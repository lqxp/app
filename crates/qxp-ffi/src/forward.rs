//! Forwarding: a message sent again, as ours, to other
//! conversations. The receivers (and we) see `MessageView::forwarded`;
//! nothing names the original, its author or its conversation, and
//! nothing counts forwards.
//!
//! A file is sealed and uploaded again for each conversation, so the app
//! hands its bytes over: every piece of the `Ready` part, opened with
//! `open_media_piece` and concatenated. The copies upload during `sync`,
//! like any sent file.

use qxp_core::client::forward::ForwardSource;

use crate::messages::{conversation, message_id};
use crate::{QxpClient, QxpError};

/// What `forward_message` needs for a message.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct ForwardNeeds {
    /// A file: its bytes are required, and it goes to one-to-one
    /// conversations only.
    pub file: bool,
    /// The file has a preview, whose bytes may be given too.
    pub thumbnail: bool,
}

/// One message a forward made.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct ForwardedMessage {
    /// The message that was forwarded.
    pub source: String,
    /// The conversation the new message is in.
    pub conversation: String,
    /// The new message, ours.
    pub message: String,
}

#[uniffi::export]
impl QxpClient {
    /// Whether `message` can be forwarded and what `forward_message`
    /// needs. `NotFound` (no such message, its time is over, a
    /// conversation we are no longer in) or `Invalid` (not a text or a
    /// file: deleted, a poll, a timer line, unsupported content; or a
    /// view-once file): hide "Forward".
    pub async fn forward_info(&self, message: String) -> Result<ForwardNeeds, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let info = s.client.forward_info(message_id(&message)?)?;
                Ok(ForwardNeeds { file: info.file, thumbnail: info.thumbnail })
            })
        })
        .await
    }

    /// Forwards `message` to 1 to 8 distinct conversations (contacts or
    /// groups); returns one entry per conversation, in the order given.
    /// For a file pass `data` (its whole plaintext) and, to keep its
    /// preview, `thumbnail`; for a text pass neither. To forward several
    /// messages, call it once per message, oldest first.
    ///
    /// Everything is checked before anything is sent. `Invalid` (no
    /// target, a target twice, a message that cannot be forwarded, a file
    /// without bytes, bytes with a text, a preview for a file that has
    /// none), `NotFound` (the message, or a target that is not one of our
    /// conversations or a group we left), `AuthFailed` (bytes that are not
    /// the file's), `Unsupported` (a file for a group). As `Core`, with
    /// the core's fixed reason: "message too large" (more than 8 targets,
    /// or more file copies than the 16 uploads that may run at once),
    /// "contact blocked", "conflict: the chat is locked" (a group where we
    /// hold no role).
    pub async fn forward_message(
        &self,
        message: String,
        targets: Vec<String>,
        data: Option<Vec<u8>>,
        thumbnail: Option<Vec<u8>>,
    ) -> Result<Vec<ForwardedMessage>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let source = ForwardSource { message: message_id(&message)?, data, thumbnail };
                let targets = targets.iter().map(|t| conversation(t)).collect::<Result<Vec<_>, _>>()?;
                let made = s.client.forward_message(source, &targets).await?;
                Ok(made
                    .into_iter()
                    .map(|m| ForwardedMessage { source: m.source.to_text(), conversation: m.conversation.to_text(), message: m.message.to_text() })
                    .collect())
            })
        })
        .await
    }
}
