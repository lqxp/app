//! The sound of the connected call: our microphone out, the other
//! members' voices in, through the relay (Pons) on either transport.
//!
//! Out: 20 ms of 48 kHz mono PCM, Opus speech at constant bitrate with DTX
//! (as the web's 24 kbit/s), padded and encrypted by the call's own frame keys (SFrame,
//! [`CallFrames`]), then one RTP packet (`Direct`: WebRTC over UDP to the
//! relay, as the web client) or one native frame (`Tor`: [`MediaStream`]).
//! In: a frame is decrypted only under the member the relay names for its
//! stream, and decoded only once it decrypted, so the voice of a refused or
//! unverified member, or one the relay passes off as another's, is never
//! decoded nor played. Our frame statements go out on the data channel
//! (native `CHANNEL` records), the members' come in and are verified.
//!
//! The media run on a thread of their own: the client thread's signatures
//! and MLS commits would otherwise hold frames back. Nothing here touches a
//! key, and the relay sees only ciphertext.

use std::collections::HashMap;
use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use std::time::Instant;

use opus::{Application, Bitrate, Channels, Decoder, Encoder};
use qxp_core::client::calls::CallFrames as CoreFrames;
use qxp_core::model::{CallTransport, StreamKind};
use str0m::change::{SdpAnswer, SdpPendingOffer};
use str0m::channel::ChannelId;
use str0m::format::{Codec, FormatParams};
use str0m::media::{Direction, Frequency, MediaKind, Mid, Pt};
use str0m::net::{Protocol, Receive};
use str0m::rtp::{Extension, RtpWrite, SeqNo};
use str0m::{Candidate, Event, IceConnectionState, Input, Output, Rtc};
use tokio::net::UdpSocket;
use tokio::sync::mpsc;

use crate::calls::{CallRelay, StreamChange};
use crate::media::{MediaDown, MediaRoute, MediaStream, TrackKind, TOKEN_LEN};
use crate::{now_ms, QxpClient, QxpError};

/// Samples of one 20 ms frame at 48 kHz mono.
pub const CALL_SOUND_SAMPLES: u32 = 960;
const RATE: u32 = 48_000;
/// Constant bitrate, as the web (tiers.ts: 24 kbit/s, 60-byte frames).
const BITRATE: i32 = 24_000;
/// Padding slot of a sound frame, the web's `AUDIO_SLOT`: every frame is
/// one slot, so the relay sees one size.
const SLOT: usize = 128;
/// Opus packets up to this size carry no sound (DTX).
const DTX_PACKET: usize = 2;
/// Statement list of the microphone (the web's track 0).
const TRACK: u8 = 0;
/// The relay's receive slots for 1 to 5 other members (the web's cap).
const MAX_SLOTS: usize = 5;
/// Frames queued for the media thread; a full queue drops the next one.
const QUEUE: usize = 64;
/// Decoded frames waiting for the speaker.
const PLAY_QUEUE: usize = 64;
/// How often statements are sealed and sent (the core seals per period).
const STATEMENT_TICK_MS: u64 = 100;

fn codec(_: opus::Error) -> QxpError {
    QxpError::Invalid
}

/// 20 ms of a member's voice, decrypted and decoded.
#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CallSound {
    /// The member's number in the call.
    pub peer: u32,
    pub pcm: Vec<i16>,
}

enum Cmd {
    Frame { frame: Vec<u8>, timestamp: u32, start: bool },
    Answer(String),
    Native([u8; TOKEN_LEN]),
    Streams(Vec<(u32, Option<(u32, String)>)>),
    End,
}

/// What the client thread keeps to pass the relay's messages to the
/// media thread.
pub(crate) struct Feed(mpsc::Sender<Cmd>);

