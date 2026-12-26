package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** The app composer offers a silent send that is not a normal send. */
@OptIn(ExperimentalTestApi::class)
class M16SilentSendTest {
    private val bob = Contact(ContactId("b"), "Bob", verified = true)

    @Test
    fun silentButtonSendsSilentlyAndNotNormally() = runComposeUiTest {
        val normal = mutableListOf<String>()
        val silent = mutableListOf<String>()
        val actions = ConversationActions(
            back = null, send = { normal += it }, verify = {}, dismissWithheld = {},
            sendSilently = { silent += it },
        )
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) {
                    ConversationScreen(Conversation(bob, emptyList(), withheld = false, sending = false), actions)
                }
            }
        }
        onNodeWithTag(Tags.MessageField).performTextInput("hush")
        onNodeWithTag(Tags.ComposerTray).performClick()
        onNodeWithTag(Tags.SendSilentlyButton).performClick()
        assertEquals(listOf("hush"), silent)
        assertEquals(emptyList<String>(), normal)
    }
}
