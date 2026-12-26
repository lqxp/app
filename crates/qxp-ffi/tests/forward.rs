//! Forwarding through the bindings against a real `qxp serve`: Bob
//! forwards a text and a photo of Alice to Carol, who sees them as Bob's,
//! marked forwarded, with the same bytes. Needs PostgreSQL
//! (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary (`QXP_BIN`).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::collections::HashMap;
use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::FileKind;
use qxp_ffi::{ForwardNeeds, MediaStatus, MessageKind, MessageView, Network, QxpClient, QxpError, VaultKey};

mod support;
use support::server::{Server, DEADLINE};

/// The app's vault of media blobs, by (media, piece).
type Blobs = HashMap<(String, u32), Vec<u8>>;

async fn save_blobs(client: &QxpClient, blobs: &mut Blobs) {
    for change in client.take_sealed_changes().await.unwrap().media {
        match change.bytes {
            Some(bytes) => {
                blobs.insert((change.media, change.piece), bytes);
            }
            None => blobs.retain(|k, _| k.0 != change.media),
        }
    }
}

/// Syncs every client until `step` gives a value.
async fn until<T>(clients: &[&QxpClient], what: &str, step: impl AsyncFn() -> Option<T>) -> T {
    let started = Instant::now();
    loop {
        if let Some(value) = step().await {
            return value;
        }
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        for c in clients {
            let _retried = c.sync(150).await;
        }
    }
}

async fn find(client: &QxpClient, contact: &str, wanted: impl Fn(&MessageView) -> bool) -> Option<MessageView> {
    client.messages(contact.to_owned()).await.unwrap().into_iter().find(|m| wanted(m))
}

/// Downloads the file of `message` and returns its plaintext, as the app
/// does before it shows (or forwards) it.
async fn open_file(clients: &[&QxpClient], client: &QxpClient, blobs: &mut Blobs, message: &str) -> Vec<u8> {
    let started = Instant::now();
    let (media, pieces) = loop {
        assert!(started.elapsed() < DEADLINE, "the file never became ready");
        for c in clients {
            let _retried = c.sync(150).await;
        }
        save_blobs(client, blobs).await;
        match client.attachment_status(message.to_owned()).await.unwrap().full {
            MediaStatus::Remote => client.fetch_attachment(message.to_owned(), false).await.unwrap(),
            MediaStatus::Checking { media, pieces } => {
                let all: Vec<u8> = (0..pieces).flat_map(|p| blobs[&(media.clone(), p)].clone()).collect();
                client.check_media(media, all).await.unwrap();
            }
            MediaStatus::Ready { media, pieces, .. } => break (media, pieces),
            MediaStatus::Failed { failure } => panic!("download failed: {failure:?}"),
            _ => {}
        }
    };
    let mut plain = Vec::new();
    for piece in 0..pieces {
        let blob = blobs.get(&(media.clone(), piece)).cloned();
        plain.extend(client.open_media_piece(media.clone(), piece, blob).await.unwrap());
    }
    plain
}

