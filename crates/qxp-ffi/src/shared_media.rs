//! Shared media of a conversation: the kept messages with photos
//! and videos, files, links or voice memos, read from this device's
//! message store. Nothing is asked of a server and a link is never
//! fetched.

use qxp_core::model::{SharedMediaKind, SharedMediaQuery};

use crate::messages::{conversation, message_id, view, MessageView};
use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum SharedMediaKind {
    Media,
    Files,
    Links,
    Voice,
}

#[derive(uniffi::Record)]
pub struct SharedMediaItem {
    pub message: MessageView,
    /// The `https` links of the text, in order (kind `Links` only). Text
    /// to show; the app never opens a connection for them.
    pub links: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct SharedMediaPage {
    /// Newest first.
    pub items: Vec<SharedMediaItem>,
    /// `before` of the older page; `None` on the last one.
    pub next: Option<String>,
}

#[uniffi::export]
impl QxpClient {
    /// One page (1 to 100 messages) of a conversation's shared media of
    /// `kind`, newest first. Deleted, expired and view-once messages are
    /// left out; a conversation this account is not in gives an empty
    /// page. `Invalid` for a bad limit, `NotFound` when `before` is no
    /// longer a message of the conversation.
    pub async fn shared_media(
        &self,
        contact_id: String,
        kind: SharedMediaKind,
        before: Option<String>,
        limit: u32,
    ) -> Result<SharedMediaPage, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let query = SharedMediaQuery {
                    conversation: conversation(&contact_id)?,
                    kind,
                    before: before.as_deref().map(message_id).transpose()?,
                    limit,
                };
                let page = s.client.shared_media(&query)?;
                Ok(SharedMediaPage {
                    items: page.items.into_iter().map(|i| SharedMediaItem { message: view(i.message), links: i.links }).collect(),
                    next: page.next.map(|id| id.to_text()),
                })
            })
        })
        .await
    }
}
