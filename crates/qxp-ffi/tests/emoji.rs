//! Emoji picker preferences through the bindings against a real
//! `qxp serve`: the recently used emoji and the skin tone survive a
//! restart, anything but one RGI emoji is refused, and a recent emoji
//! reacts to a message the contact then sees.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_ffi::{Network, QxpClient, QxpError};

mod support;
use support::server::{Server, DEADLINE};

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

#[test]
fn emoji_prefs_survive_a_restart_and_react() {
    let server = Server::start(0);
    block_on(async {
        let open = |state| QxpClient::from_signed_config(server.signed_config.clone(), state, Network::Direct);
        let alice = open(None).await.unwrap();
        let bob = open(None).await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();

        let empty = alice.emoji_prefs().await.unwrap();
        assert!(empty.recent.is_empty());
        assert_eq!(empty.tone, 0);
        for bad in ["", "a", "👍👍", "\u{2764}", "\u{1f3fb}", "<img>"] {
            let refused = alice.note_emoji_used(bad.into()).await;
            assert!(matches!(refused, Err(QxpError::Invalid)), "{bad:?}: {refused:?}");
        }
        assert!(matches!(alice.set_emoji_tone(6).await, Err(QxpError::Invalid)));

        alice.note_emoji_used("👍\u{1f3fd}".into()).await.unwrap();
        alice.note_emoji_used("🎉".into()).await.unwrap();
        assert_eq!(alice.set_emoji_tone(3).await.unwrap().recent, ["🎉", "👍\u{1f3fd}"]);

        // A restart keeps them.
        let state = alice.export_state().await.unwrap();
        drop(alice);
        let alice = open(Some(state)).await.unwrap();
        let kept = alice.emoji_prefs().await.unwrap();
        assert_eq!((kept.recent.as_slice(), kept.tone), (["🎉".to_owned(), "👍\u{1f3fd}".to_owned()].as_slice(), 3));

        // The first recent reacts to Bob's message; Bob sees it, and
        // has no preferences of Alice's.
        let link = alice.create_invite().await.unwrap();
        let at_bob = bob.accept_invite(link).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let at_alice = alice.contacts().await.unwrap().remove(0).id;
        bob.send_text(at_bob.clone(), "hello".into()).await.unwrap();
        sync_until(&alice, &bob, "alice receives", async |c| c.messages(at_alice.clone()).await.unwrap().iter().any(|m| !m.from_me)).await;
        let target = alice.messages(at_alice.clone()).await.unwrap().into_iter().find(|m| !m.from_me).unwrap().id;
        assert!(alice.toggle_reaction(at_alice.clone(), target.clone(), kept.recent[0].clone()).await.unwrap());
        sync_until(&bob, &alice, "bob sees the reaction", async |c| {
            c.messages(at_bob.clone()).await.unwrap().iter().any(|m| m.id == target && m.reactions.iter().any(|r| r.emoji == "🎉" && r.count == 1))
        })
        .await;
        assert!(bob.emoji_prefs().await.unwrap().recent.is_empty());
    });
}
