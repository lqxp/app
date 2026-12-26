//! The bindings against a real `qxp serve` on 127.0.0.1, over the direct
//! transport: registration, login, an invitation and a message each way;
//! a call whose media goes through a native stream, behind a local TLS
//! front that routes by ALPN as the production one does.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`, a role that may create
//! databases and roles) and the `qxp` binary (`QXP_BIN`, or the one built
//! next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::client::MessageStatus;
use qxp_core::model::{CallMedia, CallState, CallTransport, QrContent, QrVerification};
use qxp_ffi::{
    CallEvent, CallRelay, MediaDown, Network, OutgoingContent, PowProgress, Quote, QxpClient, QxpError, ReactionCount, SealedPage, StoreRepairs,
    TrackKind, VaultKey,
};

mod support;
use support::front::media_front;
use support::server::{Server, DEADLINE};

/// Syncs both clients, as two running apps would, until `done` holds for
/// the first. The sender's deposits leave during its own sync (send
/// shaping delays them). Errors are retried: a feed refused during a
/// backoff or a refill not yet possible clears on a later call.
async fn sync_until(client: &QxpClient, peer: &QxpClient, what: &str, done: impl AsyncFn(&QxpClient) -> bool) {
    let started = Instant::now();
    let mut last = None;
    while !done(client).await {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}; last error {last:?}");
        for c in [client, peer] {
            if let Err(e) = c.sync(150).await {
                last = Some(e);
            }
        }
    }
}

async fn received(client: &QxpClient, contact: &str, text: &str) -> bool {
    let messages = client.messages(contact.to_owned()).await.unwrap();
    messages.iter().any(|m| !m.from_me && m.text.as_deref() == Some(text) && m.status == MessageStatus::Received)
}

#[test]
fn register_login_invite_and_message_round_trip() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = open().await.unwrap();
        let bob = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();

        alice.login("alice".into(), "correct horse battery staple".into()).await.unwrap();
        let wrong = alice.login("alice".into(), "not the password".into()).await;
        assert!(matches!(wrong, Err(QxpError::AuthFailed)), "{wrong:?}");

        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let link = alice.create_invite().await.unwrap();
        let bob_contact = bob.accept_invite(link).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let alice_contact = alice.contacts().await.unwrap().remove(0).id;

        alice.send_text(alice_contact.clone(), "bonjour Bob".into()).await.unwrap();
        sync_until(&bob, &alice, "bob receives", async |c| received(c, &bob_contact, "bonjour Bob").await).await;
        bob.send_text(bob_contact.clone(), "salut Alice".into()).await.unwrap();
        sync_until(&alice, &bob, "alice receives", async |c| received(c, &alice_contact, "salut Alice").await).await;

        let views = bob.contacts().await.unwrap();
        let names: Vec<String> = views.iter().map(|c| c.display_name.clone()).collect();
        assert_eq!(names, ["Alice"]);
        assert!(views.iter().all(|c| !c.key_changed));
        // The state and the message store survive a restart of the client.
        let state = alice.export_state().await.unwrap();
        let messages = alice.export_message_store().await.unwrap();
        drop(alice);
        let again = QxpClient::from_signed_config(server.signed_config.clone(), Some(state), Network::Direct)
            .await
            .unwrap();
        assert!(again.messages(alice_contact.clone()).await.unwrap().is_empty());
        again.import_message_store(messages).await.unwrap();
        let texts: Vec<Option<String>> = again.messages(alice_contact).await.unwrap().into_iter().map(|m| m.text).collect();
        assert_eq!(texts, [Some("bonjour Bob".to_owned()), Some("salut Alice".to_owned())]);
    });
}

