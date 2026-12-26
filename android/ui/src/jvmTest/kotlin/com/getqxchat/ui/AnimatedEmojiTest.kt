package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MotionLevel
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.AnimatedEmoji
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.EmojiAloneTag
import com.getqxchat.ui.screens.EmojiData
import com.getqxchat.ui.screens.EmojiPlaying
import com.getqxchat.ui.screens.MaxPlaying
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.emojiFile
import com.getqxchat.ui.screens.emojiOnly
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import kotlin.math.roundToInt
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Animated Noto emoji in the app, the web's rules:
// emoji-only messages and reaction chips animate, emoji inside text stay
// glyphs; reduced motion keeps all of them static; an emoji off screen
// does not play; at most MaxPlaying play at once; nothing is fetched.
// Screens: emojianim-<what>-<phone|desktop>-<light|dark>[-<lang>]-app.png in qxp.shots.
@OptIn(ExperimentalTestApi::class)
class AnimatedEmojiTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/emoji").apply { mkdirs() }
    private val en by lazy { runBlocking { EmojiData.load("en") } }

    private val animated = SemanticsMatcher.keyIsDefined(EmojiPlaying)
    private val playing = SemanticsMatcher.expectValue(EmojiPlaying, true)

    @Test
    fun oneToThreeEmojiAloneAreAnEmojiOnlyMessage() {
        val only = { t: String -> emojiOnly(t, en::isEmoji) }
        assertEquals(listOf("🎉"), only("🎉"))
        assertEquals(listOf("🎉", "👍🏽", "❤️"), only(" 🎉 👍🏽❤️ "))
        assertEquals(listOf("👩🏻‍❤️‍💋‍👨🏼"), only("👩🏻‍❤️‍💋‍👨🏼"))
        assertEquals(listOf("🇫🇷", "1️⃣"), only("🇫🇷1️⃣"))
        for (t in listOf("", "  ", "hi", "great 🎉", "🎉!", "🎉🎉🎉🎉", "❤", "👍👍👍👍", "x🎉")) assertNull(t, only(t))
    }

    @Test
    fun everyEmojiHasItsBundledFile() {
        assertEquals("files/emoji/anim/2764_fe0f.webp", emojiFile("❤️"))
        assertEquals("files/emoji/anim/1f44d_1f3fd.webp", emojiFile("👍🏽"))
        val loader = AnimatedEmojiTest::class.java.classLoader
        val found = en.base.count { loader.getResource("composeResources/com.getqxchat.ui.res/${emojiFile(it)}") != null }
        // 879 animations, skin tones included: 609 of the 1923 base emoji.
        assertTrue("$found of ${en.base.size}", found > 600)
    }

    private val bob = Contact(ContactId("b"), "Bob", verified = true)
    private val now = 1_764_000_000_000L
    private val messages = listOf(
        Message(MessageId("1"), false, "great party 🎉 see you", now - 120_000, Delivery.Received, reactions = listOf(Reaction("❤️", 2, true), Reaction("😂", 1, false))),
        Message(MessageId("2"), true, "🥳🎉", now - 60_000, Delivery.Received),
        Message(MessageId("3"), false, "👍🏽", now - 30_000, Delivery.Received),
    )

    @Composable
    private fun Chat() = ConversationScreen(Conversation(bob, messages, withheld = false, sending = false), ConversationActions({}, {}, {}, {}))

    private fun ComposeUiTest.waitPlaying(n: Int) = waitUntil(timeoutMillis = 15_000) { onAllNodes(playing, useUnmergedTree = true).fetchSemanticsNodes().size == n }

    @Test
    fun emojiOnlyMessagesAndReactionsAnimateInlineEmojiDoNot() = runComposeUiTest {
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { Chat() } } }
        // 🥳 🎉 and 👍🏽 alone, the two reaction chips: five; the 🎉 inside the first message is text.
        waitPlaying(5)
        assertEquals(2, onAllNodesWithTag(EmojiAloneTag, useUnmergedTree = true).fetchSemanticsNodes().size)
        val shownAsAnimation = onAllNodes(animated, useUnmergedTree = true).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }
        assertEquals(listOf("❤️", "😂", "🥳", "🎉", "👍🏽").sorted(), shownAsAnimation.filterNotNull().sorted())
    }

    @Test
    fun reducedMotionKeepsEveryEmojiAGlyph() = runComposeUiTest {
        setContent {
            QxTheme(Appearance(motion = MotionLevel.Reduced), dark = false, contrast = Contrast.Standard, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { Chat() } }
        }
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag(EmojiAloneTag, useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        waitForIdle()
        assertEquals(0, onAllNodes(animated, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun anEmojiOffScreenDoesNotPlayAndNoMoreThanTheCapPlay() = runComposeUiTest {
        // 20 emoji in a 300 dp column that scrolls: all composed, six wholly on screen.
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(200.dp, 300.dp)) {
                    Column(Modifier.height(300.dp).verticalScroll(rememberScrollState())) { repeat(20) { AnimatedEmoji("🎉", 48.dp) } }
                }
            }
        }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(animated, useUnmergedTree = true).fetchSemanticsNodes().size == 20 }
        // Those on screen play (fewer than MaxPlaying, so none waits for a slot); those off it do not.
        assertTrue(300 / 48 + 1 < MaxPlaying)
        waitUntil(timeoutMillis = 15_000) { onAllNodes(playing, useUnmergedTree = true).fetchSemanticsNodes().size >= 6 }
        Thread.sleep(300)
        waitForIdle()
        val nodes = onAllNodes(animated, useUnmergedTree = true).fetchSemanticsNodes()
        for ((i, n) in nodes.withIndex()) {
            // Bounds in root are clipped to the screen: whole bounds are wholly on screen, none wholly off.
            val shown = n.boundsInRoot.height.roundToInt()
            if (shown == n.size.height) assertTrue("emoji $i on screen", n.config[EmojiPlaying])
            if (shown == 0) assertFalse("emoji $i off screen", n.config[EmojiPlaying])
        }
        assertEquals(13, nodes.count { it.boundsInRoot.height == 0f })
    }

    @Test
    fun atMostMaxPlayingPlayAtOnce() = runComposeUiTest {
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(400.dp, 800.dp)) { Column { repeat(MaxPlaying + 4) { AnimatedEmoji("🎉", 24.dp) } } }
            }
        }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(animated, useUnmergedTree = true).fetchSemanticsNodes().size == MaxPlaying + 4 }
        waitPlaying(MaxPlaying)
        Thread.sleep(1_000)
        waitForIdle()
        assertEquals(MaxPlaying, onAllNodes(playing, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun theFramesMove() = runComposeUiTest {
        // 160 dp of emoji in the middle of 200 dp of page, at density 1 in the test window.
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(200.dp)) { Box(contentAlignment = Alignment.Center) { AnimatedEmoji("😂", 160.dp) } } } }
        waitPlaying(1)
        val first = onRoot().captureToImage().toAwtImage()
        // Frames follow the wall clock, not the test clock.
        Thread.sleep(700)
        waitForIdle()
        val later = onRoot().captureToImage().toAwtImage()
        val w = first.width
        val h = first.height
        val differ = (0 until w step 4).sumOf { x -> (0 until h step 4).count { y -> first.getRGB(x, y) != later.getRGB(x, y) } }
        assertNotEquals(0, differ)
        // Transparent around the face, on either frame: the page shows through
        // (a pack that lost the alpha drew black and white boxes there).
        val page = first.getRGB(1, 1)
        for (image in listOf(first, later)) for ((x, y) in listOf(23 to 23, w - 24 to 23, 23 to h - 24, w - 24 to h - 24)) {
            assertEquals("corner $x,$y", page, image.getRGB(x, y))
        }
        // A coloured emoji, not a blank square.
        val colours = (0 until w step 4).flatMap { x -> (0 until h step 4).map { y -> first.getRGB(x, y) } }.toSet()
        assertTrue(colours.size > 20)
    }

    @Test
    fun drawingEmojiFetchesNothing() {
        val asked = mutableListOf<URI>()
        val before = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> {
                asked += uri
                return listOf(Proxy.NO_PROXY)
            }
            override fun connectFailed(uri: URI, sa: SocketAddress, ioe: IOException) {}
        })
        try {
            runComposeUiTest {
                setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { Chat() } } }
                waitPlaying(5)
                Thread.sleep(500)
                waitForIdle()
            }
        } finally {
            ProxySelector.setDefault(before)
        }
        assertEquals(emptyList<URI>(), asked)
    }

    // Screens.

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "emojianim-$name-app.png"))
    }

    private fun all(name: String, reduced: Boolean = false, languages: List<Pair<String, Strings>> = listOf("" to English), content: @Composable () -> Unit, check: ComposeUiTest.() -> Unit) {
        for ((lang, strings) in languages) for ((form, size) in listOf("phone" to DpSize(390.dp, 844.dp), "desktop" to DpSize(1280.dp, 800.dp))) for (dark in listOf(false, true)) runComposeUiTest {
            setContent {
                QxTheme(Appearance(motion = if (reduced) MotionLevel.Reduced else MotionLevel.Expressive), dark = dark, contrast = Contrast.Standard, strings = strings) {
                    Surface(Modifier.size(size)) { content() }
                }
            }
            check()
            shot("$name-$form-${if (dark) "dark" else "light"}${if (lang.isEmpty()) "" else "-$lang"}")
        }
    }

    private val languages = listOf("en" to English, "fr" to French, "es" to Spanish, "ru" to Russian, "pl" to Polish)

    @Test
    fun conversationAnimatedInFiveLanguages() = all("chat", languages = languages, content = { Chat() }) {
        waitPlaying(5)
        // A frame well into the animation, not the first.
        Thread.sleep(600)
    }

    @Test
    fun pickerStaysStatic() = all("picker", content = { Chat() }) {
        onNodeWithTag(Tags.EmojiButton).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(playing, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // The grid is glyphs, as on the web (where they move only under the pointer).
        assertEquals(0, onAllNodes(animated and hasAnyAncestor(hasTestTag(Tags.EmojiPicker)), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue(onAllNodes(hasTestTag(Tags.EmojiCell), useUnmergedTree = true).fetchSemanticsNodes().size > 20)
    }

    private val settings = SettingsState(
        login = "bobf85753", identityKey = "221543766162011716104842590948", configNumber = 1,
        account = AccountSettings(PrivacyProfile.Standard, typing = true, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        device = DeviceSettings(notificationsEnabled = false, mediaCacheMb = 500),
    )

    @Test
    fun theCreditInFiveLanguages() = all("licences", languages = languages, content = {
        SettingsSectionScreen(SettingsSection.About, settings, SettingsActions({}, {}, {}), back = null, subject = "licences")
    }) {
        waitUntil(timeoutMillis = 10_000) { onAllNodes(SemanticsMatcher("credit") { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { "Noto Emoji Animation" in it.text } == true }).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun conversationReducedMotion() = all("chat-reduced", reduced = true, content = { Chat() }) {
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag(EmojiAloneTag, useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
    }

    @Test
    fun reactionChipsUpClose() = all("reactions", content = {
        val many = Message(MessageId("9"), false, "Who is in for Friday?", now, Delivery.Received, reactions = listOf("❤️", "😂", "👍🏽", "🎉", "🔥", "😮").mapIndexed { i, e -> Reaction(e, i + 1, i == 0) })
        ConversationScreen(Conversation(bob, listOf(many), withheld = false, sending = false), ConversationActions({}, {}, {}, {}))
    }) {
        waitPlaying(6)
        Thread.sleep(400)
    }

    /** One more frame can be drawn after its emoji has gone or changed: a closed bitmap would bring the whole program down. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aClosedAnimationDrawsNothing() = androidx.compose.ui.test.runComposeUiTest {
        val gone = kotlinx.coroutines.runBlocking { com.getqxchat.ui.screens.loadEmojiAnimation("🎉") }!!
        gone.close()
        setContent { androidx.compose.foundation.Canvas(Modifier.size(24.dp)) { with(gone) { draw() } } }
        onRoot().captureToImage()
    }
}