impl Feed {
    /// Forwards what the media path needs of a relay message.
    pub(crate) fn on_relay(&self, relay: &CallRelay) {
        let cmd = match relay {
            CallRelay::Answer { sdp } => Cmd::Answer(sdp.clone()),
            CallRelay::Native { token } => match <[u8; TOKEN_LEN]>::try_from(token.as_slice()) {
                Ok(token) => Cmd::Native(token),
                Err(_) => return,
            },
            CallRelay::Streams { streams } => Cmd::Streams(
                streams
                    .iter()
                    .map(|s| match s {
                        StreamChange::Added { stream, owner, kind: StreamKind::Audio, slot } => (*stream, Some((*owner, slot.clone()))),
                        // Video comes later: its streams are not ours to play.
                        StreamChange::Added { stream, .. } | StreamChange::Removed { stream } => (*stream, None),
                    })
                    .collect(),
            ),
            CallRelay::Turn { .. } | CallRelay::Screen { .. } => return,
        };
        // A full queue loses a relay message; the media thread is never
        // that far behind.
        let _lost = self.0.try_send(cmd);
    }

    pub(crate) fn end(&self) {
        let _gone = self.0.try_send(Cmd::End);
    }
}

struct Outgoing {
    encoder: Encoder,
    timestamp: u32,
    in_dtx: bool,
}

impl Outgoing {
    fn new() -> Result<Self, QxpError> {
        let mut encoder = Encoder::new(RATE, Channels::Mono, Application::Voip).map_err(codec)?;
        encoder.set_bitrate(Bitrate::Bits(BITRATE)).map_err(codec)?;
        encoder.set_vbr(false).map_err(codec)?;
        // Opus 1.5 encoder CTL OPUS_SET_DTX:
        // https://opus-codec.org/docs/opus_api-1.5/group__opus__encoderctls.html
        encoder.set_dtx(true).map_err(codec)?;
        Ok(Self { encoder, timestamp: 0, in_dtx: true })
    }

    fn encode(&mut self, pcm: &[i16]) -> Result<Option<(Vec<u8>, u32, bool)>, QxpError> {
        let opus = self.encoder.encode_vec(pcm, SLOT - 1).map_err(codec)?;
        let timestamp = self.timestamp;
        self.timestamp = self.timestamp.wrapping_add(CALL_SOUND_SAMPLES);
        // Decided on the packet: OPUS_GET_IN_DTX is also set for the full frame
        // that refreshes the listeners' background noise every 400 ms. The first
        // empty packet of a silence goes out, as browsers send it.
        if opus.len() <= DTX_PACKET {
            if std::mem::replace(&mut self.in_dtx, true) {
                return Ok(None);
            }
            return Ok(Some((opus, timestamp, false)));
        }
        let start = std::mem::take(&mut self.in_dtx);
        Ok(Some((opus, timestamp, start)))
    }
}

/// The sound of the call we are connected to. Feed it the microphone with
/// [`CallAudio::send`]; play what [`CallAudio::receive`] returns.
#[derive(uniffi::Object)]
pub struct CallAudio {
    frames: CoreFrames,
    outgoing: Mutex<Outgoing>,
    cmd: mpsc::Sender<Cmd>,
    sounds: tokio::sync::Mutex<mpsc::Receiver<CallSound>>,
}

#[uniffi::export]
impl QxpClient {
    /// Opens the media session of the connected call for its sound and
    /// starts the media thread. `Direct` only after the user has seen the
    /// IP notice; `Tor` streams through Arti. `others`: the other members
    /// we expect now (receive slots, 1 to 5).
    pub async fn start_call_audio(&self, transport: CallTransport, others: u32) -> Result<Arc<CallAudio>, QxpError> {
        let slots = usize::try_from(others).unwrap_or(MAX_SLOTS).clamp(1, MAX_SLOTS);
        self.call(move |s| {
            Box::pin(async move {
                let conn = s.call.as_mut().ok_or_else(|| QxpError::State { reason: "no call connection".into() })?;
                if s.audio.is_some() {
                    return Err(QxpError::State { reason: "call sound already started".into() });
                }
                let frames = conn.frames();
                let link = match transport {
                    CallTransport::Direct => {
                        let (direct, offer) = Direct::new(slots)?;
                        s.client.open_call_media(conn, transport).await?;
                        s.client.send_call_media_offer(conn, &offer).await?;
                        Link::Direct(Box::new(direct))
                    }
                    CallTransport::Tor => {
                        let route = s.media.clone().ok_or(QxpError::Unsupported)?;
                        s.client.open_call_media(conn, transport).await?;
                        Link::Native { route, stream: None }
                    }
                };
                let (audio, feed) = CallAudio::start(frames, link)?;
                s.audio = Some(feed);
                Ok(audio)
            })
        })
        .await
    }
}

