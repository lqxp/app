//! Messages beyond plain text: replies, edits, reactions, pages and
//! threads, with the same names as the web client's core API.

use qxp_core::client::MessageStatus;
use qxp_core::model::{
    AppContent, Author, FileKind, ContactKeyId, ConversationId, DeliveryStatus, Emoji, ExpiryTimer, MemberRef, MessageId,
    MessageState, MessageView as CoreMessageView, NotSent, OutgoingContent as CoreContent, Quote as CoreQuote, TextFormat,
};

use crate::{QxpClient, QxpError};

#[derive(uniffi::Record)]
pub struct MessageView {
    pub id: String,
    pub from_me: bool,
    /// None for content of a type or schema this version cannot show. A
    /// text shows its last edit.
    pub text: Option<String>,
    pub sent_at_ms: u64,
    pub status: MessageStatus,
    /// The author changed the text; the versions come from `edit_history`.
    pub edited: bool,
    /// In the order each emoji first appeared.
    pub reactions: Vec<ReactionCount>,
    /// The message this one answers, for a reply.
    pub quote: Option<Quote>,
    /// The author's contact key, `None` for our own messages; in a group
    /// it is the member id of `group_members`.
    pub sender: Option<String>,
    /// What the message is when it is not a text.
    pub kind: MessageKind,
    /// A disappearing message goes at this time.
    pub expires_at_ms: Option<u64>,
    /// Show "Forwarded": the sender forwarded it from elsewhere (never
    /// said from where or from whom).
    pub forwarded: bool,
    /// Pinned in its conversation (`pinned_messages` lists them).
    #[uniffi(default = false)]
    pub pinned: bool,
    /// Starred on this device (`saved_messages` lists every conversation's);
    /// the other members never see it.
    #[uniffi(default = false)]
    pub saved: bool,
    /// How to show `text`: plain, or the Markdown subset (rendered
    /// escaped, no remote images, links opened only on a tap).
    pub format: TextFormat,
    /// The tick under the bubble: sending, sent, delivered or read for
    /// ours (read only while our read receipts are on), received for
    /// others'.
    pub state: MessageState,
    /// One of ours in a group while our read receipts are on: the members
    /// (`GroupMember::member`) who have read it.
    pub seen_by: Option<Vec<String>>,
    /// Replies kept in this message's thread, including those outside the page.
    pub thread_replies: u32,
    /// One of ours the contact will never read, or not as shown here: say
    /// so in place of the tick.
    #[uniffi(default = None)]
    pub not_sent: Option<NotSent>,
}

/// What waited too long for the contact's new key to be confirmed.
#[uniffi::remote(Enum)]
pub enum NotSent {
    /// The message itself. A file goes again with `forward_message` to its
    /// own conversation, in place of this one.
    Message,
    /// Our last edit: the contact has the text before it.
    Edit,
    /// Our delete for everyone: the contact still has the message.
    Delete,
    /// The message left without an answer: the contact may have it.
    MaybeMessage,
    /// Written by a newer version.
    Unknown,
}

#[uniffi::remote(Enum)]
pub enum TextFormat {
    Plain,
    Markdown,
}

#[uniffi::remote(Enum)]
pub enum MessageState {
    Sending,
    Sent,
    Delivered,
    Read,
    Received,
}

#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum MessageKind {
    Text,
    /// Its tally comes from `poll`.
    Poll { question: String },
    /// Its state and bytes come from the attachment calls.
    Attachment { file: FileKind, size: u64, name: Option<String>, duration_ms: Option<u32>, waveform: Option<Vec<u8>> },
    /// Deleted for everyone by its author or a moderator.
    Deleted,
    /// A change to the disappearing-message timer, not user content.
    ExpiryChange,
    /// A content type or schema this version cannot show.
    Unsupported,
}

#[uniffi::remote(Enum)]
pub enum FileKind {
    File,
    Image,
    Video,
    Audio,
    Voice,
    Avatar,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct ReactionCount {
    pub emoji: String,
    pub count: u32,
    /// One of them is ours: toggling the emoji removes it.
    pub mine: bool,
}

/// The message a reply answers, as this device has it: only its id
/// travels with the reply, the snippet comes from the local copy.
#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum Quote {
    /// The original's first line, at most 120 characters.
    Text { id: String, from_me: bool, snippet: String, truncated: bool },
    /// An original of a content type this version cannot read.
    Unsupported { id: String, from_me: bool },
    /// "Original message unavailable".
    Unavailable { id: String },
}

