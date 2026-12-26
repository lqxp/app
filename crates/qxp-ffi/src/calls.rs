//! One-to-one calls: signalling through the Studio and the choice of the
//! media transport per call. `Direct` (WebRTC over UDP to our relay) is the
//! default once the user has seen the IP notice; `Tor` sends the media on
//! a [`MediaStream`] through Arti. Peers never see each other's address
//! either way: the relay is between them.
//!
//! The app holds one call connection at a time, driven by
//! [`QxpClient::sync_call`] while the call runs.

use std::sync::Arc;

use qxp_core::client::calls::{CallConn, CallStatus};
use qxp_core::model::{
    CallEnd, CallId, CallMedia, CallRefusal, CallState, CallTransport, ClientEvent, MediaFlags, PeerChange,
    RelayMessage, StreamChange as RelayStream, StreamKind,
};

use crate::callhost::host_error;
use crate::media::{MediaStream, TOKEN_LEN};
use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum CallTransport {
    Direct,
    Tor,
}

#[uniffi::remote(Record)]
pub struct CallMedia {
    pub audio: bool,
    pub video: bool,
    pub screen: bool,
}

#[uniffi::remote(Record)]
pub struct MediaFlags {
    pub microphone: bool,
    pub camera: bool,
    pub screen: bool,
    pub deafened: bool,
}

#[uniffi::remote(Enum)]
pub enum CallRefusal {
    CapacityFull,
    TokenInvalid,
    SessionFull,
    Expired,
    Closed,
}

#[uniffi::remote(Enum)]
pub enum CallEnd {
    HungUp,
    RemoteHungUp,
    Declined,
    Cancelled,
    Missed,
    NoAnswer,
    AnsweredElsewhere,
    Refused { refusal: CallRefusal },
    ConnectionLost,
    Unreachable,
    RoomChanged,
    Removed,
}

#[uniffi::remote(Enum)]
pub enum CallState {
    Ringing,
    Calling,
    Connecting,
    Active,
    Ended { end: CallEnd },
}

#[uniffi::remote(Enum)]
pub enum StreamKind {
    Audio,
    Video,
    Screen,
}

#[uniffi::remote(Enum)]
pub enum PeerChange {
    Joined,
    Left,
    Verified,
    Refused,
}

/// A change of the streams that reach us through the relay.
#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum StreamChange {
    /// Stream `stream` of member `owner` now arrives on receive slot `slot`.
    Added { stream: u32, owner: u32, kind: StreamKind, slot: String },
    Removed { stream: u32 },
}

/// What the media relay sent us.
#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum CallRelay {
    /// Direct transport: TURN credentials valid until `expires` (seconds
    /// since the epoch) and the TURN URLs to use them with.
    Turn { expires: u64, username: String, password: String, urls: Vec<String> },
    /// Direct transport: the SDP answer to our offer.
    Answer { sdp: String },
    /// Tor transport: the token for [`QxpClient::open_media_stream`].
    Native { token: Vec<u8> },
    Streams { streams: Vec<StreamChange> },
    /// Whether the relay's budget took our screen share.
    Screen { admitted: bool },
}

impl From<RelayMessage> for CallRelay {
    fn from(m: RelayMessage) -> Self {
        match m {
            RelayMessage::Turn { expires, username, password, urls } => Self::Turn { expires, username, password, urls },
            RelayMessage::Answer { sdp } => Self::Answer { sdp },
            RelayMessage::Native { token } => Self::Native { token: token.0.to_vec() },
            RelayMessage::Streams { changes } => Self::Streams {
                streams: changes
                    .into_iter()
                    .map(|s| match s {
                        RelayStream::Added { stream, owner, kind, slot } => StreamChange::Added { stream, owner: owner.0, kind, slot },
                        RelayStream::Removed { stream } => StreamChange::Removed { stream },
                    })
                    .collect(),
            },
            RelayMessage::Screen { admitted } => Self::Screen { admitted },
        }
    }
}

