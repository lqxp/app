//! Files in messages. Sending stores our copy in the media cache and shows
//! the message at once; `sync` moves the chunks (uploads, then downloads).
//! The cache lives in the app's vault as blobs the core encrypts itself:
//! `take_sealed_changes` hands the ones to write or delete, the app reads
//! them back for `check_media` and `open_media_piece`.

use qxp_core::attachment::{pack_voice, parse_voice, strip_metadata};
use qxp_core::model::{FileKind, MediaFailure, MediaId, MediaPart, MediaState, OutgoingAttachment, RenderPolicy, VoiceBitrate};

use crate::messages::{conversation, message_id};
use crate::{QxpClient, QxpError};

/// Chunks moved by one `sync` at most, so user calls queued behind it wait
/// a bounded time.
pub(crate) const TRANSFER_STEPS_PER_SYNC: usize = 32;

#[uniffi::remote(Enum)]
pub enum MediaFailure {
    Corrupt,
    Missing,
    Refused,
    Cancelled,
    ServerRefused,
    GroupRefused,
    Interrupted,
    NotSent,
}

/// Where one part (the file or its preview) of an attachment stands.
#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum MediaStatus {
    Uploading { done: u32, total: u32 },
    /// Not fetched: offer to download it.
    Remote,
    Scheduled,
    Downloading { done: u32, total: u32 },
    /// Read the `pieces` blobs of `media` and hand them to `check_media`.
    Checking { media: String, pieces: u32 },
    /// In the cache as `pieces` blobs; `inline` when it may be shown in the
    /// chat (an image the core checked), `voice` for a checked voice memo
    /// to play; otherwise saved as a file only.
    Ready { media: String, pieces: u32, inline: bool, voice: bool },
    Expired,
    Failed { failure: MediaFailure },
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct AttachmentStatus {
    pub full: MediaStatus,
    pub thumbnail: Option<MediaStatus>,
}

/// A cache blob to write (`bytes`) or, without bytes, every piece of
/// `media` to delete. The bytes are already encrypted by the core.
#[derive(uniffi::Record, Debug)]
pub struct MediaBlobChange {
    pub media: String,
    pub piece: u32,
    pub bytes: Option<Vec<u8>>,
}

/// The Opus frames of a voice memo, for the platform's decoder: 48 kHz
/// mono, 20 ms each.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct VoiceFrames {
    pub frames: Vec<Vec<u8>>,
    pub duration_ms: u32,
}

/// Packs Opus frames (each at most what constant bitrate allows at
/// `bitrate`: 40 bytes at 16 kbit/s, 60 at 24) into a voice memo.
/// `Invalid` for a frame too large (the encoder was not in constant
/// bitrate) or lengths that do not add up.
#[uniffi::export]
pub fn pack_voice_memo(bitrate: VoiceBitrate, frames: Vec<Vec<u8>>) -> Result<Vec<u8>, QxpError> {
    let lengths = frames.iter().map(|f| u8::try_from(f.len()).map_err(|_| QxpError::Invalid)).collect::<Result<Vec<_>, _>>()?;
    pack_voice(bitrate, &frames.concat(), &lengths).map_err(|e| QxpError::from(qxp_core::CoreError::from(e)))
}

/// The frames of a received voice memo (a ready part).
#[uniffi::export]
pub fn voice_frames(memo: Vec<u8>) -> Result<VoiceFrames, QxpError> {
    let parsed = parse_voice(&memo).map_err(|e| QxpError::from(qxp_core::CoreError::from(e)))?;
    Ok(VoiceFrames { frames: parsed.frames().map(<[u8]>::to_vec).collect(), duration_ms: parsed.duration_ms() })
}

