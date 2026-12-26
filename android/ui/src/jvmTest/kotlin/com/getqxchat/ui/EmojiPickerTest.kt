package com.getqxchat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.EmojiPrefs
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.EmojiCategory
import com.getqxchat.ui.screens.EmojiData
import com.getqxchat.ui.screens.EmojiPicker
import com.getqxchat.ui.screens.EmojiPrefsStore
import com.getqxchat.ui.screens.LocalEmojiPrefs
import com.getqxchat.ui.screens.ShortcodeSuggestions
import com.getqxchat.ui.screens.SkinTones
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.shortcodeAt
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The emoji picker: every RGI emoji with CLDR names in five
// languages, skin tones, recents kept by the core, `:shortcode`
// suggestions. Screens are saved as emoji-<what>-<phone|desktop>-<light|dark>-app.png
// in the directory named by qxp.shots (build/screenshots/emoji otherwise).
@OptIn(ExperimentalTestApi::class)
class EmojiPickerTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/emoji").apply { mkdirs() }
    private val fr by lazy { runBlocking { EmojiData.load("fr") } }

    @Test
    fun theDataIsTheRgiSetWithNamesInEveryLanguage() = runBlocking {
        val en = EmojiData.load("en")
        assertEquals(EmojiCategory.entries.toSet(), en.groups.keys)
        assertTrue(en.base.none { e -> SkinTones.any { it in e } })
        assertEquals(en.base.size, en.base.toSet().size)
        assertTrue(en.isEmoji("👍🏽") && !en.isEmoji("👍👍") && !en.isEmoji("x"))
        for (lang in listOf("fr", "es", "ru", "pl", "xx")) assertTrue(lang, EmojiData.load(lang).base.size == en.base.size)
        assertEquals("visage riant aux larmes", fr.name("😂"))
        assertTrue(fr.matches("❤️", "coeur") && fr.matches("❤️", "heart") && fr.matches("🐱", "chat"))
        assertFalse(fr.matches("🐱", ""))
        assertTrue(EmojiData.load("ru").matches("🐱", "кош"))
        assertTrue("👍" in fr.search("pouce"))
        assertEquals(emptyList<String>(), fr.search("zzzqqq"))
        assertEquals(listOf("🥳", "🎉"), EmojiData.load("en").suggest("party").take(2))
    }

    @Test
    fun skinTonesFollowUnicode() {
        assertEquals("👍🏽", fr.withTone("👍", SkinTones[2]))
        assertEquals("😀", fr.withTone("😀", SkinTones[2]))
        assertEquals("👍", fr.withTone("👍", ""))
        // Every toned form the picker offers is one the core accepts.
        for (t in SkinTones) for (e in fr.base) assertTrue(e, fr.isEmoji(fr.withTone(e, t)))
    }

    @Test
    fun onlyAColonAtAWordStartOpensShortcodes() {
        for (text in listOf("", ":", ":a", "10:30", "a:bc", "http://example", "::sm", ": sm", ":sm ile", ":" + "a".repeat(33), "see:smile", ":sm:")) {
            assertNull(text, shortcodeAt(text))
        }
        assertEquals("sm", shortcodeAt(":sm"))
        assertEquals("thumbs_up", shortcodeAt("hi :thumbs_up"))
        assertEquals("cœur", shortcodeAt("hi\n:cœur"))
        assertEquals("сердце", shortcodeAt(":сердце"))
    }

    @Test
    fun theStoreShowsWhatTheCoreAnswers() = runComposeUiTest {
        val calls = mutableListOf<String>()
        lateinit var store: EmojiPrefsStore
        setContent { A11yScale {
            val scope = rememberCoroutineScope()
            store = remember {
                EmojiPrefsStore(
                    scope,
                    read = { calls += "read"; EmojiPrefs(listOf("🎉"), 2) },
                    use = { calls += "use $it"; EmojiPrefs(listOf(it, "🎉"), 2) },
                    tone = { calls += "tone $it"; EmojiPrefs(listOf("🎉"), it) },
                )
            }
        }}
        runOnIdle { store.load(); store.load() }
        waitUntil { store.prefs.value.recent == listOf("🎉") }
        runOnIdle { store.used("👍") }
        waitUntil { store.prefs.value.recent == listOf("👍", "🎉") }
        runOnIdle { store.setTone(4) }
        waitUntil { store.prefs.value.tone == 4 }
        assertEquals(listOf("read", "use 👍", "tone 4"), calls)
    }

    private val bob = Contact(ContactId("b"), "Bob", verified = true)
    private val now = System.currentTimeMillis()
    private val messages = listOf(Message(MessageId("1"), false, "hi Alice", now - 60_000, Delivery.Received))

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        assertAccessible("emoji-$name")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "emoji-$name-app.png"))
    }

    /** Renders [content] on a phone and a desktop window, light and dark, with [prefs] kept, runs [check], saves each. */
    private fun all(name: String, prefs: EmojiPrefs = EmojiPrefs(), strings: Strings = English, content: @Composable () -> Unit, check: ComposeUiTest.() -> Unit = {}) {
        for ((form, size) in listOf("phone" to DpSize(390.dp, 844.dp), "desktop" to DpSize(1280.dp, 800.dp))) for (dark in listOf(false, true)) runComposeUiTest {
            setContent { A11yScale {
                val scope = rememberCoroutineScope()
                val store = remember { EmojiPrefsStore(scope, read = { prefs }, use = { EmojiPrefs(listOf(it) + prefs.recent, prefs.tone) }, tone = { prefs.copy(tone = it) }) }
                QxTheme(dark = dark, strings = strings) {
                    CompositionLocalProvider(LocalEmojiPrefs provides store) { Surface(Modifier.size(size)) { content() } }
                }
            }}
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() || onAllNodesWithTag(Tags.ShortcodeOption).fetchSemanticsNodes().isNotEmpty() || onAllNodesWithTag(Tags.EmojiPicker).fetchSemanticsNodes().isEmpty() }
            check()
            shot("$name-$form-${if (dark) "dark" else "light"}")
        }
    }

    @Composable
    private fun Chat() = ConversationScreen(Conversation(bob, messages, withheld = false, sending = false), ConversationActions({}, {}, {}, {}))

    private fun ComposeUiTest.openPicker() {
        onNodeWithTag(Tags.EmojiButton).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun pickerFirstOpen() = all("picker", content = { Chat() }) { openPicker() }

    @Test
    fun pickerWithRecentsAndATone() = all("picker-recents", EmojiPrefs(listOf("🎉", "👍🏽", "❤️"), 3), content = { Chat() }) {
        openPicker()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().size == 3 }
        onNodeWithTag(Tags.EmojiPicker).assertIsDisplayed()
    }

    @Test
    fun pickerSearchInFrench() = all("picker-search", strings = French, content = { Chat() }) {
        openPicker()
        onNodeWithTag(Tags.EmojiSearch).performTextInput("coeur")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun pickerNoResult() = all("picker-empty", content = { Chat() }) {
        openPicker()
        onNodeWithTag(Tags.EmojiSearch).performTextInput("zzzqqq")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun shortcodeSuggestionsInTheComposer() = all("shortcode", content = { Chat() }) {
        onNodeWithTag(Tags.MessageField).performTextInput("great :thumbs")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.ShortcodeOption).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aShortcodeSuggestionReplacesTheQuery() = runComposeUiTest {
        var text by mutableStateOf("great :thumbs_up")
        setContent { A11yScale { QxTheme(dark = false, strings = English) { Column { ShortcodeSuggestions(text) { text = it }; Text(text) } } }}
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.ShortcodeOption).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithTag(Tags.ShortcodeOption).onFirst().performClick()
        assertEquals("great 👍", text)
    }

    @Test
    fun aPickedEmojiBecomesRecent() = runComposeUiTest {
        lateinit var store: EmojiPrefsStore
        setContent { A11yScale {
            val scope = rememberCoroutineScope()
            store = remember { EmojiPrefsStore(scope, use = { EmojiPrefs(listOf(it)) }) }
            QxTheme(dark = false, strings = English) { CompositionLocalProvider(LocalEmojiPrefs provides store) { EmojiPicker(onPick = {}) } }
        }}
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithTag(Tags.EmojiCell).onFirst().performClick()
        waitUntil { store.prefs.value.recent == listOf("😀") }
    }
}
