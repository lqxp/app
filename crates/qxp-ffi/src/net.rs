//! Network platform of the apps: `qxp.2` WebSockets and HTTP GETs of the
//! Vitrine, straight over TCP or through Tor (Arti), as the user's Tor
//! switch says; the switch takes effect while the client runs.
//!
//! Only the endpoints of the signed configuration (and the Studio next to
//! the Poste) are reachable; any other URL is refused before a connection
//! is attempted. TLS is 1.3 with
//! the X25519MLKEM768 group only, like the server, and never resumes a
//! session: a ticket shown on a feed connection would link it to the
//! account-bound Guichet connection that received it.

use std::io;
use std::sync::{Arc, PoisonError, RwLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use async_trait::async_trait;
use futures::future::LocalBoxFuture;
use futures::{SinkExt, StreamExt};
use http_body_util::{BodyExt, Empty, Limited};
use hyper::body::Bytes;
use qxp_core::client::{ClientConfig, Platform, Socket};
use qxp_core::{CoreError, Result};
use crate::PowMeter;
use rustls::client::Resumption;
use rustls::pki_types::ServerName;
use rustls::RootCertStore;
use tokio::io::{AsyncRead, AsyncWrite};
use tokio_rustls::TlsConnector;
use tokio_tungstenite::tungstenite::client::IntoClientRequest;
use tokio_tungstenite::tungstenite::http::Uri;
use tokio_tungstenite::tungstenite::protocol::WebSocketConfig;
use tokio_tungstenite::tungstenite::Message;
use tokio_tungstenite::WebSocketStream;

/// Largest message tier is 61 440 bytes; a frame above this is refused
/// before it is buffered.
const MAX_FRAME: usize = 64 * 1024;
/// Vitrine documents (log entries, proofs, cosignatures) stay far below.
const MAX_DOCUMENT: usize = 4 * 1024 * 1024;
/// A cold Tor start waits for the consensus and microdescriptors inside
/// the first connection.
const CONNECT_TIMEOUT: Duration = Duration::from_secs(120);
const HTTP_TIMEOUT: Duration = Duration::from_secs(120);
const CLOSE_TIMEOUT: Duration = Duration::from_secs(5);

/// The connections the client makes, one Tor isolation group each.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) enum Plane {
    Guichet,
    PosteRpc,
    PosteFeed,
    Vitrine,
    /// Call signalling, one connection per call.
    Studio,
    /// Native media stream of a call (`qxp-media/1`).
    Media,
}

/// Endpoints of the signed configuration.
pub(crate) struct PlaneUrls {
    pub(crate) guichet: String,
    pub(crate) poste_rpc: String,
    pub(crate) poste_feed: String,
    pub(crate) vitrine: String,
    /// `None` when the Poste URL has no Studio beside it.
    pub(crate) studio: Option<String>,
}

impl PlaneUrls {
    pub(crate) fn new(config: &ClientConfig) -> Self {
        Self {
            guichet: config.guichet_url.clone(),
            poste_rpc: config.poste_rpc_url.clone(),
            poste_feed: config.poste_feed_url.clone(),
            vitrine: config.vitrine_url.trim_end_matches('/').to_owned(),
            studio: qxp_core::client::studio::studio_url(&config.poste_rpc_url).ok(),
        }
    }

    pub(crate) fn websocket(&self, url: &str) -> Option<Plane> {
        if url == self.guichet {
            Some(Plane::Guichet)
        } else if url == self.poste_rpc {
            Some(Plane::PosteRpc)
        } else if url == self.poste_feed {
            Some(Plane::PosteFeed)
        } else if self.studio.as_deref() == Some(url) {
            Some(Plane::Studio)
        } else {
            None
        }
    }

    pub(crate) fn is_document(&self, url: &str) -> bool {
        url.strip_prefix(self.vitrine.as_str())
            .is_some_and(|rest| rest.is_empty() || rest.starts_with('/') || rest.starts_with('?'))
    }
}

#[derive(Debug, PartialEq, Eq)]
pub(crate) struct Endpoint {
    pub(crate) host: String,
    pub(crate) port: u16,
    pub(crate) tls: bool,
}

