//! Native media stream of a call: when the user picks Tor for a call, the
//! media cannot use UDP, so whole SFrame frames travel on one TLS 1.3
//! stream (ALPN `qxp-media/1`) to the server's media relay, through Arti
//! like every other connection of the app.
//!
//! Records are `type:u8 len:u24 body`, big-endian, the format of
//! `qxp-pons/src/native.rs`. The first record is `HELLO` with the 32-byte
//! token the Studio handed out. Frames are already encrypted end to end
//! when they get here; this layer only carries them.
//!
//! The stream runs on a thread of its own, away from the client thread,
//! whose signatures and MLS commits would otherwise hold frames back.

use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;

use futures::channel::oneshot;
use qxp_core::client::ClientConfig;
use qxp_core::CoreError;
use rustls::pki_types::ServerName;
#[cfg(feature = "direct")]
use rustls::RootCertStore;
use tokio::io::{AsyncReadExt, AsyncWriteExt, ReadHalf, WriteHalf};
use tokio::sync::mpsc;
use tokio_rustls::TlsConnector;

use crate::net::{self, Endpoint, Plane, Stream, Transport};
use crate::QxpError;

/// Largest record body the relay sends or accepts (a video key frame of the
/// highest layer).
pub const MAX_RECORD: usize = 131_072;
/// Token length, `id:16 || secret:16`.
pub const TOKEN_LEN: usize = 32;
/// Records waiting to be written; a full queue refuses the next frame
/// instead of delaying every later one.
const SEND_QUEUE: usize = 64;
const RECEIVE_QUEUE: usize = 256;
/// Through a fresh Tor circuit, as for the Studio.
const CONNECT_TIMEOUT: Duration = Duration::from_secs(60);

const HELLO: u8 = 0x01;
const TRACK: u8 = 0x02;
const FRAME: u8 = 0x03;
const CHANNEL: u8 = 0x04;
const KEYFRAME: u8 = 0x05;
const FRAME_DOWN: u8 = 0x81;
const CHANNEL_DOWN: u8 = 0x82;
const KEYFRAME_DOWN: u8 = 0x83;
const FLAG_PACKET: u8 = 0b01;
const FLAG_MARKER: u8 = 0b10;

#[derive(uniffi::Enum, Clone, Copy, Debug, PartialEq, Eq)]
pub enum TrackKind {
    Audio,
    Video,
}

/// What the relay sends a native member.
#[derive(uniffi::Enum, Clone, Debug, PartialEq, Eq)]
pub enum MediaDown {
    /// A frame of `stream` (named by a `Streams` relay event). `packet`:
    /// one RTP payload of a browser sender, not a whole frame; `marker`
    /// ends a frame of such packets.
    Frame { stream: u32, layer: u8, packet: bool, marker: bool, seq: u16, timestamp: u32, payload: Vec<u8> },
    /// A data-channel message of member `sender`.
    Channel { sender: u32, data: Vec<u8> },
    /// Someone needs a key frame of our `track`, `layer`.
    Keyframe { track: u8, layer: u8 },
}

fn record(kind: u8, body: &[&[u8]]) -> Vec<u8> {
    let len: usize = body.iter().map(|b| b.len()).sum();
    let mut r = Vec::with_capacity(4 + len);
    r.push(kind);
    r.extend_from_slice(&u32::try_from(len).unwrap_or(u32::MAX).to_be_bytes()[1..]);
    for part in body {
        r.extend_from_slice(part);
    }
    r
}

fn be32(b: &[u8]) -> u32 {
    u32::from_be_bytes([b[0], b[1], b[2], b[3]])
}

impl MediaDown {
    fn decode(kind: u8, body: &[u8]) -> Option<Self> {
        match (kind, body.len()) {
            (FRAME_DOWN, 13..) if body[5] & !(FLAG_PACKET | FLAG_MARKER) == 0 => Some(Self::Frame {
                stream: be32(&body[0..4]),
                layer: body[4],
                packet: body[5] & FLAG_PACKET != 0,
                marker: body[5] & FLAG_MARKER != 0,
                seq: u16::from_be_bytes([body[6], body[7]]),
                timestamp: be32(&body[8..12]),
                payload: body[12..].to_vec(),
            }),
            (CHANNEL_DOWN, 5..) => Some(Self::Channel { sender: be32(&body[0..4]), data: body[4..].to_vec() }),
            (KEYFRAME_DOWN, 2) => Some(Self::Keyframe { track: body[0], layer: body[1] }),
            _ => None,
        }
    }
}