impl CallAudio {
    fn start(frames: CoreFrames, link: Link) -> Result<(Arc<Self>, Feed), QxpError> {
        let outgoing = Outgoing::new()?;
        let (cmd_tx, cmd_rx) = mpsc::channel(QUEUE);
        let (sound_tx, sound_rx) = mpsc::channel(PLAY_QUEUE);
        let worker_frames = frames.clone();
        std::thread::Builder::new()
            .name("qxp-call-sound".into())
            .spawn(move || {
                let Ok(runtime) = tokio::runtime::Builder::new_current_thread().enable_all().build() else { return };
                runtime.block_on(run(link, worker_frames, cmd_rx, sound_tx));
            })
            .map_err(|_| QxpError::Stopped)?;
        let audio = Arc::new(Self { frames, outgoing: Mutex::new(outgoing), cmd: cmd_tx.clone(), sounds: tokio::sync::Mutex::new(sound_rx) });
        Ok((audio, Feed(cmd_tx)))
    }
}

#[uniffi::export]
impl CallAudio {
    /// Sends 20 ms of our microphone ([`CALL_SOUND_SAMPLES`] samples).
    /// `Busy`: the frame was dropped (a late one is worth nothing);
    /// `Stopped`: the call's media ended.
    pub fn send(&self, pcm: Vec<i16>) -> Result<(), QxpError> {
        if pcm.len() != CALL_SOUND_SAMPLES as usize {
            return Err(QxpError::Invalid);
        }
        // DTX suppresses the frame before encryption and before either transport.
        let Some((opus, timestamp, start)) = self.outgoing.lock().map_err(|_| QxpError::Stopped)?.encode(&pcm)? else { return Ok(()) };
        // One slot holds the Opus frame and the padding marker.
        let frame = self.frames.encrypt(&opus, SLOT, TRACK)?;
        match self.cmd.try_send(Cmd::Frame { frame, timestamp, start }) {
            Ok(()) => Ok(()),
            Err(mpsc::error::TrySendError::Full(_)) => Err(QxpError::Busy),
            Err(mpsc::error::TrySendError::Closed(_)) => Err(QxpError::Stopped),
        }
    }

    /// The next 20 ms of a member's voice; `Stopped` once the media ended.
    pub async fn receive(&self) -> Result<CallSound, QxpError> {
        self.sounds.lock().await.recv().await.ok_or(QxpError::Stopped)
    }

    /// Ends the call's media (hanging up ends it too).
    pub fn end(&self) {
        let _gone = self.cmd.try_send(Cmd::End);
    }
}

/// Which member each sound stream belongs to, as the relay says, and a
/// decoder per member.
#[derive(Default)]
struct Router {
    streams: HashMap<u32, (u32, String)>,
    decoders: HashMap<u32, Decoder>,
}

impl Router {
    fn on_streams(&mut self, changes: Vec<(u32, Option<(u32, String)>)>) {
        for (stream, added) in changes {
            match added {
                Some(owner) => self.streams.insert(stream, owner),
                None => self.streams.remove(&stream),
            };
        }
    }

    fn owner_of_stream(&self, stream: u32) -> Option<u32> {
        self.streams.get(&stream).map(|(owner, _)| *owner)
    }

    fn owner_of_slot(&self, slot: &str) -> Option<u32> {
        self.streams.values().find(|(_, s)| s == slot).map(|(owner, _)| *owner)
    }

