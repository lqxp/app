//! The server-admin section's client (lqxp):
//! each request is signed with the operator key by
//! `qxp_core::admin` and sent over plain HTTP/1.1 to the admin listener,
//! which the server keeps on loopback; the operator reaches it through SSH
//! port forwarding. Never through Tor. The server checks everything.

use std::net::{IpAddr, Ipv4Addr};
use std::sync::Arc;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use http_body_util::{BodyExt, Empty, Limited};
use hyper::body::Bytes;
use hyper::StatusCode;
use qxp_core::admin;
use qxp_core::sig::MlDsa65Key;
use serde::Deserialize;
use tokio_tungstenite::tungstenite::http::Uri;
use zeroize::Zeroizing;

const TIMEOUT: Duration = Duration::from_secs(20);
/// The catalogue holds 16 server badges at most; answers stay far below.
const MAX_ANSWER: usize = 64 * 1024;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum AdminError {
    /// Wrong operator key, or any other refused signature.
    #[error("unauthorized")]
    Unauthorized,
    /// No such account, badge not in the catalogue, or not held.
    #[error("not found")]
    NotFound,
    /// Already granted, or a built-in badge.
    #[error("conflict")]
    Conflict,
    /// A malformed address, key, login or badge.
    #[error("invalid")]
    Invalid,
    #[error("network")]
    Network,
}

/// A connection to an admin listener. The operator key lives only in
/// this object (its seed is zeroed on drop) and is never written anywhere.
#[derive(uniffi::Object)]
pub struct AdminSession {
    ip: IpAddr,
    port: u16,
    authority: String,
    key: MlDsa65Key,
}

#[uniffi::export]
impl AdminSession {
    /// `url`: the admin listener, `http://` on a loopback address.
    /// `key`: the base64 of the operator key file, UTF-8, zeroed here.
    /// Nothing is sent yet.
    #[uniffi::constructor]
    pub fn new(url: String, key: Vec<u8>) -> Result<Arc<Self>, AdminError> {
        let key = Zeroizing::new(key);
        let (ip, port, authority) = loopback(&url).ok_or(AdminError::Invalid)?;
        let text = std::str::from_utf8(&key).map_err(|_| AdminError::Invalid)?;
        let key = admin::operator_key(text).map_err(|_| AdminError::Invalid)?;
        Ok(Arc::new(Self { ip, port, authority, key }))
    }

    /// The badges of the catalogue that can be granted (not the built-in ones).
    pub fn grantable(&self) -> Result<Vec<String>, AdminError> {
        #[derive(Deserialize)]
        struct Entry {
            badge: String,
            reserved: bool,
        }
        #[derive(Deserialize)]
        struct Catalogue {
            badges: Vec<Entry>,
        }
        let c: Catalogue = json(&self.call("GET", "/admin/v1/badges")?)?;
        Ok(c.badges.into_iter().filter(|b| !b.reserved).map(|b| b.badge).collect())
    }

    /// The badges the account of `login` holds.
    pub fn account_badges(&self, login: String) -> Result<Vec<String>, AdminError> {
        #[derive(Deserialize)]
        struct Held {
            badges: Vec<String>,
        }
        let held: Held = json(&self.call("GET", &admin::account_badges_path(&login, None))?)?;
        Ok(held.badges)
    }

    pub fn grant(&self, login: String, badge: String) -> Result<(), AdminError> {
        self.call("POST", &admin::account_badges_path(&login, Some(&badge))).map(drop)
    }

    pub fn revoke(&self, login: String, badge: String) -> Result<(), AdminError> {
        self.call("DELETE", &admin::account_badges_path(&login, Some(&badge))).map(drop)
    }
}

impl AdminSession {
    /// One signed request with an empty body; blocks the calling thread.
    fn call(&self, method: &str, path: &str) -> Result<Bytes, AdminError> {
        let now = SystemTime::now().duration_since(UNIX_EPOCH).map_or(0, |d| u64::try_from(d.as_millis()).unwrap_or(u64::MAX));
        let headers = admin::sign_request(&self.key, method, path, b"", now, admin::REQUEST_TTL_MS).map_err(|_| AdminError::Invalid)?;
        let runtime = tokio::runtime::Builder::new_current_thread().enable_all().build().map_err(|_| AdminError::Network)?;
        runtime.block_on(async {
            tokio::time::timeout(TIMEOUT, self.send(method, path, headers)).await.map_err(|_| AdminError::Network)?
        })
    }

    async fn send(&self, method: &str, path: &str, headers: Vec<(&'static str, String)>) -> Result<Bytes, AdminError> {
        let tcp = tokio::net::TcpStream::connect((self.ip, self.port)).await.map_err(|_| AdminError::Network)?;
        let (mut sender, connection) = hyper::client::conn::http1::handshake(hyper_util::rt::TokioIo::new(tcp))
            .await
            .map_err(|_| AdminError::Network)?;
        let driver = tokio::spawn(connection);
        let mut request = hyper::Request::builder().method(method).uri(path).header(hyper::header::HOST, &self.authority);
        for (name, value) in headers {
            request = request.header(name, value);
        }
        let request = request.body(Empty::<Bytes>::new()).map_err(|_| AdminError::Invalid)?;
        let answer = async {
            let response = sender.send_request(request).await.map_err(|_| AdminError::Network)?;
            match response.status() {
                s if s.is_success() => {}
                StatusCode::UNAUTHORIZED => return Err(AdminError::Unauthorized),
                StatusCode::NOT_FOUND => return Err(AdminError::NotFound),
                StatusCode::CONFLICT => return Err(AdminError::Conflict),
                StatusCode::BAD_REQUEST => return Err(AdminError::Invalid),
                _ => return Err(AdminError::Network),
            }
            let body = Limited::new(response.into_body(), MAX_ANSWER).collect().await.map_err(|_| AdminError::Network)?;
            Ok(body.to_bytes())
        }
        .await;
        driver.abort();
        answer
    }
}

fn json<T: serde::de::DeserializeOwned>(bytes: &[u8]) -> Result<T, AdminError> {
    serde_json::from_slice(bytes).map_err(|_| AdminError::Network)
}

// plain HTTP to loopback only, no TLS and no remote admin; a
// listener on another host would need TLS (and its certificate pinned) here.
/// Address, port and Host header of an `http://` URL on loopback with no
/// path, or `None`.
fn loopback(url: &str) -> Option<(IpAddr, u16, String)> {
    let uri: Uri = url.parse().ok()?;
    if uri.scheme_str() != Some("http") || !matches!(uri.path(), "" | "/") || uri.query().is_some() {
        return None;
    }
    let host = uri.host()?;
    let ip = if host.eq_ignore_ascii_case("localhost") {
        IpAddr::V4(Ipv4Addr::LOCALHOST)
    } else {
        host.trim_start_matches('[').trim_end_matches(']').parse().ok()?
    };
    ip.is_loopback().then(|| (ip, uri.port_u16().unwrap_or(80), uri.authority().map(ToString::to_string).unwrap_or_default()))
}
