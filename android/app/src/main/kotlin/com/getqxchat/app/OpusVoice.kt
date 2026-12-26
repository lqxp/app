package com.getqxchat.app

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import androidx.annotation.RequiresApi
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.core.rms
import com.getqxchat.ui.core.waveform
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RATE = 48_000
/** One Opus frame of a voice memo: 20 ms of mono 16-bit audio. */
private const val FRAME_SAMPLES = RATE / 50
private const val DEQUEUE_US = 10_000L
/** Opus's usual encoder delay at 48 kHz, as OpusHead carries it. */
private const val PRE_SKIP = 312
private const val SEEK_PREROLL_NS = 80_000_000L
/** A voice memo holds at most 15 minutes of 20 ms frames. */
private const val MAX_FRAMES = 45_000

/** Android 10 has the platform's Opus encoder and decoder. */
fun voiceSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/**
 * Microphone to Opus at a constant bitrate, through the platform's own
 * encoder (MediaCodec): the frames come out one by one, ready for a voice
 * memo, which refuses any frame larger than the bitrate allows. A
 * MediaRecorder writes an Ogg file in variable bitrate, which a memo
 * would refuse. [askMic] asks for RECORD_AUDIO when needed.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class OpusRecorder(private val askMic: suspend () -> Boolean) : VoiceRecorder {
    private var job: Job? = null
    private var frames = mutableListOf<ByteArray>()
    private var levels = mutableListOf<Double>()
    @Volatile
    private var stopping = false

    @SuppressLint("MissingPermission") // askMic checked it just before.
    override suspend fun start(kbps: Int): Boolean {
        if (job != null || !askMic()) return false
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, kbps * 1000)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
        }
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format) ?: return false
        val codec = MediaCodec.createByCodecName(name)
        val cbr = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_AUDIO_OPUS).encoderCapabilities
            ?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) == true
        if (!cbr) {
            codec.release()
            return false
        }
        val minBuffer = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, FRAME_SAMPLES * 4))
        if (mic.state != AudioRecord.STATE_INITIALIZED) {
            codec.release()
            mic.release()
            return false
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        mic.startRecording()
        frames = mutableListOf()
        levels = mutableListOf()
        stopping = false
        job = CoroutineScope(Dispatchers.IO).launch { encode(mic, codec) }
        return true
    }

    private fun CoroutineScope.encode(mic: AudioRecord, codec: MediaCodec) {
        val pcm = ShortArray(FRAME_SAMPLES)
        val info = MediaCodec.BufferInfo()
        var samples = 0L
        var ended = false
        try {
            while (isActive && !ended) {
                if (!stopping && frames.size < MAX_FRAMES) {
                    val read = mic.read(pcm, 0, pcm.size)
                    if (read > 0) {
                        levels += rms(pcm, read)
                        val index = codec.dequeueInputBuffer(DEQUEUE_US)
                        if (index >= 0) {
                            val input = checkNotNull(codec.getInputBuffer(index)).order(ByteOrder.LITTLE_ENDIAN)
                            input.clear()
                            input.asShortBuffer().put(pcm, 0, read)
                            codec.queueInputBuffer(index, 0, read * 2, samples * 1_000_000 / RATE, 0)
                            samples += read
                        }
                    }
                } else {
                    val index = codec.dequeueInputBuffer(DEQUEUE_US)
                    if (index >= 0) codec.queueInputBuffer(index, 0, 0, samples * 1_000_000 / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                val out = codec.dequeueOutputBuffer(info, DEQUEUE_US)
                if (out >= 0) {
                    // The first buffer is the codec's configuration (OpusHead), not a frame.
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        val buffer = checkNotNull(codec.getOutputBuffer(out))
                        frames += ByteArray(info.size).also { buffer.position(info.offset); buffer.get(it) }
                    }
                    ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(out, false)
                }
            }
        } finally {
            mic.stop()
            mic.release()
            codec.stop()
            codec.release()
        }
    }

    override suspend fun stop(): RecordedVoice? {
        val running = job ?: return null
        stopping = true
        running.join()
        job = null
        return frames.takeIf { it.isNotEmpty() }?.let { RecordedVoice(it.toList(), waveform(levels.toList())) }
    }

    override fun cancel() {
        job?.cancel()
        job = null
    }
}

/**
 * Plays a voice memo's Opus frames through the platform's decoder from a
 * given frame, at 1x, 1.5x or 2x (AudioTrack's playback speed keeps the
 * pitch), reporting the frame reached; cancelling pauses.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class OpusPlayer : VoicePlayer {
    override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = playOpus(frames, from, speed, progress)
}

@RequiresApi(Build.VERSION_CODES.Q)
private suspend fun playOpus(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, 1).apply {
        setByteBuffer("csd-0", opusHead())
        setByteBuffer("csd-1", ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(PRE_SKIP * 1_000_000_000L / RATE).also { it.flip() })
        setByteBuffer("csd-2", ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(SEEK_PREROLL_NS).also { it.flip() })
    }
    val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
        .setBufferSizeInBytes(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))
        .build()
    // Pitch stays at 1: at 1.5x and 2x the voice is faster, not higher.
    track.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f)
    codec.configure(format, null, null, 0)
    codec.start()
    track.play()
    val info = MediaCodec.BufferInfo()
    var next = from
    var reached = from
    var ended = false
    try {
        while (isActive && !ended) {
            val index = codec.dequeueInputBuffer(DEQUEUE_US)
            if (index >= 0) {
                if (next < frames.size) {
                    val frame = frames[next]
                    checkNotNull(codec.getInputBuffer(index)).apply { clear(); put(frame) }
                    codec.queueInputBuffer(index, 0, frame.size, next * 20_000L, 0)
                    next++
                } else {
                    codec.queueInputBuffer(index, 0, 0, next * 20_000L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
            }
            val out = codec.dequeueOutputBuffer(info, DEQUEUE_US)
            if (out >= 0) {
                val pcm = checkNotNull(codec.getOutputBuffer(out))
                pcm.position(info.offset)
                pcm.limit(info.offset + info.size)
                track.write(pcm, info.size, AudioTrack.WRITE_BLOCKING)
                if (info.size > 0) progress(++reached)
                ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(out, false)
            }
        }
    } finally {
        track.stop()
        track.release()
        codec.stop()
        codec.release()
    }
}

/** OpusHead of RFC 7845 §5.1: version 1, mono, the pre-skip, 48 kHz, no gain, mapping family 0. */
private fun opusHead(): ByteBuffer = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).apply {
    put("OpusHead".toByteArray(Charsets.US_ASCII))
    put(1)
    put(1)
    putShort(PRE_SKIP.toShort())
    putInt(RATE)
    putShort(0)
    put(0)
    flip()
}