/// A client opened from a vault seals only what changed (pages first,
/// then the state) and comes back from those records with its messages;
/// a damaged record is reported as a corrupted state.
#[test]
fn vault_records_carry_the_client_across_a_restart() {
    let server = Server::start(0);
    block_on(async {
        let vault = VaultKey::create().unwrap();
        let mut pages: Vec<SealedPage> = Vec::new();
        let mut state = None;
        let mut save = async |client: &QxpClient| {
            let changes = client.take_sealed_changes().await.unwrap();
            for page in changes.pages {
                pages.retain(|p| (p.conversation.as_str(), p.index) != (page.conversation.as_str(), page.index));
                if page.sealed.is_some() {
                    pages.push(page);
                }
            }
            if changes.state.is_some() {
                state = changes.state;
            }
        };
        let alice = QxpClient::from_vault(server.signed_config.clone(), vault.clone(), None, Vec::new(), Network::Direct)
            .await
            .unwrap();
        assert!(!alice.signed_in().await.unwrap());
        let bob = QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct).await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        assert!(alice.signed_in().await.unwrap());
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let alice_id = bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let bob_id = alice.contacts().await.unwrap().remove(0).id;
        bob.send_text(alice_id, "salut Alice".into()).await.unwrap();
        sync_until(&alice, &bob, "alice receives", async |c| received(c, &bob_id, "salut Alice").await).await;
        save(&alice).await;
        assert!(state.is_some(), "a changed state is sealed");
        assert!(!pages.is_empty(), "the message page is sealed");
        let quiet = alice.take_sealed_changes().await.unwrap();
        assert!(quiet.state.is_none() && quiet.pages.is_empty(), "nothing changed, nothing to write");
        drop(alice);

        let reopen = |state: Option<Vec<u8>>, pages: Vec<SealedPage>| {
            QxpClient::from_vault(server.signed_config.clone(), vault.clone(), state, pages, Network::Direct)
        };
        let copy = |p: &SealedPage| SealedPage { conversation: p.conversation.clone(), index: p.index, sealed: p.sealed.clone() };
        let again = reopen(state.clone(), pages.iter().map(copy).collect()).await.unwrap();
        assert!(again.signed_in().await.unwrap());
        assert!(received(&again, &bob_id, "salut Alice").await);
        drop(again);

        let mut bad_state = state.clone().unwrap();
        let last = bad_state.len() - 1;
        bad_state[last] ^= 1;
        let refused = reopen(Some(bad_state), Vec::new()).await;
        assert!(matches!(refused, Err(QxpError::StateCorrupted)), "{:?}", refused.err());
        let mut moved: Vec<SealedPage> = pages.iter().map(copy).collect();
        moved[0].index += 1;
        // A page out of its place never opens: it costs its messages, not the account.
        let without = reopen(state.clone(), moved).await.unwrap();
        assert!(without.signed_in().await.unwrap());
        assert!(!received(&without, &bob_id, "salut Alice").await);
        assert_eq!(without.store_repairs().await.unwrap(), StoreRepairs { repaired: 0, lost_messages: 0, unreadable_pages: 1, settings_reset: false });
        drop(without);
        // The pages without their state: nothing to open, their texts can still be read.
        let refused = reopen(None, pages.iter().map(copy).collect()).await;
        assert!(matches!(refused, Err(QxpError::StateCorrupted)), "{:?}", refused.err());
        assert!(vault.readable_messages(pages.iter().map(copy).collect()).iter().any(|m| !m.from_me && m.text == "salut Alice"));
        let mut newer = state.unwrap();
        newer[0] = 2;
        let refused = reopen(Some(newer), Vec::new()).await;
        assert!(matches!(refused, Err(QxpError::Unsupported)), "{:?}", refused.err());
    });
}