    /// Decrypts `frame` as `owner`'s and decodes it; `None` for anything
    /// that did not decrypt, which is never decoded.
    fn play(&mut self, owner: Option<u32>, frame: &[u8], decrypt: impl FnOnce(&[u8], u32) -> Option<Vec<u8>>) -> Option<CallSound> {
        let peer = owner?;
        let opus = decrypt(frame, peer);
        let opus = opus?;
        if opus.is_empty() {
            return None;
        }
        let decoder = match self.decoders.entry(peer) {
            std::collections::hash_map::Entry::Occupied(d) => d.into_mut(),
            std::collections::hash_map::Entry::Vacant(v) => v.insert(Decoder::new(RATE, Channels::Mono).ok()?),
        };
        let mut pcm = vec![0i16; CALL_SOUND_SAMPLES as usize * 6];
        let n = decoder.decode(&opus, &mut pcm, false).ok()?;
        pcm.truncate(n);
        Some(CallSound { peer, pcm })
    }
}

/// WebRTC to the relay over UDP, in RTP mode: each sound frame is one RTP
/// payload, as the web's encoded transform leaves it.
struct Direct {
    rtc: Rtc,
    pending: Option<SdpPendingOffer>,
    own: Mid,
    socket: Option<Arc<UdpSocket>>,
    local: Option<SocketAddr>,
    channel: Option<ChannelId>,
    seq: u64,
    timeout: Instant,
}

impl Direct {
    /// The session and its offer: one sending sound line, `slots`
    /// receiving ones, the statements' data channel; Opus only, the MID
    /// extension only (no audio level, which would tell who speaks), no
    /// candidate (the relay learns our address from the checked STUN
    /// request).
    fn new(slots: usize) -> Result<(Self, String), QxpError> {
        let now = Instant::now();
        let mut builder = Rtc::builder().set_rtp_mode(true).clear_codecs();
        builder.codec_config().add_config(
            Pt::new_with_value(111),
            None,
            Codec::Opus,
            Frequency::FORTY_EIGHT_KHZ,
            Some(2),
            FormatParams { min_p_time: Some(10), use_inband_fec: Some(false), use_dtx: Some(true), stereo: Some(false), ..FormatParams::default() },
        );
        let mut rtc = builder.clear_extension_map().set_extension(1, Extension::RtpMid).build(now);
        let mut api = rtc.sdp_api();
        let own = api.add_media(MediaKind::Audio, Direction::SendOnly, None, None, None);
        for _ in 0..slots {
            api.add_media(MediaKind::Audio, Direction::RecvOnly, None, None, None);
        }
        api.add_channel("statements".into());
        let (offer, pending) = api.apply().ok_or(QxpError::Invalid)?;
        let sdp = offer.to_sdp_string().lines().filter(|l| !l.starts_with("a=candidate:")).map(|l| format!("{l}\r\n")).collect();
        Ok((Self { rtc, pending: Some(pending), own, socket: None, local: None, channel: None, seq: 1, timeout: now }, sdp))
    }

    /// Takes the relay's answer and binds our socket toward its address.
    async fn accept(&mut self, sdp: &str) -> Result<(), QxpError> {
        let pending = self.pending.take().ok_or(QxpError::Invalid)?;
        let relay = relay_address(sdp).ok_or(QxpError::Invalid)?;
        let answer = SdpAnswer::from_sdp_string(sdp).map_err(|_| QxpError::Invalid)?;
        self.rtc.sdp_api().accept_answer(pending, answer).map_err(|_| QxpError::Invalid)?;
        let any: SocketAddr = if relay.is_ipv4() { ([0, 0, 0, 0], 0).into() } else { (std::net::Ipv6Addr::UNSPECIFIED, 0).into() };
        let socket = UdpSocket::bind(any).await.map_err(|_| QxpError::Network { reason: "udp".into() })?;
        // Connecting picks the local address the route to the relay uses:
        // our one candidate.
        socket.connect(relay).await.map_err(|_| QxpError::Network { reason: "udp".into() })?;
        let local = socket.local_addr().map_err(|_| QxpError::Network { reason: "udp".into() })?;
        let candidate = Candidate::host(local, "udp").map_err(|_| QxpError::Invalid)?;
        self.rtc.add_local_candidate(candidate);
        self.socket = Some(Arc::new(socket));
        self.local = Some(local);
        Ok(())
    }

