package com.getqxchat.ui

import com.getqxchat.ui.i18n.verifying
import com.getqxchat.ui.screens.VerifyTags
import androidx.compose.foundation.layout.size
import javax.imageio.ImageIO
import java.io.File
import com.getqxchat.ui.state.UnsentKind
import com.getqxchat.ui.state.Unsent
import com.getqxchat.ui.screens.SafetyContent
import com.getqxchat.ui.core.QrMatrix
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.runtime.Composable
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.KeyQuestions
import com.getqxchat.ui.core.Lost
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.Tick
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.EnglishGroupCall
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.KeyQuestionSheet
import com.getqxchat.ui.screens.SafetyActions
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.ChatWork
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.theme.QxTheme
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val bob = ContactId("b")
private val carol = ContactId("c")

/** The core refuses to send to a contact whose key changed since it was verified; the app asks, once for every way of sending. */
class KeyQuestionTest {
    /** The core's rule: a contact held under a key opens when that key is confirmed. */
    private val held = mutableMapOf(bob to "k1", carol to "k1")
    private val sent = mutableListOf<ContactId>()
    private var duringConfirm = {}
    private val keys = KeyQuestions { contact, key ->
        duringConfirm()
        if (held[contact] != key) throw CoreFailure.Conflict
        held -= contact
    }

    private fun CoroutineScope.send(to: ContactId) = async {
        try {
            keys.asking { held[to]?.let { throw CoreFailure.KeyUnconfirmed(to, it) }; sent += to }
            true
        } catch (_: CoreFailure.KeyUnconfirmed) {
            false
        }
    }

    private suspend fun answer(contact: ContactId, yes: Boolean) {
        val question = keys.open.filterNotNull().first()
        assertEquals(contact, question.contact)
        question.answer(yes)
        keys.open.first { it !== question }
    }

    private fun run(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(5.seconds, block) }

    @Test
    fun nothingLeavesUntilAYesAndANoLeavesNothing() = run {
        val refused = send(bob)
        answer(bob, false)
        assertEquals(false, refused.await())
        assertEquals("k1", held[bob])
        val accepted = send(bob)
        answer(bob, true)
        assertEquals(true, accepted.await())
        assertEquals(listOf(bob), sent)
    }

    @Test
    fun aYesForOneContactDoesNotOpenAnother() = run {
        val first = send(bob)
        val second = send(bob)
        answer(bob, true)
        assertTrue(first.await() && second.await())
        val other = send(carol)
        answer(carol, false)
        assertEquals(false, other.await())
        assertEquals(listOf(bob, bob), sent)
    }

    @Test
    fun aKeyThatChangesWhileTheUserAnswersAsksAgain() = run {
        duringConfirm = { held[bob] = "k2"; duringConfirm = {} }
        val pending = send(bob)
        answer(bob, true)
        answer(bob, false)
        assertEquals(false, pending.await())
        assertTrue(sent.isEmpty())
    }

