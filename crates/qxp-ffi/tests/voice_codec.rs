//! The desktop voice path: PCM through the CBR encoder, packed as a memo,
//! parsed back and decoded, as the desktop recorder and player use it.
#![allow(clippy::unwrap_used)]

use qxp_core::model::VoiceBitrate;
use qxp_ffi::{pack_voice_memo, voice_frames, VoiceDecoder, VoiceEncoder, VoiceStretch, VOICE_FRAME_SAMPLES};

/// A second of a 440 Hz tone at about half scale.
fn tone(frames: usize) -> Vec<i16> {
    (0..frames * VOICE_FRAME_SAMPLES as usize)
        .map(|i| ((i as f64 * 440.0 * std::f64::consts::TAU / 48_000.0).sin() * 16_000.0) as i16)
        .collect()
}

fn rms(pcm: &[i16]) -> f64 {
    (pcm.iter().map(|&s| f64::from(s).powi(2)).sum::<f64>() / pcm.len() as f64).sqrt()
}

#[test]
fn a_memo_survives_encode_pack_parse_decode() {
    for (bitrate, slot) in [(VoiceBitrate::Kbps16, 40), (VoiceBitrate::Kbps24, 60)] {
        let pcm = tone(50);
        let encoder = VoiceEncoder::new(bitrate).unwrap();
        let frames: Vec<Vec<u8>> = pcm.chunks(VOICE_FRAME_SAMPLES as usize).map(|f| encoder.encode(f.to_vec()).unwrap()).collect();
        assert_eq!(frames.len(), 50);
        // Constant bitrate: no frame is larger than its slot in the memo.
        assert!(frames.iter().all(|f| !f.is_empty() && f.len() <= slot), "{bitrate:?}");

        let memo = pack_voice_memo(bitrate, frames).unwrap();
        let parsed = voice_frames(memo).unwrap();
        assert_eq!(parsed.duration_ms, 1_000);

        let decoder = VoiceDecoder::new().unwrap();
        let out: Vec<i16> = parsed.frames.into_iter().flat_map(|f| decoder.decode(f).unwrap()).collect();
        assert_eq!(out.len(), pcm.len());
        // The codec delays and reshapes the wave; its energy survives.
        let (a, b) = (rms(&pcm), rms(&out[4_800..]));
        assert!((b / a - 1.0).abs() < 0.3, "{bitrate:?}: rms {a} in, {b} out");
    }
}

#[test]
fn a_frame_of_the_wrong_size_is_refused() {
    let encoder = VoiceEncoder::new(VoiceBitrate::Kbps16).unwrap();
    assert!(encoder.encode(vec![0; 100]).is_err());
    assert!(VoiceDecoder::new().unwrap().decode(vec![]).is_err());
}

/// Frequency from the rising zero crossings of a steady stretch.
fn frequency(pcm: &[i16]) -> f64 {
    let rising = pcm.windows(2).filter(|w| w[0] < 0 && w[1] >= 0).count();
    rising as f64 * 48_000.0 / pcm.len() as f64
}

#[test]
fn faster_playback_keeps_the_pitch() {
    for speed in [1.5f32, 2.0] {
        let pcm = tone(150); // three seconds
        let stretch = VoiceStretch::new(speed).unwrap();
        let mut out: Vec<i16> = pcm.chunks(VOICE_FRAME_SAMPLES as usize).flat_map(|f| stretch.process(f.to_vec()).unwrap()).collect();
        out.extend(stretch.flush().unwrap());
        // Shorter by the speed (within the stretcher's latency)...
        let expected = pcm.len() as f64 / f64::from(speed);
        assert!((out.len() as f64 - expected).abs() < 0.05 * expected, "{speed}x: {} samples, {expected} expected", out.len());
        // ...at the same pitch: 440 Hz within 2 %, measured past the start-up.
        let f = frequency(&out[out.len() / 4..out.len() * 3 / 4]);
        assert!((f / 440.0 - 1.0).abs() < 0.02, "{speed}x plays at {f} Hz");
    }
}

#[test]
fn a_speed_outside_one_to_two_is_refused() {
    assert!(VoiceStretch::new(0.5).is_err());
    assert!(VoiceStretch::new(3.0).is_err());
}
