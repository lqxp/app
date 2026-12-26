//! The command queue of `QxpClient`, offline.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use base64::engine::general_purpose::STANDARD as B64;
use base64::Engine as _;
use futures::executor::block_on;
use futures::FutureExt;
use qxp_core::noise::StaticKeys;
use qxp_core::sig::{IdentityKey, MlDsa65Key};
use qxp_ffi::{AppData, ChatValues, Network, QxpClient, QxpError, RowValue, VaultKey};

fn signed_config() -> Vec<u8> {
    let log = IdentityKey::generate().unwrap();
    let json = serde_json::to_vec(&serde_json::json!({
        "guichetUrl": "wss://qxp.invalid/guichet",
        "posteRpcUrl": "wss://qxp.invalid/poste",
        "posteFeedUrl": "wss://qxp.invalid/feed",
        "vitrineUrl": "https://qxp.invalid/vitrine",
        "guichetStatic": B64.encode(StaticKeys::generate().unwrap().public().to_bytes()),
        "posteStatic": B64.encode(StaticKeys::generate().unwrap().public().to_bytes()),
        "checkpointKey": B64.encode(MlDsa65Key::generate().unwrap().public()),
        "logKey": B64.encode(log.public()),
        "issuer": "qxp.invalid",
        "origin": "https://qxp.invalid",
        "feedId": 1,
        "inviteBase": "https://qxp.invalid/#invite=",
        // The core needs at least one witness; offline nothing is cosigned.
        "witnesses": [B64.encode(MlDsa65Key::generate().unwrap().public())],
        "witnessThreshold": 1,
    }))
    .unwrap();
    qxp_core::signedconfig::sign(&log, 1, 40_000, &json).unwrap()
}

#[test]
fn a_call_cancelled_before_it_runs_is_skipped() {
    block_on(async {
        let client = QxpClient::from_signed_config(signed_config(), None, Network::Offline).await.unwrap();
        // Device creation signs with SLH-DSA-SHA2-128s: it keeps the client
        // thread busy while the next call is queued and then cancelled.
        let mut slow = Box::pin(client.ensure_device());
        assert!((&mut slow).now_or_never().is_none());
        assert!(client.export_state().now_or_never().is_none());
        slow.await.unwrap();
        assert_eq!(client.cancelled_calls().await.unwrap(), 1);
        assert_eq!(client.identity_public().await.unwrap().len(), 32);
    });
}

#[test]
fn offline_client_reports_a_network_error() {
    block_on(async {
        let client = QxpClient::from_signed_config(signed_config(), None, Network::Offline).await.unwrap();
        client.ensure_device().await.unwrap();
        match client.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await {
            Err(QxpError::Network { reason }) => assert_eq!(reason, "offline"),
            other => panic!("expected a network error, got {other:?}"),
        }
    });
}

#[test]
fn release_builds_accept_only_the_production_log_key() {
    let config = signed_config();
    let own_key = qxp_core::signedconfig::verify(&config).unwrap().log_key.to_vec();
    assert!(matches!(qxp_ffi::check_production_config(config.clone(), Vec::new()), Err(QxpError::NotProduction)));
    let other = IdentityKey::generate().unwrap().public().to_vec();
    assert!(matches!(qxp_ffi::check_production_config(config.clone(), other), Err(QxpError::NotProduction)));
    qxp_ffi::check_production_config(config.clone(), own_key).unwrap();
    let mut forged = config;
    let last = forged.len() - 1;
    forged[last] ^= 1;
    assert!(matches!(qxp_ffi::check_production_config(forged, Vec::new()), Err(QxpError::ConfigRefused { .. })));
}

#[test]
fn calls_need_a_studio_and_a_connection() {
    block_on(async {
        let client = QxpClient::from_signed_config(signed_config(), None, Network::Offline).await.unwrap();
        // This configuration's Poste URL has no Studio beside it.
        assert!(matches!(client.open_media_stream(vec![0; 32]).await, Err(QxpError::Unsupported)));
        assert!(matches!(client.open_call_media(qxp_core::model::CallTransport::Tor).await, Err(QxpError::State { .. })));
        assert!(matches!(client.connect_call("not a call id".into()).await, Err(QxpError::Invalid)));
        assert!(client.take_call_events().await.unwrap().is_empty());
    });
}