#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum CallEvent {
    /// A contact calls: ring until a `State` event ends it.
    Incoming { call_id: String, contact_id: String, media: CallMedia },
    State { call_id: String, state: CallState },
    Peer { call_id: String, peer: u32, change: PeerChange },
    /// Session data from a member, for the media layer.
    Signal { call_id: String, from: u32, payload: Vec<u8> },
    MediaState { call_id: String, peer: u32, media: MediaFlags },
    Relay { call_id: String, relay: CallRelay },
    /// A host control of a group call took effect.
    Host { call_id: String, event: crate::CallHostEvent },
}

impl CallEvent {
    /// `None` for the events that are not about calls.
    #[must_use]
    pub fn from_client(e: ClientEvent) -> Option<Self> {
        Some(match e {
            ClientEvent::CallIncoming { call, conversation, media } => Self::Incoming {
                call_id: call.to_text(),
                contact_id: conversation.to_text(),
                media,
            },
            ClientEvent::CallState { call, state } => Self::State { call_id: call.to_text(), state },
            ClientEvent::CallPeer { call, peer, change } => Self::Peer { call_id: call.to_text(), peer: peer.0, change },
            ClientEvent::CallSignal { call, from, payload } => Self::Signal {
                call_id: call.to_text(),
                from: from.0,
                payload: payload.0,
            },
            ClientEvent::CallMediaState { call, peer, media } => Self::MediaState { call_id: call.to_text(), peer: peer.0, media },
            ClientEvent::CallRelay { call, message } => Self::Relay { call_id: call.to_text(), relay: message.into() },
            ClientEvent::CallHost { call, event } => Self::Host { call_id: call.to_text(), event: event.into() },
            _ => return None,
        })
    }
}

fn call_id(text: &str) -> Result<CallId, QxpError> {
    CallId::from_text(text).map_err(|_| QxpError::Invalid)
}

fn connected(call: &mut Option<CallConn>) -> Result<&mut CallConn, QxpError> {
    call.as_mut().ok_or(QxpError::State { reason: "no call connection".into() })
}

