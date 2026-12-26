//! Emoji picker preferences: the recently used emoji and the
//! skin tone, kept in the core state on this device.

use crate::{QxpClient, QxpError};

/// Most recent first, at most 24; tone 0 (default) to 5 (U+1F3FB to
/// U+1F3FF).
#[derive(Debug, uniffi::Record)]
pub struct EmojiPrefs {
    pub recent: Vec<String>,
    pub tone: u8,
}

impl From<qxp_core::client::emoji_prefs::EmojiPrefs> for EmojiPrefs {
    fn from(p: qxp_core::client::emoji_prefs::EmojiPrefs) -> Self {
        Self { recent: p.recent.iter().map(|e| e.as_str().to_owned()).collect(), tone: p.tone }
    }
}

#[uniffi::export]
impl QxpClient {
    pub async fn emoji_prefs(&self) -> Result<EmojiPrefs, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.emoji_prefs().into()) })).await
    }

    /// Puts `emoji` first in the recently used list. `Invalid` unless it
    /// is exactly one fully-qualified RGI emoji.
    pub async fn note_emoji_used(&self, emoji: String) -> Result<EmojiPrefs, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.note_emoji_used(&emoji)?.into()) })).await
    }

    /// `Invalid` above 5.
    pub async fn set_emoji_tone(&self, tone: u8) -> Result<EmojiPrefs, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_emoji_tone(tone)?.into()) })).await
    }

    /// Empties the recently used list; the tone stays.
    pub async fn clear_recent_emoji(&self) -> Result<EmojiPrefs, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.clear_recent_emoji().into()) })).await
    }
}
