//! Tor through Arti, inside the library: no SOCKS port, no other process.
//!
//! Arti runs on a small runtime of its own, so circuits keep moving while
//! the client thread computes (SLH-DSA signatures, MLS commits). Every plane
//! connection and every slot gets a fresh isolation token. Arti only
//! reaches the directory authorities and relays; every stream it opens goes
//! to our server.
//!
//! The Tor page reads what stock Arti already holds: the relay list of its
//! consensus, the path of the feed's circuit, and the country of each relay
//! from Arti's embedded GeoIP database. Nothing is looked up elsewhere.

use std::path::Path;
use std::sync::{Arc, Mutex, PoisonError};

use arti_client::config::TorClientConfigBuilder;
use arti_client::{
    BootstrapBehavior, DataStream, IsolationToken, StreamPrefs, TorClient, TorClientConfig,
};
use qxp_core::{CoreError, Result};
use tor_geoip::HasCountryCode;
use tor_linkspec::HasRelayIds;
use tor_netdir::{NetDir, Relay, Timeliness};
use tor_netdoc::doc::netstatus::RelayBandwidth;
use tor_proto::client::stream::ClientStreamCtrl;
use tor_rtcompat::tokio::TokioRustlsRuntime;

use crate::net::{Endpoint, Plane, Stream};
use crate::TorRelay;

const TOR_THREADS: usize = 2;

type Client = Arc<TorClient<TokioRustlsRuntime>>;

pub(crate) struct Tor {
    // Shut down without blocking in `Drop`: the platform is dropped on the
    // client thread, inside its runtime, where a blocking shutdown panics.
    runtime: Option<tokio::runtime::Runtime>,
    client: Client,
    /// The relays of the feed's circuit, entry first, as last connected.
    circuit: Arc<Mutex<Option<Vec<TorRelay>>>>,
}

impl Tor {
    /// Prepares Arti with its state and cache under `data_dir`. Nothing
    /// touches the network until the first connection, which bootstraps.
    pub(crate) fn new(data_dir: &Path) -> Result<Self> {
        // Arti's own TLS (to relays) needs a process-wide provider. An
        // error means one is already installed, which is all Arti needs.
        let _installed = rustls::crypto::CryptoProvider::install_default(
            rustls::crypto::aws_lc_rs::default_provider(),
        );
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(TOR_THREADS)
            .thread_name("qxp-tor")
            .enable_all()
            .build()
            .map_err(|_| CoreError::Network("tor runtime"))?;
        let config = config(data_dir)?;
        let client = {
            let _entered = runtime.enter();
            let rt =
                TokioRustlsRuntime::current().map_err(|_| CoreError::Network("tor runtime"))?;
            TorClient::with_runtime(rt)
                .config(config)
                .bootstrap_behavior(BootstrapBehavior::OnDemand)
                .create_unbootstrapped()
                .map_err(|_| CoreError::Network("tor client"))?
        };
        Ok(Self {
            runtime: Some(runtime),
            client,
            circuit: Arc::default(),
        })
    }

    /// Reconnections, including slot rotation, must not share a circuit.
    pub(crate) fn isolation(&self, _plane: Plane) -> IsolationToken {
        IsolationToken::new()
    }

    pub(crate) async fn dial(&self, plane: Plane, to: &Endpoint) -> Result<Box<dyn Stream>> {
        let mut prefs = StreamPrefs::new();
        prefs.set_isolation(self.isolation(plane));
        let circuit = (plane == Plane::PosteFeed).then(|| Arc::clone(&self.circuit));
        let (host, port) = (to.host.clone(), to.port);
        let stream = self
            .on_runtime(move |client| async move {
                let stream = client
                    .connect_with_prefs((host.as_str(), port), &prefs)
                    .await
                    .map_err(|_| CoreError::Network("tor connect"))?;
                if let Some(slot) = circuit {
                    *slot.lock().unwrap_or_else(PoisonError::into_inner) =
                        path_of(&client, &stream);
                }
                Ok(stream)
            })
            .await?;
        Ok(Box::new(stream))
    }

    /// Every usable relay of the consensus Arti holds; bootstraps first.
    pub(crate) async fn relays(&self) -> Result<Vec<TorRelay>> {
        self.on_runtime(|client| async move {
            client
                .bootstrap()
                .await
                .map_err(|_| CoreError::Network("tor bootstrap"))?;
            Ok(netdir(&client)?.relays().map(|r| view(&r)).collect())
        })
        .await
    }

    /// The feed's circuit, entry first; `None` before the feed connects.
    pub(crate) fn circuit(&self) -> Option<Vec<TorRelay>> {
        self.circuit
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .clone()
    }

    async fn on_runtime<T, F, Fut>(&self, job: F) -> Result<T>
    where
        T: Send + 'static,
        F: FnOnce(Client) -> Fut,
        Fut: std::future::Future<Output = Result<T>> + Send + 'static,
    {
        let runtime = self
            .runtime
            .as_ref()
            .ok_or(CoreError::Network("tor stopped"))?;
        runtime
            .spawn(job(self.client.clone()))
            .await
            .map_err(|_| CoreError::Network("tor task"))?
    }
}

fn netdir(client: &Client) -> Result<Arc<NetDir>> {
    let dirs = client
        .dirmgr()
        .map_err(|_| CoreError::Network("tor directory"))?;
    dirs.netdir(Timeliness::Timely)
        .map_err(|_| CoreError::Network("tor directory"))
}