/// Registration under a proof of work reports its progress while the
/// client thread is busy solving it; then recovery words are set up, a
/// short invite code joins two accounts, and a fresh device recovers the
/// account with the words.
#[test]
fn pow_progress_recovery_words_and_invite_code() {
    const BITS: u8 = 6;
    let server = Server::start(BITS);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = std::sync::Arc::new(open().await.unwrap());
        assert_eq!(alice.pow_progress(), None);
        let registering = {
            let alice = std::sync::Arc::clone(&alice);
            std::thread::spawn(move || block_on(alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into())))
        };
        let mut seen: Vec<PowProgress> = Vec::new();
        while !registering.is_finished() {
            if let Some(p) = alice.pow_progress() {
                seen.push(p);
            }
            std::thread::sleep(std::time::Duration::from_millis(1));
        }
        registering.join().unwrap().unwrap();
        assert!(!seen.is_empty(), "no progress seen during the proof of work");
        assert!(seen.iter().all(|p| p.expected == 1 << BITS), "{seen:?}");
        assert!(seen.windows(2).all(|w| w[0].tried <= w[1].tried), "{seen:?}");
        assert_eq!(alice.pow_progress(), None, "progress cleared after registration");

        assert!(alice.recovery_required().await.unwrap());
        let setup = alice.recovery_generate().await.unwrap();
        let words: Vec<String> = String::from_utf8(setup.words.clone()).unwrap().split(' ').map(str::to_owned).collect();
        assert_eq!(words.len(), 24);
        assert_eq!(setup.confirm.len(), 3);
        let answers = |shift: usize| -> Vec<u8> {
            let picked: Vec<&str> = setup.confirm.iter().map(|&i| words[(usize::from(i) + shift) % 24].as_str()).collect();
            picked.join(" ").into_bytes()
        };
        let wrong = alice.recovery_confirm("correct horse battery staple".into(), answers(1)).await;
        assert!(matches!(wrong, Err(QxpError::Invalid)), "{wrong:?}");
        alice.recovery_confirm("correct horse battery staple".into(), answers(0)).await.unwrap();
        assert!(!alice.recovery_required().await.unwrap());

        let bob = open().await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let code = alice.create_invite_code().await.unwrap();
        assert!(code.expires_at_ms > 0);
        let unknown = bob.accept_invite_code("0000-0000".into()).await;
        assert!(matches!(unknown, Err(QxpError::NotFound)), "{unknown:?}");
        let alice_id = bob.accept_invite_code(code.code.clone()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let bob_id = alice.contacts().await.unwrap().remove(0).id;
        assert!(!alice.contacts().await.unwrap()[0].verified);
        assert_eq!(
            alice.safety_number_with(bob_id.clone()).await.unwrap(),
            bob.safety_number_with(alice_id).await.unwrap()
        );
        let shown = alice.safety(bob_id.clone()).await.unwrap();
        alice.set_verified(bob_id.clone(), Some(shown.key)).await.unwrap();
        assert!(alice.contacts().await.unwrap()[0].verified);
        let added = alice.take_events().await.unwrap();
        assert!(added.iter().any(|e| matches!(e, qxp_ffi::CoreEvent::ConversationAdded { contact_id } if *contact_id == bob_id)), "{added:?}");
        let reused = bob.accept_invite_code(code.code).await;
        assert!(matches!(reused, Err(QxpError::NotFound)), "{reused:?}");

        let phrase = words.join(" ");
        let fresh = open().await.unwrap();
        let refused = fresh.recover("alice".into(), phrase.replacen(&words[0], &words[1], 1).into_bytes(), "x".into()).await;
        assert!(refused.is_err(), "wrong words accepted");
        fresh.recover("alice".into(), phrase.into_bytes(), "a new passphrase".into()).await.unwrap();
        fresh.login("alice".into(), "a new passphrase".into()).await.unwrap();
        let old = fresh.login("alice".into(), "correct horse battery staple".into()).await;
        assert!(matches!(old, Err(QxpError::AuthFailed)), "{old:?}");
    });
}

async fn text_of(client: &QxpClient, contact: &str, text: &str) -> Option<qxp_ffi::MessageView> {
    client.messages(contact.to_owned()).await.unwrap().into_iter().find(|m| m.text.as_deref() == Some(text))
}