/// Reads one record. The length is checked before the body is allocated.
async fn read_record<R: tokio::io::AsyncRead + Unpin>(reader: &mut R) -> std::io::Result<(u8, Vec<u8>)> {
    let mut header = [0u8; 4];
    reader.read_exact(&mut header).await?;
    let len = be32(&[0, header[1], header[2], header[3]]) as usize;
    if len > MAX_RECORD {
        return Err(std::io::ErrorKind::InvalidData.into());
    }
    let mut body = vec![0u8; len];
    reader.read_exact(&mut body).await?;
    Ok((header[0], body))
}

/// Where native media streams go: the host and port of the Studio, which
/// the server's front splits from the web traffic by ALPN.
#[derive(Clone)]
pub(crate) struct MediaRoute {
    transport: Arc<Transport>,
    tls: TlsConnector,
    host: String,
    port: u16,
    /// Tests send Tor sessions to a local front without Arti.
    redirected: bool,
}

impl MediaRoute {
    pub(crate) fn new(transport: Arc<Transport>, config: &ClientConfig) -> Result<Self, QxpError> {
        let studio = qxp_core::client::studio::studio_url(&config.poste_rpc_url)?;
        let uri = studio.parse().map_err(|_| QxpError::Invalid)?;
        let Endpoint { host, port, .. } = net::endpoint(&uri)?;
        Ok(Self {
            transport,
            tls: TlsConnector::from(net::media_tls_config(net::webpki_roots())?),
            host,
            port,
            redirected: false,
        })
    }

    /// Tests only: a local front with its own certificate.
    #[cfg(feature = "direct")]
    pub(crate) fn redirect(&mut self, host: String, port: u16, roots: RootCertStore) -> Result<(), QxpError> {
        self.tls = TlsConnector::from(net::media_tls_config(roots)?);
        self.host = host;
        self.port = port;
        self.redirected = true;
        Ok(())
    }

    async fn connect(&self, token: &[u8; TOKEN_LEN]) -> Result<Box<dyn Stream>, CoreError> {
        let dialer = self.transport.current();
        // A Tor session never falls back to a direct stream: with Tor off
        // there is no Tor session.
        if !dialer.is_tor() && !self.redirected {
            return Err(CoreError::Network("tor off"));
        }
        let to = Endpoint { host: self.host.clone(), port: self.port, tls: true };
        let tcp = dialer.dial(Plane::Media, &to).await?;
        let name = ServerName::try_from(self.host.clone()).map_err(|_| CoreError::Network("tls name"))?;
        let mut tls = self.tls.connect(name, tcp).await.map_err(|e| net::tls_error(&e))?;
        // A front that ignored the ALPN would hand the stream to the web
        // server, which must never see the token.
        if tls.get_ref().1.alpn_protocol() != Some(net::MEDIA_ALPN) {
            return Err(CoreError::Network("media alpn"));
        }
        tls.write_all(&record(HELLO, &[token])).await.map_err(|_| CoreError::Network("send"))?;
        tls.flush().await.map_err(|_| CoreError::Network("send"))?;
        Ok(Box::new(tls))
    }
}

/// A native media stream of the current call. Dropping it or calling
/// [`MediaStream::close`] closes the stream; the relay also closes it when
/// the member leaves the Studio.
#[derive(uniffi::Object)]
pub struct MediaStream {
    up: Mutex<Option<mpsc::Sender<Vec<u8>>>>,
    down: tokio::sync::Mutex<mpsc::Receiver<MediaDown>>,
}

