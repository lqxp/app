package com.getqxchat.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.Reactions
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.QxTheme
import androidx.compose.ui.test.SemanticsMatcher
import com.getqxchat.ui.screens.EmojiPlaying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A reaction chip never cuts its emoji: the square stands whole inside it, whatever the size of the text. */
@OptIn(ExperimentalTestApi::class)
class ReactionChipTest {
    @Test
    fun theEmojiStandsWholeInItsChip() {
        for (text in listOf(0.85f, 1f, 2f)) runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, text)) {
                    QxTheme { Reactions(English, listOf(Reaction("\uD83C\uDF89", 1, mine = false)), {}, androidx.compose.ui.Modifier) }
                }
            }
            // The picture is read off the test's thread; until then a glyph stands in, measured wider than its square.
            waitUntil("the emoji's picture at $text", 5_000) {
                onAllNodes(SemanticsMatcher.keyIsDefined(EmojiPlaying), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            val chip = onNodeWithTag(Tags.Reaction).getBoundsInRoot()
            val emoji = onNodeWithText("\uD83C\uDF89", useUnmergedTree = true).getBoundsInRoot()
            assertEquals("at $text", 18.dp, emoji.width)
            assertEquals("at $text", 18.dp, emoji.height)
            assertTrue("at $text: $emoji in $chip", emoji.left >= chip.left && emoji.right <= chip.right && emoji.top >= chip.top && emoji.bottom <= chip.bottom)
        }
    }
}