/// A reply, a reaction and an edit cross the server with what the web
/// client's API gives them; the safety-number codes of both sides match
/// each other and not themselves.
#[test]
fn replies_reactions_edits_and_safety_codes() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = open().await.unwrap();
        let bob = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let alice_id = bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let bob_id = alice.contacts().await.unwrap().remove(0).id;

        let first = alice
            .send(bob_id.clone(), OutgoingContent::Text { body: "premier".into(), reply_to: None, mentions: vec![], everyone: false })
            .await
            .unwrap();
        sync_until(&bob, &alice, "bob receives", async |c| received(c, &alice_id, "premier").await).await;
        bob.send(alice_id.clone(), OutgoingContent::Text { body: "réponse".into(), reply_to: Some(first.clone()), mentions: vec![], everyone: false })
            .await
            .unwrap();
        assert!(bob.toggle_reaction(alice_id.clone(), first.clone(), "👍".into()).await.unwrap());
        sync_until(&alice, &bob, "alice sees the reply and the reaction", async |c| {
            text_of(c, &bob_id, "réponse").await.is_some() && !text_of(c, &bob_id, "premier").await.unwrap().reactions.is_empty()
        })
        .await;
        let reply = text_of(&alice, &bob_id, "réponse").await.unwrap();
        assert_eq!(
            reply.quote,
            Some(Quote::Text { id: first.clone(), from_me: true, snippet: "premier".into(), truncated: false })
        );
        let original = text_of(&alice, &bob_id, "premier").await.unwrap();
        assert_eq!(original.reactions, [ReactionCount { emoji: "👍".into(), count: 1, mine: false }]);
        assert!(!original.edited);

        alice.send(bob_id.clone(), OutgoingContent::Edit { target: first.clone(), body: "premier, corrigé".into() }).await.unwrap();
        sync_until(&bob, &alice, "bob sees the edit", async |c| {
            text_of(c, &alice_id, "premier, corrigé").await.is_some_and(|m| m.edited)
        })
        .await;
        let versions: Vec<String> = bob.edit_history(alice_id.clone(), first.clone()).await.unwrap().into_iter().map(|v| v.body).collect();
        assert_eq!(versions, ["premier", "premier, corrigé"]);
        let refused = bob.send(alice_id.clone(), OutgoingContent::Reaction { target: first.clone(), emoji: "x".into(), add: true }).await;
        assert!(matches!(refused, Err(QxpError::Invalid)), "{refused:?}");

        let newest = bob.message_page(alice_id.clone(), None, 1).await.unwrap();
        assert_eq!(newest.len(), 1);
        assert_eq!(newest[0].text.as_deref(), Some("réponse"));
        let thread: Vec<Option<String>> = bob.thread_messages(alice_id.clone(), first.clone()).await.unwrap().into_iter().map(|m| m.text).collect();
        assert_eq!(thread, [Some("premier, corrigé".to_owned()), Some("réponse".to_owned())]);
        let page = bob.message_page(alice_id.clone(), None, 50).await.unwrap();
        assert_eq!(page.iter().find(|m| m.id == first).unwrap().thread_replies, 1);
        assert_eq!(page.iter().find(|m| m.text.as_deref() == Some("réponse")).unwrap().thread_replies, 0);
        bob.send(alice_id.clone(), OutgoingContent::Text { body: "encore".into(), reply_to: Some(first.clone()), mentions: vec![], everyone: false }).await.unwrap();
        let page = bob.message_page(alice_id.clone(), None, 50).await.unwrap();
        assert_eq!(page.iter().find(|m| m.id == first).unwrap().thread_replies, 2);

        let alice_code = alice.safety_qr(bob_id.clone()).await.unwrap();
        assert!(matches!(qxp_ffi::qr_decode(alice_code.clone()), Ok(QrContent::SafetyNumber { version: 1 })));
        assert_eq!(alice.verify_qr(bob_id.clone(), alice_code.clone()).await.unwrap(), QrVerification::Mismatch);
        assert!(!alice.contacts().await.unwrap()[0].verified);
        assert_eq!(bob.verify_qr(alice_id.clone(), alice_code).await.unwrap(), QrVerification::Match);
        assert!(bob.contacts().await.unwrap()[0].verified);

        assert_eq!(alice.login_name().await.unwrap().as_deref(), Some("alice"));
        assert_eq!(alice.config_seq().await.unwrap(), Some(1));
        assert!(matches!(alice.channel_status().await, Err(QxpError::NotFound)));
    });
}