impl MediaStream {
    /// Connects on a thread of its own; returns once the token is sent.
    pub(crate) async fn open(route: Arc<MediaRoute>, token: [u8; TOKEN_LEN]) -> Result<Arc<Self>, QxpError> {
        let (up_tx, up_rx) = mpsc::channel(SEND_QUEUE);
        let (down_tx, down_rx) = mpsc::channel(RECEIVE_QUEUE);
        let (ready_tx, ready_rx) = oneshot::channel();
        thread::Builder::new()
            .name("qxp-media".into())
            .spawn(move || {
                let runtime = match tokio::runtime::Builder::new_current_thread().enable_all().build() {
                    Ok(runtime) => runtime,
                    Err(_) => {
                        let _gone = ready_tx.send(Err(QxpError::Stopped));
                        return;
                    }
                };
                runtime.block_on(async move {
                    let connected = tokio::time::timeout(CONNECT_TIMEOUT, route.connect(&token)).await;
                    let stream = match connected {
                        Ok(Ok(stream)) => stream,
                        Ok(Err(e)) => {
                            let _gone = ready_tx.send(Err(e.into()));
                            return;
                        }
                        Err(_) => {
                            let _gone = ready_tx.send(Err(QxpError::Timeout));
                            return;
                        }
                    };
                    if ready_tx.send(Ok(())).is_err() {
                        return;
                    }
                    let (reader, writer) = tokio::io::split(stream);
                    // Whichever side ends first ends the stream.
                    futures::future::select(Box::pin(write_loop(writer, up_rx)), Box::pin(read_loop(reader, down_tx))).await;
                });
            })
            .map_err(|_| QxpError::Stopped)?;
        ready_rx.await.map_err(|_| QxpError::Stopped)??;
        Ok(Arc::new(Self { up: Mutex::new(Some(up_tx)), down: tokio::sync::Mutex::new(down_rx) }))
    }

    fn queue(&self, record: Vec<u8>) -> Result<(), QxpError> {
        let up = self.up.lock().map_err(|_| QxpError::Stopped)?;
        match up.as_ref().ok_or(QxpError::Stopped)?.try_send(record) {
            Ok(()) => Ok(()),
            Err(mpsc::error::TrySendError::Full(_)) => Err(QxpError::Busy),
            Err(mpsc::error::TrySendError::Closed(_)) => Err(QxpError::Stopped),
        }
    }
}

async fn write_loop(mut writer: WriteHalf<Box<dyn Stream>>, mut up: mpsc::Receiver<Vec<u8>>) {
    while let Some(first) = up.recv().await {
        let mut batch = vec![first];
        while let Ok(next) = up.try_recv() {
            batch.push(next);
        }
        for r in &batch {
            if writer.write_all(r).await.is_err() {
                return;
            }
        }
        // Arti holds a partial cell until a flush.
        if writer.flush().await.is_err() {
            return;
        }
    }
    // Closed by the app: end TLS cleanly so the relay frees the member at
    // once. A relay that already closed leaves nothing to release.
    let _closed = writer.shutdown().await;
}

/// Ends on the first record that does not parse, as the relay does.
async fn read_loop(mut reader: ReadHalf<Box<dyn Stream>>, down: mpsc::Sender<MediaDown>) {
    while let Ok((kind, body)) = read_record(&mut reader).await {
        let Some(message) = MediaDown::decode(kind, &body) else { return };
        if down.send(message).await.is_err() {
            return;
        }
    }
}

#[uniffi::export]
impl MediaStream {
    /// Declares sending track `track` (0 to 3) before its first frame;
    /// `layers` is 1 for audio, 1 to 3 for video.
    pub fn declare_track(&self, track: u8, kind: TrackKind, layers: u8) -> Result<(), QxpError> {
        let kind = match kind {
            TrackKind::Audio => 0,
            TrackKind::Video => 1,
        };
        self.queue(record(TRACK, &[&[track, kind, layers]]))
    }

    /// Sends one encrypted frame. `Busy` when the queue is full: drop the
    /// frame, a late one is worth nothing.
    pub fn send_frame(&self, track: u8, layer: u8, timestamp: u32, payload: Vec<u8>) -> Result<(), QxpError> {
        if payload.is_empty() || payload.len() > MAX_RECORD - 6 {
            return Err(QxpError::Invalid);
        }
        self.queue(record(FRAME, &[&[track, layer], &timestamp.to_be_bytes(), &payload]))
    }

    /// A data-channel message (frame statement) for the other members.
    pub fn send_channel(&self, data: Vec<u8>) -> Result<(), QxpError> {
        if data.is_empty() || data.len() > MAX_RECORD {
            return Err(QxpError::Invalid);
        }
        self.queue(record(CHANNEL, &[&data]))
    }

