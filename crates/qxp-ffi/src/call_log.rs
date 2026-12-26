//! Call history, with the names of the web client's core API: the
//! calls this device placed or that rang here, kept only in the encrypted
//! state, never on a server or the user's other devices. Read
//! `call_log` again on `CallEvent::State` with `Ended` and on
//! `CoreEvent::CallMissed`.

use qxp_core::model::{CallDirection, CallEnd, CallId, CallMedia};

use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum CallDirection {
    Outgoing,
    Incoming,
}

/// One call of the history.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct CallLogEntry {
    pub id: String,
    pub contact_id: String,
    pub direction: CallDirection,
    pub media: CallMedia,
    pub end: CallEnd,
    /// When it was placed or started ringing here (ms since the epoch).
    pub started_ms: u64,
    pub answered: bool,
    /// From the answer to the end; 0 when never answered.
    pub duration_ms: u64,
    /// Rang here and nobody answered it, on any of our devices.
    pub missed: bool,
    /// Erased at this time (the conversation's disappearing timer).
    pub expires_ms: Option<u64>,
}

/// How many entries the history keeps; the oldest gives way.
#[uniffi::export]
pub fn max_call_log() -> u32 {
    u32::try_from(qxp_core::client::call_log::MAX_CALL_LOG).unwrap_or(u32::MAX)
}

#[uniffi::export]
impl QxpClient {
    /// The call history, newest first, without expired entries.
    pub async fn call_log(&self) -> Result<Vec<CallLogEntry>, QxpError> {
        self.call(|s| {
            Box::pin(async move {
                Ok(s.client
                    .call_log()
                    .into_iter()
                    .map(|e| CallLogEntry {
                        id: e.id.to_text(),
                        contact_id: e.conversation.to_text(),
                        direction: e.direction,
                        media: e.media,
                        end: e.end,
                        started_ms: e.started_ms,
                        answered: e.answered,
                        duration_ms: e.duration_ms,
                        missed: e.missed,
                        expires_ms: e.expires_ms,
                    })
                    .collect())
            })
        })
        .await
    }

    /// Deletes one entry. `NotFound` when it is not there.
    pub async fn delete_call_log_entry(&self, id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { s.client.delete_call_log_entry(&CallId::from_text(&id)?).map_err(Into::into) })).await
    }

    /// Deletes the whole call history.
    pub async fn clear_call_log(&self) -> Result<(), QxpError> {
        self.call(|s| Box::pin(async move {
            s.client.clear_call_log();
            Ok(())
        })).await
    }
}
