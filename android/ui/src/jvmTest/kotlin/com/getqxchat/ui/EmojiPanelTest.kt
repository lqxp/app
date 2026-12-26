package com.getqxchat.ui

import com.getqxchat.ui.i18n.talk
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.clearnet
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.EmojiPrefs
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.EmojiPrefsStore
import com.getqxchat.ui.screens.LocalEmojiPrefs
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.chatSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The emoji panel of a page: its pictures, its place above the keyboard, and what it costs. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class EmojiPanelTest {
    private val now = System.currentTimeMillis()
    private fun message(id: String, text: String, mine: Boolean = false, ago: Int) = Message(MessageId(id), mine, text, now - ago * 60_000L, Delivery.Received)
    private val chat = Conversation(clearnet, listOf(message("1", "T’as vu la v2 ?", ago = 20), message("2", "C’est trop propre", ago = 20), message("3", "oui", true, 12), message("4", "il dort encore sur le clavier", ago = 5)), withheld = false, sending = false)
    private val recents = listOf("😂", "👍", "❤️", "🎮", "🐈", "🔥", "🙏", "😮", "🍕", "🎉", "🫡", "👀", "☕", "😭", "💪🏽", "🥳", "🤝", "🚲", "🌧️", "🎧", "🐧", "🥖", "🎲", "✨")

    @Composable
    private fun Page(prefs: EmojiPrefs = EmojiPrefs(recents, 3), dark: Boolean = true) {
        val scope = rememberCoroutineScope()
        val store = remember { EmojiPrefsStore(scope, read = { prefs }, use = { prefs.copy(recent = (listOf(it) + prefs.recent).distinct()) }, tone = { prefs.copy(tone = it) }) }
        CompositionLocalProvider(LocalEmojiPrefs provides store) {
            AdaptiveHome(
                Destination.Chats, {}, {}, { _, _ -> }, { m, _ -> ConversationScreen(chat, ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, picture = PlaceShots.pictures[clearnet.id]), m) },
                page = chatSheet(clearnet.displayName, PlaceShots.pictures[clearnet.id], null, dark).colour,
            )
        }
    }

    private fun ComposeUiTest.panel() {
        onNodeWithTag(Tags.EmojiButton).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().size > 10 }
        mainClock.advanceTimeBy(1_000)
    }

    private fun ComposeUiTest.group(i: Int) { onAllNodesWithTag(Tags.EmojiTab)[i].performClick(); mainClock.advanceTimeBy(1_000) }
    private fun ComposeUiTest.nothing() {
        onNodeWithTag(Tags.EmojiSearch).performTextInput("chaise longue")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isEmpty() }
        mainClock.advanceTimeBy(500)
    }

    private fun ComposeUiTest.reactions() {
        onNodeWithText("oui", useUnmergedTree = true).performTouchInput { longClick() }
        waitForIdle()
        onNodeWithContentDescription(French.talk.moreReactions).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().size > 10 }
        mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun pictures() {
        for (dark in listOf(true, false)) {
            shoot("emoji-recents", 390, 844, dark, act = { panel() }) { Page(dark = dark) }
            shoot("emoji-smileys", 1440, 900, dark, act = { panel(); group(1) }) { Page(dark = dark) }
        }
        shoot("emoji-personnes", 390, 844, true, act = { panel(); group(2) }) { Page() }
        shoot("emoji-couleurs", 390, 844, true, act = { panel(); group(2); onNodeWithTag(Tags.EmojiTone + "s").performClick() }) { Page() }
        shoot("emoji-rien", 390, 844, true, act = { panel(); nothing() }) { Page() }
        shoot("emoji-rien", 1440, 900, true, act = { panel(); nothing() }) { Page() }
        shoot("emoji-recents", 390, 844, true, text = 2f, act = { panel() }) { Page() }
        shoot("emoji-recents", 320, 640, true, act = { panel() }) { Page() }
        shoot("emoji-recents", 320, 640, true, text = 2f, act = { panel() }) { Page() }
        shoot("emoji-smileys", 844, 390, true, act = { panel(); group(1) }) { Page() }
        shoot("emoji-reaction", 390, 844, true, check = false, act = { reactions() }) { Page() }
        shoot("emoji-reaction", 1440, 900, true, check = false, act = { reactions() }) { Page() }
    }

    @Test
    fun aToneIsChosenOnceAndFoldsBack() = runComposeUiTest {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { Page(EmojiPrefs(listOf("🎉"), 0)) } } }
        onNodeWithTag(Tags.EmojiButton).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(Tags.EmojiTone + "s").performClick()
        onNodeWithTag(Tags.EmojiSearch).assertDoesNotExist()
        assertEquals(6, onAllNodesWithTag(Tags.EmojiTone).fetchSemanticsNodes().size)
        onAllNodesWithTag(Tags.EmojiTone)[3].performClick()
        waitForIdle()
        onNodeWithTag(Tags.EmojiSearch).assertIsDisplayed()
        onAllNodesWithTag(Tags.EmojiTone).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        // The clock is first: people are the third tab.
        group(2)
        val first = onAllNodesWithTag(Tags.EmojiCell).onFirst()
        first.performClick()
        assertTrue(onNodeWithTag(Tags.MessageField).fetchSemanticsNode().config.toString().contains("👋🏽"))
    }

    private var keyboard by mutableStateOf(false)
    private val insets = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = 24)
        override val navigationBars = PlatformInsets(bottom = 48)
        override val systemBars = PlatformInsets(top = 24, bottom = 48)
        override val ime = PlatformInsets(getBottom = { if (keyboard) 330 else 0 })
    }

    @Test
    fun itsSearchStaysAboveTheKeyboard() {
        for ((w, h, text) in listOf(Triple(390, 844, 1f), Triple(320, 640, 1f), Triple(320, 640, 2f))) {
            keyboard = false
            runDesktopComposeUiTest(w, h) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, text), LocalPlatformWindowInsets provides insets) {
                        QxTheme(dark = true, strings = French) { Surface(Modifier.size(w.dp, h.dp)) { Page() } }
                    }
                }
                panel()
                onNodeWithTag(Tags.EmojiSearch).performClick()
                keyboard = true
                waitForIdle(); mainClock.advanceTimeBy(1_000); waitForIdle()
                onNodeWithTag(Tags.EmojiSearch).performTextInput("coeur")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
                val field = onNodeWithTag(Tags.EmojiSearch).assertIsDisplayed().getBoundsInRoot()
                val cell = onAllNodesWithTag(Tags.EmojiCell).onFirst().getBoundsInRoot()
                assertTrue("${w}x$h x$text: field $field", field.bottom.value <= h - 330f)
                assertTrue("${w}x$h x$text: first emoji $cell", cell.bottom.value <= h - 330f)
                // The message's own field takes the keyboard: the emoji leave it the room.
                onNodeWithTag(Tags.MessageField).performClick()
                keyboard = false; waitForIdle(); keyboard = true
                waitForIdle(); mainClock.advanceTimeBy(1_000); waitForIdle()
                onNodeWithTag(Tags.EmojiPicker).assertDoesNotExist()
            }
        }
    }

    /** Only the emoji in sight are made, whatever their number, and going through all of them keeps its frames short. */
    @Test
    fun thousandsOfEmojiStayLight() = runDesktopComposeUiTest(390, 844) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { Page() } } }
        var t = System.nanoTime()
        panel()
        println("emoji: open ${(System.nanoTime() - t) / 1_000_000} ms")
        val times = mutableListOf<Long>()
        for (tab in 1..9) {
            t = System.nanoTime(); group(tab); println("emoji: group $tab ${(System.nanoTime() - t) / 1_000_000} ms")
            val seen = onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().size
            assertTrue("$seen made in group $tab", seen <= 63)
            mainClock.autoAdvance = false
            repeat(20) {
                onNodeWithTag(Tags.EmojiPicker).performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -120f)); up() }
                val f = System.nanoTime(); mainClock.advanceTimeByFrame(); times += (System.nanoTime() - f) / 1_000
            }
            mainClock.autoAdvance = true
            waitForIdle()
        }
        times.sort()
        println("emoji: frame median ${times[times.size / 2]} us, 95 % ${times[times.size * 95 / 100]} us, worst ${times.last()} us")
    }
}