    fn send(&mut self, frame: Vec<u8>, timestamp: u32, start: bool) {
        if !self.rtc.is_connected() {
            return;
        }
        let Some(pt) = self.rtc.codec_config().params().first().map(|p| p.pt()) else { return };
        let seq = self.seq;
        self.seq += 1;
        if let Some(tx) = self.rtc.direct_api().stream_tx_by_mid(self.own, None) {
            tx.write_rtp(RtpWrite::new(pt, SeqNo::from(seq), timestamp, Instant::now(), frame).marker(start));
        }
    }

    fn send_channel(&mut self, data: &[u8]) {
        if let Some(mut channel) = self.channel.and_then(|c| self.rtc.channel(c)) {
            let _lost = channel.write(true, data);
        }
    }

    /// Runs str0m's output: packets out, frames and statements in. False
    /// once the session is gone.
    fn drain(&mut self, router: &mut Router, frames: &CoreFrames, sounds: &mpsc::Sender<CallSound>) -> bool {
        loop {
            match self.rtc.poll_output() {
                Ok(Output::Timeout(t)) => {
                    self.timeout = t;
                    return true;
                }
                Ok(Output::Transmit(t)) => {
                    if let Some(socket) = &self.socket {
                        let _lost = socket.try_send_to(&t.contents, t.destination);
                    }
                }
                Ok(Output::Event(Event::RtpPacket(p))) => {
                    let slot = self.rtc.direct_api().stream_rx(&p.header.ssrc).map(|rx| rx.mid().to_string());
                    let owner = slot.and_then(|s| router.owner_of_slot(&s));
                    if let Some(sound) = router.play(owner, &p.payload, |f, peer| frames.decrypt_from(f, peer, now_ms()).ok()) {
                        let _late = sounds.try_send(sound);
                    }
                }
                Ok(Output::Event(Event::ChannelOpen(id, _))) => self.channel = Some(id),
                Ok(Output::Event(Event::Connected)) => {},
                // The relay puts the sender's number first.
                Ok(Output::Event(Event::ChannelData(d))) => {
                    let _refused = frames.on_statement(&d.data, now_ms());
                }
                Ok(Output::Event(Event::IceConnectionStateChange(IceConnectionState::Disconnected))) => return false,
                Ok(Output::Event(_)) => {}
                Err(_) => return false,
            }
        }
    }

    fn input(&mut self, n: usize, buf: &[u8], source: SocketAddr) -> bool {
        let (Some(local), Ok(contents)) = (self.local, buf[..n].try_into()) else { return true };
        let input = Input::Receive(Instant::now(), Receive { proto: Protocol::Udp, source, destination: local, contents });
        self.rtc.handle_input(input).is_ok()
    }
}

/// The relay's address in its answer (its one host candidate).
fn relay_address(sdp: &str) -> Option<SocketAddr> {
    sdp.lines().filter_map(|l| l.strip_prefix("a=candidate:")).find_map(|c| {
        let w: Vec<&str> = c.split_ascii_whitespace().collect();
        if w.len() < 6 || !w[2].eq_ignore_ascii_case("udp") {
            return None;
        }
        let ip: std::net::IpAddr = w[4].parse().ok()?;
        Some(SocketAddr::new(ip, w[5].parse().ok()?))
    })
}

enum Link {
    Direct(Box<Direct>),
    Native { route: Arc<MediaRoute>, stream: Option<Arc<MediaStream>> },
}

enum Got {
    Udp(usize, SocketAddr),
    Down(MediaDown),
    Closed,
}

async fn receive(udp: Option<Arc<UdpSocket>>, stream: Option<Arc<MediaStream>>, buf: &mut [u8]) -> Got {
    if let Some(socket) = udp {
        return match socket.recv_from(buf).await {
            Ok((n, source)) => Got::Udp(n, source),
            // ICMP unreachable and the like: str0m's timeouts decide.
            Err(_) => Got::Udp(0, ([0, 0, 0, 0], 0).into()),
        };
    }
    if let Some(stream) = stream {
        return stream.receive().await.map_or(Got::Closed, Got::Down);
    }
    std::future::pending().await
}