pub(crate) fn endpoint(uri: &Uri) -> Result<Endpoint> {
    let (tls, default_port) = match uri.scheme_str() {
        Some("wss" | "https") => (true, 443),
        Some("ws" | "http") => (false, 80),
        _ => return Err(CoreError::Network("url scheme")),
    };
    let host = uri.host().filter(|h| !h.is_empty()).ok_or(CoreError::Network("url host"))?;
    Ok(Endpoint {
        host: host.to_owned(),
        port: uri.port_u16().unwrap_or(default_port),
        tls,
    })
}

pub(crate) trait Stream: AsyncRead + AsyncWrite + Unpin + Send {}
impl<T: AsyncRead + AsyncWrite + Unpin + Send> Stream for T {}

/// How bytes reach the server.
pub(crate) enum Dialer {
    /// No network at all (state tools, known-answer tests).
    Offline,
    /// Plain TCP to the server: it sees the device's address. TLS is
    /// required unless `plaintext` (test builds reaching a local server).
    Direct { plaintext: bool },
    #[cfg(feature = "tor")]
    // Boxed: Arti's client and runtime make it far larger than the others.
    Tor(Box<crate::tor::Tor>),
}

impl Dialer {
    /// Direct connections of a release build: TLS only. Test builds
    /// (`direct`) also reach a local server without it.
    pub(crate) fn direct() -> Self {
        Self::Direct { plaintext: cfg!(feature = "direct") }
    }

    /// Through Tor the exit relay sees the plaintext, so TLS is required.
    fn requires_tls(&self) -> bool {
        match self {
            Self::Offline => false,
            Self::Direct { plaintext } => !plaintext,
            #[cfg(feature = "tor")]
            Self::Tor(_) => true,
        }
    }

    pub(crate) fn is_tor(&self) -> bool {
        #[cfg(feature = "tor")]
        {
            matches!(self, Self::Tor(_))
        }
        #[cfg(not(feature = "tor"))]
        false
    }

    pub(crate) async fn dial(&self, plane: Plane, to: &Endpoint) -> Result<Box<dyn Stream>> {
        match self {
            Self::Offline => {
                let _unused = (plane, to);
                Err(CoreError::Network("offline"))
            }
            Self::Direct { .. } => {
                let _unused = plane;
                let tcp = tokio::net::TcpStream::connect((to.host.as_str(), to.port))
                    .await
                    .map_err(|_| CoreError::Network("connect"))?;
                tcp.set_nodelay(true).map_err(|_| CoreError::Network("connect"))?;
                Ok(Box::new(tcp))
            }
            #[cfg(feature = "tor")]
            Self::Tor(tor) => tor.dial(plane, to).await,
        }
    }
}

/// The dialer in use, shared by the platform and the media streams. The
/// Tor switch replaces it; a connection being opened keeps the dialer it
/// started with, and Arti stops once no connection holds it.
pub(crate) struct Transport(RwLock<Arc<Dialer>>);

impl Transport {
    pub(crate) fn new(dialer: Dialer) -> Self {
        Self(RwLock::new(Arc::new(dialer)))
    }

    pub(crate) fn current(&self) -> Arc<Dialer> {
        self.0.read().unwrap_or_else(PoisonError::into_inner).clone()
    }

    pub(crate) fn set(&self, dialer: Dialer) {
        *self.0.write().unwrap_or_else(PoisonError::into_inner) = Arc::new(dialer);
    }
}

/// TLS 1.3, X25519MLKEM768 only, WebPKI roots, no resumption.
pub(crate) fn tls_config(roots: RootCertStore) -> Result<Arc<rustls::ClientConfig>> {
    let mut provider = rustls::crypto::aws_lc_rs::default_provider();
    provider.kx_groups = vec![rustls::crypto::aws_lc_rs::kx_group::X25519MLKEM768];
    let mut config = rustls::ClientConfig::builder_with_provider(Arc::new(provider))
        .with_protocol_versions(&[&rustls::version::TLS13])
        .map_err(|_| CoreError::Network("tls config"))?
        .with_root_certificates(roots)
        .with_no_client_auth();
    config.resumption = Resumption::disabled();
    config.alpn_protocols = vec![b"http/1.1".to_vec()];
    Ok(Arc::new(config))
}

