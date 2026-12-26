//! Chat-list flags: pin, archive, mark unread, the local name of a
//! contact, marking read from the list and clearing a conversation's
//! history. All of it stays on the user's devices.

use qxp_core::client::chat_flags::{ChatFlags, ConversationFlags};

use crate::messages::conversation;
use crate::{QxpClient, QxpError};

#[uniffi::remote(Record)]
pub struct ChatFlags {
    pub pinned: bool,
    pub archived: bool,
    pub marked_unread: bool,
    pub nickname: Option<String>,
}

/// The flags of one conversation.
#[derive(uniffi::Record)]
pub struct ChatFlagsOf {
    pub contact_id: String,
    pub flags: ChatFlags,
}

impl From<ConversationFlags> for ChatFlagsOf {
    fn from(f: ConversationFlags) -> Self {
        Self { contact_id: f.conversation.to_text(), flags: f.flags }
    }
}

#[uniffi::export]
impl QxpClient {
    /// Every conversation whose flags differ from the defaults.
    pub async fn chat_flags(&self) -> Result<Vec<ChatFlagsOf>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.all_chat_flags().into_iter().map(Into::into).collect()) })).await
    }

    /// `NotFound` for an unknown conversation; `Invalid` for a nickname
    /// that is empty, over 64 bytes, padded with spaces, holding a
    /// control character, or set on a group.
    pub async fn set_chat_flags(&self, contact_id: String, flags: ChatFlags) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_chat_flags(conversation(&contact_id)?, flags)?) })).await
    }

    /// Marks a conversation read from the chat list; no read receipt is
    /// sent.
    pub async fn mark_chat_read(&self, contact_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.mark_chat_read(conversation(&contact_id)?)?) })).await
    }

    /// Messages of the contact the core counts as unread. `NotFound` for
    /// an unknown conversation.
    pub async fn unread_count(&self, contact_id: String) -> Result<u32, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.unread_count(conversation(&contact_id)?)?) })).await
    }

    /// The flags of every conversation as one snapshot for the user's
    /// other devices, to be sealed by the household group (at most 4 096
    /// entries). The household transport is not built yet.
    pub async fn chat_flags_sync(&self) -> Result<Vec<u8>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.chat_flags_sync()?.to_vec()) })).await
    }

    /// Erases the messages of a conversation on this device; the
    /// conversation stays.
    pub async fn clear_history(&self, contact_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.clear_history(conversation(&contact_id)?)?) })).await
    }
}
