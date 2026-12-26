//! Call history through the bindings against a real `qxp serve`: a
//! cancelled call is missed on the callee's side, a declined one is not,
//! entries delete one by one or all at once, and the history survives a
//! restart from the state.
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::{CallDirection, CallEnd, CallMedia};
use qxp_ffi::{max_call_log, CallEvent, Network, QxpClient, QxpError};

mod support;
use support::server::{Server, DEADLINE};

const AUDIO: CallMedia = CallMedia { audio: true, video: false, screen: false };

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
fn the_call_history_logs_missed_and_declined_calls() {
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
        assert_eq!(max_call_log(), 200);
        assert!(bob.call_log().await.unwrap().is_empty());

        // Alice cancels before Bob answers: missed on Bob's side.
        let first = alice.start_call(bob_id.clone(), AUDIO).await.unwrap();
        alice.hang_up(first.clone()).await.unwrap();
        let sent = alice.call_log().await.unwrap();
        assert_eq!((sent[0].id.as_str(), sent[0].direction, sent[0].end, sent[0].missed), (first.as_str(), CallDirection::Outgoing, CallEnd::Cancelled, false));
        sync_until(&bob, &alice, "bob logs a missed call", async |c| c.call_log().await.unwrap().len() == 1).await;
        let got = bob.call_log().await.unwrap().remove(0);
        assert_eq!((got.contact_id.as_str(), got.direction, got.missed, got.answered, got.duration_ms), (alice_id.as_str(), CallDirection::Incoming, true, false, 0));

        // Bob declines the second: not missed.
        let second = alice.start_call(bob_id.clone(), AUDIO).await.unwrap();
        let started = Instant::now();
        loop {
            assert!(started.elapsed() < DEADLINE, "bob never rang");
            // The invitation leaves with Alice's send delay: her sync sends it.
            let _ = alice.sync(150).await;
            bob.sync(150).await.unwrap();
            if bob.take_call_events().await.unwrap().iter().any(|e| matches!(e, CallEvent::Incoming { call_id, .. } if *call_id == second)) {
                break;
            }
        }
        bob.decline_call(second.clone()).await.unwrap();
        sync_until(&alice, &bob, "alice reads the decline", async |c| c.call_log().await.unwrap().len() == 2).await;
        assert_eq!(alice.call_log().await.unwrap()[0].end, CallEnd::Declined);
        let log = bob.call_log().await.unwrap();
        assert_eq!(log.iter().map(|e| e.id.as_str()).collect::<Vec<_>>(), [second.as_str(), first.as_str()]);
        assert!(!log[0].missed && log[0].end == CallEnd::Declined);

        // One entry deleted, then the history survives a restart.
        bob.delete_call_log_entry(second.clone()).await.unwrap();
        assert!(matches!(bob.delete_call_log_entry(second.clone()).await, Err(QxpError::NotFound)));
        let state = bob.export_state().await.unwrap();
        let again = QxpClient::from_signed_config(server.signed_config.clone(), Some(state), Network::Offline).await.unwrap();
        assert_eq!(again.call_log().await.unwrap(), bob.call_log().await.unwrap());
        again.clear_call_log().await.unwrap();
        assert!(again.call_log().await.unwrap().is_empty());
    });
}