/// [`tls_config`] for native media streams: the front routes them to the
/// media relay by this ALPN alone.
pub(crate) fn media_tls_config(roots: RootCertStore) -> Result<Arc<rustls::ClientConfig>> {
    let mut config = (*tls_config(roots)?).clone();
    config.alpn_protocols = vec![MEDIA_ALPN.to_vec()];
    Ok(Arc::new(config))
}

pub(crate) const MEDIA_ALPN: &[u8] = b"qxp-media/1";

pub(crate) fn webpki_roots() -> RootCertStore {
    RootCertStore {
        roots: webpki_roots::TLS_SERVER_ROOTS.to_vec(),
    }
}

pub(crate) struct NetPlatform {
    planes: PlaneUrls,
    transport: Arc<Transport>,
    tls: TlsConnector,
    pow: Arc<PowMeter>,
}

impl NetPlatform {
    pub(crate) fn new(planes: PlaneUrls, dialer: Dialer, tls: Arc<rustls::ClientConfig>, pow: Arc<PowMeter>) -> Self {
        Self {
            planes,
            transport: Arc::new(Transport::new(dialer)),
            tls: TlsConnector::from(tls),
            pow,
        }
    }

    /// The transport, shared with the native media streams of calls and
    /// switched by the Tor setting.
    pub(crate) fn transport(&self) -> Arc<Transport> {
        self.transport.clone()
    }

    async fn open(&self, plane: Plane, to: &Endpoint) -> Result<Box<dyn Stream>> {
        let dialer = self.transport.current();
        if !to.tls && dialer.requires_tls() {
            return Err(CoreError::Network(if dialer.is_tor() { "plaintext refused over tor" } else { "plaintext refused" }));
        }
        let stream = dialer.dial(plane, to).await?;
        if !to.tls {
            return Ok(stream);
        }
        let name = ServerName::try_from(to.host.clone()).map_err(|_| CoreError::Network("tls name"))?;
        let tls = self.tls.connect(name, stream).await.map_err(|e| tls_error(&e))?;
        Ok(Box::new(tls))
    }

    async fn upgrade(&self, plane: Plane, url: &str) -> Result<NetSocket> {
        let mut request = url.into_client_request().map_err(|_| CoreError::Network("url"))?;
        let protocol = qxp_wire::SUBPROTOCOL.parse().map_err(|_| CoreError::Network("subprotocol"))?;
        request.headers_mut().insert("sec-websocket-protocol", protocol);
        let to = endpoint(request.uri())?;
        let stream = self.open(plane, &to).await?;
        let limits = WebSocketConfig {
            max_message_size: Some(MAX_FRAME),
            max_frame_size: Some(MAX_FRAME),
            ..WebSocketConfig::default()
        };
        let (ws, _) = tokio_tungstenite::client_async_with_config(request, stream, Some(limits))
            .await
            .map_err(|_| CoreError::Network("upgrade"))?;
        Ok(NetSocket { ws })
    }

    async fn get(&self, url: &str) -> Result<Vec<u8>> {
        let uri: Uri = url.parse().map_err(|_| CoreError::Network("url"))?;
        let to = endpoint(&uri)?;
        let stream = self.open(Plane::Vitrine, &to).await?;
        let (mut sender, connection) = hyper::client::conn::http1::handshake(hyper_util::rt::TokioIo::new(stream))
            .await
            .map_err(|_| CoreError::Network("http"))?;
        let driver = tokio::spawn(connection);
        let authority = uri.authority().ok_or(CoreError::Network("url host"))?.as_str().to_owned();
        let path = uri.path_and_query().map_or("/", |p| p.as_str()).to_owned();
        let request = hyper::Request::get(path)
            .header(hyper::header::HOST, authority)
            .body(Empty::<Bytes>::new())
            .map_err(|_| CoreError::Network("http"))?;
        let body = async {
            let response = sender.send_request(request).await.map_err(|_| CoreError::Network("http"))?;
            if !response.status().is_success() {
                return Err(CoreError::Network("http status"));
            }
            let collected = Limited::new(response.into_body(), MAX_DOCUMENT)
                .collect()
                .await
                .map_err(|_| CoreError::Network("http body"))?;
            Ok(collected.to_bytes().to_vec())
        }
        .await;
        driver.abort();
        body
    }
}

