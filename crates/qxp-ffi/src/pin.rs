//! Pinned messages, with the names of the web client's core API:
//! pin and unpin a message for everyone in a conversation, and the list
//! the pinned bar shows. `MessageView::pinned` marks the bubbles. A pin
//! or an unpin raises `CoreEvent::MessageChanged` (and `GroupChanged` in
//! a group): read `pinned_messages` again on those and on
//! `MessageExpired`.

use qxp_core::CoreError;

use crate::messages::{conversation, message_id, view, MessageView};
use crate::{QxpClient, QxpError};

/// How many pinned messages a conversation shows.
#[uniffi::export]
pub fn max_pins() -> u32 {
    u32::try_from(qxp_core::client::Client::MAX_PINS).unwrap_or(u32::MAX)
}

fn refused(e: CoreError) -> QxpError {
    match e {
        CoreError::Conflict(_) => QxpError::Conflict,
        CoreError::TooLarge => QxpError::Quota,
        other => other.into(),
    }
}

#[uniffi::export]
impl QxpClient {
    /// Pins `message` for everyone in the conversation; pinning one
    /// already pinned moves it first. One-to-one: both sides may pin and
    /// the pin shows once the server ordered it (`MessageChanged`).
    /// Group: owner, admins and moderators only, shown at once.
    /// `NotFound` for a conversation or a message this device does not
    /// have, or a deleted message; `Quota` with `max_pins` messages
    /// pinned; `Conflict` in a group where our role may not pin.
    pub async fn pin_message(&self, contact_id: String, message: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { s.client.pin_message(conversation(&contact_id)?, message_id(&message)?).await.map_err(refused) })).await
    }

    /// Unpins `message` for everyone in the conversation. Errors as
    /// `pin_message`, without `Quota`.
    pub async fn unpin_message(&self, contact_id: String, message: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { s.client.unpin_message(conversation(&contact_id)?, message_id(&message)?).await.map_err(refused) })).await
    }

    /// The pinned messages of a conversation, the last pinned first, at
    /// most `max_pins`. One that is deleted or expires leaves the list.
    /// `NotFound` for an unknown conversation.
    pub async fn pinned_messages(&self, contact_id: String) -> Result<Vec<MessageView>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.pinned_messages(conversation(&contact_id)?)?.into_iter().map(view).collect()) })).await
    }

    /// Whether this user may pin and unpin in the conversation (hide the
    /// action otherwise): always in a one-to-one conversation, with a
    /// role in a group. `false` for an unknown conversation.
    pub async fn can_pin_messages(&self, contact_id: String) -> Result<bool, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.can_pin_messages(conversation(&contact_id)?)) })).await
    }
}
