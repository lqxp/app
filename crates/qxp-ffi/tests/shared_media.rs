//! Shared media of a conversation through the bindings, against a real
//! `qxp serve` on 127.0.0.1: a photo, a file and a link sent by Alice show
//! in Bob's tabs, each in its own; the photo leaves when Alice deletes it.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{FileKind, SharedMediaKind};
use qxp_ffi::{MessageKind, Network, OutgoingContent, QxpClient, QxpError, VaultKey};

mod support;
use support::server::{Server, DEADLINE};

const PHOTO: &[u8] = include_bytes!("data/gps-orient6.jpg");
const KINDS: [SharedMediaKind; 4] = [SharedMediaKind::Media, SharedMediaKind::Files, SharedMediaKind::Links, SharedMediaKind::Voice];

async fn open(server: &Server) -> std::sync::Arc<QxpClient> {
    QxpClient::from_vault(server.signed_config.clone(), VaultKey::create().unwrap(), None, Vec::new(), Network::Direct).await.unwrap()
}

async fn sync_until(clients: [&QxpClient; 2], what: &str, done: impl AsyncFn() -> bool) {
    let started = Instant::now();
    while !done().await {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        for c in clients {
            let _retried = c.sync(150).await;
        }
    }
}

async fn ids(client: &QxpClient, contact: &str, kind: SharedMediaKind) -> Vec<String> {
    client.shared_media(contact.to_owned(), kind, None, 100).await.unwrap().items.into_iter().map(|i| i.message.id).collect()
}

fn text(body: &str) -> OutgoingContent {
    OutgoingContent::Text { body: body.into(), reply_to: None, mentions: Vec::new(), everyone: false }
}

#[test]
fn a_photo_a_file_and_a_link_show_in_their_tabs_until_deleted() {
    let server = Server::start(0);
    block_on(async {
        let alice = open(&server).await;
        let bob = open(&server).await;
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        let alice_id = bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        sync_until([&alice, &bob], "alice sees bob", async || !alice.contacts().await.unwrap().is_empty()).await;
        let bob_id = alice.contacts().await.unwrap().remove(0).id;

        let photo = alice.send_attachment(bob_id.clone(), FileKind::Image, "image/jpeg".into(), None, PHOTO.to_vec(), None).await.unwrap();
        let file = alice
            .send_attachment(bob_id.clone(), FileKind::File, "application/pdf".into(), Some("plan.pdf".into()), b"%PDF-1.7 plan".to_vec(), None)
            .await
            .unwrap();
        let link = alice.send(bob_id.clone(), text("the page: https://example.org/plan?v=2.")).await.unwrap();
        alice.send(bob_id.clone(), text("no link in this one")).await.unwrap();
        // Looks like the bank, goes to the other host: never listed.
        alice.send(bob_id.clone(), text("https://bank.example@evil.example/login http://example.org javascript:alert(1)")).await.unwrap();

        sync_until([&alice, &bob], "bob has the five messages", async || bob.messages(alice_id.clone()).await.unwrap().len() >= 5).await;

        for (who, contact) in [(&*bob, &alice_id), (&*alice, &bob_id)] {
            assert_eq!(ids(who, contact, SharedMediaKind::Media).await, std::slice::from_ref(&photo));
            assert_eq!(ids(who, contact, SharedMediaKind::Files).await, std::slice::from_ref(&file));
            assert_eq!(ids(who, contact, SharedMediaKind::Voice).await, Vec::<String>::new());
            let links = who.shared_media(contact.clone(), SharedMediaKind::Links, None, 100).await.unwrap();
            assert_eq!(links.items.len(), 1);
            assert_eq!((links.items[0].message.id.clone(), links.items[0].links.clone()), (link.clone(), vec!["https://example.org/plan?v=2".to_owned()]));
            assert!(links.next.is_none());
        }
        let files = bob.shared_media(alice_id.clone(), SharedMediaKind::Files, None, 100).await.unwrap();
        assert!(matches!(&files.items[0].message.kind, MessageKind::Attachment { file: FileKind::File, name: Some(n), .. } if n == "plan.pdf"));

        // Listing started no download: the file is still on the server only.
        assert!(matches!(bob.attachment_status(file.clone()).await.unwrap().full, qxp_ffi::MediaStatus::Remote | qxp_ffi::MediaStatus::Scheduled));

        // A conversation neither is in, and a bad limit.
        let nowhere = "A".repeat(alice_id.len());
        for kind in KINDS {
            assert!(bob.shared_media(nowhere.clone(), kind, None, 100).await.unwrap().items.is_empty());
        }
        assert!(matches!(bob.shared_media(alice_id.clone(), SharedMediaKind::Media, None, 0).await, Err(QxpError::Invalid)));
        assert!(matches!(bob.shared_media(alice_id.clone(), SharedMediaKind::Media, None, 101).await, Err(QxpError::Invalid)));

        // Alice deletes the photo for everyone: gone from both lists.
        alice.send(bob_id.clone(), OutgoingContent::Delete { targets: vec![photo.clone()] }).await.unwrap();
        sync_until([&alice, &bob], "the photo leaves bob's shared media", async || ids(&bob, &alice_id, SharedMediaKind::Media).await.is_empty()).await;
        assert!(ids(&alice, &bob_id, SharedMediaKind::Media).await.is_empty());
        assert_eq!(ids(&bob, &alice_id, SharedMediaKind::Files).await, [file]);
        assert_eq!(ids(&bob, &alice_id, SharedMediaKind::Links).await, [link]);
    });
}