#[derive(uniffi::Enum)]
pub enum OutgoingContent {
    /// 1 to 1 024 UTF-8 bytes; `reply_to` answers a message of the same
    /// conversation. In a group, `mentions` names members (their
    /// `GroupMember::member`) and `everyone` mentions them all.
    Text { body: String, reply_to: Option<String>, mentions: Vec<String>, everyone: bool },
    /// As `Text`, the body written in the Markdown subset.
    Markdown { body: String, reply_to: Option<String>, mentions: Vec<String>, everyone: bool },
    /// A new text for one of our own texts, within 24 hours of it and at
    /// most 10 times.
    Edit { target: String, body: String },
    /// Adds or removes our reaction on a message of the conversation.
    Reaction { target: String, emoji: String, add: bool },
    /// Changes the conversation's disappearing-message timer.
    ExpiryChange { timer: ExpiryTimer },
    /// Deletes our own messages for everyone (within the edit window).
    Delete { targets: Vec<String> },
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct MessageVersion {
    pub body: String,
    /// Sender clock, display only.
    pub sent_at_ms: u64,
}

pub(crate) fn conversation(contact_id: &str) -> Result<ConversationId, QxpError> {
    Ok(ConversationId::from_text(contact_id)?)
}

pub(crate) fn message_id(text: &str) -> Result<MessageId, QxpError> {
    Ok(MessageId::from_text(text)?)
}

pub(crate) fn member(text: &str) -> Result<MemberRef, QxpError> {
    Ok(MemberRef(ContactKeyId::from_text(text)?))
}

impl TryFrom<OutgoingContent> for CoreContent {
    type Error = QxpError;

