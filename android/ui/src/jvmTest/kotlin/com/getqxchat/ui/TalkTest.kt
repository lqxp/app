package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.Lost
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.PollOption
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.core.Tick
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.FeedItem
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.Me
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.RUN_MAX
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.WidthClass
import com.getqxchat.ui.screens.feedOf
import com.getqxchat.ui.screens.pageSheet
import com.getqxchat.ui.screens.piecesOf
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO

/** The conversation page: how the messages are cut into surfaces, what each state of trust says, and its pictures. */
@OptIn(ExperimentalTestApi::class)
class TalkTest {
    private val out = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/talk").apply { mkdirs() }
    private val minute = 60_000L
    private val day = 86_400_000L
    private val noon = System.currentTimeMillis() / day * day + 12 * 3_600_000L

    private fun drawn(w: Int, h: Int, colour: Int) = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply {
        val g = createGraphics()
        g.paint = GradientPaint(0f, 0f, Color(colour).brighter(), 0f, h.toFloat(), Color(colour).darker())
        g.fillRect(0, 0, w, h)
        g.color = Color(colour); g.fillOval(w / 4, h / 5, w / 2, w / 2)
        g.dispose()
    }

    private fun photo(colour: Int) = AttachmentShown.Image(ByteArrayOutputStream().also { ImageIO.write(drawn(900, 600, colour), "png", it) }.toByteArray())

    private var n = 0
    private fun say(text: String?, at: Long, mine: Boolean = false, by: MemberId? = null, id: String = "m${n++}", tick: Tick? = if (mine) Tick.Read else null, kind: MessageKind = MessageKind.Text, more: Message.() -> Message = { this }) =
        Message(MessageId(id), mine, text, noon + at * minute, if (mine) Delivery.Confirmed else Delivery.Received, tick = tick, kind = kind, sender = by).more()

    private val clearnet = Contact(ContactId("1"), "Clearnet", verified = true)
    private val lan = Contact(ContactId("2"), "LAN à Brest", verified = false, group = Group(5, null, removed = false, locked = false, slowModeSeconds = 0))
    private val kis = GroupMember(MemberId("k"), "kisakay", null, me = false, mutedUntilMs = null)
    private val ips = GroupMember(MemberId("i"), "ips", null, me = false, mutedUntilMs = null)
    private val me = GroupMember(MemberId("me"), "Snayz", null, me = true, mutedUntilMs = null)
    private val picture = Picture(drawn(96, 96, 0x2f5788).toComposeImageBitmap())

    private val two = listOf(
        say("Le serveur est revenu ?", -300), say("Oui, depuis ce matin.", -299, true),
        say("J’ai refait la page des sauvegardes hier soir", 0), say("Tu peux regarder quand tu veux, rien ne presse", 1) { copy(reactions = listOf(Reaction("👍", 1, true), Reaction("🎉", 1, false))) },
        say("Je regarde", 5, true), say("C’est bien plus clair comme ça", 6, true) { copy(replyTo = Quote.Text(false, "J’ai refait la page des sauvegardes hier soir", false, MessageId("m2")), edited = true) },
        say("Je t’envoie ça ce soir", 12),
    )

    private val poll = Poll("On part quand ?", listOf(PollOption("Vendredi soir", listOf(kis.id, me.id, ips.id)), PollOption("Samedi après-midi", listOf(ips.id)), PollOption("Dimanche", emptyList())), multi = false, closed = false, voters = 3, ownChoices = 1, canClose = true)
    private val inGroup = listOf(
        say("Qui vient à la LAN ?", 0, by = kis.id), say("Il reste deux places dans la voiture", 1, by = kis.id),
        say("Moi", 2, by = ips.id), say("Pareil @kisakay", 4, true) { copy(seenBy = listOf(kis.id, ips.id)) },
        say(null, 8, by = kis.id, id = "poll", kind = MessageKind.Poll("On part quand ?")),
        say("Vendredi alors", 20, by = ips.id),
    )

    private fun chat(contact: Contact, messages: List<Message>, more: Conversation.() -> Conversation = { this }) =
        Conversation(contact, messages, withheld = false, sending = false, members = if (contact.group != null) listOf(me, kis, ips) else emptyList()).more()

