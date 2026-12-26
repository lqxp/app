package com.getqxchat.ui

import com.getqxchat.ui.core.WAVEFORM_POINTS
import com.getqxchat.ui.core.rms
import com.getqxchat.ui.core.waveform
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTest {
    @Test
    fun theWaveformHasAtMost64PointsScaledToTheLoudest() {
        val long = waveform(List(1000) { if (it in 500..520) 900.0 else 30.0 })
        assertEquals(WAVEFORM_POINTS, long.size)
        assertEquals(255, long.maxOf { it.toInt() and 0xFF })
        assertEquals(3, waveform(listOf(1.0, 2.0, 4.0)).size)
        assertEquals(listOf(63, 127, 255), waveform(listOf(1.0, 2.0, 4.0)).map { it.toInt() and 0xFF })
        assertEquals(1, waveform(emptyList()).size)
        assertEquals(0, waveform(listOf(0.0, 0.0)).maxOf { it.toInt() })
    }

    @Test
    fun loudnessIsTheRootMeanSquare() {
        assertEquals(1000.0, rms(shortArrayOf(1000, -1000, 1000, -1000)), 0.001)
        assertEquals(0.0, rms(ShortArray(0)), 0.0)
    }
}

class PlayNextTest {
    @Test
    fun theNextMemoPlaysWhenOneEnds() {
        val played = mutableListOf<String>()
        val player = object : com.getqxchat.ui.core.VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) {
                played += String(frames.single())
            }
        }
        val memo = { name: String -> com.getqxchat.ui.core.AttachmentShown.Voice(listOf(name.toByteArray()), 20) }
        val ids = listOf("a", "b", "c").map { com.getqxchat.ui.core.MessageId(it) }
        kotlinx.coroutines.runBlocking {
            val playback = com.getqxchat.ui.screens.VoicePlayback(this)
            playback.next = { id -> ids.getOrNull(ids.indexOf(id) + 1)?.let { it to memo(it.raw) } }
            playback.toggle(ids[1], memo("b"), player)
        }
        assertEquals(listOf("b", "c"), played)
    }
}