    fn try_from(c: OutgoingContent) -> Result<Self, QxpError> {
        let format = if matches!(c, OutgoingContent::Markdown { .. }) { TextFormat::Markdown } else { TextFormat::Plain };
        Ok(match c {
            OutgoingContent::Text { body, reply_to, mentions, everyone }
            | OutgoingContent::Markdown { body, reply_to, mentions, everyone } => Self::Text {
                body,
                format,
                reply_to: reply_to.as_deref().map(message_id).transpose()?,
                mentions: mentions.iter().map(|m| member(m)).collect::<Result<_, _>>()?,
                everyone,
            },
            OutgoingContent::Edit { target, body } => Self::Edit { target: message_id(&target)?, body },
            OutgoingContent::Reaction { target, emoji, add } => Self::Reaction {
                target: message_id(&target)?,
                emoji: Emoji::parse(&emoji)?,
                add,
            },
            OutgoingContent::ExpiryChange { timer } => Self::ExpiryChange { timer },
            OutgoingContent::Delete { targets } => Self::Delete {
                targets: targets.iter().map(|t| message_id(t)).collect::<Result<_, _>>()?,
            },
        })
    }
}

pub(crate) fn status(s: DeliveryStatus) -> MessageStatus {
    match s {
        DeliveryStatus::Queued => MessageStatus::Pending,
        DeliveryStatus::Acked { .. } => MessageStatus::Acked,
        DeliveryStatus::Included { .. } => MessageStatus::Included,
        DeliveryStatus::Received => MessageStatus::Received,
    }
}

fn quote(q: CoreQuote) -> Quote {
    match q {
        CoreQuote::Text { id, author, snippet, truncated } => Quote::Text {
            id: id.to_text(),
            from_me: author == Author::Me,
            snippet,
            truncated,
        },
        CoreQuote::Unsupported { id, author } => Quote::Unsupported { id: id.to_text(), from_me: author == Author::Me },
        CoreQuote::Unavailable { id } => Quote::Unavailable { id: id.to_text() },
    }
}

pub(crate) fn view(m: CoreMessageView) -> MessageView {
    let forwarded = match &m.content {
        AppContent::Text(t) => t.flags.forwarded,
        AppContent::Attachment(a) => a.flags.forwarded,
        _ => false,
    };
    let mut format = TextFormat::Plain;
    let (text, kind) = match m.content {
        AppContent::Text(t) => {
            format = t.format;
            (Some(t.body), MessageKind::Text)
        }
        AppContent::PollCreate(p) => (None, MessageKind::Poll { question: p.question }),
        AppContent::Attachment(a) => (
            None,
            MessageKind::Attachment { file: a.kind, size: a.size, name: a.name, duration_ms: a.duration_ms, waveform: a.waveform },
        ),
        AppContent::Deleted => (None, MessageKind::Deleted),
        AppContent::ExpiryChange(_) => (None, MessageKind::ExpiryChange),
        _ => (None, MessageKind::Unsupported),
    };
    MessageView {
        id: m.id.to_text(),
        from_me: m.author == Author::Me,
        sender: match m.author {
            Author::Peer { contact_key, .. } => Some(contact_key.to_text()),
            Author::Me => None,
        },
        text,
        kind,
        expires_at_ms: m.expires_at_ms,
        sent_at_ms: m.sent_at_ms,
        status: status(m.delivery),
        edited: m.edited,
        reactions: m
            .reactions
            .into_iter()
            .map(|r| ReactionCount { emoji: r.emoji.as_str().to_owned(), count: r.count, mine: r.mine })
            .collect(),
        quote: m.quote.map(quote),
        forwarded,
        pinned: m.pinned,
        saved: m.saved,
        format,
        state: m.status,
        seen_by: m.seen_by.map(|s| s.members.into_iter().map(|m| m.0.to_text()).collect()),
        thread_replies: m.thread_replies,
        not_sent: m.not_sent,
    }
}

#[uniffi::export]
impl QxpClient {
    /// Sends content; returns its message id (queued when offline or
    /// without a token: the background work sends it).
    pub async fn send(&self, contact_id: String, content: OutgoingContent) -> Result<String, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = conversation(&contact_id)?;
                Ok(s.client.send(id, content.try_into()?).await?.to_text())
            })
        })
        .await
    }

    /// Sends text marked silent; receivers notify without sound or
    /// vibration. `Invalid` for anything but `OutgoingContent::Text`.
    pub async fn send_silently(&self, contact_id: String, content: OutgoingContent) -> Result<String, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = conversation(&contact_id)?;
                Ok(s.client.send_silently(id, content.try_into()?).await?.to_text())
            })
        })
        .await
    }

    /// At most `limit` (1 to 200) messages older than `before` (the newest
    /// when absent), oldest first.
    pub async fn message_page(&self, contact_id: String, before: Option<String>, limit: u32) -> Result<Vec<MessageView>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = conversation(&contact_id)?;
                let before = before.as_deref().map(message_id).transpose()?;
                let limit = usize::try_from(limit).map_err(|_| QxpError::Invalid)?;
                let page = s.client.message_page(id, before, limit)?;
                Ok(s.client.message_views(&page).into_iter().map(view).collect())
            })
        })
        .await
    }

    /// A thread, oldest first: its first message when still kept, then
    /// every reply in it.
    pub async fn thread_messages(&self, contact_id: String, root: String) -> Result<Vec<MessageView>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let thread = s.client.thread(conversation(&contact_id)?, message_id(&root)?)?;
                Ok(s.client.message_views(&thread).into_iter().map(view).collect())
            })
        })
        .await
    }

    /// Adds our reaction `emoji` on `target`, or removes it when we have
    /// it; returns whether it is ours now. `NotFound` for a message the
    /// conversation does not have, `Invalid` for an emoji outside the
    /// allow-list or a 65th distinct emoji on the message.
    pub async fn toggle_reaction(&self, contact_id: String, target: String, emoji: String) -> Result<bool, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let emoji = Emoji::parse(&emoji)?;
                Ok(s.client.toggle_reaction(conversation(&contact_id)?, message_id(&target)?, emoji).await?)
            })
        })
        .await
    }

    /// The versions of a message, oldest first: the original text, then
    /// each edit.
    pub async fn edit_history(&self, contact_id: String, message: String) -> Result<Vec<MessageVersion>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let versions = s.client.edit_history(conversation(&contact_id)?, message_id(&message)?)?;
                Ok(versions.into_iter().map(|v| MessageVersion { body: v.body, sent_at_ms: v.sent_at_ms }).collect())
            })
        })
        .await
    }
}