async fn run(mut link: Link, frames: CoreFrames, mut cmds: mpsc::Receiver<Cmd>, sounds: mpsc::Sender<CallSound>) {
    let mut router = Router::default();
    let mut buf = vec![0u8; 2_000];
    let mut tick = tokio::time::interval(std::time::Duration::from_millis(STATEMENT_TICK_MS));
    loop {
        let (udp, stream, deadline) = match &mut link {
            Link::Direct(d) => {
                if !d.drain(&mut router, &frames, &sounds) {
                    return;
                }
                (d.socket.clone(), None, Some(d.timeout))
            }
            Link::Native { stream, .. } => (None, stream.clone(), None),
        };
        let wait = async {
            match deadline {
                Some(t) => tokio::time::sleep_until(t.into()).await,
                None => std::future::pending().await,
            }
        };
        tokio::select! {
            cmd = cmds.recv() => {
                let Some(cmd) = cmd else { return };
                match (cmd, &mut link) {
                    (Cmd::End, Link::Native { stream: Some(s), .. }) => {
                        s.end();
                        return;
                    }
                    (Cmd::End, _) => return,
                    (Cmd::Streams(changes), _) => router.on_streams(changes),
                    (Cmd::Frame { frame, timestamp, start }, Link::Direct(d)) => d.send(frame, timestamp, start),
                    (Cmd::Frame { frame, timestamp, .. }, Link::Native { stream: Some(s), .. }) => {
                        let _late = s.send_frame(TRACK, 0, timestamp, frame);
                    }
                    (Cmd::Answer(sdp), Link::Direct(d)) => {
                        if d.accept(&sdp).await.is_err() {
                            return;
                        }
                    }
                    (Cmd::Native(token), Link::Native { route, stream }) if stream.is_none() => {
                        let Ok(s) = MediaStream::open(route.clone(), token).await else { return };
                        if s.declare_track(TRACK, TrackKind::Audio, 1).is_err() {
                            return;
                        }
                        *stream = Some(s);
                    }
                    _ => {}
                }
            }
            got = receive(udp, stream, &mut buf) => match (got, &mut link) {
                (Got::Udp(n, source), Link::Direct(d)) => {
                    if n > 0 && !d.input(n, &buf, source) {
                        return;
                    }
                }
                (Got::Down(MediaDown::Frame { stream, payload, .. }), _) => {
                    let owner = router.owner_of_stream(stream);
                    if let Some(sound) = router.play(owner, &payload, |f, peer| frames.decrypt_from(f, peer, now_ms()).ok()) {
                        let _late = sounds.try_send(sound);
                    }
                }
                (Got::Down(MediaDown::Channel { sender, data }), _) => {
                    let mut message = sender.to_be_bytes().to_vec();
                    message.extend_from_slice(&data);
                    let _refused = frames.on_statement(&message, now_ms());
                }
                (Got::Closed, _) => return,
                _ => {}
            },
            () = wait => {
                if let Link::Direct(d) = &mut link {
                    if d.rtc.handle_input(Input::Timeout(Instant::now())).is_err() {
                        return;
                    }
                }
            }
            _ = tick.tick() => {
                // Nothing to seal yet (no frame sent) is not an end.
                let statements = frames.take_statements(now_ms());
                for s in statements.unwrap_or_default() {
                    match &mut link {
                        Link::Direct(d) => d.send_channel(&s),
                        Link::Native { stream: Some(m), .. } => {
                            let _late = m.send_channel(s);
                        }
                        Link::Native { .. } => {}
                    }
                }
            }
        }
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)]
mod tests {
    use super::*;

    fn speech() -> Vec<i16> {
        (0..960).map(|i| ((i as f32 * 0.0577).sin() * 8_000.0) as i16).collect()
    }

    fn opus_frame() -> Vec<u8> {
        Outgoing::new().unwrap().encode(&speech()).unwrap().unwrap().0
    }

