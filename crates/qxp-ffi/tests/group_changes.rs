//! Replies, edits, reactions and own deletes in a group through the
//! bindings against a real `qxp serve`; a member may not edit or delete
//! another member's message. Open invite links are listed and revoked.
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::GroupKind;
use qxp_ffi::{MessageKind, MessageView, Network, OutgoingContent, Quote, QxpClient, QxpError, VaultKey};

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

fn text(body: &str, reply_to: Option<String>) -> OutgoingContent {
    OutgoingContent::Text { body: body.into(), reply_to, mentions: vec![], everyone: false }
}

async fn message(client: &QxpClient, conversation: &str, id: &str) -> Option<MessageView> {
    client.message_page(conversation.to_owned(), None, 50).await.unwrap().into_iter().find(|m| m.id == id)
}

#[test]
fn a_member_replies_reacts_edits_and_deletes_in_a_group_and_not_for_others() {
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
        let bob_id = alice.contacts().await.unwrap().remove(0).id;
        let group = alice.create_group("Climbing".into(), GroupKind::Classic).await.unwrap();
        alice.invite_contacts_to_group(group.clone(), vec![bob_id]).await.unwrap();
        sync_until(&bob, &alice, "bob joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;
        sync_until(&alice, &bob, "alice sees bob in the group", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        let rules = alice.send(group.clone(), text("the rules", None)).await.unwrap();
        sync_until(&bob, &alice, "bob reads the rules", async |c| message(c, &group, &rules).await.is_some()).await;
        assert_eq!(bob.unread_count(group.clone()).await.unwrap(), 1, "a group counts its unread messages");

        // Bob may not change Alice's message.
        let edit = OutgoingContent::Edit { target: rules.clone(), body: "no rules".into() };
        assert!(matches!(bob.send(group.clone(), edit).await, Err(QxpError::Core { .. })));
        assert!(matches!(bob.send(group.clone(), OutgoingContent::Delete { targets: vec![rules.clone()] }).await, Err(QxpError::Core { .. })));

        // Bob answers, Alice reacts, Bob edits his answer.
        let answer = bob.send(group.clone(), text("read them", Some(rules.clone()))).await.unwrap();
        sync_until(&alice, &bob, "alice reads the answer", async |c| message(c, &group, &answer).await.is_some()).await;
        let quoted = message(&alice, &group, &answer).await.unwrap().quote;
        assert!(matches!(quoted, Some(Quote::Text { ref id, from_me: true, .. }) if *id == rules), "{quoted:?}");
        assert!(alice.toggle_reaction(group.clone(), answer.clone(), "\u{1f44d}".into()).await.unwrap());
        bob.send(group.clone(), OutgoingContent::Edit { target: answer.clone(), body: "read them twice".into() }).await.unwrap();
        sync_until(&bob, &alice, "bob sees the reaction", async |c| message(c, &group, &answer).await.is_some_and(|m| m.reactions.len() == 1 && !m.reactions[0].mine)).await;
        sync_until(&alice, &bob, "alice sees the edit", async |c| message(c, &group, &answer).await.is_some_and(|m| m.edited && m.text.as_deref() == Some("read them twice"))).await;
        let versions = alice.edit_history(group.clone(), answer.clone()).await.unwrap();
        assert_eq!(versions.iter().map(|v| v.body.as_str()).collect::<Vec<_>>(), ["read them", "read them twice"]);

        // Bob deletes his answer for everyone; Alice's message stays.
        bob.send(group.clone(), OutgoingContent::Delete { targets: vec![answer.clone()] }).await.unwrap();
        sync_until(&alice, &bob, "alice sees the delete", async |c| message(c, &group, &answer).await.is_some_and(|m| m.kind == MessageKind::Deleted)).await;
        assert_eq!(message(&alice, &group, &rules).await.unwrap().text.as_deref(), Some("the rules"));

        // The open links are listed; a revoked one leaves the list.
        alice.create_group_invite(group.clone(), 3, true, 7).await.unwrap();
        let links = alice.group_invite_links(group.clone()).await.unwrap();
        assert_eq!(links.iter().map(|l| (l.uses, l.used, l.approval)).collect::<Vec<_>>(), [(3, 0, true)]);
        alice.revoke_group_invite(group.clone(), links[0].invite.clone()).await.unwrap();
        assert!(alice.group_invite_links(group.clone()).await.unwrap().is_empty());
    });
}

