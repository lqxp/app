package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ChatFlags
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.BarSizes
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatRowAction
import com.getqxchat.ui.screens.ChatRowConfirmContent
import com.getqxchat.ui.screens.ChatRowMenuContent
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.Me
import com.getqxchat.ui.screens.PileActions
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.pileGround
import com.getqxchat.ui.screens.unreadTotal
import com.getqxchat.ui.state.ChatPreview
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.chatSheet
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The shell, the chat list and the page without anybody, with the people of the approved drawings
// (their pictures are plain ones of the same colours). Pictures go to qxp.shots/pages.
@OptIn(ExperimentalTestApi::class)
class PagesShellTest {
    private val out = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/pages").apply { mkdirs() }
    private val day = 86_400_000L
    private val noon = System.currentTimeMillis() / day * day + 2 * 3_600_000L

    private fun picture(colour: Int) = Picture(
        BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB).apply {
            val g = createGraphics()
            g.color = Color(colour); g.fillRect(0, 0, 96, 96)
            g.color = Color(colour).darker(); g.fillOval(24, 20, 48, 48); g.fillOval(8, 66, 80, 60)
            g.dispose()
        }.toComposeImageBitmap(),
    )

    private fun person(id: String, name: String, verified: Boolean = false, group: Group? = null) = Contact(ContactId(id), name, verified = verified, group = group)
    private val clearnet = person("1", "Clearnet", true)
    private val lan = person("2", "LAN à Brest", group = Group(5, null, false, false, 0))
    private val ips = person("3", "ips")
    private val people = listOf(clearnet, lan, ips, person("4", "kisakay", true), person("5", "iHorizon"), person("6", "101"), person("7", "Yann Le Bihan"))
    private val pictures = mapOf(clearnet.id to picture(0x2f5788), ips.id to picture(0x303030), ContactId("4") to picture(0x6b4a3a), ContactId("5") to picture(0xc43a78), ContactId("6") to picture(0x9c8a68))
    private val previews = mapOf(
        clearnet.id to ChatPreview("Je t’envoie ça ce soir", true, noon + 600_000),
        lan.id to ChatPreview("@Snayz tu joues ?", false, noon + 500_000, unread = 1, mention = true, group = true, sender = "kisakay"),
        ips.id to ChatPreview(null, false, noon + 400_000, unread = 2, kind = MessageKind.Attachment(FileKind.Voice, 1, null, 42_000)),
        ContactId("4") to ChatPreview("le chat dort encore sur le clavier", false, noon + 300_000),
        ContactId("5") to ChatPreview("ok", false, noon - day, draft = "On se voit ce soir"),
        ContactId("6") to ChatPreview("Merci, ça marche", false, noon - 3 * day, muted = true),
        ContactId("7") to ChatPreview("le serveur tient", false, noon - 5 * day),
    )

    private fun phase(contacts: List<Contact> = people, connection: Connection = Connection.Online, open: Contact? = null) = Phase.Chats(
        "Snayz", contacts, connection, false, emptyList(), open?.let { Conversation(it, emptyList(), withheld = false, sending = false) }, null, null, null,
        hasChannel = true, previews = previews, pictures = pictures, myPicture = picture(0x5a2a80), myStatus = StatusKind.Online,
    )

    private val quiet = ChatsActions({}, {}, {}, { _, _ -> }, search = {}, saved = {})

    /** A code of the real size, its modules drawn from the text. */
    private fun code(text: String): QrMatrix {
        val n = 41
        val random = java.util.Random(text.hashCode().toLong())
        fun eye(x: Int, y: Int): Boolean? {
            for ((a, b) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
                val u = x - a; val v = y - b
                if (u in -1..7 && v in -1..7) return u in 0..6 && v in 0..6 && (u == 0 || u == 6 || v == 0 || v == 6 || (u in 2..4 && v in 2..4))
            }
            return null
        }
        return QrMatrix(n, List(n * n) { i -> random.nextBoolean().let { bit -> eye(i % n, i / n) ?: bit } })
    }

    private var clock = 1_000_000L
    private val url = "https://qxchat.example/#/join?invite=Zk3vPq8sTn5yBc1xLw7eRj4uMg9hAd2f"
    private fun pile(online: Boolean = true) = PileActions(
        link = { if (online) url else throw CoreFailure.Network }, qr = ::code,
        newCode = { InviteCode("8QXT-3M7C", clock + 581_000) },
        useCode = { throw CoreFailure.NotFound }, useLink = { throw CoreFailure.Invalid }, now = { clock },
    )

    @Composable
    private fun App(state: Phase.Chats, actions: ChatsActions = quiet, dark: Boolean = true, again: Int = 0, navigate: (Destination) -> Unit = {}, start: Destination = Destination.Chats) {
        val nobody = state.contacts.isEmpty()
        val open = state.open
        AdaptiveHome(
            start, navigate, {}, { m, w -> ChatList(state, actions, m, w == com.getqxchat.ui.screens.WidthClass.Compact, again, beside = true) },
            open?.let { { m, _ -> com.getqxchat.ui.screens.ConversationScreen(it, com.getqxchat.ui.screens.ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}), m) } },
            me = Me(state.me, state.myPicture, state.myStatus), unread = unreadTotal(state),
            ground = if (nobody) pileGround(state.hasChannel) else androidx.compose.ui.graphics.Color.Unspecified,
            page = open?.let { chatSheet(it.contact.displayName, state.pictures[it.contact.id], null, dark).colour } ?: androidx.compose.ui.graphics.Color.Unspecified,
            whole = nobody,
        )
    }

    private val locale = Locale.getDefault()

    /** The pictures are in French; the tests that follow are not. */
    @org.junit.After
    fun giveTheLanguageBack() = Locale.setDefault(locale)

    private fun shoot(name: String, w: Int, h: Int, dark: Boolean, strings: Strings = French, text: Float = 1f, platform: PlatformFeatures = PlatformFeatures(shareText = {}), check: Boolean = true, act: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        Locale.setDefault(if (strings === French) Locale.FRANCE else Locale.UK)
        val scale = 2f
        runDesktopComposeUiTest((w * scale).toInt(), (h * scale).toInt()) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(scale, text), LocalPlatform provides platform) {
                    QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(w.dp, h.dp)) { content() } }
                }
            }
            waitForIdle()
            act()
            waitForIdle()
            val full = "pages-$name-${w}x$h-${if (dark) "sombre" else "clair"}${if (text != 1f) "-${(text * 100).toInt()}" else ""}"
            if (check) assertAccessible(full)
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "$full.png"))
        }
    }

    @Test
    fun listShots() {
        for (dark in listOf(true, false)) {
            shoot("liste", 390, 844, dark) { App(phase(), dark = dark) }
            shoot("hors-ligne", 390, 844, dark) { App(phase(connection = Connection.Offline), dark = dark) }
            shoot("ordi", 1440, 900, dark, platform = PlatformFeatures(enterSends = true)) { App(phase(open = clearnet), dark = dark) }
        }
        shoot("liste", 320, 640, true) { App(phase()) }
        shoot("liste", 390, 844, true, text = 2f) { App(phase()) }
        shoot("ordi", 1440, 900, true, text = 2f) { App(phase(open = clearnet)) }
        shoot("ordi", 1024, 540, true) { App(phase(open = clearnet)) }
        shoot("moyen", 700, 900, true) { App(phase()) }
    }

    @Test
    fun pileShots() {
        val online = quiet.copyPile(pile())
        val alone = phase(emptyList())
        for (dark in listOf(true, false)) {
            shoot("pile-code", 390, 844, dark) { App(alone, online, dark) }
            for (sheet in listOf("Share", "Link", "Code")) {
                shoot("pile-$sheet", 390, 844, dark, act = { onNodeWithTag(Tags.PileSheet + sheet).performClick() }) { App(alone, online, dark) }
                shoot("pile-$sheet", 1440, 900, dark, platform = PlatformFeatures(), act = { onNodeWithTag(Tags.PileSheet + sheet).performClick() }) { App(alone, online, dark) }
            }
            shoot("pile-code", 1440, 900, dark, platform = PlatformFeatures()) { App(alone, online, dark) }
            shoot("pile-hors-ligne", 390, 844, dark, check = false) { App(phase(emptyList(), Connection.Offline), quiet, dark) }
            shoot("pile-mon-code", 390, 844, dark, act = { onNodeWithTag(Tags.PileSheet + "Code").performClick(); onNodeWithTag(Tags.NewCode).performClick() }) { App(alone, online, dark) }
            shoot("pile-faux", 390, 844, dark, act = {
                onNodeWithTag(Tags.PileSheet + "Code").performClick()
                onNodeWithTag(Tags.CodeField).performTextInput("k7mp-49tr")
                onNodeWithTag(Tags.Submit).performClick()
            }) { App(alone, online, dark) }
        }
        shoot("pile-code", 320, 568, true) { App(alone, online) }
        shoot("pile-code", 390, 844, true, text = 2f) { App(alone, online) }
        shoot("pile-code", 1024, 700, true, text = 2f, platform = PlatformFeatures()) { App(alone, online) }
    }

    @Test
    fun menuShots() {
        val sheet = @Composable { dark: Boolean -> chatSheet("Clearnet", pictures[clearnet.id], null, dark) }
        for (dark in listOf(true, false)) {
            shoot("menu", 390, 420, dark) { sheet(dark).let { Surface(color = it.colour) { ChatRowMenuContent(clearnet, ChatFlags(), false, it) {} } } }
            shoot("effacer", 390, 420, dark) { sheet(dark).let { Surface(color = it.colour) { ChatRowConfirmContent(ChatRowAction.Clear, "Clearnet", {}, it) {} } } }
        }
    }

    private fun ChatsActions.copyPile(p: PileActions) = ChatsActions(open, newContact, resumeAfterSplitView, dismissAlarm, search = search, saved = saved, pile = p)

    @Test
    fun theBarHasTheApprovedSizes() {
        val one = BarSizes(1f, 12f)
        assertEquals(listOf(24f, 44f, 54f, 58f), listOf(one.icon, one.base, one.end, one.height))
        // The icon stops at 32 however large the text.
        assertEquals(32f, BarSizes(2f, 14f).icon)
    }

    @Test
    fun theOtherPlacesSayWhatIsNew() = runComposeUiTest {
        var at by mutableStateOf(Destination.Chats)
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { App(phase(), navigate = { at = it }, start = at) } } }
        onNodeWithTag(Tags.nav(Destination.Chats)).assertIsSelected().assertContentDescriptionEquals(English.ui.navChats)
        onNodeWithTag(Tags.nav(Destination.Calls)).performClick()
        waitForIdle()
        assertEquals(Destination.Calls, at)
        onNodeWithTag(Tags.nav(Destination.Calls)).assertIsSelected()
        onNodeWithTag(Tags.nav(Destination.Chats)).assertContentDescriptionEquals("${English.ui.navChats}, 3 new messages")
    }

    @Test
    fun aMutedChatCountsOnlyWhenItNamesUs() {
        fun total(p: ChatPreview) = unreadTotal(phase().copy(previews = mapOf(ips.id to p)))
        val p = ChatPreview("x", false, 0, unread = 4)
        assertEquals(4, total(p))
        assertEquals(0, total(p.copy(muted = true)))
        assertEquals(4, total(p.copy(muted = true, mention = true)))
    }

    @Test
    fun theOpenPlaceChosenAgainGoesToTheTopThenToTheFirstNewChat() = runComposeUiTest {
        var again by mutableIntStateOf(0)
        val many = (1..40).map { person("n$it", "Person $it") }
        val old = many.associate { it.id to ChatPreview("x", false, noon - it.id.raw.drop(1).toInt() * 60_000L, unread = if (it.id.raw == "n30") 1 else 0) }
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { App(phase(many).copy(previews = old), again = again) } } }
        onNodeWithTag(Tags.ChatRows).performTouchInput { swipeUp() }
        waitForIdle()
        onNodeWithText("Person 1", useUnmergedTree = true).assertDoesNotExist()
        again++
        waitForIdle()
        onNodeWithText("Person 1", useUnmergedTree = true).assertIsDisplayed()
        again++
        waitForIdle()
        onNodeWithText("Person 30", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun pulledDownTheListShowsItsSearchField() = runComposeUiTest {
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { App(phase()) } } }
        onNodeWithTag(Tags.Search).assertDoesNotExist()
        onNodeWithTag(Tags.ChatRows).performTouchInput { swipeDown() }
        waitForIdle()
        onNodeWithTag(Tags.Search).assertIsDisplayed().performTextInput("yann")
        waitForIdle()
        onNodeWithText("Yann Le Bihan", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText("kisakay", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun oneSheetOfThePileIsAlwaysOpen() = runComposeUiTest {
        setContent { QxTheme(dark = true, strings = English) { CompositionLocalProvider(LocalPlatform provides PlatformFeatures()) { Surface(Modifier.size(390.dp, 844.dp)) { App(phase(emptyList()), quiet.copyPile(pile())) } } } }
        onNodeWithText(English.pile.scanMe, useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag(Tags.PileSheet + "Share").performClick()
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag(Tags.PileLink).assertIsDisplayed()
        onNodeWithText(English.pile.myCode, useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag(Tags.CopyLink).performClick()
        onNodeWithText(English.pile.linkCopied, useUnmergedTree = true).assertExists()
        // Its own heading again: back to our code.
        onNodeWithTag(Tags.PileSheet + "Share").performClick()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText(English.pile.scanMe, useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag(Tags.PileLink).assertDoesNotExist()
        // The last sheet ends where the bar begins.
        val last = onNodeWithTag(Tags.PileSheet + "QxChat").getBoundsInRoot()
        assertTrue("$last", kotlin.math.abs(last.bottom.value - onNodeWithTag(Tags.NavBar).getBoundsInRoot().top.value) < 1f)
    }

    @Test
    fun aWrongLinkSaysSoAndKeepsTheText() = runComposeUiTest {
        setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { App(phase(emptyList()), quiet.copyPile(pile())) } } }
        onNodeWithTag(Tags.PileSheet + "Link").performClick()
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag(Tags.LinkField).performTextInput("https://example.org")
        onNodeWithTag(Tags.Submit).performClick()
        waitForIdle()
        onNodeWithText(English.pile.notALink).assertIsDisplayed()
        onNodeWithText("https://example.org").assertExists()
    }
}
