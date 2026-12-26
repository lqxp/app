package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.FileVault
import com.getqxchat.core.Network
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

private val zoe = Contact(ContactId("z"), "Zoé", verified = true)

/** A signed-in account with one contact, over the real core offline. */
private class Caller(private val core: Core, private val rung: AtomicInteger) : Core by core {
    override suspend fun signedIn() = true
    override suspend fun loginName() = "alice"
    override suspend fun displayName() = "Alice"
    override suspend fun recoveryRequired() = false
    override suspend fun contacts() = listOf(zoe)
    override suspend fun startCall(contact: ContactId, video: Boolean): CallId {
        rung.incrementAndGet()
        return CallId("c")
    }
}

/** A refused microphone is said before anything rings, with the way to the setting. */
@OptIn(ExperimentalTestApi::class)
class MicDeniedTest {
    private val rung = AtomicInteger()

    private fun call(mic: Boolean, start: (AppModel<*>) -> Unit = { it.openConversation(zoe.id); it.startCall(CallKind.Voice); it.placeCall() }) = runBlocking {
        val dir = Files.createTempDirectory("qxp-mic").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val config = File(requireNotNull(System.getProperty("qxp.testConfig"))).readBytes()
        val model = AppModel(FileVault(dir, null), { Caller(it.openCore(config, Network.Offline), rung) }, scope, askCallMic = { mic })
        try {
            withTimeout(60.seconds) {
                model.state.first { it is Phase.CreateVault }
                model.createVault(Secret.of("a passphrase of 2026 for tests"), Secret.of("a passphrase of 2026 for tests"))
                model.state.first { it is Phase.Chats && it.contacts.isNotEmpty() }
                start(model)
                (model.state.first { val c = (it as? Phase.Chats)?.call; c != null && (c.micRefused || c.id != null) } as Phase.Chats).call!!
            }
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    @Test
    fun aRefusedMicrophoneRingsNobody() {
        val c = call(mic = false)
        assertEquals("nobody was rung", 0, rung.get())
        assertEquals(CallStage.PreJoin, c.stage)
    }

    @Test
    fun anAllowedMicrophoneRings() {
        call(mic = true)
        assertEquals(1, rung.get())
    }

    @Test
    fun aVoiceCallFromTheHistoryStartsAtOnce() {
        val c = call(mic = true) { it.callBack(zoe.id, CallKind.Voice, atOnce = true) }
        assertEquals(1, rung.get())
        assertEquals(CallStage.Outgoing, c.stage)
    }

    /** The page before a call is for the first one only. */
    @Test
    fun onceAWayWasChosenThePhoneSignCallsAtOnce() {
        call(mic = true) { model ->
            fun now() = (model.state.value as Phase.Chats).call
            fun until(done: () -> Boolean) = runBlocking { withTimeout(30.seconds) { model.state.first { done() } } }
            model.openConversation(zoe.id)
            model.startCall(CallKind.Voice)
            assertEquals(CallStage.PreJoin, now()?.stage)
            assertEquals("nothing rings before the page is answered", 0, rung.get())
            model.placeCall()
            until { now()?.id != null }
            // The core fixes the waiting room when a call starts: a switch turned during one holds for the next.
            model.setWaitingRoom(true)
            model.hangUp()
            model.startCall(CallKind.Voice)
            assertEquals(true, now()?.waitingRoom)
            until { rung.get() == 2 }
        }
    }

    @Test
    fun aRefusedVoiceMessageSaysSoAndOpensTheSetting() = runComposeUiTest {
        var opened = 0
        val recorder = object : VoiceRecorder {
            override suspend fun start(kbps: Int) = false
            override suspend fun stop() = null
            override fun cancel() = Unit
        }
        setContent {
            QxTheme(dark = false, strings = English) {
                CompositionLocalProvider(LocalPlatform provides PlatformFeatures(voiceRecorder = recorder, micAllowed = { false }, openAppSettings = { opened++ })) {
                    Surface(Modifier.size(390.dp, 844.dp)) {
                        ConversationScreen(Conversation(zoe, emptyList(), withheld = false, sending = false), ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, sendVoice = {}))
                    }
                }
            }
        }
        onNodeWithTag(Tags.SendButton).performClick()
        waitForIdle()
        onNodeWithText(English.account.micDenied).assertExists()
        onNodeWithTag(Tags.OpenSettings).performClick()
        waitForIdle()
        assertEquals(1, opened)
    }
}