fn status(s: MediaState) -> MediaStatus {
    match s {
        MediaState::Uploading { done, total, .. } => MediaStatus::Uploading { done, total },
        MediaState::Remote => MediaStatus::Remote,
        MediaState::Scheduled => MediaStatus::Scheduled,
        MediaState::Downloading { done, total, .. } => MediaStatus::Downloading { done, total },
        MediaState::Checking { media, pieces } => MediaStatus::Checking { media: media.to_text(), pieces },
        MediaState::Ready { media, pieces, render } => MediaStatus::Ready {
            media: media.to_text(),
            pieces,
            inline: render.policy == RenderPolicy::InlineImage,
            voice: render.policy == RenderPolicy::VoiceMemo,
        },
        MediaState::Expired => MediaStatus::Expired,
        MediaState::Failed { failure } => MediaStatus::Failed { failure },
    }
}

fn media_id(text: &str) -> Result<MediaId, QxpError> {
    Ok(MediaId::from_text(text)?)
}

pub(crate) fn blob_change(b: qxp_core::model::MediaBlob) -> MediaBlobChange {
    MediaBlobChange { media: b.media.to_text(), piece: b.piece, bytes: b.bytes }
}

#[uniffi::export]
impl QxpClient {
    /// Sends a file. An image is stripped of its metadata (EXIF, GPS, XMP,
    /// ICC comments) here, before anything else sees it, and so is its
    /// preview; an image the stripper does not know is refused (`Invalid`)
    /// rather than sent with its metadata. `name` for kind `File` only.
    pub async fn send_attachment(
        &self,
        contact_id: String,
        kind: FileKind,
        mime: String,
        name: Option<String>,
        data: Vec<u8>,
        thumbnail: Option<Vec<u8>>,
    ) -> Result<String, QxpError> {
        let (data, thumbnail) = if kind == FileKind::Image {
            let clean = |b: &[u8]| strip_metadata(b).map_err(|_| QxpError::Invalid);
            (clean(&data)?, thumbnail.as_deref().map(clean).transpose()?)
        } else {
            (data, thumbnail)
        };
        self.call(move |s| {
            Box::pin(async move {
                let attachment = OutgoingAttachment { kind, mime, name, waveform: None };
                Ok(s.client.send_attachment(conversation(&contact_id)?, attachment, data, thumbnail)?.to_text())
            })
        })
        .await
    }

    /// Sends a voice memo made by [`pack_voice_memo`], with its waveform
    /// (1 to 64 amplitudes, 0-255).
    pub async fn send_voice(&self, contact_id: String, memo: Vec<u8>, waveform: Vec<u8>) -> Result<String, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let attachment = OutgoingAttachment { kind: FileKind::Voice, mime: "audio/ogg".into(), name: None, waveform: Some(waveform) };
                Ok(s.client.send_attachment(conversation(&contact_id)?, attachment, memo, None)?.to_text())
            })
        })
        .await
    }

    pub async fn attachment_status(&self, message: String) -> Result<AttachmentStatus, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let state = s.client.attachment_state(message_id(&message)?)?;
                Ok(AttachmentStatus { full: status(state.full), thumbnail: state.thumbnail.map(status) })
            })
        })
        .await
    }

    /// Fetches the file (or its preview) of a received attachment on the
    /// next syncs.
    pub async fn fetch_attachment(&self, message: String, thumbnail: bool) -> Result<(), QxpError> {
        let part = if thumbnail { MediaPart::Thumbnail } else { MediaPart::Full };
        self.call(move |s| Box::pin(async move { Ok(s.client.fetch_attachment(message_id(&message)?, part)?) })).await
    }

    pub async fn cancel_attachment(&self, message: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.cancel_attachment(message_id(&message)?)?) })).await
    }

    /// `blobs`: every blob of `media` in order, concatenated.
    pub async fn check_media(&self, media: String, blobs: Vec<u8>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.check_media(media_id(&media)?, &blobs)?) })).await
    }

    /// The plaintext of one piece of a cached file; `blob` is the vault
    /// blob of that piece (`None` while it streams and is still in memory).
    pub async fn open_media_piece(&self, media: String, piece: u32, blob: Option<Vec<u8>>) -> Result<Vec<u8>, QxpError> {
        self.call(move |s| {
            Box::pin(async move { Ok(s.client.open_media_piece(media_id(&media)?, piece, blob.as_deref())?.to_vec()) })
        })
        .await
    }
}
