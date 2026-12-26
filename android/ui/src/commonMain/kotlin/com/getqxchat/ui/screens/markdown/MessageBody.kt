package com.getqxchat.ui.screens.markdown

import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.text.AnnotatedString
import com.getqxchat.ui.screens.sheetHere
import com.getqxchat.ui.screens.search.LocalFoundWords
import com.getqxchat.ui.screens.search.MarkedText
import com.getqxchat.ui.screens.search.withFound
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.EmojiAlone
import com.getqxchat.ui.screens.LocalDrawsEmoji
import com.getqxchat.ui.screens.drawable
import com.getqxchat.ui.screens.richmath.messageRichRenderers
import com.getqxchat.ui.theme.LocalMessageStyle

/** Whether a lowercase name (spaces as underscores) is a member of the open group: only those mentions are highlighted. */
val LocalKnownMentions = staticCompositionLocalOf<(String) -> Boolean> { { false } }

/**
 * The text of a message bubble: through the Markdown renderer when the message was sent as
 * Markdown, else the plain text as before. [color] sets the text colour when it is not the
 * surrounding content colour.
 */
@Composable
fun MessageBody(m: Message, placeholder: String, color: Color = Color.Unspecified) {
    val text = m.text
    if (text != null && EmojiAlone(text)) return
    if (m.markdown && text != null) {
        val blocks = remember(text) { parseMarkdown(text) }
        val formula = LocalStrings.current.richMath.formula
        val rich = remember(text, formula) { messageRichRenderers(formula) } // math
        CompositionLocalProvider(LocalRichRenderers provides rich, LocalContentColor provides if (color == Color.Unspecified) LocalContentColor.current else color) {
            MarkdownView(blocks, isMember = LocalKnownMentions.current)
        }
    } else {
        val last = LocalLastLine.current
        val sheet = sheetHere()
        val found = LocalFoundWords.current
        val draws = LocalDrawsEmoji.current
        val shown = remember(text, placeholder, found, sheet, draws) { AnnotatedString(drawable(text ?: placeholder, draws)).withFound(found, sheet.colour) }
        MarkedText(shown, sheet.ink, style = LocalMessageStyle.current, color = color, onTextLayout = { last?.layout = it })
    }
}
