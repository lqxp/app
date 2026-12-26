//! Message basics beside `messages`: delete for me, message info (who
//! has received and read one of ours), unread counts and the first
//! unread message, reading, and local search.

use qxp_core::model::{MessageState, SearchQuery};

use crate::messages::{conversation, message_id, view, MessageView};
use crate::{QxpClient, QxpError};

/// One of our messages as its recipients have it.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct MessageInfo {
    pub message: String,
    /// As `MessageView::state`.
    pub state: MessageState,
    /// Our clock when it was sent.
    pub sent_at_ms: u64,
    /// The contact of a one-to-one conversation, or every other member of
    /// a group. Empty where receipts are not exchanged (a blocked
    /// contact, a group of more than 32 devices).
    pub recipients: Vec<RecipientInfo>,
}

/// Where one recipient is with one of our messages. `read` is always
/// false while our own read receipts are off. The times are this device's
/// clock when the receipt arrived; `None` when unknown.
#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct RecipientInfo {
    /// The group member (`GroupMember::member`); `None` for the contact
    /// of a one-to-one conversation.
    pub member: Option<String>,
    pub delivered: bool,
    pub delivered_at_ms: Option<u64>,
    pub read: bool,
    pub read_at_ms: Option<u64>,
}

/// Messages of the contact the user has not seen in one conversation.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct UnreadCount {
    pub contact_id: String,
    pub unread: u32,
}

/// A message found: open `contact_id` and jump to `message.id`.
#[derive(uniffi::Record)]
pub struct SearchHit {
    pub contact_id: String,
    pub message: MessageView,
}

#[derive(uniffi::Record)]
pub struct SearchResults {
    /// Conversations whose contact name matches (none when the search
    /// names a conversation).
    pub conversations: Vec<String>,
    /// Matching messages, newest first.
    pub messages: Vec<SearchHit>,
}

#[uniffi::export]
impl QxpClient {
    /// Delete for me: removes messages from this device only (the copy,
    /// its search entry, its cached file, its notification not yet
    /// shown). Nothing is sent and it cannot be undone. Returns how many
    /// were removed; ids the conversation does not have are skipped.
    /// `Invalid` for no id, `NotFound` for an unknown conversation,
    /// `NotEditable` when one of ours has not left yet.
    pub async fn delete_local(&self, contact_id: String, messages: Vec<String>) -> Result<u32, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let ids = messages.iter().map(|m| message_id(m)).collect::<Result<Vec<_>, _>>()?;
                Ok(s.client.delete_local(conversation(&contact_id)?, &ids)?)
            })
        })
        .await
    }

    /// Who has received and read one of our messages. `NotFound` for an
    /// unknown message, `Invalid` for a message of someone else.
    pub async fn message_info(&self, contact_id: String, message: String) -> Result<MessageInfo, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let info = s.client.message_info(conversation(&contact_id)?, message_id(&message)?)?;
                Ok(MessageInfo {
                    message: info.message.to_text(),
                    state: info.status,
                    sent_at_ms: info.sent_at_ms,
                    recipients: info
                        .recipients
                        .into_iter()
                        .map(|r| RecipientInfo {
                            member: r.member.map(|m| m.0.to_text()),
                            delivered: r.delivered,
                            delivered_at_ms: r.delivered_at_ms,
                            read: r.read,
                            read_at_ms: r.read_at_ms,
                        })
                        .collect(),
                })
            })
        })
        .await
    }

    /// The conversation is on screen up to `up_to`, a message of someone
    /// else: it and what came before stop counting as unread. With read
    /// receipts on, one receipt leaves later; with them off nothing is
    /// sent. Call it only while the conversation is visible.
    pub async fn mark_read(&self, contact_id: String, up_to: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.mark_read(conversation(&contact_id)?, message_id(&up_to)?)?) })).await
    }

    /// The unread count of every one-to-one conversation.
    pub async fn unread_counts(&self) -> Result<Vec<UnreadCount>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let counts = s.client.unread_counts();
                Ok(counts.into_iter().map(|c| UnreadCount { contact_id: c.conversation.to_text(), unread: c.unread }).collect())
            })
        })
        .await
    }

    /// The oldest message not seen yet: the "new messages" divider goes
    /// above it. `None` when nothing is unread.
    pub async fn first_unread(&self, contact_id: String) -> Result<Option<String>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.first_unread(conversation(&contact_id)?)?.map(|id| id.to_text())) })).await
    }

    /// Messages kept on this device that match `text` (every word of 2
    /// characters or more must start a word of the message), newest
    /// first: `limit` (1 to 200) of them after the first `offset` (at
    /// most 10 000), in one conversation when `contact_id` is given.
    /// Deleted and expired messages are never found.
    pub async fn search(&self, text: String, contact_id: Option<String>, limit: u32, offset: u32) -> Result<SearchResults, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let conversation = contact_id.as_deref().map(conversation).transpose()?;
                let found = s.client.search(&SearchQuery { text, conversation, limit, offset })?;
                Ok(SearchResults {
                    conversations: found.conversations.iter().map(|c| c.to_text()).collect(),
                    messages: found.messages.into_iter().map(|m| SearchHit { contact_id: m.conversation.to_text(), message: view(m) }).collect(),
                })
            })
        })
        .await
    }
}
