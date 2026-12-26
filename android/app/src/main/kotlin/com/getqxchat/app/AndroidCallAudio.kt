package com.getqxchat.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.getqxchat.ui.core.CALL_SOUND_SAMPLES
import com.getqxchat.ui.core.CallAudioDevice

private const val RATE = 48_000
/** Four frames of room each way: enough against scheduling jitter, little delay. */
private const val BUFFER_BYTES = CALL_SOUND_SAMPLES * 2 * 4

/**
 * The microphone and speaker of a call: the voice-communication
 * source, which turns on the platform's echo canceller, and a voice-call
 * track, with the device in communication mode while the call runs.
 */
class AndroidCallAudio private constructor(
    private val mic: AudioRecord,
    private val speaker: AudioTrack,
    private val audio: AudioManager,
) : CallAudioDevice {
    override fun read(into: ShortArray): Boolean {
        var got = 0
        while (got < into.size) {
            val n = mic.read(into, got, into.size - got)
            if (n <= 0) return false
            got += n
        }
        return true
    }

    override fun play(pcm: ShortArray) {
        speaker.write(pcm, 0, pcm.size)
    }

    override fun close() {
        mic.stop()
        mic.release()
        speaker.stop()
        speaker.release()
        audio.mode = AudioManager.MODE_NORMAL
    }

    companion object {
        /** Null without the RECORD_AUDIO permission or when the platform refuses either line. */
        @SuppressLint("MissingPermission") // Checked first.
        fun open(context: Context): AndroidCallAudio? {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
            val inMin = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(inMin, BUFFER_BYTES))
            if (mic.state != AudioRecord.STATE_INITIALIZED) {
                mic.release()
                return null
            }
            val outMin = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val speaker = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(outMin, BUFFER_BYTES))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (speaker.state != AudioTrack.STATE_INITIALIZED) {
                mic.release()
                speaker.release()
                return null
            }
            val audio = context.getSystemService(AudioManager::class.java)
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            mic.startRecording()
            speaker.play()
            return AndroidCallAudio(mic, speaker, audio)
        }
    }
}