#[uniffi::export]
impl QxpClient {
    /// Calls a contact; returns the call id. Join with
    /// [`QxpClient::connect_call`] while it rings.
    pub async fn start_call(&self, contact_id: String, media: CallMedia) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.start_call(&contact_id, media).await?.to_text()) })).await
    }

    pub async fn accept_call(&self, call_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.accept_call(&self::call_id(&call_id)?).await?) })).await
    }

    pub async fn decline_call(&self, call_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.decline_call(&self::call_id(&call_id)?).await?) })).await
    }

    /// Leaves, cancels or declines the call and closes its connection.
    pub async fn hang_up(&self, call_id: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = self::call_id(&call_id)?;
                let conn = s.call.take_if(|c| c.call() == id);
                if conn.is_some() {
                    s.end_audio();
                }
                Ok(s.client.hang_up(&id, conn).await?)
            })
        })
        .await
    }

    /// Joins the Studio for a call we placed or accepted. One call at a
    /// time: a connection to another call is refused.
    pub async fn connect_call(&self, call_id: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                if s.call.is_some() {
                    return Err(QxpError::State { reason: "already in a call".into() });
                }
                s.call = Some(s.client.connect_call(&self::call_id(&call_id)?).await.map_err(host_error)?);
                Ok(())
            })
        })
        .await
    }

    /// Processes the Studio for up to `idle_ms` of silence. Returns false
    /// once the call ended; its connection is then closed.
    pub async fn sync_call(&self, idle_ms: u64) -> Result<bool, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let status = s.client.sync_call(connected(&mut s.call)?, idle_ms).await;
                s.drain_events();
                if matches!(status, Ok(CallStatus::Ended) | Err(_)) {
                    if let Some(conn) = s.call.take() {
                        s.end_audio();
                        s.client.close_call(conn).await;
                    }
                }
                Ok(matches!(status?, CallStatus::Continue))
            })
        })
        .await
    }

    /// Opens the media session of the current call over `transport`. The
    /// relay answers with a `Relay` event: TURN credentials for `Direct`,
    /// the stream token for `Tor`. Use `Direct` only after the user has
    /// seen the IP notice.
    pub async fn open_call_media(&self, transport: CallTransport) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client.open_call_media(connected(&mut s.call)?, transport).await?)
            })
        })
        .await
    }

    /// The one SDP offer of a `Direct` session; the answer is a `Relay`
    /// event.
    pub async fn send_call_media_offer(&self, sdp: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client.send_call_media_offer(connected(&mut s.call)?, &sdp).await?)
            })
        })
        .await
    }

    /// Our microphone, camera and hand state, for the other members.
    pub async fn set_media_state(&self, media: MediaFlags) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client.set_media_state(connected(&mut s.call)?, media).await?)
            })
        })
        .await
    }

    /// Call events since the last call, oldest first; `take_events` has
    /// the others.
    pub async fn take_call_events(&self) -> Result<Vec<CallEvent>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.take_call_events()) })).await
    }

    /// Opens the native media stream of a `Tor` session with the token of
    /// the `Native` relay event. It runs through the same network as the
    /// client (Arti, on circuits of its own).
    pub async fn open_media_stream(&self, token: Vec<u8>) -> Result<Arc<MediaStream>, QxpError> {
        let token: [u8; TOKEN_LEN] = token.try_into().map_err(|_| QxpError::Invalid)?;
        let route = self.call(|s| Box::pin(async move { s.media.clone().ok_or(QxpError::Unsupported) })).await?;
        MediaStream::open(route, token).await
    }

    /// Tests only (`direct` builds): sends native media streams to a local
    /// TLS front at `host:port` whose certificate is `root_der`.
    pub async fn redirect_media_for_tests(&self, host: String, port: u16, root_der: Vec<u8>) -> Result<(), QxpError> {
        #[cfg(feature = "direct")]
        {
            self.call(move |s| {
                Box::pin(async move {
                    let mut roots = rustls::RootCertStore::empty();
                    roots.add(root_der.into()).map_err(|_| QxpError::Invalid)?;
                    let mut route = s.media.as_deref().ok_or(QxpError::Unsupported)?.clone();
                    route.redirect(host, port, roots)?;
                    s.media = Some(Arc::new(route));
                    Ok(())
                })
            })
            .await
        }
        #[cfg(not(feature = "direct"))]
        {
            let _unused = (host, port, root_der);
            Err(QxpError::Unsupported)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use qxp_core::model::{CallPeer, ConversationId, NativeMediaToken};

    #[test]
    fn only_call_events_pass_and_relay_messages_keep_their_fields() {
        let call = CallId::from_bytes([1; 32]);
        let native = ClientEvent::CallRelay { call, message: RelayMessage::Native { token: NativeMediaToken([9; 32]) } };
        assert_eq!(
            CallEvent::from_client(native),
            Some(CallEvent::Relay { call_id: call.to_text(), relay: CallRelay::Native { token: vec![9; 32] } })
        );
        let streams = RelayMessage::Streams {
            changes: vec![
                RelayStream::Added { stream: 4, owner: CallPeer(2), kind: StreamKind::Video, slot: "1".into() },
                RelayStream::Removed { stream: 3 },
            ],
        };
        assert_eq!(
            CallRelay::from(streams),
            CallRelay::Streams {
                streams: vec![
                    StreamChange::Added { stream: 4, owner: 2, kind: StreamKind::Video, slot: "1".into() },
                    StreamChange::Removed { stream: 3 }
                ]
            }
        );
        assert_eq!(CallEvent::from_client(ClientEvent::TypingChanged { conversation: ConversationId::from_bytes([2; 16]), typing: true }), None);
        assert!(call_id("not an id").is_err());
        assert_eq!(call_id(&call.to_text()).unwrap(), call);
    }
}