    private fun acts(picture: Picture? = null, change: ConversationActions.() -> ConversationActions = { this }) =
        ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, profile = {}, search = {}, sendImage = {}, sendFile = {}, sendVoice = {}, picture = picture, now = { noon + 30 * minute }, unblock = {}).change()

    @Composable
    private fun App(open: Conversation, actions: ConversationActions) {
        val pictures = if (actions.picture != null) mapOf(open.contact.id to actions.picture) else emptyMap()
        val state = Phase.Chats("Snayz", listOf(clearnet, lan, Contact(ContactId("3"), "ips", false)).map { if (it.id == open.contact.id) open.contact else it }, Connection.Online, false, emptyList(), open, null, null, null, pictures = pictures)
        AdaptiveHome(
            Destination.Chats, {}, {}, { m, w -> ChatList(state, ChatsActions({}, {}, {}, { _, _ -> }, search = {}, saved = {}), m, w == WidthClass.Compact, 0, beside = true) },
            { m, w -> ConversationScreen(open, if (w == WidthClass.Compact || w == WidthClass.Medium) actions else actions.copy(back = null), m) },
            me = Me("Snayz"), page = pageSheet(open.contact, actions.picture, null).colour,
        )
    }

    private val silence = object : com.getqxchat.ui.core.VoiceRecorder {
        override suspend fun start(kbps: Int) = true
        override suspend fun stop(): com.getqxchat.ui.core.RecordedVoice? = null
        override fun cancel() {}
    }

    private val locale = Locale.getDefault()

    /** The pictures are in French; the tests that follow are not. */
    @org.junit.After
    fun giveTheLanguageBack() = Locale.setDefault(locale)

    private fun shoot(name: String, open: Conversation, actions: ConversationActions, w: Int = 390, h: Int = 844, dark: Boolean = true, text: Float = 1f, strings: Strings = French, check: Boolean = true, act: ComposeUiTest.() -> Unit = {}) {
        Locale.setDefault(if (strings === French) Locale.FRANCE else Locale.UK)
        val scale = 2f
        runDesktopComposeUiTest((w * scale).toInt(), (h * scale).toInt()) {
            setContent {
                CompositionLocalProvider(com.getqxchat.ui.screens.LocalSheetShift provides if (w == 1440) 235.dp else 0.dp, LocalDensity provides Density(scale, text), LocalPlatform provides PlatformFeatures(enterSends = w > 600, voiceRecorder = silence, pickFile = { null }, takePhoto = { null })) {
                    QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(w.dp, h.dp)) { App(open, actions) } }
                }
            }
            waitForIdle()
            act()
            // The photos are read off the screen's thread.
            Thread.sleep(200)
            waitForIdle()
            val full = "conv-$name-${w}x$h-${if (dark) "sombre" else "clair"}${if (text != 1f) "-${(text * 100).toInt()}" else ""}"
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$full.png"))
            if (check) assertAccessible(full)
        }
    }

    private fun ComposeUiTest.menuOf(text: String) = onNodeWithText(text).performTouchInput { longClick() }

    private val media = listOf(
        say(null, 0, id = "a", kind = MessageKind.Attachment(FileKind.Image, 400_000, null, null)), say(null, 0, id = "b", kind = MessageKind.Attachment(FileKind.Image, 400_000, null, null)),
        say(null, 0, id = "c", kind = MessageKind.Attachment(FileKind.Image, 400_000, null, null)), say("Prises hier", 1),
        say(null, 6, true, id = "f", kind = MessageKind.Attachment(FileKind.File, 2_400_000, "plan-de-la-salle.pdf", null)),
        say(null, 7, true, id = "v", kind = MessageKind.Attachment(FileKind.Voice, 9_000, null, 42_000, waveform = ByteArray(64) { ((it * 37) % 90 + 10).toByte() })),
    )
    private val shownMedia = mapOf(
        MessageId("a") to photo(0x4b7a9c), MessageId("b") to photo(0xa8643c), MessageId("c") to photo(0x4f7f4f),
        MessageId("f") to AttachmentShown.Remote, MessageId("v") to AttachmentShown.Voice(List(2_100) { ByteArray(20) }, 42_000),
    )
    private val states = listOf(
        say("Celui-ci est arrivé", 0, true, tick = Tick.Delivered), say("Celui-là attend le réseau", 1, true, tick = Tick.Sending),
        say(null, 10, kind = MessageKind.Deleted), say("Transféré d’ailleurs", 11) { copy(forwarded = true) },
        say("Ma correction", 16, true) { copy(lost = Lost.Edit, edited = true, pinned = true) }, say("Épinglé et gardé", 22) { copy(saved = true) },
    )

    @Test
    fun pages() {
        for (dark in listOf(true, false)) {
            shoot("deux", chat(clearnet, two), acts(picture), dark = dark)
            shoot("groupe", chat(lan, inGroup) { copy(polls = mapOf(MessageId("poll") to poll)) }, acts(), dark = dark)
            shoot("groupe-clos", chat(lan, inGroup) { copy(polls = mapOf(MessageId("poll") to poll.copy(closed = true, canClose = false))) }, acts(), dark = dark)
            shoot("fichiers", chat(clearnet, media) { copy(attachments = shownMedia) }, acts(picture), dark = dark)
            shoot("etats", chat(clearnet, states) { copy(pins = listOf(states[4])) }, acts(picture) { copy(offline = true) }, dark = dark)
            shoot("ordi", chat(clearnet, two), acts(picture), 1440, 900, dark)
            shoot("ordi-groupe", chat(lan, inGroup) { copy(polls = mapOf(MessageId("poll") to poll)) }, acts(), 1440, 900, dark)
            shoot("vide", chat(clearnet, emptyList()), acts(picture), dark = dark)
            shoot("vide-non-verifie", chat(clearnet.copy(verified = false), emptyList()), acts(picture), dark = dark)
            shoot("cle", chat(clearnet.copy(verified = false, keyChanged = true), two), acts(picture), dark = dark)
            shoot("bloque", chat(clearnet.copy(blocked = true), two), acts(picture), dark = dark)
        }
    }

    @Test
    fun smallAndLarge() {
        for ((w, h) in listOf(390 to 844, 320 to 640)) for (text in if (w == 320) listOf(1f, 2f) else listOf(2f)) {
            shoot("deux", chat(clearnet, two), acts(picture), w, h, text = text)
            shoot("groupe", chat(lan, inGroup) { copy(polls = mapOf(MessageId("poll") to poll)) }, acts(), w, h, text = text)
            shoot("fichiers", chat(clearnet, media) { copy(attachments = shownMedia) }, acts(picture), w, h, text = text)
            shoot("cle", chat(clearnet.copy(verified = false, keyChanged = true), two), acts(picture), w, h, text = text)
            shoot("vide", chat(clearnet.copy(verified = false), emptyList()), acts(picture), w, h, text = text)
        }
        shoot("ordi", chat(clearnet, two), acts(picture), 1024, 540)
        shoot("ordi", chat(clearnet, two), acts(picture), 1440, 900, text = 2f)
        shoot("tablette", chat(lan, inGroup) { copy(polls = mapOf(MessageId("poll") to poll)) }, acts(), 700, 900)
        val long = clearnet.copy(displayName = "Maximilienne-Alexandrine de la Rochefoucauld-Montbéliard", verified = false)
        val words = listOf(say("Anticonstitutionnellement".repeat(6), 0), say("مرحبا، هل وصلت الرسالة؟", 4), say("شكرا", 5, true), say("https://qxchat.example/une/adresse/tres/longue/qui/ne/se/coupe/pas/toute/seule", 9, true))
        shoot("longs", chat(long, words), acts(), 320, 640)
        shoot("arabe", chat(clearnet.copy(displayName = "أحمد بن عبد الله"), words), acts())
    }

    @Test
    fun menus() {
        for (dark in listOf(true, false)) {
            val open = chat(clearnet, two) { copy(canPin = true) }
            shoot("menu-moi", open, acts(picture), dark = dark) { menuOf("Je regarde") }
            shoot("menu-recu", open, acts(picture), dark = dark) { menuOf("Je t’envoie ça ce soir") }
            shoot("supprimer", open, acts(picture), dark = dark) { menuOf("Je regarde"); onNodeWithTag(Tags.DeleteAction).performClick() }
            shoot("modifier", open, acts(picture), dark = dark) { menuOf("Je regarde"); onNodeWithTag(Tags.EditAction).performClick() }
            shoot("repondre", open, acts(picture), dark = dark) { menuOf("Je t’envoie ça ce soir"); onNodeWithTag(Tags.ReplyAction).performClick(); onNodeWithTag(Tags.MessageField).performTextInput("Parfait") }
            shoot("plus", chat(lan, inGroup), acts(), dark = dark) { onNodeWithTag(Tags.MessageField).performTextInput("Salut"); onNodeWithTag(Tags.ComposerTray).performClick() }
            shoot("menu-ordi", open, acts(picture), 1440, 900, dark) { menuOf("Je regarde") }
        }
        shoot("menu-moi", chat(clearnet, two) { copy(canPin = true) }, acts(picture), 320, 640, text = 2f) { menuOf("Je regarde") }
    }

    @Test
    fun messagesOfOneAuthorMakeOneSurface() {
        fun m(id: String, at: Long, mine: Boolean = false, by: MemberId? = null, kind: MessageKind = MessageKind.Text) = say("x", at, mine, by, id, kind = kind)
        fun cut(vararg m: Message, divider: String? = null, imported: Int? = null) = feedOf(m.toList(), divider?.let(::MessageId), imported) { it / day }.map { i ->
            when (i) { is FeedItem.Run -> i.messages.joinToString("+") { it.id.raw }; is FeedItem.Day -> "day"; FeedItem.New -> "new"; FeedItem.Imported -> "imported"; is FeedItem.Timer -> "timer" }
        }
        assertEquals(listOf("day", "a+b", "c"), cut(m("a", 0), m("b", 3), m("c", 4, mine = true)))
        assertEquals("more than three minutes apart", listOf("day", "a", "b"), cut(m("a", 0), m("b", 4)))
        assertEquals("two members", listOf("day", "a", "b"), cut(m("a", 0, by = kis.id), m("b", 0, by = ips.id)))
        assertEquals("another day", listOf("day", "a", "day", "b"), cut(m("a", 0), m("b", 24 * 60)))
        assertEquals(listOf("day", "a", "new", "b"), cut(m("a", 0), m("b", 0), divider = "b"))
        assertEquals(listOf("day", "a", "imported", "b"), cut(m("a", 0), m("b", 0), imported = 1))
        assertEquals(listOf("day", "a", "imported"), cut(m("a", 0), imported = 1))
        assertEquals("a poll stands alone", listOf("day", "a", "p", "b"), cut(m("a", 0), m("p", 0, kind = MessageKind.Poll("?")), m("b", 0)))
        assertEquals(listOf("day", "a", "timer", "b"), cut(m("a", 0), m("t", 0, kind = MessageKind.ExpiryChange), m("b", 0)))
        val burst = feedOf(List(1_000) { m("b$it", 0) }, null, null) { 0 }
        assertTrue(burst.filterIsInstance<FeedItem.Run>().all { it.messages.size <= RUN_MAX })
        assertEquals("each has its own key", burst.size, burst.map { it.key }.toSet().size)
        val photo = MessageKind.Attachment(FileKind.Image, 1, null, null)
        assertEquals(listOf(2, 1), piecesOf(listOf(m("a", 0, kind = photo), m("b", 0, kind = photo), m("c", 0))).map { it.size })
    }

    @Test
    fun onlyACheckedKeySaysNobodyElseReads() = runComposeUiTest {
        var contact by androidx.compose.runtime.mutableStateOf(clearnet)
        var messages by androidx.compose.runtime.mutableStateOf(emptyList<Message>())
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat(contact, messages), acts()) } } }
        for (said in listOf(emptyList(), two.take(1))) {
            messages = said
            contact = clearnet
            waitForIdle()
            onNodeWithText(English.talk.introOnly("Clearnet")).assertIsDisplayed()
            onAllNodesWithTag(Tags.UnverifiedBanner).assertCountEqualsTo(0)
            contact = clearnet.copy(verified = false)
            waitForIdle()
            onNodeWithText(English.talk.introServer).assertIsDisplayed()
            onNodeWithText(English.talk.introOnly("Clearnet")).assertDoesNotExist()
            onNodeWithTag(Tags.UnverifiedBanner).assertIsDisplayed()
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEqualsTo(count: Int) = assertEquals(count, fetchSemanticsNodes().size)

    @Test
    fun aBlockedContactLeavesTheBarToOneButton() = runComposeUiTest {
        var asked = 0
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat(clearnet.copy(blocked = true), two), acts { copy(unblock = { asked++ }) }) } } }
        for (tag in listOf(Tags.MessageField, Tags.SendButton, Tags.VoiceCall, Tags.VideoCall)) onNodeWithTag(tag).assertDoesNotExist()
        onNodeWithTag(Tags.Unblock).performClick()
        assertEquals(1, asked)
    }

    @Test
    fun aPollIsClosedOnlyAfterAYes() = runComposeUiTest {
        val closed = mutableListOf<String>()
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat(lan, inGroup) { copy(polls = mapOf(MessageId("poll") to poll)) }, acts { copy(closePoll = { closed += it.raw }) }) } } }
        onNodeWithText(English.groups.closePoll, useUnmergedTree = true).performClick()
        assertEquals(emptyList<String>(), closed)
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        assertEquals(listOf("poll"), closed)
    }

    /** A thousand messages open as fast as ten do, and nothing is drawn while nothing changes. */
    @Test
    fun aThousandMessagesStayLazy() = runComposeUiTest {
        val many = List(1_000) { say("ligne $it", it * 4L - 4_000, mine = it % 2 == 0, id = "l$it") }
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat(clearnet, many), acts()) } } }
        waitForIdle()
        onNodeWithText("ligne 999").assertIsDisplayed()
        val composed = onAllNodesWithTag(Tags.Bubble).fetchSemanticsNodes().size
        assertTrue("$composed messages composed", composed < 60)
    }
}
