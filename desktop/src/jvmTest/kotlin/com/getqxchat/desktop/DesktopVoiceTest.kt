package com.getqxchat.desktop

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.core.VoiceEncoder
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import com.getqxchat.core.VoiceBitrate as FfiVoiceBitrate

/** A second of a 440 Hz tone, as Opus frames from the qxp-ffi encoder. */
private fun toneFrames(frames: Int = 50): List<ByteArray> = VoiceEncoder(FfiVoiceBitrate.KBPS16).use { e ->
    (0 until frames).map { f -> e.encode(List(960) { i -> (sin((f * 960 + i) * 440.0 * 2 * PI / 48_000) * 16_000).toInt().toShort() }) }
}

/** Collects what the player writes, in place of the speakers. */
private class Recorded : PcmSink {
    val samples: MutableList<Short> = Collections.synchronizedList(mutableListOf())
    override fun write(pcm: ShortArray) { samples += pcm.toList() }
    override fun drain() = Unit
    override fun close() = Unit
}

/** Feeds a tone, then ends, in place of the microphone. */
private class Tone(private var frames: Int) : PcmSource {
    override fun read(into: ShortArray): Int {
        if (frames-- <= 0) return -1
        for (i in into.indices) into[i] = (sin(i * 440.0 * 2 * PI / 48_000) * 12_000).toInt().toShort()
        return into.size
    }
    override fun close() { frames = 0 }
}

/** The desktop voice path on libopus: record, play, seek, speed. */
@OptIn(ExperimentalTestApi::class)
class DesktopVoiceTest {
    @Test
    fun thePlayerDecodesEveryFrameFromASeekPoint() = runBlocking {
        val out = Recorded()
        var reached = 0
        DesktopVoicePlayer { out }.play(toneFrames(), from = 10, speed = 1f) { reached = it }
        assertEquals(50, reached)
        // Seeking to frame 10 plays the 40 frames left, 20 ms each.
        assertEquals(40 * 960, out.samples.size)
        val rms = sqrt(out.samples.drop(4_800).sumOf { it.toDouble() * it } / (out.samples.size - 4_800))
        assertTrue("rms $rms", rms in 8_000.0..14_000.0)
    }

    @Test
    fun twiceAsFastKeepsThePitch() = runBlocking {
        val out = Recorded()
        DesktopVoicePlayer { out }.play(toneFrames(150), from = 0, speed = 2f) {}
        // Three seconds play in about one and a half...
        assertEquals(150 * 960 / 2.0, out.samples.size.toDouble(), 150 * 960 * 0.05)
        // ...and the 440 Hz tone stays at 440 Hz within 2 %.
        val mid = out.samples.subList(out.samples.size / 4, out.samples.size * 3 / 4)
        val hz = mid.zipWithNext().count { (a, b) -> a < 0 && b >= 0 } * 48_000.0 / mid.size
        assertEquals(440.0, hz, 8.8)
    }

    @Test
    fun theRecorderMakesFramesAMemoTakes() = runBlocking {
        val recorder = DesktopVoiceRecorder { Tone(25) }
        assertTrue(recorder.start(16))
        kotlinx.coroutines.delay(500)
        val voice = checkNotNull(recorder.stop())
        assertEquals(25, voice.frames.size)
        assertTrue(voice.frames.all { it.size in 1..40 })
        assertTrue(voice.waveform.isNotEmpty())
        // The frames pack into a memo as the core checks it.
        com.getqxchat.core.packVoiceMemo(FfiVoiceBitrate.KBPS16, voice.frames)
        Unit
    }

    @Test
    fun theDesktopPlayButtonIsLiveAndPlays() = runComposeUiTest {
        val out = Recorded()
        val features = DesktopFeatures.copy(voicePlayer = DesktopVoicePlayer { out })
        val frames = toneFrames()
        val memo = Message(MessageId("v"), false, null, 1_767_225_600_000, Delivery.Received, kind = MessageKind.Attachment(FileKind.Voice, 2_000, null, 1_000, ByteArray(8) { 120 }))
        val open = Conversation(Contact(ContactId("b"), "Bob", verified = false), listOf(memo), withheld = false, sending = false, attachments = mapOf(memo.id to AttachmentShown.Voice(frames, 1_000)))
        setContent {
            QxTheme(dark = false, strings = English) {
                CompositionLocalProvider(LocalPlatform provides features) {
                    Surface(Modifier.size(1000.dp, 800.dp)) { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
                }
            }
        }
        onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).performClick()
        waitUntil(timeoutMillis = 5_000) { out.samples.size >= 50 * 960 }
        waitForIdle()
        // At the end the memo rewinds and the button offers play again.
        onNodeWithContentDescription(English.account.play, useUnmergedTree = true).assertExists()
        onNodeWithText("0:00 / 0:01", useUnmergedTree = true).assertExists()
    }
}
