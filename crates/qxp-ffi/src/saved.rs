//! Saved messages, with the names of the web client's core API:
//! star and unstar a message on this device only, and the "Saved" list
//! over every conversation. `MessageView::saved` marks the bubbles. A star
//! or an unstar raises `CoreEvent::MessageChanged`: read `saved_messages`
//! again on it and on `MessageExpired`. Nothing is ever sent, so no group
//! role is needed.

use crate::messages::{conversation, message_id, view, MessageView};
use crate::{QxpClient, QxpError};

/// One entry of the "Saved" list: the message and the conversation it
/// belongs to (a contact id, or a group id), so a tap can open it there.
#[derive(uniffi::Record)]
pub struct SavedMessage {
    pub conversation: String,
    pub message: MessageView,
}

#[uniffi::export]
impl QxpClient {
    /// Stars or unstars `message` on this device: the other members never
    /// learn it. `NotFound` for an unknown conversation or message, a
    /// message deleted for everyone, a timer line or view-once content.
    /// A mark that changes nothing is a no-op.
    pub async fn set_saved(&self, contact_id: String, message: String, saved: bool) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move {
            s.client.set_saved(conversation(&contact_id)?, message_id(&message)?, saved).map_err(QxpError::from)
        }))
        .await
    }

    /// Every starred message of every conversation, the newest first. One
    /// deleted for everyone, expired or view once leaves the list.
    pub async fn saved_messages(&self) -> Result<Vec<SavedMessage>, QxpError> {
        self.call(|s| Box::pin(async move {
            Ok(s.client
                .saved_messages()
                .into_iter()
                .map(|m| {
                    let conversation = m.conversation.to_text();
                    SavedMessage { conversation, message: view(m) }
                })
                .collect())
        }))
        .await
    }
}
