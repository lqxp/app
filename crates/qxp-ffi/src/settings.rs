//! Settings of the account, of this device and of each conversation, and
//! what the settings screen shows about the account.

use qxp_core::model::{
    AutoDownload, ConversationSettings, DeviceSettings, ExpiryTimer, NotifyContent, NotifyDetail, PrivacyProfile, ProfileSharing,
    Settings, VoiceBitrate,
};

use crate::messages::conversation;
use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum PrivacyProfile {
    Standard,
    Maximum,
}

#[uniffi::remote(Enum)]
pub enum ExpiryTimer {
    Off,
    Min1,
    Min5,
    Hour1,
    Hour8,
    Day1,
    Week1,
    Week4,
}

#[uniffi::remote(Enum)]
pub enum AutoDownload {
    WifiOnly,
    Always,
    Never,
}

#[uniffi::remote(Enum)]
pub enum NotifyContent {
    NewMessageOnly,
    Off,
}

/// What a notification of a conversation shows.
#[uniffi::remote(Enum)]
pub enum NotifyDetail {
    Hidden,
    Sender,
    SenderAndText,
}

/// How much of our profile a contact receives.
#[uniffi::remote(Enum)]
pub enum ProfileSharing {
    Full,
    NameOnly,
}

#[uniffi::remote(Enum)]
pub enum VoiceBitrate {
    Kbps16,
    Kbps24,
}

#[uniffi::remote(Record)]
pub struct Settings {
    pub profile: PrivacyProfile,
    pub typing: bool,
    pub read_receipts: bool,
    pub default_timer: ExpiryTimer,
    pub auto_download: AutoDownload,
    pub notify: NotifyContent,
    pub voice_bitrate: VoiceBitrate,
}

#[uniffi::remote(Record)]
pub struct DeviceSettings {
    pub notifications_enabled: bool,
    pub media_cache_mb: u32,
    pub do_not_disturb_until_ms: Option<u64>,
}

#[uniffi::remote(Record)]
pub struct ConversationSettings {
    pub typing: bool,
    pub muted_until_ms: Option<u64>,
    pub notify_detail: NotifyDetail,
    pub profile: ProfileSharing,
}

#[uniffi::export]
impl QxpClient {
    pub async fn settings(&self) -> Result<Settings, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.settings()) })).await
    }

    /// Stores the settings as given (switches changed after a profile keep
    /// the profile).
    pub async fn set_settings(&self, settings: Settings) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                s.client.set_settings(settings);
                Ok(())
            })
        })
        .await
    }

    /// Resets every switch to the profile's values and returns them.
    pub async fn apply_privacy_profile(&self, profile: PrivacyProfile) -> Result<Settings, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.apply_privacy_profile(profile)) })).await
    }

    pub async fn device_settings(&self) -> Result<DeviceSettings, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.device_settings()) })).await
    }

    /// `Invalid` when `media_cache_mb` is outside 128 to 16 384.
    pub async fn set_device_settings(&self, settings: DeviceSettings) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_device_settings(settings)?) })).await
    }

    /// `NotFound` for an unknown conversation.
    pub async fn conversation_settings(&self, contact_id: String) -> Result<ConversationSettings, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.conversation_settings(conversation(&contact_id)?)?) })).await
    }

    pub async fn set_conversation_settings(&self, contact_id: String, settings: ConversationSettings) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_conversation_settings(conversation(&contact_id)?, settings)?) }))
            .await
    }

    /// The login of the account on this device, once registered or
    /// signed in.
    pub async fn login_name(&self) -> Result<Option<String>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.state().login.clone()) })).await
    }

    /// Fingerprint of the identity key (30 digits), for the user's own
    /// devices only: contacts compare per-conversation safety numbers and
    /// never see this key.
    pub async fn fingerprint(&self) -> Result<String, QxpError> {
        self.call(|s| Box::pin(async move { Ok(qxp_core::identity::fingerprint(&s.client.identity_public()?)) })).await
    }

    /// Sequence number of the signed configuration in use.
    pub async fn config_seq(&self) -> Result<Option<u64>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.config_seq()) })).await
    }
}