/// Drives both clients (feed and call connection) until `done` holds for
/// the events gathered so far, which it receives with the client.
async fn calls_until(
    pair: [&QxpClient; 2],
    events: &mut [Vec<CallEvent>; 2],
    what: &str,
    done: impl Fn(&[Vec<CallEvent>; 2]) -> bool,
) {
    let started = Instant::now();
    while !done(events) {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}; events {events:?}");
        for (c, ev) in pair.iter().zip(events.iter_mut()) {
            // Not connected yet, or tokens still being refilled: retried.
            let _feed = c.sync(100).await;
            let _call = c.sync_call(100).await;
            ev.extend(c.take_call_events().await.unwrap());
        }
    }
}

fn native_token(events: &[CallEvent]) -> Option<Vec<u8>> {
    events.iter().find_map(|e| match e {
        CallEvent::Relay { relay: CallRelay::Native { token }, .. } => Some(token.clone()),
        _ => None,
    })
}

#[test]
fn a_call_over_tor_carries_frames_on_native_media_streams() {
    let server = Server::start(0);
    let (front, cert) = media_front(server.native_port);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = open().await.unwrap();
        let bob = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        for c in [&alice, &bob] {
            c.redirect_media_for_tests("localhost".into(), front, cert.clone()).await.unwrap();
        }
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let bob_contact = bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let alice_contact = alice.contacts().await.unwrap().remove(0).id;

        // Nothing to drive before a call is connected.
        assert!(matches!(alice.sync_call(10).await, Err(QxpError::State { .. })));
        let audio = CallMedia { audio: true, video: false, screen: false };
        let call = alice.start_call(alice_contact, audio).await.unwrap();
        let mut events = [Vec::new(), Vec::new()];
        let started = Instant::now();
        // The first call token comes with a refill during a later sync.
        while let Err(e) = alice.connect_call(call.clone()).await {
            assert!(started.elapsed() < DEADLINE, "alice cannot join: {e:?}");
            alice.sync(100).await.unwrap_or(());
        }
        calls_until([&alice, &bob], &mut events, "bob rings", |ev| {
            ev[1].iter().any(|e| matches!(e, CallEvent::Incoming { call_id, contact_id, media } if *call_id == call && *contact_id == bob_contact && *media == audio))
        })
        .await;
        bob.accept_call(call.clone()).await.unwrap();
        let started = Instant::now();
        while let Err(e) = bob.connect_call(call.clone()).await {
            assert!(started.elapsed() < DEADLINE, "bob cannot join: {e:?}");
            bob.sync(100).await.unwrap_or(());
        }
        assert!(matches!(bob.connect_call(call.clone()).await, Err(QxpError::State { .. })));

        for c in [&alice, &bob] {
            c.open_call_media(CallTransport::Tor).await.unwrap();
        }
        calls_until([&alice, &bob], &mut events, "both get a stream token", |ev| ev.iter().all(|e| native_token(e).is_some())).await;
        let a_stream = alice.open_media_stream(native_token(&events[0]).unwrap()).await.unwrap();
        let b_stream = bob.open_media_stream(native_token(&events[1]).unwrap()).await.unwrap();
        assert!(matches!(alice.open_media_stream(vec![1; 31]).await, Err(QxpError::Invalid)));

        a_stream.declare_track(0, TrackKind::Audio, 1).unwrap();
        let payload = b"an SFrame frame through the relay".to_vec();
        // Bob may attach after alice's first frames: alice sends until one
        // arrives as sent. The call connections are kept alive meanwhile.
        let mut got = None;
        for i in 1..=200u32 {
            a_stream.send_frame(0, 0, i * 960, payload.clone()).unwrap();
            let next = futures::future::select(
                Box::pin(b_stream.receive()),
                Box::pin(async {
                    let _call = bob.sync_call(50).await;
                }),
            )
            .await;
            if let futures::future::Either::Left((Ok(MediaDown::Frame { payload: p, packet, .. }), _)) = next {
                assert!(!packet);
                got = Some(p);
                break;
            }
            let _call = alice.sync_call(10).await;
        }
        assert_eq!(got.as_deref(), Some(&payload[..]), "no frame from alice reached bob");
        assert!(matches!(a_stream.send_frame(0, 0, 0, Vec::new()), Err(QxpError::Invalid)));

        // Hanging up ends the media session: the relay closes the stream.
        alice.hang_up(call.clone()).await.unwrap();
        let started = Instant::now();
        loop {
            assert!(started.elapsed() < DEADLINE, "alice's stream still open after she left");
            if matches!(a_stream.receive().await, Err(QxpError::Stopped)) {
                break;
            }
        }
        calls_until([&alice, &bob], &mut events, "bob sees the end", |ev| {
            ev[1].iter().any(|e| matches!(e, CallEvent::State { state: CallState::Ended { .. }, .. }))
        })
        .await;
        b_stream.end();
    });
}