#[test]
fn a_text_and_a_photo_are_forwarded_to_a_third_person() {
    const PHOTO: &[u8] = include_bytes!("data/gps-orient6.jpg");
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_vault(server.signed_config.clone(), VaultKey::create().unwrap(), None, Vec::new(), Network::Direct);
        let (alice, bob, carol) = (open().await.unwrap(), open().await.unwrap(), open().await.unwrap());
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        carol.register("carol".into(), "a third long passphrase".into(), "Carol".into()).await.unwrap();
        let all: [&QxpClient; 3] = [&alice, &bob, &carol];
        for c in all {
            c.sync(100).await.unwrap();
        }
        let bob_alice = bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
        let alice_bob = until(&all, "alice sees bob", async || alice.contacts().await.unwrap().pop().map(|c| c.id)).await;
        let bob_carol = bob.accept_invite(carol.create_invite().await.unwrap()).await.unwrap();
        let carol_bob = until(&all, "carol sees bob", async || carol.contacts().await.unwrap().pop().map(|c| c.id)).await;

        alice.send_text(alice_bob.clone(), "read this".into()).await.unwrap();
        alice.send_attachment(alice_bob.clone(), FileKind::Image, "image/jpeg".into(), None, PHOTO.to_vec(), None).await.unwrap();
        let text = until(&all, "bob has the text", async || find(&bob, &bob_alice, |m| m.text.as_deref() == Some("read this")).await).await;
        let photo = until(&all, "bob has the photo", async || find(&bob, &bob_alice, |m| matches!(m.kind, MessageKind::Attachment { .. })).await).await;
        assert!(!text.forwarded && !photo.forwarded);
        let mut bob_blobs = Blobs::new();
        let photo_bytes = open_file(&all, &bob, &mut bob_blobs, &photo.id).await;
        assert!(photo_bytes.starts_with(&[0xFF, 0xD8]));

        assert_eq!(bob.forward_info(text.id.clone()).await.unwrap(), ForwardNeeds { file: false, thumbnail: false });
        assert_eq!(bob.forward_info(photo.id.clone()).await.unwrap(), ForwardNeeds { file: true, thumbnail: false });
        // Refused, and nothing reaches Carol: a photo without its bytes,
        // with other bytes, a message Bob does not have, no target.
        let to_carol = vec![bob_carol.clone()];
        assert!(matches!(bob.forward_message(photo.id.clone(), to_carol.clone(), None, None).await, Err(QxpError::Invalid)));
        let mut other = photo_bytes.clone();
        *other.last_mut().unwrap() ^= 1;
        assert!(matches!(bob.forward_message(photo.id.clone(), to_carol.clone(), Some(other), None).await, Err(QxpError::AuthFailed)));
        assert!(matches!(bob.forward_message("AAAAAAAAAAAAAAAAAAAAAA".into(), to_carol.clone(), None, None).await, Err(QxpError::NotFound)));
        assert!(matches!(bob.forward_message(text.id.clone(), Vec::new(), None, None).await, Err(QxpError::Invalid)));
        assert!(bob.messages(bob_carol.clone()).await.unwrap().is_empty());

        let sent_text = bob.forward_message(text.id.clone(), to_carol.clone(), None, None).await.unwrap();
        let sent_photo = bob.forward_message(photo.id.clone(), to_carol, Some(photo_bytes.clone()), None).await.unwrap();
        assert_eq!((sent_text.len(), sent_photo.len()), (1, 1));
        assert_eq!((&sent_text[0].source, &sent_text[0].conversation), (&text.id, &bob_carol));
        assert!(sent_text[0].message != text.id && sent_photo[0].message != photo.id);
        // Bob's own copies carry the mark.
        let own = bob.messages(bob_carol.clone()).await.unwrap();
        assert_eq!(own.len(), 2);
        assert!(own.iter().all(|m| m.from_me && m.forwarded));

        let got_text = until(&all, "carol has the text", async || find(&carol, &carol_bob, |m| m.id == sent_text[0].message).await).await;
        let got_photo = until(&all, "carol has the photo", async || find(&carol, &carol_bob, |m| m.id == sent_photo[0].message).await).await;
        assert_eq!((got_text.text.as_deref(), got_text.forwarded, got_text.from_me, got_text.edited), (Some("read this"), true, false, false));
        assert!(got_text.quote.is_none() && got_text.reactions.is_empty());
        assert!(got_photo.forwarded);
        assert!(matches!(&got_photo.kind, MessageKind::Attachment { file: FileKind::Image, size, .. } if *size == photo_bytes.len() as u64));
        // Both are Bob's for Carol: one sender, the only contact she has.
        assert!(got_text.sender.is_some() && got_text.sender == got_photo.sender);
        let mut carol_blobs = Blobs::new();
        assert!(open_file(&all, &carol, &mut carol_blobs, &got_photo.id).await == photo_bytes);
        // A text Bob writes himself is not marked.
        bob.send_text(bob_carol, "from me".into()).await.unwrap();
        let plain = until(&all, "carol has bob's own text", async || find(&carol, &carol_bob, |m| m.text.as_deref() == Some("from me")).await).await;
        assert!(!plain.forwarded);
    });
}
