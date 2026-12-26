//! Star / saved messages through the bindings against a real `qxp serve`:
//! a star is this device's own mark, the other side never learns it, a
//! plain group member stars without any role, and the "Saved" list spans
//! the conversations. Needs PostgreSQL and the `qxp` binary, as
//! `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::GroupKind;
use qxp_ffi::{CoreEvent, Network, OutgoingContent, QxpClient, QxpError};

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

async fn saved(client: &QxpClient) -> Vec<String> {
    client.saved_messages().await.unwrap().into_iter().map(|m| m.message.id).collect()
}

async fn has(client: &QxpClient, conversation: &str, id: &str) -> bool {
    client.message_page(conversation.to_owned(), None, 50).await.unwrap().iter().any(|m| m.id == id)
}

#[test]
fn a_star_is_local_and_the_list_spans_conversations() {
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
        assert!(saved(&alice).await.is_empty() && saved(&bob).await.is_empty());

        // Bob stars Alice's message: his list and the bubble show it.
        let note = alice.send(bob_id.clone(), text("the door code")).await.unwrap();
        sync_until(&bob, &alice, "bob receives", async |c| has(c, &alice_id, &note).await).await;
        bob.take_events().await.unwrap();
        bob.set_saved(alice_id.clone(), note.clone(), true).await.unwrap();
        assert_eq!(saved(&bob).await, std::slice::from_ref(&note));
        assert!(bob.saved_messages().await.unwrap()[0].message.saved);
        assert!(bob.message_page(alice_id.clone(), None, 50).await.unwrap().iter().any(|m| m.id == note && m.saved));
        let events = bob.take_events().await.unwrap();
        assert!(
            events.iter().any(|e| matches!(e, CoreEvent::MessageChanged { contact_id, message_id } if *contact_id == alice_id && *message_id == note)),
            "no event"
        );
        // Starring again changes nothing, and unknown targets are refused.
        bob.set_saved(alice_id.clone(), note.clone(), true).await.unwrap();
        assert!(bob.take_events().await.unwrap().is_empty());
        assert!(matches!(bob.set_saved(alice_id.clone(), "AAAAAAAAAAAAAAAAAAAAAA".into(), true).await, Err(QxpError::NotFound)));
        assert!(matches!(bob.set_saved(note.clone(), note.clone(), true).await, Err(QxpError::NotFound)));

        // A group too, where Bob is a plain member without any role.
        let group = alice.create_group("Climbing".into(), GroupKind::Classic).await.unwrap();
        alice.invite_contacts_to_group(group.clone(), vec![bob_id.clone()]).await.unwrap();
        sync_until(&bob, &alice, "bob joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;
        sync_until(&alice, &bob, "alice sees bob in the group", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        let rules = alice.send(group.clone(), text("the rules")).await.unwrap();
        sync_until(&bob, &alice, "bob reads the rules", async |c| has(c, &group, &rules).await).await;
        assert!(!bob.can_pin_messages(group.clone()).await.unwrap());
        bob.set_saved(group.clone(), rules.clone(), true).await.unwrap();

        // The list spans both conversations, and Alice never sees a star.
        let list = saved(&bob).await;
        assert_eq!(list.len(), 2);
        assert!(list.contains(&note) && list.contains(&rules));
        alice.send(bob_id.clone(), text("after the stars")).await.unwrap();
        sync_until(&bob, &alice, "bob reads on", async |c| c.message_page(alice_id.clone(), None, 50).await.unwrap().iter().any(|m| m.text.as_deref() == Some("after the stars"))).await;
        sync_until(&alice, &bob, "alice reads her own", async |c| has(c, &bob_id, &note).await).await;
        assert!(saved(&alice).await.is_empty(), "a star is never sent");
        assert!(!alice.message_page(bob_id.clone(), None, 50).await.unwrap().iter().any(|m| m.saved));

        // Unstarring removes only our own mark.
        bob.set_saved(alice_id.clone(), note.clone(), false).await.unwrap();
        assert_eq!(saved(&bob).await, std::slice::from_ref(&rules));
        alice.set_saved(group.clone(), rules.clone(), true).await.unwrap();
        assert_eq!(saved(&alice).await, std::slice::from_ref(&rules));
        assert_eq!(saved(&bob).await, [rules]);
    });
}
