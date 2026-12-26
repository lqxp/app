//! Group calls and screen share, with the names of the web
//! client's core API. A group is rung with [`QxpClient::start_call`] on its
//! conversation id; its voice room is opened with [`QxpClient::join_room`];
//! both are then joined with `connect_call`. The members come from
//! [`QxpClient::call_list`] and the `Peer` / `MediaState` call events.
//!
//! The media path encrypts and decrypts frames through [`CallFrames`], the
//! call's own keys from the core (SFrame under the group's MLS exporter):
//! nothing here touches a key. A frame of a member whose announcement was
//! refused, or one the relay names under another member, fails to decrypt
//! and must not be played.

use std::sync::Arc;

use qxp_core::client::calls::CallFrames as CoreFrames;
use qxp_core::model::{CallDirection, CallMedia, CallState, CallView, MediaFlags};

use crate::{now_ms, QxpClient, QxpError};

/// A member of a call as this device sees it.
#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CallMember {
    pub peer: u32,
    /// Its announcement verified: its call keys are bound to its MLS leaf
    /// and its frames can play. False until then, and after a refusal.
    pub verified: bool,
    pub leaf: Option<u32>,
    pub media: Option<MediaFlags>,
    /// The name its announcement carried (a member names itself).
    pub name: Option<String>,
}

/// A call of this device that has not ended.
#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CallInfo {
    pub call_id: String,
    pub conversation_id: String,
    pub direction: CallDirection,
    pub state: CallState,
    pub media: CallMedia,
    pub created_ms: u64,
    /// A group's voice room: joined at will, never rings.
    pub room: bool,
    pub group: bool,
    /// Our number in the call, once joined.
    pub own_peer: Option<u32>,
    pub members: Vec<CallMember>,
}

impl From<CallView> for CallInfo {
    fn from(v: CallView) -> Self {
        Self {
            call_id: v.call.to_text(),
            conversation_id: v.conversation.to_text(),
            direction: v.direction,
            state: v.state,
            media: v.media,
            created_ms: v.created_ms,
            room: v.room,
            group: v.group,
            own_peer: v.peer.map(|p| p.0),
            members: v
                .peers
                .into_iter()
                .map(|p| CallMember {
                    peer: p.peer.0,
                    verified: p.verified,
                    leaf: p.leaf,
                    media: p.media,
                    name: p.name,
                })
                .collect(),
        }
    }
}

fn no_call() -> QxpError {
    QxpError::State { reason: "no call connection".into() }
}

#[uniffi::export]
impl QxpClient {
    /// Opens the voice room of a group; returns its call id, the same for
    /// every member on one group epoch and UTC day. A contact has no room
    /// (`Invalid`); a conversation we do not hold is `NotFound`.
    pub async fn join_room(&self, conversation_id: String) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.join_room(&conversation_id)?.to_text()) })).await
    }

    /// Calls of this device that have not ended, with their members.
    pub async fn call_list(&self) -> Result<Vec<CallInfo>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.calls().into_iter().map(CallInfo::from).collect()) })).await
    }

    /// Asks the relay to take our screen; it answers with a `Screen` relay
    /// event, and drops the screen's packets until it says admitted.
    pub async fn request_call_screen(&self) -> Result<(), QxpError> {
        self.call(|s| {
            Box::pin(async move {
                let conn = s.call.as_mut().ok_or_else(no_call)?;
                Ok(s.client.request_call_screen(conn).await?)
            })
        })
        .await
    }

    /// The frame keys of the call we are connected to, for the media path.
    pub async fn call_frames(&self) -> Result<Arc<CallFrames>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(Arc::new(CallFrames(s.call.as_ref().ok_or_else(no_call)?.frames()))) })).await
    }
}

/// Frame encryption of one call membership. Usable from the media threads
/// while the client is busy; it learns no new member once the membership
/// closes.
#[derive(uniffi::Object)]
pub struct CallFrames(CoreFrames);

#[uniffi::export]
impl CallFrames {
    /// Pads `payload` to a multiple of `slot` bytes and encrypts it on
    /// `track` (0 sound, 1 camera, 2 screen).
    pub fn encrypt(&self, payload: Vec<u8>, slot: u32, track: u8) -> Result<Vec<u8>, QxpError> {
        let slot = usize::try_from(slot).map_err(|_| QxpError::Invalid)?;
        Ok(self.0.encrypt(&payload, slot, track)?)
    }

    /// Decrypts a frame that came on a stream of member `peer`. A frame of
    /// any other member, of a refused member, or one its sender's
    /// statements contradict fails: never play it.
    pub fn decrypt_from(&self, frame: Vec<u8>, peer: u32) -> Result<Vec<u8>, QxpError> {
        Ok(self.0.decrypt_from(&frame, peer, now_ms())?)
    }

    /// Our statements for the relay's data channel, one message each.
    pub fn take_statements(&self) -> Result<Vec<Vec<u8>>, QxpError> {
        Ok(self.0.take_statements(now_ms())?)
    }

    /// A data-channel message of a member; fails when it does not verify.
    pub fn on_statement(&self, message: Vec<u8>) -> Result<(), QxpError> {
        Ok(self.0.on_statement(&message, now_ms())?)
    }
}
