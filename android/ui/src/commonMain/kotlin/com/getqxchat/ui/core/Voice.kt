package com.getqxchat.ui.core

import kotlin.math.sqrt

/** Opus frames of a recording (48 kHz mono, 20 ms each) and its waveform summary. */
class RecordedVoice(val frames: List<ByteArray>, val waveform: ByteArray)

/**
 * The platform's voice recorder: Opus at a constant bitrate, the only
 * frames a voice memo takes (a frame over the bitrate is refused).
 */
interface VoiceRecorder {
    /** Starts recording; false when the microphone or the encoder is not available. */
    suspend fun start(kbps: Int): Boolean
    /** Stops and returns what was recorded; null when nothing was. */
    suspend fun stop(): RecordedVoice?
    fun cancel()
}

/**
 * Plays a voice memo's Opus frames from frame [from] at [speed] (1, 1.5
 * or 2), reporting the frame reached; returns at the end and stops when
 * cancelled (pause).
 */
interface VoicePlayer {
    suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit)
}

/** Samples of 20 ms of call sound, 48 kHz mono 16-bit. */
const val CALL_SOUND_SAMPLES = 960

/**
 * The sound of the connected call. Frames are encrypted end to end
 * in the core; a member's frames that do not verify never come out.
 */
interface CallSound {
    /** Sends 20 ms of our microphone; false once the call's media ended. */
    fun send(pcm: ShortArray): Boolean
    /** The next 20 ms of a member's voice, by its number in the call; null once the media ended. */
    suspend fun receive(): Pair<Int, ShortArray>?
    fun end()
}

/** The platform's microphone and speaker for one call, 48 kHz mono 16-bit, opened for voice communication. */
interface CallAudioDevice {
    /** Fills [into] with the next 20 ms of the microphone (blocking); false once closed or failed. */
    fun read(into: ShortArray): Boolean
    fun play(pcm: ShortArray)
    fun close()
}

/** What a held microphone press has become. */
enum class HoldGesture { None, Cancel, Lock }

/** Travel (dp) that cancels (towards the start edge) or locks (up) a held recording. */
const val CANCEL_DP = 96f
const val LOCK_DP = 72f
/** A press shorter than this is a tap: it starts a recording that waits for Send. */
const val TAP_MS = 350L
/** A held recording shorter than this was a slip and is not sent. */
const val MIN_VOICE_MS = 600

/** [dx] and [dy] in dp from where the press started, [dx] negative towards the start edge. */
fun holdGesture(dx: Float, dy: Float): HoldGesture {
    val left = if (-dx >= CANCEL_DP) -dx / CANCEL_DP else 0f
    val up = if (-dy >= LOCK_DP) -dy / LOCK_DP else 0f
    if (left == 0f && up == 0f) return HoldGesture.None
    return if (left >= up) HoldGesture.Cancel else HoldGesture.Lock
}

/** Each frame of a voice memo is 20 ms. */
const val VOICE_FRAME_MS = 20

/** Most amplitudes a voice memo's waveform carries. */
const val WAVEFORM_POINTS = 64

/**
 * The waveform of a recording from the loudness of its successive
 * stretches ([levels], any scale): at most [WAVEFORM_POINTS] values,
 * 0 to 255, the loudest stretch at 255.
 */
fun waveform(levels: List<Double>): ByteArray {
    if (levels.isEmpty()) return ByteArray(1)
    val points = minOf(WAVEFORM_POINTS, levels.size)
    val buckets = (0 until points).map { i ->
        val from = i * levels.size / points
        val to = maxOf(from + 1, (i + 1) * levels.size / points)
        levels.subList(from, to).max()
    }
    val top = buckets.max().takeIf { it > 0.0 } ?: 1.0
    return ByteArray(points) { (buckets[it] / top * 255).toInt().coerceIn(0, 255).toByte() }
}

/** Root mean square of 16-bit samples, the loudness [waveform] takes. */
fun rms(samples: ShortArray, count: Int = samples.size): Double {
    if (count == 0) return 0.0
    var sum = 0.0
    for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
    return sqrt(sum / count)
}
