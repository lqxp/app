//! Opus for the desktop voice memos: a constant-bitrate encoder
//! whose frames fit the memo container (`pack_voice_memo`), and a decoder
//! for its frames. 48 kHz mono, 20 ms frames, as Android's MediaCodec path.

use std::sync::Mutex;

use opus::{Application, Bitrate, Channels, Decoder, Encoder};
use qxp_core::attachment::{frame_len, VOICE_FRAME_US, VOICE_SAMPLE_RATE};
use qxp_core::model::VoiceBitrate;

use crate::QxpError;

/// Samples in one 20 ms frame at 48 kHz mono.
pub const VOICE_FRAME_SAMPLES: u32 = VOICE_SAMPLE_RATE / 1_000 * (VOICE_FRAME_US / 1_000);

fn codec(_: opus::Error) -> QxpError {
    QxpError::Invalid
}

/// Encodes 20 ms of PCM at a time, in constant bitrate.
#[derive(uniffi::Object)]
pub struct VoiceEncoder {
    inner: Mutex<Encoder>,
    max: usize,
}

#[uniffi::export]
impl VoiceEncoder {
    #[uniffi::constructor]
    pub fn new(bitrate: VoiceBitrate) -> Result<Self, QxpError> {
        let mut e = Encoder::new(VOICE_SAMPLE_RATE, Channels::Mono, Application::Voip).map_err(codec)?;
        let bps = i32::try_from(bitrate.bits_per_second()).map_err(|_| QxpError::Invalid)?;
        e.set_bitrate(Bitrate::Bits(bps)).map_err(codec)?;
        e.set_vbr(false).map_err(codec)?;
        Ok(Self { inner: Mutex::new(e), max: frame_len(bitrate) })
    }

    /// One frame of exactly [`VOICE_FRAME_SAMPLES`] samples; `Invalid` otherwise.
    pub fn encode(&self, pcm: Vec<i16>) -> Result<Vec<u8>, QxpError> {
        if pcm.len() != VOICE_FRAME_SAMPLES as usize {
            return Err(QxpError::Invalid);
        }
        let mut e = self.inner.lock().map_err(|_| QxpError::Invalid)?;
        e.encode_vec(&pcm, self.max).map_err(codec)
    }
}

/// Decodes the frames of one memo, in order.
#[derive(uniffi::Object)]
pub struct VoiceDecoder {
    inner: Mutex<Decoder>,
}

#[uniffi::export]
impl VoiceDecoder {
    #[uniffi::constructor]
    pub fn new() -> Result<Self, QxpError> {
        Ok(Self { inner: Mutex::new(Decoder::new(VOICE_SAMPLE_RATE, Channels::Mono).map_err(codec)?) })
    }

    /// The [`VOICE_FRAME_SAMPLES`] samples of one frame; `Invalid` for an
    /// empty or corrupt frame.
    pub fn decode(&self, frame: Vec<u8>) -> Result<Vec<i16>, QxpError> {
        if frame.is_empty() {
            return Err(QxpError::Invalid);
        }
        let mut d = self.inner.lock().map_err(|_| QxpError::Invalid)?;
        let mut out = vec![0i16; VOICE_FRAME_SAMPLES as usize];
        let n = d.decode(&frame, &mut out, false).map_err(codec)?;
        out.truncate(n);
        Ok(out)
    }

    /// Starts over, for a seek: the next frame decodes without the past.
    pub fn reset(&self) -> Result<(), QxpError> {
        self.inner.lock().map_err(|_| QxpError::Invalid)?.reset_state().map_err(codec)
    }
}

/// Plays a memo faster at the same pitch (1.5x and 2x), through
/// Signalsmith Stretch (MIT). Only the desktop needs it: Android's
/// AudioTrack keeps the pitch itself, and there `new` is `Invalid`.
#[derive(uniffi::Object)]
pub struct VoiceStretch {
    #[cfg(not(target_os = "android"))]
    inner: Mutex<Stretcher>,
}

#[cfg(not(target_os = "android"))]
struct Stretcher {
    stretch: signalsmith_stretch::Stretch,
    speed: f64,
    /// Output samples owed to the next call, so rounding never drifts.
    owed: f64,
}

#[cfg(not(target_os = "android"))]
fn to_f32(pcm: &[i16]) -> Vec<f32> {
    pcm.iter().map(|&s| f32::from(s) / 32_768.0).collect()
}

#[cfg(not(target_os = "android"))]
fn to_i16(out: &[f32]) -> Vec<i16> {
    // The float is clamped to the i16 range first, so the cast cannot wrap.
    #[allow(clippy::cast_possible_truncation)]
    out.iter().map(|&s| (s * 32_768.0).round().clamp(-32_768.0, 32_767.0) as i16).collect()
}

#[uniffi::export]
impl VoiceStretch {
    /// `Invalid` outside 1x to 2x.
    #[uniffi::constructor]
    pub fn new(speed: f32) -> Result<Self, QxpError> {
        if !(1.0..=2.0).contains(&speed) {
            return Err(QxpError::Invalid);
        }
        #[cfg(not(target_os = "android"))]
        {
            let stretch = signalsmith_stretch::Stretch::preset_default(1, VOICE_SAMPLE_RATE);
            Ok(Self { inner: Mutex::new(Stretcher { stretch, speed: f64::from(speed), owed: 0.0 }) })
        }
        #[cfg(target_os = "android")]
        Err(QxpError::Invalid)
    }

    /// The samples of `pcm` played at the speed: about `len / speed` of them.
    pub fn process(&self, pcm: Vec<i16>) -> Result<Vec<i16>, QxpError> {
        #[cfg(not(target_os = "android"))]
        {
            let mut s = self.inner.lock().map_err(|_| QxpError::Invalid)?;
            let due = s.owed + pcm.len() as f64 / s.speed;
            // `due` is a few thousand samples at most: no truncation.
            #[allow(clippy::cast_possible_truncation, clippy::cast_sign_loss)]
            let n = due.floor() as usize;
            s.owed = due - n as f64;
            let mut out = vec![0f32; n];
            s.stretch.process(to_f32(&pcm), &mut out);
            Ok(to_i16(&out))
        }
        #[cfg(target_os = "android")]
        {
            let _ = pcm;
            Err(QxpError::Invalid)
        }
    }

    /// What the stretcher still holds, at the end of a memo.
    pub fn flush(&self) -> Result<Vec<i16>, QxpError> {
        #[cfg(not(target_os = "android"))]
        {
            let mut s = self.inner.lock().map_err(|_| QxpError::Invalid)?;
            let mut out = vec![0f32; s.stretch.output_latency()];
            s.stretch.flush(&mut out);
            Ok(to_i16(&out))
        }
        #[cfg(target_os = "android")]
        Err(QxpError::Invalid)
    }
}