pub(crate) fn tls_error(e: &io::Error) -> CoreError {
    match e.get_ref().and_then(|inner| inner.downcast_ref::<rustls::Error>()) {
        Some(rustls::Error::InvalidCertificate(_)) => CoreError::Network("tls certificate"),
        Some(rustls::Error::PeerIncompatible(_) | rustls::Error::AlertReceived(_)) => CoreError::Network("tls refused"),
        _ => CoreError::Network("tls"),
    }
}

#[async_trait(?Send)]
impl Platform for NetPlatform {
    async fn connect(&self, url: &str) -> Result<Box<dyn Socket>> {
        let plane = self.planes.websocket(url).ok_or(CoreError::Network("url not in the configuration"))?;
        let socket = tokio::time::timeout(CONNECT_TIMEOUT, self.upgrade(plane, url))
            .await
            .map_err(|_| CoreError::Timeout)??;
        Ok(Box::new(socket))
    }

    async fn http_get(&self, url: &str) -> Result<Vec<u8>> {
        if !self.planes.is_document(url) {
            return Err(CoreError::Network("url not in the configuration"));
        }
        tokio::time::timeout(HTTP_TIMEOUT, self.get(url))
            .await
            .map_err(|_| CoreError::Timeout)?
    }

    fn now_ms(&self) -> u64 {
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map_or(0, |d| u64::try_from(d.as_millis()).unwrap_or(u64::MAX))
    }

    fn sleep(&self, ms: u64) -> LocalBoxFuture<'static, ()> {
        Box::pin(tokio::time::sleep(Duration::from_millis(ms)))
    }

    fn pow_progress(&self, tried: u64, expected: u64) {
        self.pow.set(tried, expected);
    }
}

struct NetSocket {
    ws: WebSocketStream<Box<dyn Stream>>,
}

#[async_trait(?Send)]
impl Socket for NetSocket {
    async fn send(&mut self, frame: Vec<u8>) -> Result<()> {
        // `send` flushes: Arti buffers a stream's writes until a flush.
        self.ws.send(Message::Binary(frame)).await.map_err(|_| CoreError::Network("send"))
    }

    async fn recv(&mut self, timeout_ms: u64) -> Result<Option<Vec<u8>>> {
        loop {
            let next = tokio::time::timeout(Duration::from_millis(timeout_ms), self.ws.next())
                .await
                .map_err(|_| CoreError::Timeout)?;
            return match next {
                None | Some(Ok(Message::Close(_))) => Ok(None),
                Some(Ok(Message::Binary(b))) => Ok(Some(b)),
                // tungstenite answers pings itself; a ping restarts the wait.
                Some(Ok(Message::Ping(_) | Message::Pong(_) | Message::Frame(_))) => continue,
                Some(Ok(Message::Text(_))) => Err(CoreError::Network("text frame")),
                Some(Err(_)) => Err(CoreError::Network("receive")),
            };
        }
    }

