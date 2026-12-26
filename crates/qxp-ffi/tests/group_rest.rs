//! The last group rows through the bindings against a real `qxp
//! serve`: group calls turned off by the owner (a plain member may not,
//! and may no longer ring), the preview of an invite link before joining
//! (a changed link previews nothing), and the account's own badge list
//! the badge choice offers. Needs PostgreSQL and the `qxp` binary, as
//! `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{CallMedia, GroupKind};
use qxp_ffi::{GroupPolicyEdit, Network, QxpClient};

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
fn calls_off_invite_preview_and_own_badges() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let alice = open().await.unwrap();
        let bob = open().await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();
        assert!(alice.own_badges().await.unwrap().is_empty(), "a new account holds no badge");

        let group = alice.create_group("Climbing".into(), GroupKind::Community).await.unwrap();
        let link = alice.create_group_invite(group.clone(), 0, false, 2).await.unwrap();
        // A changed link and junk preview nothing.
        let mut changed = link.clone();
        let last = changed.pop().unwrap();
        changed.push(if last == 'A' { 'B' } else { 'A' });
        assert!(bob.preview_group_link(changed).await.is_err());
        assert!(bob.preview_group_link("junk".into()).await.is_err());
        let preview = bob.preview_group_link(link.clone()).await.unwrap();
        assert_eq!((preview.title.as_str(), preview.kind, preview.approval, preview.uses), ("Climbing", GroupKind::Community, false, 0));
        assert!(bob.groups().await.unwrap().is_empty(), "a preview joins nothing");

        bob.join_group_by_link(link, "Bob".into()).await.unwrap();
        sync_until(&alice, &bob, "bob added", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        sync_until(&bob, &alice, "bob in", async |c| c.group_members(group.clone()).await.is_ok_and(|m| m.len() == 2)).await;
        assert!(bob.group_policy(group.clone()).await.unwrap().calls_enabled);

        let off = || GroupPolicyEdit { calls_enabled: Some(false), ..GroupPolicyEdit::default() };
        assert!(bob.set_group_policy(group.clone(), off()).await.is_err(), "a plain member may not turn calls off");
        alice.set_group_policy(group.clone(), off()).await.unwrap();
        sync_until(&bob, &alice, "bob sees calls off", async |c| !c.group_policy(group.clone()).await.unwrap().calls_enabled).await;
        let audio = CallMedia { audio: true, video: false, screen: false };
        assert!(bob.start_call(group.clone(), audio).await.is_err(), "nobody rings a group with calls off");

        // Calls back on, for admins only: the plain member is refused, the
        // owner rings.
        let only = GroupPolicyEdit { calls_enabled: Some(true), calls_admins_only: Some(true), ..GroupPolicyEdit::default() };
        assert!(bob.set_group_policy(group.clone(), GroupPolicyEdit { calls_admins_only: Some(true), ..GroupPolicyEdit::default() }).await.is_err(), "a plain member may not set it");
        alice.set_group_policy(group.clone(), only).await.unwrap();
        sync_until(&bob, &alice, "bob sees admins only", async |c| c.group_policy(group.clone()).await.is_ok_and(|p| p.calls_enabled && p.calls_admins_only)).await;
        assert!(bob.start_call(group.clone(), audio).await.is_err(), "a plain member does not ring under admins only");
        alice.start_call(group.clone(), audio).await.unwrap();

        // The member-list fingerprint: the same words on both sides, other
        // words once the member set changes.
        sync_until(&alice, &bob, "same epoch", async |c| {
            let (a, b) = (c.group_member_list_fingerprint(group.clone()).await.unwrap(), bob.group_member_list_fingerprint(group.clone()).await.unwrap());
            a.epoch == b.epoch
        })
        .await;
        let a = alice.group_member_list_fingerprint(group.clone()).await.unwrap();
        assert_eq!(a, bob.group_member_list_fingerprint(group.clone()).await.unwrap());
        assert_eq!(a.words.len(), 6);
        bob.leave_group(group.clone()).await.unwrap();
        sync_until(&alice, &bob, "bob gone", async |c| c.group_members(group.clone()).await.unwrap().len() == 1).await;
        assert_ne!(alice.group_member_list_fingerprint(group.clone()).await.unwrap().words, a.words);
    });
}
