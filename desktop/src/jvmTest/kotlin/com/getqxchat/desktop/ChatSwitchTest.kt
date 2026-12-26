package com.getqxchat.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.getqxchat.ui.QxChatContent
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.Safety
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PickedFile
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val choir = climbing.copy(id = ContactId("choir"), displayName = "Choir")

/** Notes what reaches the account, and for which chat; nothing does once it is closed. */
private class NotedCore : Core by SampleCore() {
    val done = CopyOnWriteArrayList<String>()
    /** Holds back texts and deletions until completed. */
    @Volatile var gate: CompletableDeferred<Unit>? = null
    @Volatile var refuse = false
    @Volatile private var closed = false

    private suspend fun note(what: String) {
        gate?.await()
        if (closed || refuse) throw CoreFailure.Network
        done += what
    }

    override suspend fun groups() = listOf(climbing, choir)
    override suspend fun sendText(contact: ContactId, text: String) = MessageId("sent").also { note("${contact.raw}: $text") }
    override suspend fun sendFile(contact: ContactId, name: String, mime: String, bytes: ByteArray) = MessageId("file").also { note("${contact.raw}: $name") }
    override suspend fun sendVoice(contact: ContactId, voice: RecordedVoice, kbps: Int) = MessageId("voice").also { note("${contact.raw}: voice") }
    override suspend fun edit(contact: ContactId, message: MessageId, text: String) = note("${contact.raw}: $text")
    /** The contact's key now; what was compared under another one is refused. */
    @Volatile var key = "k1"
    override suspend fun safety(contact: ContactId) = Safety(key, "$key ".repeat(20).trim(), null, key)
    override suspend fun setVerified(contact: ContactId, key: String?) { if (key != this.key) throw CoreFailure.Conflict else done += "${contact.raw}: verified $key" }
    override suspend fun deleteLocal(contact: ContactId, messages: List<MessageId>) = messages.size.also { note("${contact.raw}: deleted ${messages.single().raw}") }
    override fun close() { closed = true }
}

