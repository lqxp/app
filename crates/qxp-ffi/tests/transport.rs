//! The Tor switch of the apps against a real `qxp serve` on 127.0.0.1:
//! An explicitly direct client with no Arti at all, then Tor turned on and off
//! while the client runs. One test per binary: it counts the process's Arti threads.
//! Needs PostgreSQL and the `qxp` binary, as `local_server.rs`.

#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

use std::path::PathBuf;

use futures::executor::block_on;
use qxp_ffi::{Network, QxpClient, QxpError};

mod support;
use support::server::Server;

/// Arti's runtime threads are named `qxp-tor` (see `src/tor.rs`).
fn tor_threads() -> usize {
    std::fs::read_dir("/proc/self/task")
        .unwrap()
        .filter(|t| {
            let comm = t.as_ref().unwrap().path().join("comm");
            std::fs::read_to_string(comm).is_ok_and(|name| name.trim_end() == "qxp-tor")
        })
        .count()
}

fn temp_dir() -> PathBuf {
    let dir = std::env::temp_dir().join(format!("qxp-ffi-transport-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    dir
}

#[cfg(feature = "tor")]
fn tor(dir: &std::path::Path) -> Network {
    Network::Tor { data_dir: dir.to_str().unwrap().to_owned() }
}

/// Arti shuts its runtime down in the background once the last connection
/// is gone.
#[cfg(feature = "tor")]
fn wait_for_no_tor_threads() {
    use std::time::{Duration, Instant};

    let started = Instant::now();
    while tor_threads() != 0 {
        assert!(started.elapsed() < Duration::from_secs(10), "Arti still runs {} threads with Tor off", tor_threads());
        std::thread::sleep(Duration::from_millis(50));
    }
}

#[test]
fn tor_switch_applies_while_the_client_runs() {
    let server = Server::start(0);
    let dir = temp_dir();
    block_on(async {
        let alice = QxpClient::from_signed_config(server.signed_config.clone(), None, Network::Direct).await.unwrap();
        alice.register("alice".into(), "correct horse battery staple".into(), "Alice".into()).await.unwrap();
        alice.sync(100).await.unwrap();
        // This client starts explicitly direct: Arti is never started and writes nothing.
        assert_eq!(tor_threads(), 0);
        assert!(!dir.join("tor").exists());
        // The Tor page has nothing to read with Tor off.
        assert!(matches!(alice.tor_relays().await, Err(QxpError::Unsupported)));
        assert!(matches!(alice.tor_circuit().await, Err(QxpError::Unsupported)));
        assert_eq!(tor_threads(), 0);

        #[cfg(feature = "tor")]
        {
            alice.set_network(tor(&dir)).await.unwrap();
            assert!(dir.join("tor/state").is_dir());
            assert!(tor_threads() > 0);
            // The feed opened directly is closed by the switch; every new
            // connection goes to Arti, which refuses a plaintext local
            // server before touching the network.
            let over_tor = alice.sync(100).await;
            assert!(
                matches!(&over_tor, Err(QxpError::Network { reason }) if reason == "plaintext refused over tor"),
                "{over_tor:?}"
            );
            let invite = alice.create_invite().await;
            assert!(matches!(&invite, Err(QxpError::Network { reason }) if reason == "plaintext refused over tor"), "{invite:?}");
            // No feed went through Tor, so no circuit to show.
            assert_eq!(alice.tor_circuit().await.unwrap(), None);

            alice.set_network(Network::Direct).await.unwrap();
            wait_for_no_tor_threads();
        }
        #[cfg(not(feature = "tor"))]
        {
            let refused = alice.set_network(Network::Tor { data_dir: dir.to_str().unwrap().to_owned() }).await;
            assert!(matches!(refused, Err(QxpError::Unsupported)), "{refused:?}");
        }

        // Back to direct (or never left it): the same client works on.
        alice.sync(100).await.unwrap();
        alice.create_invite().await.unwrap();
        assert_eq!(tor_threads(), 0);
    });
    std::fs::remove_dir_all(dir).unwrap();
}