/// A group through the bindings: Alice invites her contact Bob, who joins
/// on his own; a mention, a poll, a role and a mute cross the server, and
/// the admin log keeps the changes.
#[test]
fn groups_invite_mentions_polls_roles_and_the_admin_log() {
    use qxp_core::model::{GroupKind, GroupRole};
    use qxp_ffi::{AdminAction, MessageKind};
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = open().await.unwrap();
        let bob = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let bob_contact = alice.contacts().await.unwrap().remove(0).id;

        let group = alice.create_group("Climbing".into(), GroupKind::Community).await.unwrap();
        assert_eq!(alice.groups().await.unwrap()[0].own_role, Some(GroupRole::Owner));
        alice.invite_contacts_to_group(group.clone(), vec![bob_contact]).await.unwrap();
        sync_until(&bob, &alice, "bob joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;
        sync_until(&alice, &bob, "alice sees bob in the group", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        let members = alice.group_members(group.clone()).await.unwrap();
        let bob_member = members.iter().find(|m| !m.me).unwrap().member.clone();

        alice
            .send(group.clone(), OutgoingContent::Text { body: "on y va".into(), reply_to: None, mentions: vec![], everyone: true })
            .await
            .unwrap();
        sync_until(&bob, &alice, "bob reads the mention", async |c| {
            c.message_page(group.clone(), None, 20).await.unwrap().iter().any(|m| m.text.as_deref() == Some("on y va") && m.sender.is_some())
        })
        .await;
        assert!(bob.take_events().await.unwrap().iter().any(|e| matches!(e, qxp_ffi::CoreEvent::Mentioned { contact_id, .. } if *contact_id == group)));

        let poll = alice.create_poll(group.clone(), "Samedi ?".into(), vec!["oui".into(), "non".into()], false, None).await.unwrap();
        sync_until(&bob, &alice, "bob sees the poll", async |c| {
            c.message_page(group.clone(), None, 20).await.unwrap().iter().any(|m| m.kind == MessageKind::Poll { question: "Samedi ?".into() })
        })
        .await;
        bob.vote_poll(group.clone(), poll.clone(), 0b01).await.unwrap();
        sync_until(&alice, &bob, "alice counts the vote", async |c| c.poll(group.clone(), poll.clone()).await.unwrap().voters == 1).await;
        let tally = alice.poll(group.clone(), poll.clone()).await.unwrap();
        assert_eq!(tally.options[0].voters, std::slice::from_ref(&bob_member));
        assert!(tally.can_close);

        alice.set_group_role(group.clone(), bob_member.clone(), Some(GroupRole::Moderator)).await.unwrap();
        alice.mute_group_member(group.clone(), bob_member.clone(), Some(u64::MAX)).await.unwrap();
        sync_until(&bob, &alice, "bob is a muted moderator", async |c| {
            c.group_members(group.clone()).await.unwrap().iter().any(|m| m.me && m.role == Some(GroupRole::Moderator) && m.muted_until_ms.is_some())
        })
        .await;
        // Read where the commits were received: the committer's own log
        // has no role change (lqxp int-e b1cbc67, recorded as a core gap).
        let log = bob.group_admin_log(group.clone()).await.unwrap();
        assert!(log.iter().any(|e| e.action == AdminAction::RoleChanged { member: bob_member.clone(), role: Some(GroupRole::Moderator) }), "{log:?}");
        assert!(log.iter().any(|e| matches!(&e.action, AdminAction::Muted { member, .. } if *member == bob_member)), "{log:?}");
        let link = alice.create_group_invite(group.clone(), 0, true, 7).await.unwrap();
        assert!(!link.is_empty());
    });
}

