//! Group calls and screen share through the bindings against a
//! real `qxp serve`: three members of a group meet in its voice room and
//! verify each other, a contact outside the group cannot open the room, a
//! member's media state and screen request cross the Studio, and a frame
//! played only on its sender's stream (a frame the relay names under
//! another member is refused, so it never plays).
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{CallTransport, GroupKind, MediaFlags};
use qxp_ffi::{CallEvent, CallInfo, CallRelay, Network, QxpClient, QxpError};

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

/// Drives every member's feed and call connection until `done` holds.
async fn calls_until(members: &[&QxpClient], events: &mut [Vec<CallEvent>], what: &str, done: impl AsyncFn(&[Vec<CallEvent>]) -> bool) {
    let started = Instant::now();
    while !done(events).await {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        for (c, ev) in members.iter().zip(events.iter_mut()) {
            let _feed = c.sync(100).await;
            let _call = c.sync_call(100).await;
            ev.extend(c.take_call_events().await.unwrap());
        }
    }
}

async fn the_call(c: &QxpClient, id: &str) -> Option<CallInfo> {
    c.call_list().await.unwrap().into_iter().find(|v| v.call_id == id)
}

async fn verified(c: &QxpClient, id: &str) -> usize {
    the_call(c, id).await.map_or(0, |v| v.members.iter().filter(|m| m.verified).count())
}

/// The first call token comes with a refill during a later sync.
async fn connect(c: &QxpClient, id: &str) {
    let started = Instant::now();
    while let Err(e) = c.connect_call(id.to_owned()).await {
        assert!(started.elapsed() < DEADLINE, "cannot join: {e:?}");
        c.sync(100).await.unwrap_or(());
    }
}

#[test]
fn three_members_meet_in_the_voice_room_and_outsiders_stay_out() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let (alice, bob, carol, dave) = (open().await.unwrap(), open().await.unwrap(), open().await.unwrap(), open().await.unwrap());
        for (c, login) in [(&alice, "alice"), (&bob, "bob"), (&carol, "carol"), (&dave, "dave")] {
            c.register(login.into(), "a long enough passphrase".into(), login.into()).await.unwrap();
            c.sync(100).await.unwrap();
        }
        for (other, n) in [(&bob, 1), (&carol, 2), (&dave, 3)] {
            other.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
            sync_until(&alice, other, "alice sees her contact", async |c| c.contacts().await.unwrap().len() == n).await;
        }
        let contacts = alice.contacts().await.unwrap();
        let id_of = |name: &str| contacts.iter().find(|c| c.display_name == name).unwrap().id.clone();
        let group = alice.create_group("Standup".into(), GroupKind::Classic).await.unwrap();
        alice.invite_contacts_to_group(group.clone(), vec![id_of("bob"), id_of("carol")]).await.unwrap();
        for c in [&bob, &carol] {
            sync_until(c, &alice, "the member joins", async |c| c.groups().await.unwrap().iter().any(|g| g.contact_id == group)).await;
        }

        // Negative first: Dave knows Alice, not the group; a contact has no room.
        assert!(matches!(dave.join_room(group.clone()).await, Err(QxpError::NotFound | QxpError::Invalid)));
        assert!(matches!(alice.join_room(id_of("bob")).await, Err(QxpError::Invalid)));
        assert!(matches!(alice.request_call_screen().await, Err(QxpError::State { .. })));
        assert!(matches!(alice.call_frames().await, Err(QxpError::State { .. })));

        // One room per group, epoch and UTC day: the members meet once each
        // has read every commit of the group.
        let members: [&QxpClient; 3] = [&alice, &bob, &carol];
        let started = Instant::now();
        let room = loop {
            let mut rooms = Vec::new();
            for c in members {
                rooms.push(c.join_room(group.clone()).await.unwrap());
            }
            if rooms.iter().all(|r| *r == rooms[0]) {
                break rooms.remove(0);
            }
            assert!(started.elapsed() < DEADLINE, "the members never shared a room: {rooms:?}");
            for c in members {
                let _feed = c.sync(150).await;
            }
        };
        assert_eq!(alice.join_room(group.clone()).await.unwrap(), room, "joining twice is the same call");
        for c in members {
            connect(c, &room).await;
        }
        let info = the_call(&alice, &room).await.unwrap();
        assert!(info.room && info.group && info.conversation_id == group);
        let mut events = vec![Vec::new(), Vec::new(), Vec::new()];
        calls_until(&members, &mut events, "three members verify each other", async |_| {
            verified(&alice, &room).await == 2 && verified(&bob, &room).await == 2 && verified(&carol, &room).await == 2
        })
        .await;
        assert!(!events.iter().flatten().any(|e| matches!(e, CallEvent::Incoming { .. })), "a room never rings");
        let carol_peer = the_call(&carol, &room).await.unwrap().own_peer.unwrap();
        let bob_peer = the_call(&bob, &room).await.unwrap().own_peer.unwrap();

        // Bob's camera and screen reach the others; the relay answers his
        // screen once his media session is open.
        let flags = MediaFlags { microphone: true, camera: true, screen: true, deafened: false };
        bob.set_media_state(flags).await.unwrap();
        bob.open_call_media(CallTransport::Tor).await.unwrap();
        calls_until(&members, &mut events, "bob's media session opens", async |ev| {
            ev[1].iter().any(|e| matches!(e, CallEvent::Relay { relay: CallRelay::Native { .. }, .. }))
        })
        .await;
        bob.request_call_screen().await.unwrap();
        calls_until(&members, &mut events, "alice sees bob share, bob hears from the relay", async |ev| {
            let seen = the_call(&alice, &room).await.unwrap().members.iter().any(|m| m.peer == bob_peer && m.media == Some(flags));
            seen && ev[1].iter().any(|e| matches!(e, CallEvent::Relay { relay: CallRelay::Screen { .. }, .. }))
        })
        .await;

        // A frame plays only on its sender's stream: Carol's frame named
        // as Bob's is refused, as is one of a member nobody announced.
        let frame = carol.call_frames().await.unwrap().encrypt(b"carol's sound".to_vec(), 64, 0).unwrap();
        let keys = alice.call_frames().await.unwrap();
        assert!(keys.decrypt_from(frame.clone(), bob_peer).is_err());
        assert!(keys.decrypt_from(frame.clone(), 9_999).is_err());
        assert_eq!(keys.decrypt_from(frame, carol_peer).unwrap(), b"carol's sound");

        // Carol leaves; the room goes on for Alice and Bob.
        carol.hang_up(room.clone()).await.unwrap();
        calls_until(&members[..2], &mut events[..2], "carol left", async |_| verified(&alice, &room).await == 1).await;
        assert!(the_call(&alice, &room).await.is_some());
        for c in [&alice, &bob] {
            c.hang_up(room.clone()).await.unwrap();
        }
    });
}
