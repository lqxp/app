//! Chat-list flags through the bindings against a real `qxp serve`: pin,
//! archive, mark unread and a nickname survive a restart; a new message
//! brings an archived chat back; marking read from the list clears the
//! count; clearing the history keeps the conversation.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::household::sync::SyncMessage;
use qxp_ffi::{ChatFlags, Network, QxpClient, QxpError};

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

async fn texts(client: &QxpClient, contact: &str) -> Vec<String> {
    client.messages(contact.to_owned()).await.unwrap().into_iter().filter(|m| !m.from_me).filter_map(|m| m.text).collect()
}

fn flags(pinned: bool, archived: bool, marked_unread: bool, nickname: Option<&str>) -> ChatFlags {
    ChatFlags { pinned, archived, marked_unread, nickname: nickname.map(str::to_owned) }
}

#[test]
fn chat_flags_survive_a_restart_and_follow_the_messages() {
    let server = Server::start(0);
    block_on(async {
        let open = |state| QxpClient::from_signed_config(server.signed_config.clone(), state, Network::Direct);
        let alice = open(None).await.unwrap();
        let bob = open(None).await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let link = alice.create_invite().await.unwrap();
        let at_bob = bob.accept_invite(link).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
        let at_alice = alice.contacts().await.unwrap().remove(0).id;

        assert!(alice.chat_flags().await.unwrap().is_empty());
        let set = flags(true, true, true, Some("Bobby"));
        alice.set_chat_flags(at_alice.clone(), set.clone()).await.unwrap();
        for bad in ["", " Bob", "Bo\nb", &"n".repeat(65)] {
            let refused = alice.set_chat_flags(at_alice.clone(), flags(false, false, false, Some(bad))).await;
            assert!(matches!(refused, Err(QxpError::Invalid)), "{bad:?}: {refused:?}");
        }
        let unknown = alice.set_chat_flags("A".repeat(at_alice.len()), flags(true, false, false, None)).await;
        assert!(matches!(unknown, Err(QxpError::NotFound)), "{unknown:?}");

        // The snapshot for the user's other devices carries the change;
        // the household group seals it, never the server in clear.
        let Ok(SyncMessage::ChatFlags(sent)) = SyncMessage::decode(&alice.chat_flags_sync().await.unwrap()) else {
            panic!("not a chat flags snapshot");
        };
        assert_eq!(sent.len(), 1);
        assert_eq!(sent[0].flags, set);
        let Ok(SyncMessage::ChatFlags(none)) = SyncMessage::decode(&bob.chat_flags_sync().await.unwrap()) else {
            panic!("not a chat flags snapshot");
        };
        assert!(none.is_empty());

        // A restart keeps them.
        let state = alice.export_state().await.unwrap();
        drop(alice);
        let alice = open(Some(state)).await.unwrap();
        let kept = alice.chat_flags().await.unwrap();
        assert_eq!(kept.len(), 1);
        assert_eq!((kept[0].contact_id.as_str(), &kept[0].flags), (at_alice.as_str(), &set));

        // A message from Bob brings the archived chat back; the pin, the
        // unread mark and the nickname stay.
        bob.send_text(at_bob.clone(), "one".into()).await.unwrap();
        sync_until(&alice, &bob, "alice receives", async |c| texts(c, &at_alice).await == ["one"]).await;
        assert_eq!(alice.chat_flags().await.unwrap()[0].flags, flags(true, false, true, Some("Bobby")));
        assert_eq!(alice.unread_count(at_alice.clone()).await.unwrap(), 1);

        // Read from the list: nothing unread, no mark.
        alice.mark_chat_read(at_alice.clone()).await.unwrap();
        assert_eq!(alice.unread_count(at_alice.clone()).await.unwrap(), 0);
        assert_eq!(alice.chat_flags().await.unwrap()[0].flags, flags(true, false, false, Some("Bobby")));

        // The history goes, the conversation and its flags stay, and the
        // next message arrives as before.
        alice.clear_history(at_alice.clone()).await.unwrap();
        assert!(alice.messages(at_alice.clone()).await.unwrap().is_empty());
        assert_eq!(alice.contacts().await.unwrap().len(), 1);
        bob.send_text(at_bob.clone(), "two".into()).await.unwrap();
        sync_until(&alice, &bob, "alice receives again", async |c| texts(c, &at_alice).await == ["two"]).await;
        assert_eq!(alice.unread_count(at_alice.clone()).await.unwrap(), 1);
        assert_eq!(texts(&bob, &at_bob).await, Vec::<String>::new(), "bob keeps his copy of what he sent");
        assert_eq!(bob.messages(at_bob.clone()).await.unwrap().len(), 2);

        // Bob learns nothing of it: no flag on his side.
        assert!(bob.chat_flags().await.unwrap().is_empty());
    });
}
