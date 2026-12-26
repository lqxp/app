//! The sound of a one-to-one call through a real `qxp serve` and its relay:
//! Alice and Bob each send 20 ms frames of a tone, Opus-encoded and
//! SFrame-encrypted by their call keys, and each hears the other's tone,
//! decoded under the member the relay named. Once over WebRTC on UDP to the
//! relay (`Direct`, the web client's wire), once over native streams
//! (`Tor`, through a local TLS front as the production one).
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::sync::Arc;
use std::time::Instant;

use futures::executor::block_on;
use futures::future::{select, Either};
use qxp_core::model::{CallMedia, CallTransport};
use qxp_ffi::{CallAudio, CallEvent, Network, QxpClient, QxpError, CALL_SOUND_SAMPLES};

mod support;
use support::front::media_front;
use support::server::{Server, DEADLINE};

async fn sync_until(client: &QxpClient, peer: &QxpClient, what: &str, done: impl AsyncFn(&QxpClient) -> bool) {
    let started = Instant::now();
    while !done(client).await {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        for c in [client, peer] {
            let _retried = c.sync(150).await;
        }
    }
}

/// A tone of `hz` (a different one per speaker), 20 ms at a time.
fn tone(hz: f32, frame: u32) -> Vec<i16> {
    let n = CALL_SOUND_SAMPLES as usize;
    (0..n).map(|i| ((2.0 * std::f32::consts::PI * hz * (frame as usize * n + i) as f32 / 48_000.0).sin() * 8_000.0) as i16).collect()
}

/// Mean power of `pcm` at `hz` (Goertzel), relative to its total power.
fn share_at(pcm: &[i16], hz: f32) -> f32 {
    let w = 2.0 * std::f32::consts::PI * hz / 48_000.0;
    let (mut s1, mut s2) = (0.0f32, 0.0f32);
    for &x in pcm {
        let s = f32::from(x) + 2.0 * w.cos() * s1 - s2;
        s2 = s1;
        s1 = s;
    }
    let at = s1 * s1 + s2 * s2 - 2.0 * w.cos() * s1 * s2;
    let total: f32 = pcm.iter().map(|&x| f32::from(x) * f32::from(x)).sum();
    if total == 0.0 {
        0.0
    } else {
        at / (total * pcm.len() as f32 / 2.0)
    }
}

/// Alice calls Bob, both join; returns the call id.
async fn call(alice: &QxpClient, bob: &QxpClient) -> String {
    alice.sync(100).await.unwrap();
    bob.sync(100).await.unwrap();
    bob.accept_invite(alice.create_invite().await.unwrap()).await.unwrap();
    sync_until(alice, bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;
    let contact = alice.contacts().await.unwrap().remove(0).id;
    let call = alice.start_call(contact, CallMedia { audio: true, video: false, screen: false }).await.unwrap();
    let started = Instant::now();
    while let Err(e) = alice.connect_call(call.clone()).await {
        assert!(started.elapsed() < DEADLINE, "alice cannot join: {e:?}");
        alice.sync(100).await.unwrap_or(());
    }
    let started = Instant::now();
    loop {
        assert!(started.elapsed() < DEADLINE, "bob never rang");
        // The ring leaves during Alice's own feed sync (send shaping).
        let _feed = alice.sync(100).await;
        let _feed = bob.sync(100).await;
        let _call = alice.sync_call(50).await;
        if bob.take_call_events().await.unwrap().iter().any(|e| matches!(e, CallEvent::Incoming { call_id, .. } if *call_id == call)) {
            break;
        }
    }
    bob.accept_call(call.clone()).await.unwrap();
    let started = Instant::now();
    while let Err(e) = bob.connect_call(call.clone()).await {
        assert!(started.elapsed() < DEADLINE, "bob cannot join: {e:?}");
        bob.sync(100).await.unwrap_or(());
    }
    call
}

async fn own_peer(c: &QxpClient) -> u32 {
    c.call_list().await.unwrap()[0].own_peer.unwrap()
}

/// Both speak until each heard the other's tone, decoded as the other's.
async fn talk(alice: &QxpClient, bob: &QxpClient, a: &Arc<CallAudio>, b: &Arc<CallAudio>) {
    let (a_peer, b_peer) = (own_peer(alice).await, own_peer(bob).await);
    let (mut a_heard, mut b_heard) = (0u32, 0u32);
    let started = Instant::now();
    let mut frame = 0;
    while a_heard < 10 || b_heard < 10 {
        assert!(started.elapsed() < DEADLINE, "the voices never crossed: alice heard {a_heard}, bob heard {b_heard}");
        frame += 1;
        // Busy (queue full) and the first frames before the session is up are dropped, as the app would.
        let _a = a.send(tone(440.0, frame));
        let _b = b.send(tone(1_000.0, frame));
        for (me, audio, other_peer, other_hz, heard) in [(alice, a, b_peer, 1_000.0, &mut a_heard), (bob, b, a_peer, 440.0, &mut b_heard)] {
            if let Either::Left((Ok(sound), _)) = select(Box::pin(audio.receive()), Box::pin(me.sync_call(10))).await {
                assert_eq!(sound.peer, other_peer, "a voice played as someone else's");
                assert_eq!(sound.pcm.len(), CALL_SOUND_SAMPLES as usize);
                // Opus needs a few frames to settle; then the tone dominates.
                if frame > 20 && share_at(&sound.pcm, other_hz) > 0.5 {
                    *heard += 1;
                }
            }
        }
    }
    eprintln!("call sound: both heard 10 frames of the other's tone after {} ms, {frame} frames sent", started.elapsed().as_millis());
}

#[test]
fn a_direct_call_carries_both_voices_through_the_relay() {
    let server = Server::start(0);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let (alice, bob) = (open().await.unwrap(), open().await.unwrap());
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        // No call connection: no sound.
        assert!(matches!(alice.start_call_audio(CallTransport::Direct, 1).await, Err(QxpError::State { .. })));
        let id = call(&alice, &bob).await;

        let a = alice.start_call_audio(CallTransport::Direct, 1).await.unwrap();
        let b = bob.start_call_audio(CallTransport::Direct, 1).await.unwrap();
        assert!(matches!(alice.start_call_audio(CallTransport::Direct, 1).await, Err(QxpError::State { .. })));
        assert!(matches!(a.send(vec![0; 10]), Err(QxpError::Invalid)));
        talk(&alice, &bob, &a, &b).await;

        // Hanging up ends the sound.
        alice.hang_up(id).await.unwrap();
        let started = Instant::now();
        while !matches!(a.send(tone(440.0, 0)), Err(QxpError::Stopped)) {
            assert!(started.elapsed() < DEADLINE, "the sound outlived the call");
            let _drained = select(Box::pin(a.receive()), Box::pin(bob.sync_call(10))).await;
        }
        b.end();
    });
}

#[test]
fn a_tor_call_carries_both_voices_on_native_streams() {
    let server = Server::start(0);
    let (front, cert) = media_front(server.native_port);
    block_on(async {
        let open = || QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct);
        let (alice, bob) = (open().await.unwrap(), open().await.unwrap());
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        for c in [&alice, &bob] {
            c.redirect_media_for_tests("localhost".into(), front, cert.clone()).await.unwrap();
        }
        let id = call(&alice, &bob).await;
        let a = alice.start_call_audio(CallTransport::Tor, 1).await.unwrap();
        let b = bob.start_call_audio(CallTransport::Tor, 1).await.unwrap();
        talk(&alice, &bob, &a, &b).await;
        alice.hang_up(id).await.unwrap();
        a.end();
        b.end();
    });
}