    async fn close(&mut self) {
        // The connection is dropped either way; a peer that already closed
        // or does not answer leaves nothing to release.
        let _closed = tokio::time::timeout(CLOSE_TIMEOUT, self.ws.close(None)).await;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn planes() -> PlaneUrls {
        PlaneUrls {
            guichet: "wss://qxp.example/v2/guichet/rpc".into(),
            poste_rpc: "wss://qxp.example/v2/poste/rpc".into(),
            poste_feed: "wss://qxp.example/v2/poste/feed".into(),
            vitrine: "https://qxp.example/v2/vitrine".into(),
            studio: Some("wss://qxp.example/v2/studio".into()),
        }
    }

    #[test]
    fn each_configured_endpoint_maps_to_its_plane() {
        let p = planes();
        assert_eq!(p.websocket("wss://qxp.example/v2/guichet/rpc"), Some(Plane::Guichet));
        assert_eq!(p.websocket("wss://qxp.example/v2/poste/rpc"), Some(Plane::PosteRpc));
        assert_eq!(p.websocket("wss://qxp.example/v2/poste/feed"), Some(Plane::PosteFeed));
        assert_eq!(p.websocket("wss://qxp.example/v2/studio"), Some(Plane::Studio));
        assert!(p.is_document("https://qxp.example/v2/vitrine/head?cosigned=1"));
        assert!(p.is_document("https://qxp.example/v2/vitrine"));
    }

    #[test]
    fn urls_outside_the_configuration_are_refused() {
        let p = planes();
        for url in [
            "wss://qxp.example/v2/guichet/rpc/",
            "wss://evil.example/v2/guichet/rpc",
            "ws://qxp.example/v2/poste/feed",
            "wss://qxp.example/v2/poste/feed?x=1",
            "wss://qxp.example/v2/studio/",
            "ws://qxp.example/v2/studio",
        ] {
            assert_eq!(p.websocket(url), None, "{url}");
        }
        for url in [
            "https://qxp.example/v2/vitrinex/head",
            "https://qxp.example.evil/v2/vitrine/head",
            "http://qxp.example/v2/vitrine/head",
            "https://qxp.example/v2/vitri",
        ] {
            assert!(!p.is_document(url), "{url}");
        }
    }

    #[test]
    fn endpoints_take_the_scheme_default_port() {
        let e = |s: &str| endpoint(&s.parse().unwrap());
        assert_eq!(
            e("wss://qxp.example/v2/guichet/rpc").unwrap(),
            Endpoint { host: "qxp.example".into(), port: 443, tls: true }
        );
        assert_eq!(
            e("http://127.0.0.1:8091/v2/vitrine").unwrap(),
            Endpoint { host: "127.0.0.1".into(), port: 8091, tls: false }
        );
        assert!(matches!(e("ftp://qxp.example/x"), Err(CoreError::Network("url scheme"))));
    }

    #[tokio::test]
    async fn foreign_urls_are_refused_before_dialing() {
        let platform = NetPlatform::new(planes(), Dialer::Offline, tls_config(webpki_roots()).unwrap(), std::sync::Arc::default());
        assert!(matches!(
            platform.connect("wss://elsewhere.example/").await,
            Err(CoreError::Network("url not in the configuration"))
        ));
        assert!(matches!(
            platform.http_get("https://elsewhere.example/v2/vitrine").await,
            Err(CoreError::Network("url not in the configuration"))
        ));
    }

    /// Only test builds may reach a server without TLS; a release that
    /// connects directly still needs it.
    #[tokio::test]
    async fn release_builds_refuse_plaintext_directly() {
        let planes = PlaneUrls {
            guichet: "ws://127.0.0.1:9/v2/guichet/rpc".into(),
            poste_rpc: "ws://127.0.0.1:9/v2/poste/rpc".into(),
            poste_feed: "ws://127.0.0.1:9/v2/poste/feed".into(),
            vitrine: "http://127.0.0.1:9/v2/vitrine".into(),
            studio: None,
        };
        let platform = NetPlatform::new(planes, Dialer::Direct { plaintext: false }, tls_config(webpki_roots()).unwrap(), std::sync::Arc::default());
        assert!(matches!(platform.connect("ws://127.0.0.1:9/v2/guichet/rpc").await, Err(CoreError::Network("plaintext refused"))));
        assert!(matches!(platform.http_get("http://127.0.0.1:9/v2/vitrine/head").await, Err(CoreError::Network("plaintext refused"))));
    }
}

#[cfg(test)]
mod tls_tests {
    use rustls::client::Resumption;
    use rustls::pki_types::{CertificateDer, PrivateKeyDer, PrivatePkcs8KeyDer};
    use rustls::crypto::SupportedKxGroup;
    use rustls::{HandshakeKind, NamedGroup};
    use tokio::io::{AsyncReadExt, AsyncWriteExt};
    use tokio::net::TcpListener;
    use tokio_rustls::TlsAcceptor;