const WEBP: &[u8] = include_bytes!("../../../../lqxp/crates/qxp-core/tests/data/media/meta.webp");
const PNG: &[u8] = include_bytes!("../../../../lqxp/crates/qxp-core/tests/data/media/meta.png");

/// A group's description and image: set by its owner, read by a member,
/// refused for a plain member, a PNG and a description over 512 bytes.
#[test]
fn an_owner_sets_the_group_description_and_image_and_a_member_reads_them() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_vault(server.signed_config.clone(), VaultKey::create().unwrap(), None, Vec::new(), Network::Direct);
        let alice = open().await.unwrap();
        let bob = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.login("alice".into(), "correct horse battery staple".into()).await.unwrap();
        bob.login("bob".into(), "another long passphrase".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let bob_id = alice.contacts().await.unwrap().remove(0).id;
        let group = alice.create_group("Climbing".into(), GroupKind::Classic).await.unwrap();
        alice.invite_contacts_to_group(group.clone(), vec![bob_id]).await.unwrap();
        sync_until(&bob, &alice, "bob joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;

        assert!(alice.group_about(group.clone()).await.unwrap().may_edit);
        assert!(!bob.group_about(group.clone()).await.unwrap().may_edit);
        assert_eq!(alice.group_about(group.clone()).await.unwrap().description, None);

        // Refusals first.
        assert!(matches!(bob.set_group_description(group.clone(), "mine".into()).await, Err(QxpError::Core { .. })));
        assert!(matches!(bob.set_group_image(group.clone(), Some(WEBP.to_vec())).await, Err(QxpError::Core { .. })));
        assert!(matches!(alice.set_group_image(group.clone(), Some(PNG.to_vec())).await, Err(QxpError::Invalid)));
        assert!(alice.set_group_description(group.clone(), "x".repeat(513)).await.is_err());
        assert_eq!(alice.group_about(group.clone()).await.unwrap().description, None);

        alice.set_group_description(group.clone(), "Saturdays at the crag".into()).await.unwrap();
        alice.set_group_image(group.clone(), Some(WEBP.to_vec())).await.unwrap();
        let seen = async |c: &QxpClient| c.group_about(group.clone()).await.unwrap();
        let mine = seen(&alice).await;
        assert_eq!(mine.description.as_deref(), Some("Saturdays at the crag"));
        assert!(mine.has_image);
        let mut about = seen(&bob).await;
        let started = Instant::now();
        while about.description.is_none() || about.image.is_none() {
            assert!(started.elapsed() < DEADLINE, "bob never got the group info: {about:?}");
            for c in [&alice, &bob] {
                let _ = c.sync(150).await;
            }
            about = seen(&bob).await;
        }
        assert_eq!(about.description.as_deref(), Some("Saturdays at the crag"));
        assert!(about.has_image && !about.may_edit);
        // The vault holds the image's piece once fetched; the app opens it from there.
        let media = about.image.unwrap();
        let mut blobs: std::collections::BTreeMap<u32, Vec<u8>> = std::collections::BTreeMap::new();
        let started = Instant::now();
        while !blobs.contains_key(&0) {
            assert!(started.elapsed() < DEADLINE, "the image never reached bob's vault");
            let _ = bob.sync(150).await;
            for change in bob.take_sealed_changes().await.unwrap().media {
                if let (true, Some(bytes)) = (change.media == media, change.bytes) {
                    blobs.insert(change.piece, bytes);
                }
            }
        }
        let mut opened = Vec::new();
        for (piece, blob) in blobs {
            opened.extend(bob.open_media_piece(media.clone(), piece, Some(blob)).await.unwrap());
        }
        assert!(opened.starts_with(b"RIFF") && opened.len() > 100, "a WebP came back");

        // An admin clears both; a member sees them gone.
        alice.set_group_description(group.clone(), String::new()).await.unwrap();
        alice.set_group_image(group.clone(), None).await.unwrap();
        let cleared = seen(&alice).await;
        assert!((cleared.description.clone(), cleared.has_image) == (None, false), "{cleared:?}");
    });
}
