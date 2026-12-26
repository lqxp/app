//! Group members beyond the roster through the bindings against a real
//! `qxp serve`: both ends see the same safety words, a mark stays on the
//! device that set it, a stranger cannot be verified, a badge the account
//! does not hold is refused, and the admin log keeps the name of a member
//! after the owner removed it (with the owner's own role change).
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{GroupKind, GroupRole};
use qxp_ffi::{AdminAction, GroupLogName, Network, QxpClient, QxpError};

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

/// The one member of a two-member group who is not us.
async fn other(c: &QxpClient, group: &str) -> qxp_ffi::GroupMember {
    c.group_members(group.to_owned()).await.unwrap().into_iter().find(|m| !m.me).unwrap()
}

#[test]
fn group_verification_badges_and_names_in_the_admin_log() {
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
        let bob_contact = alice.contacts().await.unwrap().remove(0).id;
        let group = alice.create_group("Climbing".into(), GroupKind::Community).await.unwrap();
        alice.invite_contacts_to_group(group.clone(), vec![bob_contact]).await.unwrap();
        sync_until(&bob, &alice, "bob joins", async |c| c.group_members(group.clone()).await.is_ok_and(|m| m.len() == 2)).await;
        sync_until(&alice, &bob, "alice sees bob", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        let (bob_member, alice_member) = (other(&alice, &group).await.member, other(&bob, &group).await.member);

        // Refusals first: a stranger, ourselves, a badge not held.
        let stranger = "A".repeat(43);
        assert!(alice.set_group_member_verified(group.clone(), stranger.clone(), true).await.is_err());
        assert!(alice.group_member_safety_words(group.clone(), stranger).await.is_err());
        let own = alice.group_members(group.clone()).await.unwrap().into_iter().find(|m| m.me).unwrap().member;
        assert!(alice.set_group_member_verified(group.clone(), own, true).await.is_err());
        assert!(matches!(alice.show_group_badge(group.clone(), "early".into()).await, Err(QxpError::NotFound)));
        assert!(alice.shown_group_badges(group.clone()).await.unwrap().is_empty());

        let words = alice.group_member_safety_words(group.clone(), bob_member.clone()).await.unwrap();
        assert_eq!(words.len(), 8);
        assert_eq!(words, bob.group_member_safety_words(group.clone(), alice_member.clone()).await.unwrap());
        assert_eq!(
            alice.group_member_safety_number(group.clone(), bob_member.clone()).await.unwrap(),
            bob.group_member_safety_number(group.clone(), alice_member).await.unwrap()
        );
        assert!(!other(&alice, &group).await.verified);
        alice.set_group_member_verified(group.clone(), bob_member.clone(), true).await.unwrap();
        assert!(other(&alice, &group).await.verified);
        assert!(!other(&bob, &group).await.verified, "the mark stays on the device that set it");
        assert!(other(&bob, &group).await.badges.is_empty());

        alice.set_group_role(group.clone(), bob_member.clone(), Some(GroupRole::Moderator)).await.unwrap();
        sync_until(&alice, &bob, "role ordered", async |c| other(c, &group).await.role == Some(GroupRole::Moderator)).await;
        alice.remove_group_member(group.clone(), bob_member.clone()).await.unwrap();
        sync_until(&alice, &bob, "bob removed", async |c| c.group_members(group.clone()).await.unwrap().len() == 1).await;
        let log = alice.group_admin_log(group.clone()).await.unwrap();
        assert!(log.iter().any(|e| e.action == AdminAction::RoleChanged { member: bob_member.clone(), role: Some(GroupRole::Moderator) }), "{log:?}");
        assert!(log.iter().any(|e| e.action == AdminAction::Removed { member: bob_member.clone() }), "{log:?}");
        let names = alice.group_log_names(group.clone()).await.unwrap();
        assert!(names.contains(&GroupLogName { member: bob_member, name: "Bob".into() }), "{names:?}");
    });
}
