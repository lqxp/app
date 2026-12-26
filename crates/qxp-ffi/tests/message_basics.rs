//! Message basics through the bindings, against a real `qxp serve`:
//! Markdown, delete for me, search with pages, unread counts and the
//! first unread message, message info, delete for everyone, voice memos.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`), as `local_server`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{FileKind, MessageState, TextFormat, VoiceBitrate};
use qxp_ffi::{MessageKind, MessageView, Network, OutgoingContent, QxpClient, QxpError, RecipientInfo, UnreadCount};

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

async fn text_of(client: &QxpClient, contact: &str, text: &str) -> Option<MessageView> {
    client.messages(contact.to_owned()).await.unwrap().into_iter().find(|m| m.text.as_deref() == Some(text))
}

async fn by_id(client: &QxpClient, contact: &str, id: &str) -> Option<MessageView> {
    client.messages(contact.to_owned()).await.unwrap().into_iter().find(|m| m.id == id)
}

async fn found(client: &QxpClient, text: &str, limit: u32, offset: u32) -> Vec<(String, String)> {
    let results = client.search(text.into(), None, limit, offset).await.unwrap();
    results.messages.into_iter().map(|hit| (hit.contact_id, hit.message.id)).collect()
}

#[test]
fn markdown_delete_for_me_search_unread_info_and_voice() {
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
        // Read receipts are a switch in the settings, on by default in Standard.
        for c in [&alice, &bob] {
            let mut settings = c.settings().await.unwrap();
            assert!(settings.read_receipts);
            settings.read_receipts = true;
            c.set_settings(settings).await.unwrap();
        }

        // Markdown crosses with its format; a plain text stays plain.
        let bold = alice
            .send(bob_id.clone(), OutgoingContent::Markdown { body: "**gras** pomme".into(), reply_to: None, mentions: vec![], everyone: false })
            .await
            .unwrap();
        let une = alice.send_text(bob_id.clone(), "pomme une".into()).await.unwrap();
        let deux = alice.send_text(bob_id.clone(), "pomme deux".into()).await.unwrap();
        sync_until(&bob, &alice, "bob has the three", async |c| text_of(c, &alice_id, "pomme deux").await.is_some()).await;
        let seen = text_of(&bob, &alice_id, "**gras** pomme").await.unwrap();
        assert_eq!((seen.format, seen.state), (TextFormat::Markdown, MessageState::Received));
        assert_eq!(text_of(&bob, &alice_id, "pomme une").await.unwrap().format, TextFormat::Plain);
        assert_eq!(text_of(&alice, &bob_id, "**gras** pomme").await.unwrap().format, TextFormat::Markdown);

        // Unread counts, the first unread message and reading.
        assert_eq!(bob.unread_counts().await.unwrap(), [UnreadCount { contact_id: alice_id.clone(), unread: 3 }]);
        assert_eq!(bob.first_unread(alice_id.clone()).await.unwrap(), Some(bold.clone()));
        bob.mark_read(alice_id.clone(), une.clone()).await.unwrap();
        assert_eq!(bob.first_unread(alice_id.clone()).await.unwrap(), Some(deux.clone()));
        assert!(matches!(bob.mark_read(alice_id.clone(), "not an id".into()).await, Err(QxpError::Invalid)));
        assert!(matches!(alice.mark_read(bob_id.clone(), une.clone()).await, Err(QxpError::Invalid)), "one of our own");

        // Search: a hit names its conversation and message; pages do not
        // overlap; a name finds the conversation.
        let all = found(&bob, "pomme", 200, 0).await;
        assert_eq!(all.len(), 3);
        assert!(all.iter().all(|(contact, _)| *contact == alice_id));
        let pages = [found(&bob, "pomme", 2, 0).await, found(&bob, "pomme", 2, 2).await].concat();
        assert_eq!(pages, all);
        assert_eq!(bob.search("alice".into(), None, 10, 0).await.unwrap().conversations, std::slice::from_ref(&alice_id));
        assert_eq!(found(&bob, "deux", 10, 0).await, [(alice_id.clone(), deux.clone())]);
        assert!(matches!(bob.search("pomme".into(), None, 0, 0).await, Err(QxpError::Invalid)));

        // Delete for me: gone here, from the list, the search and the
        // unread count; Alice keeps hers.
        assert_eq!(bob.delete_local(alice_id.clone(), vec![deux.clone()]).await.unwrap(), 1);
        assert_eq!(bob.delete_local(alice_id.clone(), vec![deux.clone()]).await.unwrap(), 0);
        assert!(matches!(bob.delete_local(alice_id.clone(), vec![]).await, Err(QxpError::Invalid)));
        assert!(by_id(&bob, &alice_id, &deux).await.is_none());
        assert!(found(&bob, "deux", 10, 0).await.is_empty());
        assert_eq!(bob.unread_counts().await.unwrap()[0].unread, 0);
        assert_eq!(bob.first_unread(alice_id.clone()).await.unwrap(), None);

        // Message info: Bob's answer carries his receipt (delivered and
        // read); Alice sees both with a time.
        let nobody = RecipientInfo { member: None, delivered: false, delivered_at_ms: None, read: false, read_at_ms: None };
        let before = alice.message_info(bob_id.clone(), une.clone()).await.unwrap();
        assert!(before.recipients == [nobody] || before.recipients[0].delivered, "{:?}", before.recipients);
        bob.send_text(alice_id.clone(), "vu".into()).await.unwrap();
        sync_until(&alice, &bob, "alice sees it read", async |c| by_id(c, &bob_id, &une).await.unwrap().state == MessageState::Read).await;
        let info = alice.message_info(bob_id.clone(), une.clone()).await.unwrap();
        let [r] = info.recipients.as_slice() else { panic!("{:?}", info.recipients) };
        assert_eq!((info.state, r.member.clone(), r.delivered, r.read), (MessageState::Read, None, true, true));
        assert!(r.delivered_at_ms.is_some() && r.read_at_ms.is_some());
        assert!(by_id(&alice, &bob_id, &deux).await.is_some(), "deleted for bob only");
        assert!(matches!(bob.message_info(alice_id.clone(), une.clone()).await, Err(QxpError::Invalid)), "not bob's message");

        // Delete for everyone: a tombstone on both sides, out of the search.
        alice.send(bob_id.clone(), OutgoingContent::Delete { targets: vec![une.clone()] }).await.unwrap();
        sync_until(&bob, &alice, "bob sees the tombstone", async |c| by_id(c, &alice_id, &une).await.unwrap().kind == MessageKind::Deleted).await;
        assert_eq!(by_id(&alice, &bob_id, &une).await.unwrap().kind, MessageKind::Deleted);
        assert_eq!(found(&bob, "pomme", 200, 0).await, [(alice_id.clone(), bold.clone())]);
        assert!(found(&alice, "une", 10, 0).await.is_empty());

        // A voice memo: refused without a usable waveform, else shown
        // with its duration and waveform before any download.
        let memo = qxp_ffi::pack_voice_memo(VoiceBitrate::Kbps16, vec![vec![7u8; 40]; 50]).unwrap();
        for bad in [vec![], vec![1u8; 65]] {
            assert!(matches!(alice.send_voice(bob_id.clone(), memo.clone(), bad).await, Err(QxpError::Invalid)));
        }
        let wave: Vec<u8> = (0..32).map(|i| i * 8).collect();
        let voice = alice.send_voice(bob_id.clone(), memo, wave.clone()).await.unwrap();
        sync_until(&bob, &alice, "bob has the memo", async |c| by_id(c, &alice_id, &voice).await.is_some()).await;
        let MessageKind::Attachment { file, duration_ms, waveform, .. } = by_id(&bob, &alice_id, &voice).await.unwrap().kind else {
            panic!("not an attachment")
        };
        assert_eq!((file, duration_ms, waveform), (FileKind::Voice, Some(1_000), Some(wave)));
    });
}
