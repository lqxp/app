package com.getqxchat.desktop

import com.getqxchat.core.QxpException
import com.getqxchat.core.VoiceDecoder
import com.getqxchat.core.VoiceEncoder
import com.getqxchat.ui.core.CallAudioDevice
import com.getqxchat.core.VoiceStretch
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.core.rms
import com.getqxchat.ui.core.waveform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine
import com.getqxchat.core.VoiceBitrate as FfiVoiceBitrate

private const val RATE = 48_000f
/** One Opus frame of a voice memo: 20 ms of mono 16-bit audio. */
private const val FRAME_SAMPLES = 960
/** A voice memo holds at most 15 minutes of 20 ms frames. */
private const val MAX_FRAMES = 45_000
/** Frames decoded silently before a seek point, so Opus has its history back. */
private const val PREROLL = 4

/** Where decoded audio goes: the speakers in the app, a list in tests. */
interface PcmSink {
    fun write(pcm: ShortArray)
    /** Waits until what was written has played. */
    fun drain()
    fun close()
}

/** Where recorded audio comes from: the microphone in the app. */
interface PcmSource {
    /** Fills [into]; the count read, or -1 once closed. */
    fun read(into: ShortArray): Int
    fun close()
}

private fun format(rate: Float) = AudioFormat(rate, 16, 1, true, false)

private class SpeakerSink(rate: Float) : PcmSink {
    private val line: SourceDataLine = AudioSystem.getSourceDataLine(format(rate)).apply { open(format(rate)); start() }
    private var bytes = ByteArray(FRAME_SAMPLES * 2)

    override fun write(pcm: ShortArray) {
        if (bytes.size < pcm.size * 2) bytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            bytes[2 * i] = pcm[i].toInt().toByte()
            bytes[2 * i + 1] = (pcm[i].toInt() shr 8).toByte()
        }
        line.write(bytes, 0, pcm.size * 2)
    }

    override fun drain() = line.drain()

    override fun close() = line.close()
}

private class MicSource : PcmSource {
    private val line: TargetDataLine = AudioSystem.getTargetDataLine(format(RATE)).apply { open(format(RATE)); start() }
    private val bytes = ByteArray(FRAME_SAMPLES * 2)

    override fun read(into: ShortArray): Int {
        if (!line.isOpen) return -1
        var got = 0
        val want = into.size * 2
        while (got < want) {
            val n = line.read(bytes, got, want - got)
            if (n <= 0) return -1
            got += n
        }
        for (i in into.indices) into[i] = ((bytes[2 * i].toInt() and 0xff) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
        return into.size
    }

    override fun close() = line.close()
}

/** The microphone and speakers of a call, 48 kHz mono 16-bit. */
class DesktopCallAudio(private val mic: PcmSource, private val speaker: PcmSink) : CallAudioDevice {
    override fun read(into: ShortArray): Boolean = mic.read(into) == into.size

    override fun play(pcm: ShortArray) = speaker.write(pcm)

    override fun close() {
        mic.close()
        speaker.close()
    }

    companion object {
        /** Null when the system has no microphone or speaker line. */
        fun open(): DesktopCallAudio? {
            val mic = try { MicSource() } catch (_: Exception) { return null }
            return try {
                DesktopCallAudio(mic, SpeakerSink(RATE))
            } catch (_: Exception) {
                mic.close()
                null
            }
        }
    }
}

/**
 * Plays a memo's Opus frames through libopus (qxp-ffi) from frame [from].
 * At 1.5x and 2x the samples go through qxp-ffi's time stretch, so the
 * voice is faster at the same pitch.
 */
class DesktopVoicePlayer(private val sink: () -> PcmSink = { SpeakerSink(RATE) }) : VoicePlayer {
    override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val out = runCatching { sink() }.getOrNull() ?: return@withContext
        val stretch = if (speed > 1f) VoiceStretch(speed) else null
        try {
            VoiceDecoder().use { decoder ->
                for (i in maxOf(0, from - PREROLL) until from) decode(decoder, frames[i])
                for (i in from until frames.size) {
                    ensureActive()
                    val pcm = decode(decoder, frames[i])
                    out.write(stretch?.process(pcm.toList())?.toShortArray() ?: pcm)
                    progress(i + 1)
                }
                stretch?.let { out.write(it.flush().toShortArray()) }
                out.drain()
            }
        } finally {
            stretch?.close()
            out.close()
        }
    }

    // A frame that does not decode plays as silence: the memo goes on.
    private fun decode(decoder: VoiceDecoder, frame: ByteArray): ShortArray = try {
        decoder.decode(frame).toShortArray()
    } catch (_: QxpException) {
        ShortArray(FRAME_SAMPLES)
    }
}

/** Microphone to Opus at a constant bitrate through libopus (qxp-ffi), 20 ms at a time. */
class DesktopVoiceRecorder(private val source: () -> PcmSource = ::MicSource) : VoiceRecorder {
    private var job: Job? = null
    private var input: PcmSource? = null
    private val frames = mutableListOf<ByteArray>()
    private val levels = mutableListOf<Double>()

    override suspend fun start(kbps: Int): Boolean {
        if (job != null) return false
        val mic = runCatching { source() }.getOrNull() ?: return false
        val encoder = VoiceEncoder(if (kbps >= 24) FfiVoiceBitrate.KBPS24 else FfiVoiceBitrate.KBPS16)
        frames.clear()
        levels.clear()
        input = mic
        job = CoroutineScope(Dispatchers.IO).launch {
            val pcm = ShortArray(FRAME_SAMPLES)
            try {
                while (isActive && frames.size < MAX_FRAMES && mic.read(pcm) == FRAME_SAMPLES) {
                    levels += rms(pcm)
                    frames += encoder.encode(pcm.toList())
                }
            } finally {
                encoder.close()
            }
        }
        return true
    }

    override suspend fun stop(): RecordedVoice? {
        val running = job ?: return null
        input?.close()
        running.join()
        job = null
        input = null
        return frames.takeIf { it.isNotEmpty() }?.let { RecordedVoice(it.toList(), waveform(levels.toList())) }
    }

    override fun cancel() {
        input?.close()
        job?.cancel()
        job = null
        input = null
    }
}