    use super::*;

    /// A local TLS 1.3 server offering `groups`, with a fresh self-signed
    /// certificate; it sends session tickets (the rustls default) so that a
    /// client that resumes would do so on its second connection.
    async fn server(groups: Vec<&'static dyn SupportedKxGroup>) -> (u16, RootCertStore) {
        let certified = rcgen::generate_simple_self_signed(vec!["localhost".to_owned()]).unwrap();
        let der: CertificateDer<'static> = certified.cert.der().clone();
        let key = PrivateKeyDer::Pkcs8(PrivatePkcs8KeyDer::from(certified.signing_key.serialize_der()));
        let mut provider = rustls::crypto::aws_lc_rs::default_provider();
        provider.kx_groups = groups;
        let config = rustls::ServerConfig::builder_with_provider(Arc::new(provider))
            .with_protocol_versions(&[&rustls::version::TLS13])
            .unwrap()
            .with_no_client_auth()
            .with_single_cert(vec![der.clone()], key)
            .unwrap();
        let acceptor = TlsAcceptor::from(Arc::new(config));
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let port = listener.local_addr().unwrap().port();
        tokio::spawn(async move {
            while let Ok((tcp, _)) = listener.accept().await {
                if let Ok(mut tls) = acceptor.accept(tcp).await {
                    let _sent = tls.write_all(b"ok").await;
                    let _closed = tls.shutdown().await;
                }
            }
        });
        let mut roots = RootCertStore::empty();
        roots.add(der).unwrap();
        (port, roots)
    }

    async fn handshake(port: u16, config: Arc<rustls::ClientConfig>) -> std::io::Result<(Option<NamedGroup>, Option<HandshakeKind>)> {
        let tcp = tokio::net::TcpStream::connect(("127.0.0.1", port)).await?;
        let name = ServerName::try_from("localhost").unwrap();
        let mut tls = TlsConnector::from(config).connect(name, tcp).await?;
        let mut answer = Vec::new();
        tls.read_to_end(&mut answer).await?;
        assert_eq!(answer, b"ok");
        let (_, conn) = tls.get_ref();
        Ok((conn.negotiated_key_exchange_group().map(|g| g.name()), conn.handshake_kind()))
    }

    #[tokio::test]
    async fn handshake_uses_x25519mlkem768_and_never_resumes() {
        let all = rustls::crypto::aws_lc_rs::default_provider().kx_groups;
        let (port, roots) = server(all).await;
        let config = tls_config(roots.clone()).unwrap();
        for _ in 0..2 {
            let (group, kind) = handshake(port, config.clone()).await.unwrap();
            assert_eq!(group, Some(NamedGroup::X25519MLKEM768));
            assert_eq!(kind, Some(HandshakeKind::Full));
        }
        // Control: the same server lets a resuming client resume, so the
        // full handshakes above come from the client configuration.
        let mut resuming = (*tls_config(roots).unwrap()).clone();
        resuming.resumption = Resumption::default();
        let resuming = Arc::new(resuming);
        handshake(port, resuming.clone()).await.unwrap();
        assert_eq!(handshake(port, resuming).await.unwrap().1, Some(HandshakeKind::Resumed));
    }

    #[tokio::test]
    async fn classical_only_server_is_refused() {
        let (port, roots) = server(vec![rustls::crypto::aws_lc_rs::kx_group::X25519]).await;
        let e = handshake(port, tls_config(roots).unwrap()).await.unwrap_err();
        assert!(matches!(tls_error(&e), CoreError::Network("tls refused")), "{e}");
    }

    #[tokio::test]
    async fn unknown_certificate_is_refused() {
        let (port, _own) = server(rustls::crypto::aws_lc_rs::default_provider().kx_groups).await;
        let e = handshake(port, tls_config(webpki_roots()).unwrap()).await.unwrap_err();
        assert!(matches!(tls_error(&e), CoreError::Network("tls certificate")), "{e}");
    }
}