/// A photo with GPS and camera details in its EXIF crosses the server
/// without them: the bindings strip it before the core sees it, the
/// receiver fetches, checks and opens it from the media blobs the vault
/// would hold.
#[test]
fn an_image_is_sent_without_its_metadata() {
    use qxp_core::model::FileKind;
    use qxp_ffi::MediaStatus;
    const DIRTY: &[u8] = include_bytes!("data/gps-orient6.jpg");
    let server = Server::start(0);
    block_on(async {
        let alice = QxpClient::from_vault(server.signed_config.clone(), VaultKey::create().unwrap(), None, Vec::new(), Network::Direct)
            .await
            .unwrap();
        let bob = QxpClient::from_vault(server.signed_config.clone(), VaultKey::create().unwrap(), None, Vec::new(), Network::Direct)
            .await
            .unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let alice_id = bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let bob_id = alice.contacts().await.unwrap().remove(0).id;

        assert!(matches!(
            alice.send_attachment(bob_id.clone(), FileKind::Image, "image/png".into(), None, b"not an image".to_vec(), None).await,
            Err(QxpError::Invalid)
        ));
        alice.send_attachment(bob_id, FileKind::Image, "image/jpeg".into(), None, DIRTY.to_vec(), None).await.unwrap();
        let mut blobs: std::collections::HashMap<(String, u32), Vec<u8>> = std::collections::HashMap::new();
        let started = Instant::now();
        let (media, pieces) = loop {
            assert!(started.elapsed() < DEADLINE, "the image never became ready on bob's side");
            for c in [&alice, &bob] {
                let _retried = c.sync(150).await;
            }
            for change in bob.take_sealed_changes().await.unwrap().media {
                match change.bytes {
                    Some(bytes) => {
                        blobs.insert((change.media, change.piece), bytes);
                    }
                    None => blobs.retain(|k, _| k.0 != change.media),
                }
            }
            let Some(message) = bob.messages(alice_id.clone()).await.unwrap().into_iter().find(|m| matches!(m.kind, qxp_ffi::MessageKind::Attachment { .. })) else {
                continue;
            };
            match bob.attachment_status(message.id.clone()).await.unwrap().full {
                MediaStatus::Remote => bob.fetch_attachment(message.id, false).await.unwrap(),
                MediaStatus::Checking { media, pieces } => {
                    let all: Vec<u8> = (0..pieces).flat_map(|p| blobs[&(media.clone(), p)].clone()).collect();
                    bob.check_media(media, all).await.unwrap();
                }
                MediaStatus::Ready { media, pieces, inline, .. } => {
                    assert!(inline, "a checked JPEG shows in the chat");
                    break (media, pieces);
                }
                MediaStatus::Failed { failure } => panic!("download failed: {failure:?}"),
                _ => {}
            }
        };
        let mut received = Vec::new();
        for piece in 0..pieces {
            let blob = blobs.get(&(media.clone(), piece)).cloned();
            received.extend(bob.open_media_piece(media.clone(), piece, blob).await.unwrap());
        }
        assert!(received.starts_with(&[0xFF, 0xD8]), "a JPEG arrived");
        for planted in [&b"ExampleCam"[..], b"SN-0042-7731", b"48,51", b"Alice Example", b"xpacket", b"ICC_PROFILE"] {
            assert!(DIRTY.windows(planted.len()).any(|w| w == planted), "fixture lost its metadata");
            assert!(!received.windows(planted.len()).any(|w| w == planted), "metadata crossed the server");
        }
    });
}

