//! Linked devices and the backup through the bindings against a real
//! `qxp serve`: a pairing runs to the end (the new device joins the
//! household), both list the two devices, the first one revokes the new
//! one; a backup comes back on a fresh device with the right words only.
//! A linked device joins the account's chats by itself, talks in them and
//! reads nothing once revoked.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary
//! (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_ffi::{Network, QxpClient, QxpError};

mod support;
use support::server::{Server, DEADLINE};

/// Retries `step` until it gives a value, syncing `clients` in between
/// (the pairing objects need tokens, which come with refills).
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

#[test]
fn a_linked_device_is_listed_then_revoked() {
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
        assert!(phone.linked_devices().await.unwrap().is_empty());
        let unknown = phone.household_revoke("AAAA".into()).await;
        assert!(matches!(unknown, Err(QxpError::State { .. })), "{unknown:?}");

        let code = phone.household_pair_start("Pixel phone".into()).await.unwrap();
        until(&[&phone, &laptop], "the new device reads the code", async || laptop.household_pair_scan(code.clone(), "Laptop".into()).await.ok()).await;
        let sas = until(&[&phone, &laptop], "a short code on the new device", async || {
            let _not_yet = phone.household_pair_codes().await;
            laptop.household_pair_code().await.ok().flatten()
        })
        .await;
        let codes = until(&[&phone, &laptop], "three codes", async || phone.household_pair_codes().await.ok().flatten()).await;
        laptop.household_pair_confirm().await.unwrap();
        phone.household_pair_choose(u32::try_from(codes.iter().position(|c| *c == sas).unwrap()).unwrap()).await.unwrap();
        until(&[&phone, &laptop], "the household Welcome", async || {
            let finished = phone.household_link_finish("Pixel phone".into()).await.unwrap();
            let joined = laptop.household_link_joined("Laptop".into()).await.unwrap();
            (finished && joined).then_some(())
        })
        .await;

        let on_phone = phone.linked_devices().await.unwrap();
        let on_laptop = laptop.linked_devices().await.unwrap();
        assert_eq!(on_phone.len(), 2, "{on_phone:?}");
        assert_eq!(on_laptop.len(), 2, "{on_laptop:?}");
        let laptop_entry = on_phone.iter().find(|d| !d.this_device).unwrap();
        assert_eq!(laptop_entry.name, "Laptop");
        assert_eq!(on_laptop.iter().find(|d| d.this_device).unwrap().id, laptop_entry.id);
        let own = on_phone.iter().find(|d| d.this_device).unwrap();
        assert!(matches!(phone.household_revoke(own.id.clone()).await, Err(QxpError::Invalid)));

        phone.household_revoke(laptop_entry.id.clone()).await.unwrap();
        let left = phone.linked_devices().await.unwrap();
        assert_eq!(left.len(), 1);
        assert!(left[0].this_device);
        assert!(matches!(phone.household_revoke(laptop_entry.id.clone()).await, Err(QxpError::NotFound)));
    });
}

/// Pairs `laptop` to `phone` up to the end.
async fn link(phone: &QxpClient, laptop: &QxpClient, others: &[&QxpClient]) {
    let all: Vec<&QxpClient> = [phone, laptop].into_iter().chain(others.iter().copied()).collect();
    let code = phone.household_pair_start("Pixel phone".into()).await.unwrap();
    until(&all, "the new device reads the code", async || laptop.household_pair_scan(code.clone(), "Laptop".into()).await.ok()).await;
    let sas = until(&all, "a short code on the new device", async || {
        let _not_yet = phone.household_pair_codes().await;
        laptop.household_pair_code().await.ok().flatten()
    })
    .await;
    let codes = until(&all, "three codes", async || phone.household_pair_codes().await.ok().flatten()).await;
    laptop.household_pair_confirm().await.unwrap();
    phone.household_pair_choose(u32::try_from(codes.iter().position(|c| *c == sas).unwrap()).unwrap()).await.unwrap();
    until(&all, "the household Welcome", async || {
        let finished = phone.household_link_finish("Pixel phone".into()).await.unwrap();
        let joined = laptop.household_link_joined("Laptop".into()).await.unwrap();
        (finished && joined).then_some(())
    })
    .await;
}

async fn has(client: &QxpClient, contact: &str, text: &str) -> bool {
    client.messages(contact.to_owned()).await.unwrap().iter().any(|m| m.text.as_deref() == Some(text))
}

