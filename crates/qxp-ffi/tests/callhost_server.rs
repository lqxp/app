//! Host controls of a group call through the bindings, against a real
//! `qxp serve` on 127.0.0.1: the waiting room, an admission, mute-all and
//! a removal. Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp`
//! binary (`QXP_BIN`, or the one built next to this test).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{CallEnd, CallMedia, CallState, GroupKind, PeerChange};
use qxp_ffi::{CallEvent, CallHostEvent, Network, QxpClient, QxpError};

mod support;
use support::server::{Server, DEADLINE};

/// Syncs both clients until `done` holds for the first.
async fn sync_until(client: &QxpClient, peer: &QxpClient, what: &str, done: impl AsyncFn(&QxpClient) -> bool) {
    let started = Instant::now();
    while !done(client).await {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        let _retried = client.sync(100).await;
        let _retried = peer.sync(100).await;
    }
}

/// Drives both clients (feed and call connection) until `done` holds for
/// the call events gathered so far.
async fn calls_until(pair: [&QxpClient; 2], events: &mut [Vec<CallEvent>; 2], what: &str, done: impl Fn(&[Vec<CallEvent>; 2]) -> bool) {
    let started = Instant::now();
    while !done(events) {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}; events {events:?}");
        for (c, ev) in pair.iter().zip(events.iter_mut()) {
            // Not connected yet, or tokens still being refilled: retried.
            let _feed = c.sync(100).await;
            let _call = c.sync_call(100).await;
            ev.extend(c.take_call_events().await.unwrap());
        }
    }
}

#[test]
fn a_waiting_room_admits_mutes_and_removes_through_the_bindings() {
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
        sync_until(&bob, &alice, "bob joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;
        sync_until(&alice, &bob, "alice sees bob in the group", async |c| c.group_members(group.clone()).await.unwrap().len() == 2).await;
        let members = alice.group_members(group.clone()).await.unwrap();
        let bob_member = members.iter().find(|m| !m.me).unwrap().member.clone();
        // Each member names the leaves a call tile is mapped by.
        assert!(members.iter().all(|m| m.leaves.len() == usize::from(m.devices)), "{members:?}");
        let mut leaves: Vec<u32> = members.iter().flat_map(|m| m.leaves.clone()).collect();
        leaves.sort_unstable();
        leaves.dedup();
        assert_eq!(leaves.len(), 2);

        let audio = CallMedia { audio: true, video: false, screen: false };
        // A plain member opens no waiting room.
        assert!(matches!(bob.start_call_with_waiting_room(group.clone(), audio).await, Err(QxpError::Conflict)));
        let call = alice.start_call_with_waiting_room(group.clone(), audio).await.unwrap();
        alice.connect_call(call.clone()).await.unwrap();
        let host = |event| CallEvent::Host { call_id: call.clone(), event };
        let pair = [&*alice, &*bob];
        let mut ev = [Vec::new(), Vec::new()];
        calls_until(pair, &mut ev, "bob rings", |e| e[1].iter().any(|x| matches!(x, CallEvent::Incoming { .. }))).await;
        bob.accept_call(call.clone()).await.unwrap();
        let info = bob.call_host_info(call.clone()).await.unwrap().unwrap();
        assert!(info.waiting_room && info.must_ask && !info.can_join && !info.host, "{info:?}");
        assert!(matches!(bob.connect_call(call.clone()).await, Err(QxpError::Conflict)), "no key before the admission");

        bob.send_join_request(call.clone()).await.unwrap();
        calls_until(pair, &mut ev, "alice sees bob waiting", |e| e[0].contains(&host(CallHostEvent::WaitingChanged))).await;
        let info = alice.call_host_info(call.clone()).await.unwrap().unwrap();
        assert!(info.host && info.can_join && info.waiting == vec![bob_member.clone()], "{info:?}");
        // Bob is no host: he admits nobody, himself included.
        assert!(matches!(bob.admit_to_call(call.clone(), bob_member.clone()).await, Err(QxpError::Conflict)));
        assert!(matches!(bob.mute_all_in_call(call.clone()).await, Err(QxpError::Conflict)));

        alice.admit_to_call(call.clone(), bob_member.clone()).await.unwrap();
        calls_until(pair, &mut ev, "bob is admitted", |e| e[1].contains(&host(CallHostEvent::Admitted))).await;
        bob.connect_call(call.clone()).await.unwrap();
        let verified = |e: &Vec<CallEvent>| e.iter().any(|x| matches!(x, CallEvent::Peer { change: PeerChange::Verified, .. }));
        calls_until(pair, &mut ev, "both verify each other", |e| verified(&e[0]) && verified(&e[1])).await;

        alice.mute_all_in_call(call.clone()).await.unwrap();
        calls_until(pair, &mut ev, "bob is asked to mute", |e| {
            e[1].iter().any(|x| matches!(x, CallEvent::Host { event: CallHostEvent::MuteRequested { .. }, .. }))
        })
        .await;
        assert!(!ev[0].iter().any(|x| matches!(x, CallEvent::Host { event: CallHostEvent::MuteRequested { .. }, .. })));

        alice.remove_from_call(call.clone(), bob_member.clone()).await.unwrap();
        let removed = CallEvent::State { call_id: call.clone(), state: CallState::Ended { end: CallEnd::Removed } };
        calls_until(pair, &mut ev, "bob is removed", |e| e[1].contains(&removed) && e[1].contains(&host(CallHostEvent::Removed))).await;
        assert_eq!(alice.call_host_info(call.clone()).await.unwrap().unwrap().removed, vec![bob_member]);
        assert!(bob.call_host_info(call.clone()).await.unwrap().is_none(), "the call is over for bob");
        alice.hang_up(call).await.unwrap();
    });
}