/// Retries `step` until it gives a value, syncing `clients` in between:
/// the pairing objects need tokens, which come with refills during syncs.
async fn until<T>(clients: &[&QxpClient], what: &str, step: impl AsyncFn() -> Option<T>) -> T {
    let started = Instant::now();
    loop {
        if let Some(value) = step().await {
            return value;
        }
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        for c in clients {
            let _refill = c.sync(100).await;
        }
    }
}

/// The pairing steps through the bindings: the new device reads the code,
/// both show the same short code, the user confirms it on the new device
/// and picks it on the first one, which then receives the new device's
/// household KeyPackage. A wrong pick ends the pairing.
#[test]
fn a_new_device_pairs_up_to_its_key_package() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let phone = open().await.unwrap();
        phone.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        let laptop = open().await.unwrap();
        laptop.login("alice".into(), "correct horse battery staple".into()).await.unwrap();
        for c in [&phone, &laptop] {
            let _refill = c.sync(100).await;
        }
        let code = phone.household_pair_start("Pixel phone".into()).await.unwrap();
        assert_eq!(phone.household_pair_codes().await.unwrap(), None);
        until(&[&phone, &laptop], "the new device reads the code", async || laptop.household_pair_scan(code.clone(), "laptop".into()).await.ok()).await;
        // The first device answers when it looks for the codes; the new one then reveals its own.
        let sas = until(&[&phone, &laptop], "a short code on the new device", async || {
            let _not_yet = phone.household_pair_codes().await;
            laptop.household_pair_code().await.ok().flatten()
        })
        .await;
        let codes = until(&[&phone, &laptop], "three codes on the first device", async || phone.household_pair_codes().await.ok().flatten()).await;
        assert_eq!(codes.iter().filter(|c| **c == sas).count(), 1);
        laptop.household_pair_confirm().await.unwrap();
        let pick = codes.iter().position(|c| *c == sas).unwrap();
        phone.household_pair_choose(u32::try_from(pick).unwrap()).await.unwrap();
        assert!(!laptop.household_pair_join().await.unwrap(), "no Welcome yet");
        until(&[&phone, &laptop], "the new device's KeyPackage", async || phone.household_pair_key_package().await.ok().flatten()).await;
        // A device that logged in has no name of its own (the household
        // transfer, whose Welcome the bindings cannot forge, brings it).
        assert_eq!(laptop.display_name().await.unwrap(), "");
        assert_eq!(phone.display_name().await.unwrap(), "Alice");

        let code = phone.household_pair_start("Pixel phone".into()).await.unwrap();
        let tablet = open().await.unwrap();
        tablet.login("alice".into(), "correct horse battery staple".into()).await.unwrap();
        until(&[&phone, &tablet], "the tablet reads the code", async || tablet.household_pair_scan(code.clone(), "tablet".into()).await.ok()).await;
        let sas = until(&[&phone, &tablet], "a short code on the tablet", async || {
            let _not_yet = phone.household_pair_codes().await;
            tablet.household_pair_code().await.ok().flatten()
        })
        .await;
        let codes = until(&[&phone, &tablet], "three codes again", async || phone.household_pair_codes().await.ok().flatten()).await;
        let wrong = codes.iter().position(|c| *c != sas).unwrap();
        assert!(matches!(phone.household_pair_choose(u32::try_from(wrong).unwrap()).await, Err(QxpError::AuthFailed)));
    });
}