/// The consensus weight, in kilobytes per second.
fn bandwidth(r: &Relay<'_>) -> u64 {
    match r.rs().bandwidth() {
        RelayBandwidth::Measured(w) | RelayBandwidth::Unmeasured(w) => u64::from(*w),
        _ => 0,
    }
}

fn view(r: &Relay<'_>) -> TorRelay {
    let rs = r.rs();
    TorRelay {
        nickname: rs.nickname().to_owned(),
        fingerprint: fingerprint(r.rsa_id()),
        country: r
            .country_code()
            .map(|c| c.get().to_owned())
            .unwrap_or_default(),
        guard: rs.is_flagged_guard(),
        exit: rs.is_flagged_exit(),
        bad_exit: rs.is_flagged_bad_exit(),
        fast: rs.is_flagged_fast(),
        stable: rs.is_flagged_stable(),
        bandwidth_kbs: u32::try_from(bandwidth(r)).unwrap_or(u32::MAX),
    }
}

/// Upper-case hex of the RSA identity, as Tor's tools print it.
fn fingerprint(id: &impl std::fmt::Display) -> String {
    id.to_string().trim_start_matches('$').to_ascii_uppercase()
}

/// The relays of the stream's circuit, entry first, as the consensus
/// describes them; a relay missing from it keeps only its fingerprint.
fn path_of(client: &Client, stream: &DataStream) -> Option<Vec<TorRelay>> {
    let tunnel = stream.client_stream_ctrl()?.tunnel()?;
    let path = tunnel.all_paths().into_iter().next()?;
    let dir = netdir(client).ok();
    let hops = path
        .hops()
        .iter()
        .filter_map(|hop| hop.as_chan_target()?.rsa_identity().copied())
        .map(
            |id| match dir.as_ref().and_then(|d| d.by_id(&id).map(|r| view(&r))) {
                Some(relay) => relay,
                None => TorRelay {
                    fingerprint: fingerprint(&id),
                    ..TorRelay::default()
                },
            },
        )
        .collect();
    Some(hops)
}

fn config(data_dir: &Path) -> Result<TorClientConfig> {
    TorClientConfigBuilder::from_directories(data_dir.join("tor/state"), data_dir.join("tor/cache"))
        .build()
        .map_err(|_| CoreError::Network("tor config"))
}

impl Drop for Tor {
    fn drop(&mut self) {
        if let Some(runtime) = self.runtime.take() {
            runtime.shutdown_background();
        }
    }
}

#[cfg(test)]
mod tests {
    use arti_client::isolation::Isolation;

    use super::*;

    const PLANES: [Plane; 6] = [
        Plane::Guichet,
        Plane::PosteRpc,
        Plane::PosteFeed,
        Plane::Vitrine,
        Plane::Studio,
        Plane::Media,
    ];

    fn temp_dir(name: &str) -> std::path::PathBuf {
        let dir = std::env::temp_dir().join(format!("qxp-ffi-tor-{name}-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn each_connection_and_slot_has_its_own_circuits() {
        let dir = temp_dir("isolation");
        let tor = Tor::new(&dir).unwrap();
        for plane in PLANES {
            let first: Box<dyn Isolation> = Box::new(tor.isolation(plane));
            assert!(
                !first.compatible(&tor.isolation(plane)),
                "two {plane:?} connections share circuits"
            );
            for other in PLANES.into_iter().filter(|other| *other != plane) {
                assert!(
                    !first.compatible(&tor.isolation(other)),
                    "{plane:?} shares circuits with {other:?}"
                );
            }
        }
        drop(tor);
        std::fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn state_and_cache_stay_under_the_data_dir() {
        let dir = temp_dir("dirs");
        let tor = Tor::new(&dir).unwrap();
        assert!(dir.join("tor/state").is_dir());
        assert_eq!(
            config(&dir).unwrap().dir_mgr_config().unwrap().cache_dir,
            dir.join("tor/cache")
        );
        drop(tor);
        std::fs::remove_dir_all(dir).unwrap();
    }

    #[tokio::test]
    async fn plaintext_is_refused_before_tor_is_used() {
        use qxp_core::client::Platform;

        use crate::net::{tls_config, webpki_roots, Dialer, NetPlatform, PlaneUrls};

        let dir = temp_dir("plaintext");
        let planes = PlaneUrls {
            guichet: "ws://qxp.example/v2/guichet/rpc".into(),
            poste_rpc: "ws://qxp.example/v2/poste/rpc".into(),
            poste_feed: "ws://qxp.example/v2/poste/feed".into(),
            vitrine: "http://qxp.example/v2/vitrine".into(),
            studio: None,
        };
        let platform = NetPlatform::new(
            planes,
            Dialer::Tor(Box::new(Tor::new(&dir).unwrap())),
            tls_config(webpki_roots()).unwrap(),
            std::sync::Arc::default(),
        );
        assert!(matches!(
            platform.connect("ws://qxp.example/v2/guichet/rpc").await,
            Err(CoreError::Network("plaintext refused over tor"))
        ));
        assert!(matches!(
            platform
                .http_get("http://qxp.example/v2/vitrine/head")
                .await,
            Err(CoreError::Network("plaintext refused over tor"))
        ));
        drop(platform);
        std::fs::remove_dir_all(dir).unwrap();
    }
}