    /// Asks the sender of `stream` for a key frame.
    pub fn request_keyframe(&self, stream: u32) -> Result<(), QxpError> {
        self.queue(record(KEYFRAME, &[&stream.to_be_bytes()]))
    }

    /// The next record from the relay; `Stopped` once the stream is closed.
    pub async fn receive(&self) -> Result<MediaDown, QxpError> {
        self.down.lock().await.recv().await.ok_or(QxpError::Stopped)
    }

    /// Ends the stream. Not `close`: the Kotlin binding of every object
    /// already has one, which frees the handle.
    pub fn end(&self) {
        if let Ok(mut up) = self.up.lock() {
            up.take();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// With Tor off a Tor session fails instead of streaming directly; the
    /// listener stays untouched.
    #[tokio::test]
    async fn a_tor_session_never_streams_directly() {
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let route = MediaRoute {
            transport: Arc::new(Transport::new(net::Dialer::direct())),
            tls: TlsConnector::from(net::media_tls_config(net::webpki_roots()).unwrap()),
            host: "127.0.0.1".into(),
            port: listener.local_addr().unwrap().port(),
            redirected: false,
        };
        assert!(matches!(route.connect(&[0; TOKEN_LEN]).await, Err(CoreError::Network("tor off"))));
        let accepted = tokio::time::timeout(Duration::from_millis(200), listener.accept()).await;
        assert!(accepted.is_err(), "a direct connection was made");
    }

    #[test]
    fn records_have_the_relay_layout() {
        assert_eq!(record(HELLO, &[&[7; 32]])[..4], [HELLO, 0, 0, 32]);
        assert_eq!(record(TRACK, &[&[1, 1, 3]]), [TRACK, 0, 0, 3, 1, 1, 3]);
        let frame = record(FRAME, &[&[2, 0], &0x0102_0304u32.to_be_bytes(), b"sf"]);
        assert_eq!(frame, [FRAME, 0, 0, 8, 2, 0, 1, 2, 3, 4, b's', b'f']);
        assert_eq!(record(KEYFRAME, &[&9u32.to_be_bytes()]), [KEYFRAME, 0, 0, 4, 0, 0, 0, 9]);
    }

    #[test]
    fn down_records_decode_and_junk_is_refused() {
        let mut body = vec![0, 0, 0, 5, 1, FLAG_PACKET | FLAG_MARKER, 0, 7, 0, 0, 0, 9];
        body.extend_from_slice(b"rtp");
        assert_eq!(
            MediaDown::decode(FRAME_DOWN, &body),
            Some(MediaDown::Frame { stream: 5, layer: 1, packet: true, marker: true, seq: 7, timestamp: 9, payload: b"rtp".to_vec() })
        );
        assert_eq!(MediaDown::decode(CHANNEL_DOWN, &[0, 0, 0, 2, 0xAA]), Some(MediaDown::Channel { sender: 2, data: vec![0xAA] }));
        assert_eq!(MediaDown::decode(KEYFRAME_DOWN, &[1, 2]), Some(MediaDown::Keyframe { track: 1, layer: 2 }));
        let mut bad_flags = body.clone();
        bad_flags[5] = 0b100;
        for (kind, junk) in [
            (FRAME_DOWN, &body[..12]),
            (FRAME_DOWN, &bad_flags[..]),
            (CHANNEL_DOWN, &[0, 0, 0, 2][..]),
            (KEYFRAME_DOWN, &[1][..]),
            (FRAME, &body[..]),
            (0xFF, &body[..]),
        ] {
            assert_eq!(MediaDown::decode(kind, junk), None, "{kind:#x} {junk:?}");
        }
    }

    #[tokio::test]
    async fn an_oversized_length_is_refused_before_allocation() {
        let header = [FRAME_DOWN, 0xFF, 0xFF, 0xFF];
        let e = read_record(&mut &header[..]).await.unwrap_err();
        assert_eq!(e.kind(), std::io::ErrorKind::InvalidData);
        let mut max = vec![KEYFRAME_DOWN, 0x02, 0x00, 0x00];
        max.resize(4 + MAX_RECORD, 0);
        assert_eq!(read_record(&mut &max[..]).await.unwrap().1.len(), MAX_RECORD);
    }
}
