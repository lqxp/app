//! A contact whose key changed after it was verified, through the
//! bindings: every way of sending is refused with the contact and the key
//! to confirm, and the confirmation covers that key only.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use futures::executor::block_on;
use qxp_core::model::{CallMedia, FileKind};
use qxp_ffi::{Network, OutgoingContent, QxpClient, QxpError};

mod support;
use support::server::Server;

/// The core's fixture: one contact, marked changed by a version that did
/// not keep whether it was verified.
const CHANGED: &str = concat!(env!("CARGO_MANIFEST_DIR"), "/../../../lqxp/crates/qxp-core/tests/data/p2/alice-key-changed.state");

/// The fixture is older than the sides of a conversation, without which no
/// message is named: every account has them.
fn with_sides(state: Vec<u8>) -> Vec<u8> {
    let (none, contact) = (&b"\"kt\":[]"[..], "dWl7ANa0YyUbJoQY8B3UBQ");
    let at = state.windows(none.len()).position(|w| w == none).unwrap();
    let side = format!(r#""kt":[{{"contact_id":"{contact}","key":"{}","role":"Inviter","logged":0,"state":"pending","check_at":18446744073709551615}}]"#, "A".repeat(43));
    [&state[..at], side.as_bytes(), &state[at + none.len()..]].concat()
}

#[test]
fn sending_to_a_changed_key_names_it_until_it_is_confirmed() {
    let server = Server::start(0);
    block_on(async {
        let state = std::fs::read(CHANGED).map(with_sides).unwrap();
        let alice = QxpClient::from_signed_config(server.signed_config.clone(), Some(state), Network::Direct).await.unwrap();
        let bob = alice.contacts().await.unwrap().remove(0).id;
        let text = |body: &str| OutgoingContent::Text { body: body.into(), reply_to: None, mentions: Vec::new(), everyone: false };

        let Err(QxpError::KeyUnconfirmed { contact, key }) = alice.send_text(bob.clone(), "x".into()).await else {
            panic!("a text left for a key nobody confirmed");
        };
        assert_eq!(contact, bob);
        let media = CallMedia { audio: true, video: false, screen: false };
        for (what, refused) in [
            ("silent", alice.send_silently(bob.clone(), text("x")).await.map(drop)),
            ("typed", alice.send(bob.clone(), text("x")).await.map(drop)),
            ("file", alice.send_attachment(bob.clone(), FileKind::File, "text/plain".into(), Some("a.txt".into()), vec![1], None).await.map(drop)),
            ("call", alice.start_call(bob.clone(), media).await.map(drop)),
        ] {
            assert!(matches!(refused, Err(QxpError::KeyUnconfirmed { .. })), "{what}: {refused:?}");
        }

        let other = format!("{}A", &key[..key.len() - 1]);
        let other = if other == key { format!("{}E", &key[..key.len() - 1]) } else { other };
        assert!(matches!(alice.confirm_key(bob.clone(), other).await, Err(QxpError::Conflict)), "another key");
        assert!(matches!(alice.send_text(bob.clone(), "x".into()).await, Err(QxpError::KeyUnconfirmed { .. })));
        alice.confirm_key(bob.clone(), key).await.unwrap();
        // The fixture's account is unknown to this server: only the refusal is gone.
        let sent = alice.send_text(bob.clone(), "x".into()).await;
        assert!(!matches!(sent, Err(QxpError::KeyUnconfirmed { .. })), "{sent:?}");
        assert!(alice.contacts().await.unwrap().iter().all(|c| !c.verified), "confirmed is not verified");

        // "They match" is about the key that was compared, and no other.
        let shown = alice.safety(bob.clone()).await.unwrap();
        assert_eq!((shown.digits.len(), shown.words.len()), (60, 8));
        let other = format!("{}{}", if shown.key.starts_with('A') { "B" } else { "A" }, &shown.key[1..]);
        assert!(matches!(alice.set_verified(bob.clone(), Some(other)).await, Err(QxpError::Conflict)));
        assert!(alice.contacts().await.unwrap().iter().all(|c| !c.verified), "another key was approved");
        // A failed check holds a contact not verified too.
        alice.check_failed(bob.clone(), shown.key.clone()).await.unwrap();
        assert!(matches!(alice.send_text(bob.clone(), "x".into()).await, Err(QxpError::KeyUnconfirmed { .. })));
        alice.set_verified(bob.clone(), Some(shown.key.clone())).await.unwrap();
        assert!(alice.contacts().await.unwrap().iter().all(|c| c.verified && !c.check_failed));

        // "They don't match" takes the mark away and holds the contact again.
        alice.check_failed(bob.clone(), shown.key).await.unwrap();
        assert!(alice.contacts().await.unwrap().iter().all(|c| !c.verified && c.key_changed && c.check_failed));
        assert!(matches!(alice.send_text(bob, "x".into()).await, Err(QxpError::KeyUnconfirmed { .. })));
    });
}
