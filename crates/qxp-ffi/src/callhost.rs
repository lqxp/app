//! Host controls of group calls: the waiting room, admit, deny, mute-all
//! and remove. A host is a member whose role holds the mute right; a
//! one-to-one call has none (every method is refused as invalid).
//! Changes come as [`CallEvent::Host`](crate::CallEvent) from
//! `take_call_events`.

use qxp_core::model::{CallHostEvent as CoreHostEvent, CallHostView, CallId, CallMedia, MemberRef};
use qxp_core::CoreError;

use crate::messages::member;
use crate::{QxpClient, QxpError};

/// A host control's local refusals (a role without the mute right, a
/// member who is not a host, a call that already moved) are conflicts, as
/// the server's own conflict code is; other errors keep their mapping.
pub(crate) fn host_error(e: CoreError) -> QxpError {
    match e {
        CoreError::Conflict(_) => QxpError::Conflict,
        other => other.into(),
    }
}

/// Who may take part in a group call, as this device saw its controls.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct CallHostInfo {
    pub waiting_room: bool,
    /// This member may admit, deny, mute all and remove.
    pub host: bool,
    /// `connect_call` will work.
    pub can_join: bool,
    /// Call `send_join_request`, then wait for `Admitted`.
    pub must_ask: bool,
    /// This member is on the waiting list.
    pub waiting_self: bool,
    /// Member ids (as in `group_members`), oldest request first.
    pub waiting: Vec<String>,
    pub removed: Vec<String>,
}

impl From<CallHostView> for CallHostInfo {
    fn from(v: CallHostView) -> Self {
        let texts = |m: Vec<MemberRef>| m.into_iter().map(text).collect();
        Self {
            waiting_room: v.waiting_room,
            host: v.host,
            can_join: v.can_join,
            must_ask: v.must_ask,
            waiting_self: v.waiting_self,
            waiting: texts(v.waiting),
            removed: texts(v.removed),
        }
    }
}

/// What a host control changed.
#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum CallHostEvent {
    /// The waiting or removed list changed: read `call_host_info` again.
    WaitingChanged,
    /// This device holds the call's key: `connect_call` (when already in
    /// the call, `Moved` follows).
    Admitted,
    /// A host refused our request to join.
    Denied,
    /// A host removed us; the call ends with `CallEnd::Removed`.
    Removed,
    /// A host asks everyone to turn the microphone off: turn ours off
    /// once; the user may turn it on again.
    MuteRequested { by: String },
    /// After a removal the call runs under new keys on a new Studio
    /// membership: peers start anew, the media session is opened again.
    Moved,
    /// No new key 15 s after a removal: our media is stopped.
    KeyStalled,
}

impl From<CoreHostEvent> for CallHostEvent {
    fn from(e: CoreHostEvent) -> Self {
        match e {
            CoreHostEvent::WaitingChanged => Self::WaitingChanged,
            CoreHostEvent::Admitted => Self::Admitted,
            CoreHostEvent::Denied => Self::Denied,
            CoreHostEvent::Removed => Self::Removed,
            CoreHostEvent::MuteRequested { by } => Self::MuteRequested { by: text(by) },
            CoreHostEvent::Moved => Self::Moved,
            CoreHostEvent::KeyStalled => Self::KeyStalled,
        }
    }
}

fn text(m: MemberRef) -> String {
    m.0.to_text()
}

fn call_id(text: &str) -> Result<CallId, QxpError> {
    CallId::from_text(text).map_err(|_| QxpError::Invalid)
}

#[uniffi::export]
impl QxpClient {
    /// Calls a group with a waiting room; only a host may.
    pub async fn start_call_with_waiting_room(&self, contact_id: String, media: CallMedia) -> Result<String, QxpError> {
        self.call(move |s| {
            Box::pin(async move { Ok(s.client.start_call_with_waiting_room(&contact_id, media).await.map_err(host_error)?.to_text()) })
        })
        .await
    }

    /// `None` for an unknown or one-to-one call.
    pub async fn call_host_info(&self, call_id: String) -> Result<Option<CallHostInfo>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.call_host_view(&self::call_id(&call_id)?).map(Into::into)) })).await
    }

    /// Asks for the key of a call this device has none of (`must_ask`).
    pub async fn send_join_request(&self, call_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { s.client.send_join_request(&self::call_id(&call_id)?).await.map_err(host_error) }))
            .await
    }

    pub async fn admit_to_call(&self, call_id: String, member_id: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { s.client.admit_to_call(&self::call_id(&call_id)?, member(&member_id)?).await.map_err(host_error) })
        })
        .await
    }

    pub async fn deny_from_call(&self, call_id: String, member_id: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { s.client.deny_from_call(&self::call_id(&call_id)?, member(&member_id)?).await.map_err(host_error) })
        })
        .await
    }

    /// Asks every other member to turn its microphone off (a request).
    pub async fn mute_all_in_call(&self, call_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { s.client.mute_all_in_call(&self::call_id(&call_id)?).await.map_err(host_error) }))
            .await
    }

    /// Removes a member: the call moves to keys it does not get.
    pub async fn remove_from_call(&self, call_id: String, member_id: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { s.client.remove_from_call(&self::call_id(&call_id)?, member(&member_id)?).await.map_err(host_error) })
        })
        .await
    }
}
