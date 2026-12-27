package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.NavTags
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.firstUnreadId
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun msg(n: Int, mine: Boolean = false, reply: Quote? = null) =
    Message(MessageId("m$n"), mine, "line %02d".format(n), 1_000L * n, if (mine) Delivery.Confirmed else Delivery.Received, replyTo = reply)

/** The divider, the unread pill, the jump to the latest and the jump to a replied message. */
@OptIn(ExperimentalTestApi::class)
class UnreadNavTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }

    @Test
    fun theDividerGoesBeforeTheFirstUnreadOfOthers() {
        val list = listOf(msg(1), msg(2), msg(3, mine = true), msg(4), msg(5))
        assertNull(firstUnreadId(list, 0))
        assertEquals(MessageId("m5"), firstUnreadId(list, 1))
        assertEquals(MessageId("m4"), firstUnreadId(list, 2))
        assertEquals(MessageId("m2"), firstUnreadId(list, 3))
        assertEquals(MessageId("m1"), firstUnreadId(list, 99))
        assertNull(firstUnreadId(emptyList(), 3))
    }

    @Test
    fun everyLanguageSaysIt() {
        val said = listOf("en", "fr", "es", "ru", "pl").map { Strings.forLanguage(it).unread }
        for (u in said) {
            assertTrue(u.latest.isNotBlank() && u.openOriginal.isNotBlank())
            assertTrue(listOf(1, 2, 5, 22).all { u.newMessages(it).contains(it.toString()) || it == 1 })
        }
        assertEquals(5, said.map { it.latest }.toSet().size)
        assertEquals("Новых сообщений: 5", said[3].newMessages(5))
        assertEquals("5 nowych wiadomości", said[4].newMessages(5))
        assertEquals("22 nowe wiadomości", said[4].newMessages(22))
    }

    private fun ComposeUiTest.open(messages: List<Message>, unread: Int, strings: Strings = English) {
        val state = Conversation(Contact(ContactId("b"), "Bob", verified = true), messages, withheld = false, sending = false, unreadAtOpen = unread)
        setContent {
            QxTheme(dark = false, strings = strings) {
                Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(state, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "$name.png"))
    }

    @Test
    fun noUnreadNoDividerAndNoPillAtTheBottom() = runComposeUiTest {
        open((1..40).map { msg(it) }, unread = 0)
        onAllNodesWithTag(NavTags.Divider).assertCountEquals(0)
        onAllNodesWithTag(NavTags.Pill).assertCountEquals(0)
    }

    @Test
    fun opensAtTheDividerWithTheCountOnThePillAndTheLatestIsOneTapAway() = runComposeUiTest {
        open((1..40).map { msg(it) }, unread = 30)
        onNodeWithTag(NavTags.Divider).assertIsDisplayed()
        onNodeWithText("30 new messages").assertIsDisplayed()
        onNodeWithText("line 10").assertIsDisplayed()
        onNode(hasTestTag(NavTags.Pill) and hasAnyDescendant(hasText("new messages", substring = true)), useUnmergedTree = true).assertExists()
        shot("divider-pill-app")
        onNodeWithTag(NavTags.Pill).performClick()
        waitForIdle()
        onNodeWithText("line 40").assertIsDisplayed()
        onAllNodesWithTag(NavTags.Pill).assertCountEquals(0)
    }

    @Test
    fun aQuoteJumpsToTheRepliedMessage() = runComposeUiTest {
        val reply = msg(40, mine = true, reply = Quote.Text(fromMe = false, snippet = "line 03", truncated = false, target = MessageId("m3")))
        open((1..39).map { msg(it) } + reply, unread = 0)
        // Only the quote shows "line 03": the original is far above and not composed.
        onAllNodesWithText("line 03").assertCountEquals(1)
        onNodeWithTag(Tags.ReplyQuote).performClick()
        waitForIdle()
        onAllNodesWithText("line 03").assertCountEquals(2)
    }

    /** Reading far up, then [next] replaces the messages: true when [own] is on screen. */
    private fun ComposeUiTest.cameDown(own: String, next: (List<Message>) -> List<Message>): Boolean {
        var state by mutableStateOf(
            Conversation(Contact(ContactId("b"), "Bob", verified = true), (1..40).map { msg(it) }, withheld = false, sending = false, unreadAtOpen = 30),
        )
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(state, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
            }
        }
        waitForIdle()
        onNodeWithTag(NavTags.Pill).assertExists()
        state = state.copy(messages = next(state.messages))
        waitForIdle()
        return onAllNodesWithText(own).fetchSemanticsNodes().isNotEmpty()
    }

    private val poll = msg(41, mine = true).copy(text = null, kind = MessageKind.Poll("Saturday?"))

    @Test
    fun myTextBringsTheChatToItsEnd() = runComposeUiTest { assertTrue(cameDown("line 41") { it + msg(41, mine = true) }) }

    @Test
    fun myPollBringsTheChatToItsEnd() = runComposeUiTest { assertTrue(cameDown("Saturday?") { it + poll }) }

    @Test
    fun myPollReadTogetherWithAFriendsAnswerStillBringsTheChatDown() = runComposeUiTest { assertTrue(cameDown("Saturday?") { it + poll + msg(42) }) }

    @Test
    fun myTextBringsAFullHistoryDownToo() = runComposeUiTest { assertTrue(cameDown("line 41") { it.drop(1) + msg(41, mine = true) }) }

    @Test
    fun aFriendsMessageLeavesTheReaderWhereHeIs() = runComposeUiTest { assertTrue(!cameDown("line 41") { it + msg(41) }) }

    @Test
    fun deletingMyLastMessageMovesNothing() = runComposeUiTest {
        var state by mutableStateOf(
            Conversation(Contact(ContactId("b"), "Bob", verified = true), listOf(msg(0, mine = true)) + (1..40).map { msg(it) } + msg(41, mine = true), withheld = false, sending = false, unreadAtOpen = 31),
        )
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(state, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
            }
        }
        waitForIdle()
        state = state.copy(messages = state.messages.dropLast(1))
        waitForIdle()
        onNodeWithTag(NavTags.Pill).assertExists()
    }
}
