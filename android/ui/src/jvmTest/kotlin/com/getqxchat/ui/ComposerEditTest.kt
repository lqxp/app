package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.input.EditCommand
import androidx.compose.ui.text.input.SetComposingTextCommand
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.ChatWork
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the field holds when an edit starts and ends: the draft and the edited text never mix. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class ComposerEditTest {
    private val old = Message(MessageId("a"), true, "old words", 1_800_000_000_000, Delivery.Sending)
    private val work = ChatWork()
    private val other = ChatWork()
    private var chat by mutableStateOf("b")
    private val sent = mutableListOf<String>()
    private val edited = mutableListOf<String>()

    /** A phone's keyboard: it holds the word being typed as "composing", which a desktop keyboard never does. */
    private var keyboard: ((List<EditCommand>) -> Unit)? = null
    private fun ComposeUiTest.open(draft: String) {
        setContent {
            QxTheme(dark = false, strings = English) { InterceptPlatformTextInput({ request, _ -> keyboard = request.onEditCommand; awaitCancellation() }) {
                Surface(Modifier.size(390.dp, 844.dp)) {
                    ConversationScreen(
                        Conversation(Contact(ContactId(chat), "Bob", verified = true), listOf(old), withheld = false, sending = false),
                        ConversationActions(back = null, send = { sent += it }, verify = {}, dismissWithheld = {}, edit = { _, t -> edited += t }, work = if (chat == "b") work else other),
                    )
                }
            } }
        }
        onNodeWithTag(Tags.MessageField).performClick()
        if (draft.isNotEmpty()) onNodeWithTag(Tags.MessageField).performTextInput(draft)
    }

    private fun ComposeUiTest.edit() {
        work.editing = old
        work.editText = old.text!!
        waitForIdle()
    }

    /** Types at the end of the field being edited, which has the focus. */
    private fun ComposeUiTest.type(more: String) {
        onNodeWithTag(Tags.MessageField).performClick().performTextInput(more)
        waitForIdle()
    }

    /** Types [more] as a phone's keyboard does: the word stays composing until the next one. */
    private fun ComposeUiTest.compose(more: String) {
        onNodeWithTag(Tags.MessageField).performClick()
        waitForIdle()
        runOnIdle { checkNotNull(keyboard)(listOf(SetComposingTextCommand(more, 1))) }
        waitForIdle()
    }

    /** A finger's press leaves the focus where it is; a mouse click here would take it off the field first. */
    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.field(): String {
        waitForIdle()
        return onNodeWithTag(Tags.MessageField).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    }

    private fun ComposeUiTest.assertDraft(draft: String) {
        assertEquals(draft, field())
        assertEquals(draft, work.text)
    }

    @Test
    fun savingAnEditEmptiesTheField() = runComposeUiTest {
        open("")
        edit()
        compose(" again")
        press(Tags.SendButton)
        assertDraft("")
        assertEquals(1, edited.size)
        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun savingAnEditGivesTheDraftBack() = runComposeUiTest {
        open("draft")
        edit()
        compose(" again")
        press(Tags.SendButton)
        assertDraft("draft")
    }

    @Test
    fun cancellingAnEditGivesTheDraftBack() = runComposeUiTest {
        open("draft")
        edit()
        compose(" again")
        press(Tags.CancelEdit)
        assertDraft("draft")
    }

    @Test
    fun escapeGivesTheDraftBack() = runComposeUiTest {
        open("draft")
        edit()
        compose(" again")
        onNodeWithTag(Tags.MessageField).performKeyInput { pressKey(Key.Escape) }
        assertDraft("draft")
    }

    @Test
    fun anEditStartsOnTheMessageNotOnTheDraft() = runComposeUiTest {
        open("draft")
        edit()
        assertEquals("old words", work.editText)
        assertEquals("old words", field())
        assertEquals("draft", work.text)
    }

    @Test
    fun aReplyWaitingThroughAnEditKeepsItsDraft() = runComposeUiTest {
        open("draft")
        work.replyTo = old
        edit()
        compose(" again")
        press(Tags.SendButton)
        assertDraft("draft")
        assertEquals(old, work.replyTo)
    }

    @Test
    fun anotherChatInTheMiddleOfAnEditMixesNothing() = runComposeUiTest {
        open("draft")
        edit()
        compose(" again")
        val editing = work.editText
        chat = "c"
        assertEquals("", field())
        assertEquals("", other.text)
        chat = "b"
        assertEquals(editing, field())
        assertEquals("draft", work.text)
    }
}
