//! Our profile through the bindings against a real `qxp serve` on
//! 127.0.0.1: the core refuses what is out of bounds (a fifth link, a link
//! that is not plain https or has user info, an oversized bio, a banner
//! that is not a small WebP) and a saved profile, banner included, reaches
//! the contact. The servers' clients send a changed profile within 0 to 2 s
//! here (`Server::start_fast_profiles`); the delay is random in that window.
//! Needs PostgreSQL (`QXP_TEST_POSTGRES_URL`) and the `qxp` binary (`QXP_BIN`).

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::time::Instant;

use futures::executor::block_on;
use qxp_core::model::StatusKind;
use qxp_ffi::{Network, OwnProfile, ProfileBlock, ProfileLinkEntry, ProfileStatus, QxpClient, QxpError, VaultKey};

mod support;
use support::server::{Server, DEADLINE};

const BANNER: &[u8] = include_bytes!("../../../../lqxp/crates/qxp-core/tests/data/media/meta.webp");
const PNG: &[u8] = include_bytes!("../../../../lqxp/crates/qxp-core/tests/data/media/meta.png");
const TOO_WIDE: &[u8] = include_bytes!("../../../../lqxp/crates/qxp-core/tests/data/media/banner-1025x512.webp");

fn links(urls: &[&str]) -> ProfileBlock {
    ProfileBlock::Links { links: urls.iter().map(|u| ProfileLinkEntry { url: (*u).into(), name: None }).collect() }
}

fn profile() -> OwnProfile {
    OwnProfile {
        display_name: "Alice".into(),
        bio: Some("Walks on Sundays.".into()),
        pronouns: Some("she/her".into()),
        accent: Some(0x2090ea),
        status: Some(ProfileStatus { kind: StatusKind::Idle, text: Some("away".into()), expires_at_ms: None }),
        blocks: vec![links(&["https://example.org/alice"])],
        layout: None,
        picture_shape: None,
    }
}

async fn sync_until(client: &QxpClient, peer: &QxpClient, what: &str, done: impl AsyncFn(&QxpClient) -> bool) {
    let started = Instant::now();
    while !done(client).await {
        assert!(started.elapsed() < DEADLINE, "timed out waiting for: {what}");
        for c in [client, peer] {
            let _ = c.sync(150).await;
        }
    }
}

#[test]
fn the_core_refuses_bad_profiles_and_a_saved_one_reaches_the_contact() {
    let server = Server::start_fast_profiles(0);
    block_on(async {
        let open = || QxpClient::from_vault(server.signed_config.clone(), VaultKey::create().unwrap(), None, Vec::new(), Network::Direct);
        let (alice, bob) = (open().await.unwrap(), open().await.unwrap());
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        bob.register("bob".into(), "another long passphrase".into(), "Bob".into()).await.unwrap();
        alice.login("alice".into(), "correct horse battery staple".into()).await.unwrap();
        bob.login("bob".into(), "another long passphrase".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        bob.sync(100).await.unwrap();

        // Refusals first: each leaves the profile as it was.
        let before = alice.own_profile().await.unwrap();
        let five = links(&["https://example.org/a"; 5]);
        let refused = |p: OwnProfile| async { alice.set_profile(p).await.unwrap_err() };
        assert!(matches!(refused(OwnProfile { blocks: vec![five], ..profile() }).await, QxpError::Core { .. }), "fifth link");
        for bad in ["http://example.org/a", "https://bank.example@evil.example/", "javascript:alert(1)"] {
            assert!(matches!(refused(OwnProfile { blocks: vec![links(&[bad])], ..profile() }).await, QxpError::Invalid), "{bad}");
        }
        assert!(matches!(refused(OwnProfile { bio: Some("b".repeat(191)), ..profile() }).await, QxpError::Core { .. }), "bio");
        assert!(matches!(refused(OwnProfile { accent: Some(0x0100_0000), ..profile() }).await, QxpError::Invalid), "accent");
        assert!(alice.set_banner(Some(PNG.to_vec())).await.is_err(), "a PNG is not a banner");
        assert!(alice.set_banner(Some(TOO_WIDE.to_vec())).await.is_err(), "1025 px is too wide");
        assert!(alice.set_avatar(Some(PNG.to_vec())).await.is_err(), "a PNG is not an avatar");
        assert!(alice.set_avatar(Some(TOO_WIDE.to_vec())).await.is_err(), "1025 px is too wide");
        assert_eq!(alice.own_profile().await.unwrap(), before);
        assert_eq!(alice.banner().await.unwrap(), None);
        assert_eq!(alice.avatar().await.unwrap(), None);

        // The avatar is kept without the picture's metadata, and can be removed.
        alice.set_avatar(Some(BANNER.to_vec())).await.unwrap();
        let kept = alice.avatar().await.unwrap().unwrap();
        for tag in [&b"EXIF"[..], b"XMP "] {
            assert!(BANNER.windows(4).any(|w| w == tag), "the sample has metadata");
            assert!(!kept.windows(4).any(|w| w == tag), "metadata left in the avatar");
        }
        alice.set_avatar(None).await.unwrap();
        assert_eq!(alice.avatar().await.unwrap(), None);

        let link = alice.create_invite().await.unwrap();
        let bob_contact = bob.accept_invite(link).await.unwrap();
        sync_until(&alice, &bob, "alice sees bob", async |c| !c.contacts().await.unwrap().is_empty()).await;

        alice.set_profile(profile()).await.unwrap();
        alice.set_banner(Some(BANNER.to_vec())).await.unwrap();
        assert_eq!(alice.own_profile().await.unwrap(), profile());
        assert!(alice.banner().await.unwrap().is_some());

        sync_until(&bob, &alice, "bob receives the profile and the banner", async |c| {
            let p = c.contact_profile(bob_contact.clone()).await.unwrap();
            p.bio.is_some() && p.banner.is_some() && !p.blocks.is_empty()
        })
        .await;
        let shared = bob.contact_profile(bob_contact.clone()).await.unwrap();
        assert_eq!(shared.bio.as_deref(), Some("Walks on Sundays."));
        assert_eq!(shared.pronouns.as_deref(), Some("she/her"));
        assert_eq!(shared.accent, Some(0x2090ea));
        assert_eq!(shared.status.map(|s| s.kind), Some(StatusKind::Idle));
        assert_eq!(shared.blocks, profile().blocks);
        let media = shared.banner.unwrap();
        let sent = alice.banner().await.unwrap().unwrap();
        // The vault holds the banner's pieces once fetched; the app opens them from there.
        let mut blobs: std::collections::BTreeMap<u32, Vec<u8>> = std::collections::BTreeMap::new();
        let started = Instant::now();
        while !blobs.contains_key(&0) {
            assert!(started.elapsed() < DEADLINE, "the banner never reached bob's vault");
            for c in [&alice, &bob] {
                let _ = c.sync(150).await;
            }
            for change in bob.take_sealed_changes().await.unwrap().media {
                if change.media == media {
                    if let Some(bytes) = change.bytes {
                        blobs.insert(change.piece, bytes);
                    }
                }
            }
        }
        let mut opened = Vec::new();
        for (piece, blob) in blobs {
            opened.extend(bob.open_media_piece(media.clone(), piece, Some(blob)).await.unwrap());
        }
        assert_eq!(opened, sent);
    });
}