/** The whole app in a wide window, where the next chat opens in the same pane. */
@OptIn(ExperimentalTestApi::class)
class ChatSwitchTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val cores = CopyOnWriteArrayList<NotedCore>()
    private val model = AppModel(OpenVault(), { NotedCore().also { cores += it } }, scope)

    @After
    fun stop() = scope.cancel()

    private fun ComposeUiTest.app(platform: PlatformFeatures = PlatformFeatures()) {
        setContent {
            val phase by model.state.collectAsState()
            QxTheme(dark = true, strings = English) {
                CompositionLocalProvider(LocalPlatform provides platform) { QxChatContent(phase, model) }
            }
        }
        unlock()
    }

    private fun ComposeUiTest.unlock() {
        waitUntil(timeoutMillis = 10_000) { model.state.value is Phase.Locked }
        model.unlock(Secret.of("passphrase"))
        waitUntil(timeoutMillis = 10_000) { model.state.value is Phase.Chats }
    }

    private fun ComposeUiTest.open(chat: Contact) {
        model.openConversation(chat.id)
        waitUntil(timeoutMillis = 10_000) { (model.state.value as? Phase.Chats)?.open?.contact?.id == chat.id }
        waitForIdle()
        onNodeWithTag(Tags.MessageField).assertExists()
    }

    /** What reached the account, once something did or two seconds passed. */
    private fun ComposeUiTest.done(core: NotedCore = cores.first()): List<String> {
        val end = System.nanoTime() + 2_000_000_000
        while (core.done.isEmpty() && System.nanoTime() < end) {
            waitForIdle()
            Thread.sleep(20)
        }
        return core.done.toList()
    }

    @Test
    fun aDraftWaitsInItsChatUntilTheAppLocks() = runComposeUiTest {
        app()
        open(alice)
        onNodeWithTag(Tags.MessageField).performTextInput("only for Alice")
        open(frank)
        onAllNodesWithText("only for Alice").assertCountEquals(0)
        onNodeWithTag(Tags.MessageField).performTextInput("only for Frank")
        open(alice)
        onAllNodesWithText("only for Frank").assertCountEquals(0)
        onAllNodesWithText("only for Alice").assertCountEquals(1)
        model.lock()
        unlock()
        open(alice)
        onAllNodesWithText("only for Alice").assertCountEquals(0)
    }

    @Test
    fun aRefusedTextComesBackToTheChatItWasTypedIn() = runComposeUiTest {
        app()
        open(alice)
        val gate = CompletableDeferred<Unit>()
        cores.first().gate = gate
        cores.first().refuse = true
        onNodeWithTag(Tags.MessageField).performTextInput("only for Alice")
        onNodeWithTag(Tags.SendButton).performClick()
        waitForIdle()
        open(frank)
        gate.complete(Unit)
        waitUntil(timeoutMillis = 10_000) { (model.state.value as Phase.Chats).problem != null }
        waitForIdle()
        onAllNodesWithText("only for Alice").assertCountEquals(0)
        open(alice)
        onAllNodesWithText("only for Alice").assertCountEquals(1)
    }

    @Test
    fun aFileReadAfterLeavingGoesToTheChatItWasPickedIn() = runComposeUiTest {
        val read = CompletableDeferred<Unit>()
        app(PlatformFeatures(pickFile = { read.await(); PickedFile("notes.txt", "text/plain", ByteArray(4)) }))
        open(alice)
        onNodeWithTag(Tags.ComposerTray).performClick()
        onNodeWithTag(Tags.TrayFile).performClick()
        waitForIdle()
        open(frank)
        read.complete(Unit)
        assertEquals(listOf("alice: notes.txt"), done())
    }

    @Test
    fun aVoiceNoteStillClosingGoesToTheChatItWasSentIn() = runComposeUiTest {
        val closed = CompletableDeferred<Unit>()
        app(PlatformFeatures(voiceRecorder = object : VoiceRecorder {
            override suspend fun start(kbps: Int) = true
            override suspend fun stop(): RecordedVoice? { closed.await(); return RecordedVoice(List(100) { ByteArray(40) }, ByteArray(64)) }
            override fun cancel() = Unit
        }))
        open(alice)
        onNodeWithTag(Tags.SendButton).performClick()
        waitForIdle()
        onNodeWithTag(Tags.CancelRecording).assertExists()
        onNodeWithTag(Tags.SendButton).performClick()
        waitForIdle()
        open(frank)
        closed.complete(Unit)
        assertEquals(listOf("alice: voice"), done())
    }

    /** The undo bar is still open when the app locks: the message goes before the account closes. */
    @Test
    fun aMessageDeletedForMeStaysDeletedWhenTheAppLocks() = runComposeUiTest {
        app()
        open(bob)
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Bringing the tickets").fetchSemanticsNodes().size == 1 }
        onNodeWithText("Bringing the tickets").performTouchInput { longClick() }
        onNodeWithTag(Tags.DeleteAction).performClick()
        onNodeWithTag(ActsTags.deleteForMe).performClick()
        onAllNodesWithTag(ActsTags.undo).assertCountEquals(1)
        assertTrue("the undo bar is still open", cores.first().done.isEmpty())
        model.lock()
        waitUntil(timeoutMillis = 10_000) { model.state.value is Phase.Locked }
        assertEquals(listOf("bob: deleted 3"), done())
    }

    /** Work that never ends delays the lock, it does not prevent it; the chats are hidden meanwhile. */
    @Test
    fun aLockDoesNotWaitForeverForWhatIsBeingSent() = runComposeUiTest {
        app()
        open(alice)
        cores.first().gate = CompletableDeferred()
        model.send("stuck")
        model.lock()
        runBlocking {
            withTimeout(1.seconds) { model.state.first { it !is Phase.Chats } }
            withTimeout(10.seconds) { model.state.first { it is Phase.Locked } }
        }
        assertTrue(cores.first().done.isEmpty())
    }

    /** Alt+Down moves the chat under an open group info: lock, timer and leave would act on the next group. */
    @Test
    fun theGroupInfoDoesNotFollowToAnotherGroup() {
        fun chats(until: (Phase.Chats) -> Boolean) = runBlocking { withTimeout(10.seconds) { model.state.first { it is Phase.Chats && until(it) } as Phase.Chats } }
        runBlocking { withTimeout(10.seconds) { model.state.first { it is Phase.Locked } } }
        model.unlock(Secret.of("passphrase"))
        chats { true }
        model.openConversation(climbing.id)
        model.openGroupInfo()
        chats { it.group != null }
        Shortcuts(model).handle(Key.DirectionDown, ctrl = false, shift = false, alt = true)
        assertEquals(choir.id, chats { it.open?.contact?.id == choir.id }.open?.contact?.id)
        assertNull(runBlocking { withTimeoutOrNull(500) { delay(300); model.state.value as Phase.Chats } }!!.group)
    }

    /** Refused, by a contact's new key or anything else, nothing is lost: it waits in its own chat and leaves from there. */
    @Test
    fun aRefusedVoiceNoteFileAndEditWaitInTheirOwnChat() = runComposeUiTest {
        app()
        open(bob)
        val mine = (model.state.value as Phase.Chats).open!!.messages.first { it.fromMe && it.text != null }
        val core = cores.first()
        val gate = CompletableDeferred<Unit>()
        core.gate = gate
        core.refuse = true
        model.sendVoice(bob.id, RecordedVoice(List(100) { ByteArray(40) }, ByteArray(64)))
        model.sendFile(bob.id, PickedFile("notes.txt", "text/plain", ByteArray(4)))
        model.edit(mine.id, "a better text")
        waitForIdle()
        open(frank)
        gate.complete(Unit)
        waitUntil(timeoutMillis = 10_000) { model.workOf(bob.id).let { it.unsent.size == 2 && it.editing != null } }
        waitForIdle()
        onAllNodesWithTag(Tags.Unsent).assertCountEquals(0)
        assertTrue("nothing left", core.done.isEmpty())
        open(bob)
        assertEquals("a better text", model.workOf(bob.id).editText)
        model.workOf(bob.id).editing = null
        waitForIdle()
        onAllNodesWithTag(Tags.Unsent).assertCountEquals(2)
        core.refuse = false
        onAllNodesWithTag(Tags.SendAgain)[1].performClick()
        assertEquals(listOf("bob: notes.txt"), done())
        waitForIdle()
        onAllNodesWithTag(Tags.Unsent).assertCountEquals(1)
    }

    /** The key changes while the user compares: "They match" approves nothing, and the new number waits to be asked for. */
    @Test
    fun aNumberComparedBeforeTheKeyChangedAgainApprovesNothing() = runComposeUiTest {
        app()
        open(alice)
        model.showSafetyNumber()
        waitUntil(timeoutMillis = 10_000) { (model.state.value as Phase.Chats).safety != null }
        val core = cores.first()
        core.key = "k2"
        model.markVerified()
        waitUntil(timeoutMillis = 10_000) { (model.state.value as Phase.Chats).safety?.changedAgain == true }
        assertTrue(core.done.isEmpty())
        model.compareAgain()
        assertEquals("k2", (model.state.value as Phase.Chats).safety?.key)
        model.markVerified()
        assertEquals(listOf("alice: verified k2"), done())
    }
}
