package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PickedFile
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** The tray's picture, camera and file buttons hand what the platform picked to the right send. */
@OptIn(ExperimentalTestApi::class)
class ComposerTrayTest {
    private val bob = Contact(ContactId("b"), "Bob", verified = true)
    private val photo = byteArrayOf(1, 2, 3)
    private val doc = PickedFile("plan.pdf", "application/pdf", byteArrayOf(4, 5))

    @Test
    fun picturesCameraShotsAndFilesAreSent() = runComposeUiTest {
        val sent = mutableListOf<String>()
        val platform = PlatformFeatures(
            pickFile = { images -> if (images) PickedFile("a.jpg", "image/jpeg", photo) else doc },
            takePhoto = { photo },
        )
        val actions = ConversationActions(
            back = null, send = {}, verify = {}, dismissWithheld = {},
            sendImage = { sent += "image ${it.size}" }, sendFile = { sent += "file ${it.name}" },
        )
        setContent {
            QxTheme(dark = false, strings = English) {
                CompositionLocalProvider(LocalPlatform provides platform) {
                    Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(Conversation(bob, emptyList(), withheld = false, sending = false), actions) }
                }
            }
        }
        for (button in listOf(Tags.TrayPhoto, Tags.TrayCamera, Tags.TrayFile)) {
            onNodeWithTag(Tags.ComposerTray).performClick()
            onNodeWithTag(button).performClick()
            waitForIdle()
        }
        assertEquals(listOf("image 3", "image 3", "file plan.pdf"), sent)
    }
}

@OptIn(ExperimentalTestApi::class)
class VoiceComposerTest {
    @Test
    fun aTapRecordsTheNextSendsAtTheAccountBitrate() = runComposeUiTest {
        val started = mutableListOf<Int>()
        val recorder = object : com.getqxchat.ui.core.VoiceRecorder {
            override suspend fun start(kbps: Int): Boolean = true.also { started += kbps }
            override suspend fun stop() = com.getqxchat.ui.core.RecordedVoice(listOf(ByteArray(60)), byteArrayOf(9))
            override fun cancel() = Unit
        }
        val sent = mutableListOf<com.getqxchat.ui.core.RecordedVoice>()
        val actions = ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, sendVoice = { sent += it }, voiceKbps = 24)
        setContent {
            QxTheme(dark = false, strings = English) {
                CompositionLocalProvider(LocalPlatform provides PlatformFeatures(voiceRecorder = recorder)) {
                    Surface(Modifier.size(390.dp, 844.dp)) {
                        ConversationScreen(Conversation(Contact(ContactId("b"), "Bob", verified = true), emptyList(), withheld = false, sending = false), actions)
                    }
                }
            }
        }
        onNodeWithTag(Tags.SendButton).performClick()
        onNodeWithTag(Tags.Recording).assertExists()
        onNodeWithTag(Tags.SendButton).performClick()
        waitUntil(timeoutMillis = 5_000) { sent.size == 1 }
        onNodeWithTag(Tags.Recording).assertDoesNotExist()
        assertEquals(listOf(24), started)
        assertEquals(1, sent.single().frames.size)
    }

    private class Rig {
        val sent = mutableListOf<com.getqxchat.ui.core.RecordedVoice>()
        var cancelled = 0
        var started = 0
        val recorder = object : com.getqxchat.ui.core.VoiceRecorder {
            override suspend fun start(kbps: Int): Boolean {
                started++
                return true
            }
            // 40 frames: 800 ms, longer than a slip.
            override suspend fun stop() = com.getqxchat.ui.core.RecordedVoice(List(40) { ByteArray(40) }, byteArrayOf(9))
            override fun cancel() {
                cancelled++
            }
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.show(rig: Rig) {
        val actions = ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, sendVoice = { rig.sent += it })
        setContent {
            QxTheme(dark = false, strings = English) {
                CompositionLocalProvider(LocalPlatform provides PlatformFeatures(voiceRecorder = rig.recorder)) {
                    Surface(Modifier.size(390.dp, 844.dp)) {
                        ConversationScreen(Conversation(Contact(ContactId("b"), "Bob", verified = true), emptyList(), withheld = false, sending = false), actions)
                    }
                }
            }
        }
    }

    @Test
    fun aHeldPressShowsTheHintAndSendsOnRelease() = runComposeUiTest {
        val rig = Rig()
        show(rig)
        onNodeWithTag(Tags.SendButton).performTouchInput { down(center) }
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag(Tags.HoldHint).assertTextEquals(English.account.slideHint)
        onNodeWithTag(Tags.SendButton).performTouchInput { up() }
        waitUntil(timeoutMillis = 5_000) { rig.sent.size == 1 }
        assertEquals(1, rig.sent.size)
        onNodeWithTag(Tags.HoldHint).assertDoesNotExist()
        onNodeWithTag(Tags.Recording).assertDoesNotExist()
    }

    @Test
    fun slidingToTheStartEdgeCancels() = runComposeUiTest {
        val rig = Rig()
        show(rig)
        onNodeWithTag(Tags.SendButton).performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-120.dp.toPx(), 0f))
        }
        onNodeWithTag(Tags.HoldHint).assertTextEquals(English.account.releaseToCancel)
        onNodeWithTag(Tags.SendButton).performTouchInput { up() }
        waitUntil(timeoutMillis = 5_000) { rig.cancelled == 1 }
        assertEquals(0, rig.sent.size)
        assertEquals(1, rig.cancelled)
    }

    @Test
    fun slidingUpLocksAndTheNextPressSends() = runComposeUiTest {
        val rig = Rig()
        show(rig)
        onNodeWithTag(Tags.SendButton).performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, -100.dp.toPx()))
            up()
        }
        assertEquals(1, rig.started)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag(Tags.Recording).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(Tags.Recording).assertExists()
        assertEquals(0, rig.sent.size)
        onNodeWithTag(Tags.SendButton).performClick()
        waitUntil(timeoutMillis = 5_000) { rig.sent.size == 1 }
        assertEquals(1, rig.sent.size)
    }
}

class HoldGestureTest {
    @Test
    fun theLongerTravelWinsAndShortMovesDoNothing() {
        assertEquals(com.getqxchat.ui.core.HoldGesture.None, com.getqxchat.ui.core.holdGesture(-95f, -71f))
        assertEquals(com.getqxchat.ui.core.HoldGesture.Cancel, com.getqxchat.ui.core.holdGesture(-96f, 0f))
        assertEquals(com.getqxchat.ui.core.HoldGesture.Lock, com.getqxchat.ui.core.holdGesture(0f, -72f))
        assertEquals(com.getqxchat.ui.core.HoldGesture.Lock, com.getqxchat.ui.core.holdGesture(-100f, -90f))
        assertEquals(com.getqxchat.ui.core.HoldGesture.None, com.getqxchat.ui.core.holdGesture(200f, 200f))
    }
}

class FileNameTest {
    @Test
    fun longNamesKeepTheirExtensionAndDropDirectories() {
        assertEquals("plan.pdf", com.getqxchat.ui.core.fileName("/sdcard/Download/plan.pdf"))
        val long = "é".repeat(200) + ".jpeg"
        val cut = com.getqxchat.ui.core.fileName(long)
        assertEquals(true, cut.endsWith(".jpeg"))
        assertEquals(true, cut.encodeToByteArray().size <= 128)
    }
}