/// The app's own values are sealed into the vault state only, survive a
/// restart from the sealed records, and are not kept without a vault.
#[test]
fn app_data_survives_a_restart_from_the_vault() {
    block_on(async {
        let config = signed_config();
        let vault = VaultKey::create().unwrap();
        let client = QxpClient::from_vault(config.clone(), vault.clone(), None, Vec::new(), Network::Offline).await.unwrap();
        client.ensure_device().await.unwrap();
        assert_eq!(client.app_data().await.unwrap(), AppData::default());
        let data = AppData {
            rows: vec![RowValue { id: "AP06".into(), value: 1 }, RowValue { id: "call.transport".into(), value: 1 }],
            chats: vec![ChatValues {
                contact_id: "c1".into(),
                local_name: Some("Bobby".into()),
                note: Some("met at the station".into()),
                theme: Some("{ \"qxchatTheme\": 1, \"seed\": \"#7a3e9d\" }".into()),
                read_up_to_ms: Some(1_767_225_600_000),
                rows: vec![RowValue { id: "CV10".into(), value: 0 }],
            }],
        };
        let state = client.take_sealed_changes().await.unwrap().state.unwrap();
        client.set_app_data(data.clone()).await.unwrap();
        let sealed = client.take_sealed_changes().await.unwrap().state.expect("changed app data seals the state");
        assert!(!sealed.windows(5).any(|w| w == b"Bobby"), "the name is sealed, not in clear");
        assert!(client.take_sealed_changes().await.unwrap().state.is_none(), "nothing changed since");
        client.set_app_data(data.clone()).await.unwrap();
        assert!(client.take_sealed_changes().await.unwrap().state.is_none(), "the same values change nothing");
        let too_long = AppData { rows: vec![RowValue { id: "x".repeat(33), value: 0 }], chats: Vec::new() };
        assert!(matches!(client.set_app_data(too_long).await, Err(QxpError::Invalid)));
        drop(client);

        let again = QxpClient::from_vault(config.clone(), vault.clone(), Some(sealed), Vec::new(), Network::Offline).await.unwrap();
        assert_eq!(again.app_data().await.unwrap(), data);
        let older = QxpClient::from_vault(config.clone(), vault, Some(state), Vec::new(), Network::Offline).await.unwrap();
        assert_eq!(older.app_data().await.unwrap(), AppData::default());

        let plain = QxpClient::from_signed_config(config, None, Network::Offline).await.unwrap();
        assert!(matches!(plain.set_app_data(data).await, Err(QxpError::State { .. })));
    });
}

/// A voice memo packs frames the constant bitrate allows and gives them
/// back; a frame over the bitrate is refused (the encoder was not CBR).
#[test]
fn voice_memos_pack_and_unpack_their_frames() {
    use qxp_core::model::VoiceBitrate;
    let frames: Vec<Vec<u8>> = (0u8..50).map(|i| vec![i; 40]).collect();
    let memo = qxp_ffi::pack_voice_memo(VoiceBitrate::Kbps16, frames.clone()).unwrap();
    let back = qxp_ffi::voice_frames(memo).unwrap();
    assert_eq!(back.frames, frames);
    assert_eq!(back.duration_ms, 50 * 20);
    let too_big = vec![vec![1u8; 41]];
    assert!(matches!(qxp_ffi::pack_voice_memo(VoiceBitrate::Kbps16, too_big), Err(QxpError::Invalid)));
    assert!(qxp_ffi::pack_voice_memo(VoiceBitrate::Kbps24, vec![vec![1u8; 60]]).is_ok());
    assert!(qxp_ffi::voice_frames(b"QXVM".to_vec()).is_err());
}
