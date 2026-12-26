package com.getqxchat.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.screens.EmojiCategory
import com.getqxchat.ui.screens.EmojiData
import com.getqxchat.ui.screens.EmojiGlyph
import com.getqxchat.ui.screens.LocalDrawsEmoji
import com.getqxchat.ui.screens.markdown.MessageBody
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** A phone whose font is older than an emoji: it is not offered, and where one arrives no empty box is drawn. */
@OptIn(ExperimentalTestApi::class)
class EmojiFontGapTest {
    private val new = "\uD83E\uDEE9"
    private val old = "\uD83D\uDE00"
    private val lacks: (String) -> Boolean = { it != new }

    @Test
    fun thePickerDoesNotOfferIt() {
        val rgi = EmojiCategory.entries.joinToString("\n") { "${it.name}\t$old $new" }
        val data = EmojiData(rgi, "", "", lacks)
        assertEquals(listOf(old), data.groups.getValue(EmojiCategory.Smileys))
    }

    @Test
    fun aMessageAndAReactionShowASignInstead() = runComposeUiTest {
        setContent {
            QxTheme {
                CompositionLocalProvider(LocalDrawsEmoji provides lacks) {
                    for (markdown in listOf(false, true)) MessageBody(Message(MessageId("$markdown"), false, "${if (markdown) "**b**" else "a"} $new $old", 0, Delivery.Received, markdown = markdown), "")
                    EmojiGlyph(new, 18.dp)
                }
            }
        }
        onNodeWithText("a ❔ $old").assertExists()
        onNodeWithText("b ❔ $old").assertExists()
        onNodeWithText("❔").assertExists()
        onNodeWithText(new, substring = true).assertDoesNotExist()
    }
}
