//! Pinned messages through the bindings against a real `qxp serve`: both
//! sides of a one-to-one conversation pin, in a group only a role that
//! may, and a plain member is refused.
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{GroupKind, GroupRole};
use qxp_ffi::{max_pins, CoreEvent, Network, OutgoingContent, QxpClient, QxpError};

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

fn text(body: &str) -> OutgoingContent {
    OutgoingContent::Text { body: body.into(), reply_to: None, mentions: vec![], everyone: false }
}

async fn pins(client: &QxpClient, conversation: &str) -> Vec<String> {
    client.pinned_messages(conversation.to_owned()).await.unwrap().into_iter().map(|m| m.id).collect()
}

async fn has(client: &QxpClient, conversation: &str, id: &str) -> bool {
    client.message_page(conversation.to_owned(), None, 50).await.unwrap().iter().any(|m| m.id == id)
}

#[test]
fn pins_in_a_conversation_and_in_a_group_with_a_refused_member() {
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
        assert_eq!(max_pins(), 10);

        // One-to-one: Bob pins Alice's message, both show it; Alice unpins.
        let note = alice.send(bob_id.clone(), text("the door code")).await.unwrap();
        sync_until(&bob, &alice, "bob receives", async |c| has(c, &alice_id, &note).await).await;
        assert!(bob.can_pin_messages(alice_id.clone()).await.unwrap());
        alice.take_events().await.unwrap();
        bob.pin_message(alice_id.clone(), note.clone()).await.unwrap();
        sync_until(&bob, &alice, "bob's pin ordered", async |c| pins(c, &alice_id).await == [note.clone()]).await;
        sync_until(&alice, &bob, "alice sees the pin", async |c| pins(c, &bob_id).await == [note.clone()]).await;
        assert!(alice.pinned_messages(bob_id.clone()).await.unwrap()[0].pinned);
        assert!(alice.message_page(bob_id.clone(), None, 50).await.unwrap().iter().any(|m| m.id == note && m.pinned));
        let events = alice.take_events().await.unwrap();
        assert!(events.iter().any(|e| matches!(e, CoreEvent::MessageChanged { contact_id, message_id } if *contact_id == bob_id && *message_id == note)), "no event");
        alice.unpin_message(bob_id.clone(), note.clone()).await.unwrap();
        sync_until(&bob, &alice, "bob sees the unpin", async |c| pins(c, &alice_id).await.is_empty()).await;
        sync_until(&alice, &bob, "alice's unpin ordered", async |c| pins(c, &bob_id).await.is_empty()).await;
        // A message this conversation does not have, an unknown conversation.
        assert!(matches!(alice.pin_message(bob_id.clone(), "AAAAAAAAAAAAAAAAAAAAAA".into()).await, Err(QxpError::NotFound)));
        assert!(matches!(alice.pinned_messages(note.clone()).await, Err(QxpError::NotFound)));

        // Group: Alice owns it, Bob is a plain member.
        let group = alice.create_group("Climbing".into(), GroupKind::Classic).await.unwrap();
        alice.invite_contacts_to_group(group.clone(), vec![bob_id.clone()]).await.unwrap();
        sync_until(&bob, &alice, "bob joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;
        sync_until(&alice, &bob, "alice sees bob in the group", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        let rules = alice.send(group.clone(), text("the rules")).await.unwrap();
        sync_until(&bob, &alice, "bob reads the rules", async |c| has(c, &group, &rules).await).await;

        // Refused for Bob, and nothing is pinned for anyone.
        assert!(alice.can_pin_messages(group.clone()).await.unwrap());
        assert!(!bob.can_pin_messages(group.clone()).await.unwrap());
        assert!(matches!(bob.pin_message(group.clone(), rules.clone()).await, Err(QxpError::Conflict)));
        assert!(pins(&bob, &group).await.is_empty() && pins(&alice, &group).await.is_empty());
        // The one-to-one message is not one of the group's.
        assert!(matches!(alice.pin_message(group.clone(), note.clone()).await, Err(QxpError::NotFound)));

        // The owner pins: shown at once here, then by Bob.
        alice.pin_message(group.clone(), rules.clone()).await.unwrap();
        assert_eq!(pins(&alice, &group).await, std::slice::from_ref(&rules));
        sync_until(&bob, &alice, "bob sees the group pin", async |c| pins(c, &group).await == [rules.clone()]).await;
        assert!(bob.message_page(group.clone(), None, 50).await.unwrap().iter().any(|m| m.id == rules && m.pinned));
        // Bob still may not unpin it.
        assert!(matches!(bob.unpin_message(group.clone(), rules.clone()).await, Err(QxpError::Conflict)));

        // An admin may.
        let bob_member = alice.group_members(group.clone()).await.unwrap().into_iter().find(|m| !m.me).unwrap().member;
        alice.set_group_role(group.clone(), bob_member, Some(GroupRole::Admin)).await.unwrap();
        sync_until(&bob, &alice, "bob is admin", async |c| c.can_pin_messages(group.clone()).await.unwrap()).await;
        bob.unpin_message(group.clone(), rules.clone()).await.unwrap();
        assert!(pins(&bob, &group).await.is_empty());
        sync_until(&alice, &bob, "alice sees the unpin", async |c| pins(c, &group).await.is_empty()).await;
    });
}
