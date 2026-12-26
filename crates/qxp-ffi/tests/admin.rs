//! The admin section's client against a real `qxp serve` with an operator
//! key: the catalogue, an account's badges, a grant and a revoke,
//! each signed with the operator key; a wrong key and a badge outside the
//! catalogue are refused by the server.
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::process::Command;

use base64::engine::general_purpose::{STANDARD as B64, URL_SAFE_NO_PAD};
use base64::Engine as _;
use futures::executor::block_on;
use qxp_ffi::{AdminError, AdminSession, Network, QxpClient, QxpError};

mod support;
use support::server::Server;

#[test]
fn an_operator_grants_and_revokes_catalogue_badges() {
    let server = Server::start_with_admin(0);
    let (url, key_file) = server.operator.clone().unwrap();
    // The catalogue holds the server's own badges; "artist" is added here
    // with the operator key, as the admin section's catalogue tab would.
    let added = Command::new(&server.bin)
        .args(["admin", "request", "--key-file"])
        .arg(&key_file)
        .args(["--url", &url, "--method", "POST", "--path", "/admin/v1/badges"])
        .args(["--body", r#"{"badge":"artist","kind":"expression"}"#])
        .output()
        .unwrap();
    assert!(added.status.success(), "{}", String::from_utf8_lossy(&added.stdout));
    block_on(async {
        let alice = QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct).await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
    });

    let key = B64.encode(std::fs::read(&key_file).unwrap());
    // Plain HTTP to a loopback address only: the listener is reached
    // through SSH port forwarding, never over a network.
    for refused in ["https://127.0.0.1:8092", "http://10.0.0.1:8092", "http://admin.example:8092", "http://127.0.0.1:8092/x", "127.0.0.1:8092"] {
        assert!(matches!(AdminSession::new(refused.into(), key.clone().into_bytes()), Err(AdminError::Invalid)), "{refused}");
    }
    for accepted in ["http://127.0.0.1:8092", "http://[::1]:8092/", "http://localhost:8092"] {
        assert!(AdminSession::new(accepted.into(), key.clone().into_bytes()).is_ok(), "{accepted}");
    }
    assert!(matches!(AdminSession::new(url.clone(), b"not base64!".to_vec()), Err(AdminError::Invalid)));
    let wrong = AdminSession::new(url.clone(), B64.encode([9u8; 32]).into_bytes()).unwrap();
    assert!(matches!(wrong.grantable(), Err(AdminError::Unauthorized)));

    let admin = AdminSession::new(url, key.into_bytes()).unwrap();
    assert!(admin.grantable().unwrap().contains(&"artist".to_owned()));
    assert!(admin.account_badges("alice".into()).unwrap().is_empty());
    admin.grant("alice".into(), "artist".into()).unwrap();
    assert_eq!(admin.account_badges("alice".into()).unwrap(), ["artist"]);
    assert!(matches!(admin.grant("alice".into(), "artist".into()), Err(AdminError::Conflict)));
    admin.revoke("alice".into(), "artist".into()).unwrap();
    assert!(admin.account_badges("alice".into()).unwrap().is_empty());
    assert!(matches!(admin.grant("alice".into(), "comet".into()), Err(AdminError::NotFound)));
    assert!(matches!(admin.account_badges("nobody".into()), Err(AdminError::NotFound)));
}

/// The admin API, asked with the operator key; the answer's JSON body.
fn request(server: &Server, method: &str, path: &str, body: &str) -> serde_json::Value {
    let (url, key_file) = server.operator.clone().unwrap();
    let out = Command::new(&server.bin)
        .args(["admin", "request", "--key-file"])
        .arg(&key_file)
        .args(["--url", &url, "--method", method, "--path", path, "--body", body])
        .output()
        .unwrap();
    let text = String::from_utf8_lossy(&out.stdout).into_owned();
    assert!(out.status.success(), "{text}");
    let json = text.find('{').and_then(|at| text.get(at..)).unwrap();
    serde_json::Deserializer::from_str(json).into_iter().next().unwrap().unwrap()
}

#[test]
fn a_personal_invitation_opens_one_account() {
    const PASSWORD: &[u8] = b"correct horse battery staple";
    let server = Server::start_with_admin(0);
    request(&server, "PUT", "/admin/v1/registration", r#"{"mode":"invite"}"#);
    let issued = request(&server, "POST", "/admin/v1/invites", r#"{"count":2,"days":1}"#);
    let token = |i: usize| URL_SAFE_NO_PAD.decode(issued["invites"][i].as_str().unwrap()).unwrap();
    let register = |login: &str, invite: Vec<u8>| {
        block_on(async {
            let client = QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct).await.unwrap();
            client.register_with_invite(login.into(), PASSWORD.into(), "Someone".into(), invite).await
        })
    };
    assert!(matches!(register("alice", Vec::new()), Err(QxpError::AuthFailed)), "none given");
    assert!(matches!(register("alice", vec![7; 32]), Err(QxpError::AuthFailed)), "unknown");
    register("alice", token(0)).unwrap();
    assert!(matches!(register("bob", token(0)), Err(QxpError::AuthFailed)), "used");
    // A sign-up that does not end leaves the invitation good.
    assert!(register("alice", token(1)).is_err(), "login taken");
    register("bob", token(1)).unwrap();
    request(&server, "PUT", "/admin/v1/registration", r#"{"mode":"closed"}"#);
    assert!(matches!(register("carol", Vec::new()), Err(QxpError::Unsupported)), "closed");
    request(&server, "PUT", "/admin/v1/registration", r#"{"mode":"open"}"#);
    register("carol", vec![7; 32]).unwrap();
}