#[test]
fn a_linked_device_joins_the_chats_and_leaves_them_when_revoked() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let phone = open().await.unwrap();
        phone.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        let bob = open().await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        let laptop = open().await.unwrap();
        laptop.login("alice".into(), "correct horse battery staple".into()).await.unwrap();
        let all: [&QxpClient; 3] = [&phone, &bob, &laptop];
        for c in all {
            let _refill = c.sync(100).await;
        }
        let invite = phone.create_invite().await.unwrap();
        let at_bob = bob.accept_invite(invite).await.unwrap();
        let at_phone = until(&all, "the phone sees bob", async || phone.contacts().await.unwrap().first().map(|c| c.id.clone())).await;

        phone.send_text(at_phone.clone(), "before the link".into()).await.unwrap();
        until(&all, "bob reads the phone", async || has(&bob, &at_bob, "before the link").await.then_some(())).await;
        assert_eq!(phone.imported_history(at_phone.clone()).await.unwrap(), None);

        link(&phone, &laptop, &[&*bob]).await;
        let at_laptop = until(&all, "the laptop joins the chat", async || laptop.contacts().await.unwrap().first().map(|c| c.id.clone())).await;
        // The history the phone sent shows in the chat, marked as imported.
        let imported = until(&all, "the laptop shows what came before the link", async || {
            if !has(&laptop, &at_laptop, "before the link").await {
                return None;
            }
            laptop.imported_history(at_laptop.clone()).await.unwrap()
        })
        .await;
        assert_eq!(imported.source, "Pixel phone");
        assert!(imported.count >= 1);
        bob.send_text(at_bob.clone(), "hello both".into()).await.unwrap();
        until(&all, "bob reaches both devices", async || (has(&phone, &at_phone, "hello both").await && has(&laptop, &at_laptop, "hello both").await).then_some(())).await;
        laptop.send_text(at_laptop.clone(), "from the laptop".into()).await.unwrap();
        until(&all, "bob reads the laptop", async || has(&bob, &at_bob, "from the laptop").await.then_some(())).await;

        let id = phone.linked_devices().await.unwrap().into_iter().find(|d| !d.this_device).unwrap().id;
        phone.household_revoke(id).await.unwrap();
        until(&all, "the laptop learns it was revoked", async || (laptop.linked_devices().await.unwrap().len() == 1).then_some(())).await;
        // The apps read the list again on this event, not on a timer.
        let changed = |events: Vec<qxp_ffi::CoreEvent>| events.iter().any(|e| matches!(e, qxp_ffi::CoreEvent::DevicesChanged));
        assert!(changed(laptop.take_events().await.unwrap()), "the revoked device is told its list changed");
        assert!(changed(phone.take_events().await.unwrap()), "the device of the account too");
        bob.send_text(at_bob.clone(), "after the revocation".into()).await.unwrap();
        until(&all, "the phone reads bob", async || has(&phone, &at_phone, "after the revocation").await.then_some(())).await;
        for _ in 0..20 {
            for c in all {
                let _ = c.sync(100).await;
            }
        }
        assert!(!has(&laptop, &at_laptop, "after the revocation").await, "a revoked device must not read the chat");
    });
}

#[test]
fn a_backup_comes_back_with_the_right_words_only() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        assert!(!alice.backup_enabled().await.unwrap());
        let setup = alice.recovery_generate().await.unwrap();
        let words: Vec<String> = String::from_utf8(setup.words.clone()).unwrap().split(' ').map(str::to_owned).collect();
        let answers: Vec<&str> = setup.confirm.iter().map(|&i| words[usize::from(i)].as_str()).collect();
        alice.recovery_confirm("correct horse battery staple".into(), answers.join(" ").into_bytes()).await.unwrap();
        assert!(alice.backup_enabled().await.unwrap());
        let version = until(&[&alice], "a first backup", async || alice.backup_now().await.ok()).await;
        assert!(version >= 1);

        let phrase = words.join(" ");
        let fresh = open().await.unwrap();
        fresh.recover("alice".into(), phrase.clone().into_bytes(), "a new passphrase".into()).await.unwrap();
        // Words of the list in another order: another slot, nothing there.
        let mut shuffled = words.clone();
        shuffled.swap(0, 1);
        let wrong = fresh.restore_backup(shuffled.join(" ").into_bytes()).await;
        assert!(wrong.is_err(), "{wrong:?}");
        let garbage = fresh.restore_backup(b"not recovery words".to_vec()).await;
        assert!(garbage.is_err(), "{garbage:?}");
        let restored = fresh.restore_backup(phrase.into_bytes()).await.unwrap();
        assert_eq!(restored.version, version);
        assert_eq!(restored.display_name, "Alice");
        assert!(restored.identity_restored);
    });
}
