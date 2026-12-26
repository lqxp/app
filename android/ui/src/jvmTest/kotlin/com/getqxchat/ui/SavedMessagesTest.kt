package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.screens.saved.KeptChat
import com.getqxchat.ui.screens.saved.KeptPage
import com.getqxchat.ui.screens.saved.SavedTags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.savedWithAuthors
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

private const val T0 = 1_767_225_600_000L
private val bob = Contact(ContactId("b"), "Bob", verified = true)
private fun theirs(id: String, text: String, at: Long = T0) = Message(MessageId(id), false, text, at, Delivery.Received)

/** Star / saved messages: the star action, and the list over every chat. */
@OptIn(ExperimentalTestApi::class)
class SavedMessagesTest {
    private fun ComposeUiTest.screen(strings: Strings = English, content: @Composable () -> Unit) =
        setContent { A11yScale { QxTheme(dark = false, strings = strings) { Surface(Modifier.size(390.dp, 844.dp)) { content() } } }}

    @Test
    fun aMessageOffersSaveThenUnsave() = runComposeUiTest {
        val asked = mutableListOf<String>()
        var open by mutableStateOf(Conversation(bob, listOf(theirs("a", "hello")), withheld = false, sending = false))
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, save = { m, on -> asked += "${m.raw} $on" })) }
        onNodeWithText("hello").performTouchInput { longClick() }
        onNodeWithTag(ActsTags.save).performClick()
        assertEquals(listOf("a true"), asked)
        open = open.copy(messages = listOf(theirs("a", "hello").copy(saved = true)))
        onNodeWithText("hello").performTouchInput { longClick() }
        onNodeWithText(English.acts.unsave).performClick()
        assertEquals(listOf("a true", "a false"), asked)
    }

    @Test
    fun aDeletedMessageOffersNoStar() = runComposeUiTest {
        val open = Conversation(bob, listOf(Message(MessageId("a"), false, null, T0, Delivery.Received, kind = MessageKind.Deleted)), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithText(English.groups.deleted).performTouchInput { longClick() }
        onAllNodesWithTag(ActsTags.save).assertCountEquals(0)
    }

    @Test
    fun aTimerLineOffersNoStar() = runComposeUiTest {
        val timer = Message(MessageId("t"), false, null, T0, Delivery.Received, kind = MessageKind.ExpiryChange)
        val open = Conversation(bob, listOf(timer), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithText(English.talk.timerChanged).performTouchInput { longClick() }
        onAllNodesWithTag(ActsTags.save).assertCountEquals(0)
    }

    @Test
    fun anUnsupportedMessageStillOffersSave() = runComposeUiTest {
        val unknown = Message(MessageId("u"), false, null, T0, Delivery.Received, kind = MessageKind.Unsupported)
        val open = Conversation(bob, listOf(unknown), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithText(English.unsupportedMessage).performTouchInput { longClick() }
        onNodeWithTag(ActsTags.save).assertExists()
    }

    @Test
    fun theSavedListSpansChatsAndOpensTheMessage() = runComposeUiTest {
        val entries = listOf(
            theirs("a", "hello").copy(chat = ContactId("b"), saved = true),
            theirs("c", "the rules", at = T0 + 1_000).copy(chat = ContactId("g"), saved = true),
        )
        var open: Pair<ContactId, MessageId>? = null
        screen {
            KeptPage(
                entries, failed = false,
                chatOf = { id -> KeptChat(Contact(id, if (id == ContactId("b")) "Bob" else "Climbing", verified = false)) },
                whoOf = { "Alice" },
                onOpen = { m -> open = (m.chat ?: ContactId("?")) to m.id },
                onClose = {},
            )
        }
        onAllNodesWithTag(SavedTags.Hit).assertCountEquals(2)
        onNodeWithText("hello", substring = true).assertExists()
        onNodeWithText("the rules", substring = true).assertExists()
        onNodeWithText("Bob").assertExists()
        onNodeWithText("Climbing").assertExists()
        onAllNodesWithTag(SavedTags.Hit).onFirst().performClick()
        assertEquals(ContactId("b") to MessageId("a"), open)
    }

    @Test
    fun groupAuthorsAreResolvedOutsideTheOpenConversation() {
        val group = ContactId("g")
        val entry = theirs("g1", "the rules").copy(chat = group, sender = MemberId("alice"))
        val members = listOf(GroupMember(MemberId("alice"), "Alice", role = null, me = false, mutedUntilMs = null))

        val named = savedWithAuthors(listOf(entry), mapOf(group to members))

        assertEquals("Alice", named.single().senderName)
    }

    @Test
    fun anEmptySavedListSaysSo() = runComposeUiTest {
        screen { KeptPage(emptyList(), failed = false, chatOf = { KeptChat(null) }, whoOf = { "" }, onOpen = {}, onClose = {}) }
        onNodeWithTag(SavedTags.Empty).assertExists()
        onNodeWithText(English.saved.empty).assertExists()
        onAllNodesWithTag(SavedTags.Hit).assertCountEquals(0)
    }

    @Test
    fun aFailedReadSaysSo() = runComposeUiTest {
        screen { KeptPage(emptyList(), failed = true, chatOf = { KeptChat(null) }, whoOf = { "" }, onOpen = {}, onClose = {}) }
        onNodeWithText(English.saved.failed).assertExists()
        onAllNodesWithTag(SavedTags.Hit).assertCountEquals(0)
    }
}