    /// Only a frame that decrypted under the owner the relay named is
    /// decoded; an unknown stream or a refused frame never reaches the
    /// decoder.
    #[test]
    fn only_frames_that_decrypt_as_their_owner_play() {
        let mut r = Router::default();
        r.on_streams(vec![(4, Some((7, "1".into()))), (5, None)]);
        assert_eq!(r.owner_of_stream(4), Some(7));
        assert_eq!(r.owner_of_slot("1"), Some(7));
        assert_eq!(r.owner_of_stream(5), None);

        let opus = opus_frame();
        let mut asked = Vec::new();
        assert!(r.play(None, b"x", |_, p| {
            asked.push(p);
            None
        })
        .is_none());
        assert!(asked.is_empty(), "no owner: the frame is not even decrypted");
        assert!(r.play(Some(7), b"x", |_, _| None).is_none());
        assert!(r.decoders.is_empty(), "a refused frame created no decoder");
        let sound = r.play(Some(7), b"sframe", |f, p| (f == b"sframe" && p == 7).then(|| opus.clone())).unwrap();
        assert_eq!((sound.peer, sound.pcm.len()), (7, 960));

        r.on_streams(vec![(4, None)]);
        assert_eq!(r.owner_of_slot("1"), None);
    }

    #[test]
    fn a_constant_bitrate_frame_fits_one_slot() {
        let frame = opus_frame();
        assert_eq!(frame.len(), 60);
        assert!(frame.len() < SLOT);
    }

    #[test]
    fn the_relay_address_comes_from_its_candidate() {
        let sdp = "v=0\r\na=candidate:1 1 udp 2130706431 127.0.0.1 40000 typ host\r\n";
        assert_eq!(relay_address(sdp), Some("127.0.0.1:40000".parse().unwrap()));
        assert_eq!(relay_address("a=candidate:1 1 tcp 2 127.0.0.1 1 typ host\r\n"), None);
        assert_eq!(relay_address("v=0\r\n"), None);
    }

    #[test]
    fn opus_dtx_suppresses_silence() {
        let mut outgoing = Outgoing::new().unwrap();
        let silence = vec![0i16; CALL_SOUND_SAMPLES as usize];
        let mut suppressed = 0;
        for i in 0..100 {
            suppressed += usize::from(outgoing.encode(&silence).unwrap().is_none());
            assert_eq!(outgoing.timestamp, (i + 1) * CALL_SOUND_SAMPLES);
        }
        assert!(suppressed > 0, "an open microphone stops sending in silence");
        assert!(outgoing.in_dtx);
        let (_, timestamp, start) = outgoing.encode(&speech()).unwrap().unwrap();
        assert_eq!(timestamp, 100 * CALL_SOUND_SAMPLES, "RTP time includes suppressed samples");
        assert!(start, "speech after DTX starts a talkspurt");
    }

    /// As the browsers do: one short frame says that silence begins, then a
    /// full frame every 400 ms refreshes the listeners' background noise.
    #[test]
    fn silence_still_sends_its_marker_and_its_refresh_frames() {
        let mut outgoing = Outgoing::new().unwrap();
        let silence = vec![0i16; CALL_SOUND_SAMPLES as usize];
        // Past the encoder's 200 ms hangover.
        for _ in 0..50 {
            outgoing.encode(&silence).unwrap();
        }
        // Four seconds: ten periods of 400 ms.
        let sent: Vec<usize> = (0..200).filter_map(|_| outgoing.encode(&silence).unwrap()).map(|(opus, ..)| opus.len()).collect();
        let markers = sent.iter().filter(|n| **n <= 2).count();
        let refreshes = sent.iter().filter(|n| **n == 60).count();
        assert_eq!((markers, refreshes, sent.len()), (10, 10, 20), "{sent:?}");
    }

    /// The offer passes the relay's SDP policy: no candidate, no audio
    /// level, CBR speech with DTX.
    #[test]
    fn the_offer_shows_no_address_and_allows_silence_suppression() {
        let (_, offer) = Direct::new(2).unwrap();
        assert!(!offer.contains("a=candidate:"));
        assert!(!offer.contains("ssrc-audio-level"));
        assert!(offer.contains("usedtx=1"));
        assert_eq!(offer.matches("m=audio").count(), 3);
        assert!(offer.contains("m=application"));
    }
}