    @Test
    fun closingTheCoreRefuses() = run {
        val pending = send(bob)
        keys.open.filterNotNull().first()
        keys.refuse()
        assertEquals(false, pending.await())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theSheetNamesTheContactAndOffersToVerifyOrContinue() = runComposeUiTest {
        val asked = mutableListOf<String>()
        var strings by mutableStateOf(English)
        setContent {
            QxTheme(dark = false, strings = strings) {
                Surface(Modifier.size(390.dp, 844.dp)) { KeyQuestionSheet("Bob", { asked += "$it" }) { asked += "verify" } }
            }
        }
        for (s in listOf(English, French, Spanish, Russian, Polish)) {
            strings = s
            waitForIdle()
            onNodeWithText(s.ui.keyQuestionTitle("Bob")).assertExists()
            onNodeWithText(s.verifying.mayBeNew("Bob")).assertExists()
        }
        onNodeWithTag(Tags.KeyVerify).performClick()
        onNodeWithTag(Tags.KeyContinue).performClick()
        assertEquals(listOf("verify", "true"), asked)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aTextNotSentComesBackToTheField() = runComposeUiTest {
        val open = Conversation(Contact(bob, "Bob", verified = false), emptyList(), withheld = false, sending = false)
        val work = ChatWork().apply { giveBack("secret plan", null) }
        val actions = ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, work = work)
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(open, actions) } } }
        onNodeWithTag(Tags.MessageField).assertTextContains("secret plan")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aNumberComparedOnAKeyThatChangedIsNotOfferedAgainUntilTheUserAsks() = runComposeUiTest {
        var strings by mutableStateOf(English)
        var state by mutableStateOf(SafetySheet(bob, "Bob", "12345".repeat(12), key = "k2", changedAgain = true))
        val pressed = mutableListOf<String>()
        val actions = SafetyActions({ pressed += "match" }, {}, compareAgain = { state = state.copy(changedAgain = false) })
        setContent { QxTheme(dark = false, strings = strings) { Surface(Modifier.size(390.dp, 844.dp)) { SafetyContent(state, actions) } } }
        for (s in listOf(English, French, Spanish, Russian, Polish)) {
            strings = s
            waitForIdle()
            onNodeWithText(s.ui.keyChangedAgainTitle).assertExists()
            onNodeWithText(s.ui.keyChangedAgainBody("Bob")).assertExists()
        }
        onNodeWithTag(Tags.SafetyMatch).assertDoesNotExist()
        onNodeWithTag(Tags.ShowNewNumber).performClick()
        onNodeWithTag(Tags.SafetyMatch).assertExists()
        assertTrue(pressed.isEmpty())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun numbersThatDoNotMatchAreAnAnswerNotAWayOut() = runComposeUiTest {
        val pressed = mutableListOf<String>()
        val actions = SafetyActions({ pressed += "match" }, { pressed += "close" }, noMatch = { pressed += "no match" })
        setContent { QxTheme { Surface(Modifier.size(390.dp, 844.dp)) { SafetyContent(SafetySheet(bob, "Bob", "12345".repeat(12), key = "k"), actions) } } }
        onNodeWithTag(VerifyTags.Different).performClick()
        assertEquals(listOf("no match"), pressed)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aKeyThatChangesDuringACallIsSaidOnTheCallScreen() = runComposeUiTest {
        val quiet = CallState(bob, "Bob", CallKind.Voice, CallStage.Active, contactVerified = true, peerAnnounced = true)
        assertEquals(quiet, quiet.following(listOf(Contact(carol, "Carol", verified = false, keyChanged = true), Contact(bob, "Bob", verified = true))))
        val changed = quiet.following(listOf(Contact(bob, "Bob", verified = false, keyChanged = true)))
        assertEquals(CallStage.Active, changed.stage)
        var state by mutableStateOf(quiet)
        val pressed = mutableListOf<String>()
        val actions = CallActions({}, {}, {}, {}, {}, {}, {}, verify = { pressed += "verify" })
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { CallScreen(state, "Me", actions) } } }
        onNodeWithTag(Tags.CallKeyChanged).assertDoesNotExist()
        state = changed
        onNodeWithTag(Tags.CallKeyChanged).assertExists()
        onNodeWithText(English.ui.keyVerifyAgain).performClick()
        assertEquals(listOf("verify"), pressed)
    }

    /** Only refused call keys silence the other side; a key that changed since does not, and must not be said to. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aCallThatGoesOnDoesNotSayThatNothingPlays() = runComposeUiTest {
        val changed = CallState(bob, "Bob", CallKind.Voice, CallStage.Active, contactKeyChanged = true, peerAnnounced = true)
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(1440.dp, 900.dp)) { CallScreen(changed, "Me", CallActions({}, {}, {}, {}, {}, {}, {})) } } }
        onNodeWithText(EnglishGroupCall.mediaBlocked).assertDoesNotExist()
    }

    /** The call follows the contact, and says why it is held. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aCallSaysThatTheNumbersDidNotMatch() = runComposeUiTest {
        val call = CallState(bob, "Bob", CallKind.Voice, CallStage.Active, peerAnnounced = true).following(listOf(changed.copy(checkFailed = true)))
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(1440.dp, 900.dp)) { CallScreen(call, "Me", CallActions({}, {}, {}, {}, {}, {}, {})) } } }
        onNodeWithText(English.ui.checkFailedTitle("Bob")).assertIsDisplayed()
        onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertDoesNotExist()
    }

    /** Longer than any window, so that what is at its start is out of sight. */
    private fun long(contact: Contact) = Conversation(
        contact, List(80) { Message(MessageId("m$it"), it % 2 == 0, "line $it", 1_766_400_000_000 + it, Delivery.Sent, tick = Tick.Sent) }, withheld = false, sending = false,
    )
    private val changed = Contact(bob, "Bob", verified = false, keyChanged = true)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aKeyThatChangesInAnOpenChatShowsAtOnceAndUntilVerifiedAgain() = runComposeUiTest {
        var chat by mutableStateOf(long(Contact(bob, "Bob", verified = true)))
        var asked = 0
        setContent { QxTheme { ConversationScreen(chat, ConversationActions(back = null, send = {}, verify = { asked++ }, dismissWithheld = {})) } }
        onNodeWithText("line 79").assertIsDisplayed()
        onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertDoesNotExist()
        chat = long(changed)
        waitForIdle()
        onNodeWithText("line 79").assertIsDisplayed()
        onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertIsDisplayed()
        onNodeWithText(English.ui.keyVerifyAgain).performClick()
        assertEquals(1, asked)
        chat = long(Contact(bob, "Bob", verified = true))
        waitForIdle()
        onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertDoesNotExist()
    }

    /** The keyboard takes the lower part of the window: what was just said stays in sight. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theLastMessageStaysAboveTheKeyboard() = runComposeUiTest {
        var height by mutableStateOf(700.dp)
        setContent { QxTheme { Surface(Modifier.size(390.dp, height)) { ConversationScreen(long(Contact(bob, "Bob", verified = true)), ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) } } }
        onNodeWithText("line 79").assertIsDisplayed()
        height = 400.dp
        waitForIdle()
        onNodeWithText("line 79").assertIsDisplayed()
    }

    /** Changed while the chat was closed, or before a restart: the contact opens with the core's mark. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aChatOpenedAfterTheKeyChangedShowsItAndAGroupNever() = runComposeUiTest {
        var chat by mutableStateOf(long(changed))
        setContent { QxTheme { ConversationScreen(chat, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) } }
        onNodeWithText("line 79").assertIsDisplayed()
        onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertIsDisplayed()
        chat = long(changed.copy(group = Group(2, null, removed = false, locked = false, slowModeSeconds = 0)))
        waitForIdle()
        onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertDoesNotExist()
    }

    /** The mark of a failed check is not called a changed key, in the chat nor in the question. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun numbersThatDoNotMatchAreNotCalledAChangedKey() = runComposeUiTest {
        var asked by mutableStateOf(false)
        val chat = Conversation(Contact(bob, "Bob", verified = false, keyChanged = true, checkFailed = true), emptyList(), withheld = false, sending = false)
        setContent {
            QxTheme {
                if (asked) KeyQuestionSheet("Bob", {}, checkFailed = true) {}
                else ConversationScreen(chat, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}))
            }
        }
        repeat(2) {
            onNodeWithText(English.ui.checkFailedTitle("Bob")).assertIsDisplayed()
            onNodeWithText(English.ui.keyQuestionTitle("Bob")).assertDoesNotExist()
            asked = true
            waitForIdle()
        }
    }

    private fun lost(id: String, lost: Lost, text: String? = null, kind: MessageKind = MessageKind.Text) =
        Message(MessageId(id), true, text, 1_766_400_000_000, Delivery.Sent, kind = kind, tick = if (lost == Lost.Message || lost == Lost.MaybeMessage) Tick.Sending else Tick.Sent, lost = lost)

    private val lostChat = Conversation(
        Contact(bob, "Bob", verified = false, keyChanged = true),
        listOf(
            lost("f", Lost.Message, kind = MessageKind.Attachment(FileKind.File, 2_000, "holiday plans.pdf", null)),
            lost("m", Lost.MaybeMessage, "Bring the keys"),
            lost("e", Lost.Edit, "See you at six"), lost("d", Lost.Delete, kind = MessageKind.Deleted),
        ),
        withheld = false, sending = false,
    )

    /** What the other person will never read says so in place of a tick; a file can go again, once asked. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aMessageLostWaitingForTheKeySaysSoAndAFileGoesAgain() = runComposeUiTest {
        val again = mutableListOf<MessageId>()
        setContent { QxTheme { ConversationScreen(lostChat, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, sendLostAgain = { again += it })) } }
        onAllNodesWithTag(Tags.Lost).assertCountEquals(4)
        // The edited text itself did arrive: its own tick stays.
        onAllNodesWithTag(Tags.Delivery, useUnmergedTree = true).assertCountEquals(1)
        onNodeWithTag(Tags.SendAgain).performClick()
        assertEquals(listOf(MessageId("f")), again)
    }

    /** Every state on a phone and a desktop, light and dark, and in every language, to be looked at. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun shots() {
        val out = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/keyalert").apply { mkdirs() }
        val words = listOf("harbor", "velvet", "tundra", "glimpse", "cobalt", "ripple", "meadow", "lantern")
        val safety = SafetySheet(bob, "Bob", "0529147382018465930274619".repeat(3).take(60), qr = QrMatrix(25, List(625) { it * 7 % 3 == 0 }), words = words, key = "k")
        val call = CallState(bob, "Bob", CallKind.Voice, CallStage.Active, contactKeyChanged = true, peerAnnounced = true)
        val chat = Conversation(Contact(bob, "Bob", verified = false, keyChanged = true), emptyList(), withheld = false, sending = false)
        val work = ChatWork().apply { unsent += Unsent(UnsentKind.Voice, null) {}; unsent += Unsent(UnsentKind.File, "holiday plans.pdf") {} }
        val scenes = mapOf<String, @Composable () -> Unit>(
            "question" to { KeyQuestionSheet("Bob", {}) {} },
            "verify" to { SafetyContent(safety, SafetyActions({}, {}, scan = {})) },
            "changed-again" to { SafetyContent(safety.copy(changedAgain = true), SafetyActions({}, {})) },
            "call" to { CallScreen(call, "Me", CallActions({}, {}, {}, {}, {}, {}, {})) },
            "open-chat" to { ConversationScreen(long(changed), ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) },
            "failed-chat" to { ConversationScreen(long(changed.copy(checkFailed = true)), ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) },
            "failed-call" to { CallScreen(call.copy(contactCheckFailed = true), "Me", CallActions({}, {}, {}, {}, {}, {}, {})) },
            "lost" to { ConversationScreen(lostChat, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) },
            "unsent" to { ConversationScreen(chat, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, work = work)) },
        )
        val phone = Triple("phone", 390, 844)
        val looks = listOf(phone, Triple("desktop", 1440, 900)).flatMap { size -> listOf(false, true).map { Triple(size, it, "en" to English) } } +
            listOf("fr" to French, "es" to Spanish, "ru" to Russian, "pl" to Polish).map { Triple(phone, false, it) }
        for ((scene, content) in scenes) for ((size, dark, language) in looks) runDesktopComposeUiTest(size.second, size.third) {
            setContent { QxTheme(dark = dark, strings = language.second) { Surface(Modifier.size(size.second.dp, size.third.dp)) { content() } } }
            waitForIdle()
            val name = "key-$scene-${size.first}-${if (dark) "dark" else "light"}-${language.first}"
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
        }
    }
}
