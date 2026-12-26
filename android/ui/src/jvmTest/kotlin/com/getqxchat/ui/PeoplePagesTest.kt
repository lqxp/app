package com.getqxchat.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import com.getqxchat.ui.screens.PollWriter
import com.getqxchat.ui.theme.sheetOf
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AdminAction
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.ForwardNeeds
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupAbout
import com.getqxchat.ui.core.GroupLogEntry
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.InviteLink
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.MemberListFingerprint
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.NotifyDetail
import com.getqxchat.ui.core.OwnProfile
import com.getqxchat.ui.core.ProfileStatus
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.DeleteAccountActions
import com.getqxchat.ui.screens.DeleteAccountBottomSheet
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.subjectsOf
import com.getqxchat.ui.screens.GroupSubject
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.Me
import com.getqxchat.ui.screens.OwnProfileActions
import com.getqxchat.ui.screens.OwnProfileEditor
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.PollComposerContent
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfilePane
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.screens.SharedMediaTags
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.forward.ForwardSheet
import com.getqxchat.ui.screens.forward.ForwardSheetContent
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.state.ChatWork
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.DeleteAccountSheet
import com.getqxchat.ui.state.GroupPolicy
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.PollDraft
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxTheme
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A profile, a group, the sheet one forwards in, a poll being written: as the app draws them, and what they do. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class PeoplePagesTest {
    private val out = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/people").apply { mkdirs() }
    private val noon = 1_767_225_600_000

    private fun painted(w: Int, h: Int, from: Int, to: Int) = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply {
        val g = createGraphics()
        g.paint = GradientPaint(0f, 0f, Color(from), w.toFloat(), h.toFloat(), Color(to))
        g.fillRect(0, 0, w, h)
        g.dispose()
    }
    private val banner = ByteArrayOutputStream().also { ImageIO.write(painted(512, 256, 0x244d6b, 0xd89a5b), "png", it) }.toByteArray()
    private val face = Picture(painted(96, 96, 0x3a6ea5, 0x16324f).toComposeImageBitmap())

    private val locale = Locale.getDefault()

    @After
    fun giveTheLanguageBack() = Locale.setDefault(locale)

    private fun draw(name: String?, w: Int, h: Int, dark: Boolean = true, strings: Strings = French, text: Float = 1f, keys: Int = 0, act: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        Locale.setDefault(if (strings === French) Locale.FRANCE else Locale.UK)
        val scale = if (name == null) 1f else 2f
        val insets = object : PlatformWindowInsets { override val ime = PlatformInsets(getBottom = { (keys * scale).toInt() }) }
        runDesktopComposeUiTest((w * scale).toInt(), (h * scale).toInt()) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(scale, text), LocalPlatformWindowInsets provides insets, LocalPlatform provides PlatformFeatures(screenPrivacy = w < 900, pickImage = { null })) {
                    QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(w.dp, h.dp)) { content() } }
                }
            }
            waitForIdle()
            act()
            waitForIdle()
            if (name != null) {
                val full = "people-$name-${w}x$h-${if (dark) "sombre" else "clair"}${if (text != 1f) "-${(text * 100).toInt()}" else ""}"
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$full.png"))
                assertAccessible(full)
                assertWholeWords(full)
            }
        }
    }

    /** The sizes every page is looked at in. */
    private fun everywhere(name: String, wide: Boolean = false, act: ComposeUiTest.() -> Unit = {}, content: @Composable (wide: Boolean) -> Unit) {
        draw(name, 390, 844, act = act) { content(false) }
        draw(name, 390, 844, dark = false, act = act) { content(false) }
        draw(name, 320, 640, text = 2f, act = act) { content(false) }
        if (wide) { draw(name, 1440, 900, act = act) { content(true) }; draw(name, 1440, 900, dark = false, act = act) { content(true) } }
    }

    private val chloe = Contact(ContactId("0a1b2c3d4e5f"), "Clearnet", verified = true)
    private val profile = ContactProfile(
        chloe, username = "clearnet", pronouns = "il", status = "Au bureau jusqu’à 18 h", statusKind = StatusKind.DoNotDisturb, about = "Je répare des serveurs et des vélos.",
        links = listOf("https://clearnet.example", "https://photos.example/clearnet"), accent = 0x2f5788, banner = banner, notifyDetail = NotifyDetail.Sender, note = "Rend le tournevis samedi",
    )
    private val quiet = ProfileActions({}, {}, {}, {}, {}, {})

    @Test
    fun someonesProfile() {
        everywhere("profil", wide = true) { wide -> if (wide) ProfilePane(profile, quiet, picture = face) else ProfileSheetContent(profile, quiet, picture = face) }
        draw("profil-nu", 390, 844) { ProfileSheetContent(ContactProfile(chloe.copy(verified = false)), quiet) }
        draw("profil-meme-nom", 390, 844) { ProfileSheetContent(profile.copy(sameName = true, banner = null, localName = "Clément"), quiet) }
        draw("profil-fin", 390, 844, act = { onNodeWithTag(Tags.ProfileMessage).performScrollTo() }) { ProfileSheetContent(profile, quiet, picture = face) }
        draw("profil-menu", 390, 844, act = { onNodeWithTag(Tags.ProfileMenu).performScrollTo().performClick() }) { ProfileSheetContent(profile, quiet, picture = face) }
        draw("profil-menu", 320, 640, text = 2f, act = { onNodeWithTag(Tags.ProfileMenu).performScrollTo().performClick() }) { ProfileSheetContent(profile, quiet, picture = face) }
        draw("surnom", 390, 844, keys = 330, act = { rename() }) { ProfileSheetContent(profile, quiet, picture = face) }
    }

    private fun ComposeUiTest.rename() {
        onNodeWithTag(Tags.ProfileMenu).performScrollTo().performClick()
        onNodeWithTag(Tags.RenameContact).performScrollTo().performClick()
    }

    @Test
    fun theMenuOfAProfileKeepsEveryFunction() {
        val done = mutableListOf<String>()
        val acts = ProfileActions(
            { done += "message" }, { done += "call $it" }, { done += "verify" }, { done += "rename $it" }, {}, {}, block = { done += "block" }, remove = { done += "remove" },
            media = { done += "media" }, search = { done += "search" }, theme = { done += "theme" },
        )
        draw(null, 390, 844, strings = English, act = {
            for (tag in listOf(Tags.BlockContact, Tags.SearchHere, Tags.ChatThemeButton, SharedMediaTags.Sheet + "-open")) {
                onNodeWithTag(Tags.ProfileMenu).performScrollTo().performClick()
                onNodeWithTag(tag).performScrollTo().performClick()
                waitForIdle()
            }
            for (label in listOf(English.chat.videoCall, English.groups.removeContact)) {
                onNodeWithTag(Tags.ProfileMenu).performScrollTo().performClick()
                onNodeWithText(label).performScrollTo().performClick()
                waitForIdle()
            }
            onNodeWithTag(Tags.SafetyButton).performScrollTo().performClick()
            onNodeWithTag(Tags.ProfileMessage).performScrollTo().performClick()
            rename()
            onNodeWithTag(Tags.RenameField).performTextReplacement("Cle")
            onNodeWithTag(Tags.Submit).performClick()
        }) { ProfileSheetContent(profile, acts) }
        assertEquals(listOf("block", "search", "theme", "media", "call Video", "remove", "verify", "message", "rename Cle"), done)
    }

    private fun own(failing: Boolean = false) = OwnProfileActions(
        load = { OwnProfile("Snayz", bio = "Je code une messagerie.", pronouns = "il", accent = 0x8c4a2f, status = ProfileStatus(StatusKind.Online, "Dispo ce soir"), links = listOf("https://snayz.example")) },
        save = { if (failing) throw CoreFailure.Invalid }, banner = { banner }, setBanner = {},
    )

    @Test
    fun ourOwnProfile() {
        everywhere("moi") { OwnProfileEditor(own(), Modifier.verticalScroll(rememberScrollState()), picture = face) }
        draw("moi-suite", 390, 844, act = { onNodeWithTag(Tags.OwnProfileAddLink).performScrollTo() }) { OwnProfileEditor(own(), Modifier.verticalScroll(rememberScrollState()), picture = face) }
        draw("moi-refus", 390, 844, act = { onNodeWithTag(Tags.OwnProfileSave).performScrollTo().performClick(); waitForIdle(); onNodeWithTag(Tags.OwnProfileMessage).performScrollTo() }) {
            OwnProfileEditor(own(failing = true), Modifier.verticalScroll(rememberScrollState()), picture = face)
        }
    }

    @Test
    fun theCardOfOurProfileChangesWhileOneWrites() = draw(null, 390, 844, strings = English, act = {
        onNodeWithTag(Tags.OwnProfileName).performScrollTo().performTextReplacement("Grace H.")
        onAllNodesWithText("Grace H.").assertCountEquals(2)
    }) { OwnProfileEditor(own(), Modifier.verticalScroll(rememberScrollState())) }

    private fun member(id: String, name: String, role: GroupRole? = null, me: Boolean = false, quiet: Long? = null, verified: Boolean = false) = GroupMember(MemberId(id), name, role, me, quiet, verified = verified)
    private val members = listOf(
        member("me", "Snayz", GroupRole.Owner, me = true), member("a", "Clearnet", GroupRole.Admin, verified = true), member("b", "kisakay", GroupRole.Moderator), member("c", "Marguerite de la Fontaine-Beaumarchais"),
        member("d", "Noé", quiet = 1), member("e", "Théo"), member("f", "Ana"),
    )
    private val climbing = Contact(ContactId("g1"), "Escalade du samedi", verified = false, group = Group(7, GroupRole.Owner, removed = false, locked = false, slowModeSeconds = 0))
    private val people = listOf(climbing, chloe, Contact(ContactId("2"), "Zoé", verified = false), Contact(ContactId("3"), "Mireille", verified = false))
    private val sheet = GroupSheet(
        members, listOf(JoinRequest("r1", "Dana"), JoinRequest("r2", "Eli")), listOf(GroupLogEntry(noon, MemberId("me"), AdminAction.Muted(MemberId("d"), 1))),
        link = "https://qxchat.example/#/join?invite=group=Zk3vPq8sTn5yBc1x", policy = GroupPolicy(locked = false, slowModeSeconds = 30, timer = ExpiryTimer.Day1, callsEnabled = true),
        links = listOf(InviteLink("l1", 5, 2, approval = true, expiresDay = 20_500)), about = GroupAbout("On grimpe à dix heures, prends ta corde.", null, hasImage = false, mayEdit = true),
        fingerprint = MemberListFingerprint(listOf("acorn", "basin", "cobalt", "dune", "ember", "fjord"), 4),
    )
    private val none = GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})

    @Composable
    private fun group(wide: Boolean, of: Contact = climbing, s: GroupSheet = sheet, actions: GroupActions = none, modifier: Modifier = Modifier) =
        GroupPage(of, s, people, actions, modifier, compact = !wide)

    /** On a phone the group's own line is another node than a computer's tab; a computer shows it open already. */
    private fun ComposeUiTest.open(subject: GroupSubject) {
        val own = subject == GroupSubject.Group && onAllNodesWithTag(Tags.GroupAboutLine).fetchSemanticsNodes().isNotEmpty()
        onNodeWithTag(if (own) Tags.GroupAboutLine else Tags.groupSubject(subject)).performScrollTo().performClick()
        waitForIdle()
    }

    private val plain = climbing.copy(group = climbing.group!!.copy(ownRole = null))

    @Test
    fun aGroupsPage() {
        everywhere("groupe") { group(it) }
        for (one in listOf(GroupSubject.Group, GroupSubject.Members, GroupSubject.Requests, GroupSubject.Invite, GroupSubject.Rights, GroupSubject.Messages)) {
            everywhere("groupe-${one.name.lowercase()}", wide = true, act = { open(one) }) { group(it) }
        }
        everywhere("groupe-membre", wide = true, act = { open(GroupSubject.Members); onNodeWithTag(Tags.member("b")).performClick() }) { group(it) }
        draw("groupe-simple", 390, 844) { group(false, plain, sheet.copy(requests = emptyList(), about = GroupAbout("On grimpe à dix heures.", null, hasImage = false, mayEdit = false))) }
        draw("groupe-simple-page", 390, 844, act = { open(GroupSubject.Group) }) { group(false, plain, sheet.copy(about = GroupAbout("On grimpe à dix heures.", null, hasImage = false, mayEdit = false))) }
        draw("groupe-une-demande", 390, 844, act = { open(GroupSubject.Requests) }) { group(false, s = sheet.copy(requests = sheet.requests.take(1))) }
        for ((strings, tag) in listOf(English to "en", Spanish to "es", Russian to "ru", Polish to "pl")) draw("groupe-$tag", 320, 640, strings = strings) { group(false) }
    }

    /** What a role cannot do is not there, not even greyed. */
    @Test
    fun aGroupShowsOnlyWhatTheRoleAllows() {
        fun shown(of: Contact, s: GroupSheet = sheet) = subjectsOf(of.group!!, s.requests.size, s.policy != null)
        // The core lets no owner go.
        assertEquals(GroupSubject.entries - GroupSubject.Leave, shown(climbing))
        assertEquals(listOf(GroupSubject.Group, GroupSubject.Members, GroupSubject.Requests, GroupSubject.Media, GroupSubject.Leave), shown(plain))
        assertEquals(listOf(GroupSubject.Group, GroupSubject.Members, GroupSubject.Media), shown(climbing.copy(group = climbing.group!!.copy(removed = true))))
        assertEquals("no request, no line", false, GroupSubject.Requests in shown(climbing, sheet.copy(requests = emptyList())))
    }

    @Test
    fun theWordsOfAGroupStayAboveTheKeyboard() {
        for ((w, h, text) in listOf(Triple(390, 844, 1f), Triple(320, 640, 1f), Triple(320, 640, 2f))) draw(null, w, h, text = text, keys = 330, act = {
            open(GroupSubject.Group)
            onNodeWithTag(Tags.GroupAboutField).performScrollTo().performClick()
            waitForIdle()
            val field = onNodeWithTag(Tags.GroupAboutField).fetchSemanticsNode().boundsInRoot
            assertTrue("$w x$text: $field", field.height > 0 && field.bottom <= h - 330f + 0.5f)
        }) { group(false, modifier = Modifier.imePadding()) }
    }

    @Test
    fun forwarding() {
        val state = ForwardSheet(MessageId("m"), people, ForwardNeeds(file = false, thumbnail = false))
        val pick: ComposeUiTest.() -> Unit = { onNodeWithTag(ActsTags.forwardRow("2")).performClick(); onNodeWithTag(ActsTags.forwardRow("g1")).performClick() }
        everywhere("transferer", wide = true, act = pick) { ForwardSheetContent(state, {}, {}, mapOf(chloe.id to face)) }
        draw("transferer-fichier", 390, 844) { ForwardSheetContent(state.copy(needs = ForwardNeeds(file = true, thumbnail = false), problem = Problem.Network), {}, {}) }
    }

    @Test
    fun aPollBeingWritten() {
        val draft = PollDraft("Samedi, on part à quelle heure ?", listOf("Dix heures", "Onze heures", ""))
        val chat = Conversation(climbing, listOf(Message(MessageId("m1"), false, "On part quand ?", noon, Delivery.Received, sender = MemberId("a"))), withheld = false, sending = false, members = members)
        val work = { d: PollDraft -> ChatWork().apply { poll = d } }
        val actions = { d: PollDraft -> ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, work = work(d)) }
        everywhere("sondage", wide = true) { ConversationScreen(chat, remember { actions(draft) }) }
        draw("sondage-clavier", 390, 844, keys = 330) { ConversationScreen(chat, remember { actions(draft) }) }
        draw("sondage-clavier", 320, 640, text = 2f, keys = 330) { ConversationScreen(chat, remember { actions(draft) }) }
        draw("sondage-long", 390, 844) { ConversationScreen(chat, remember { actions(PollDraft("Samedi ?", listOf("Oui", "é".repeat(51)), multi = true)) }) }
    }

    /** The core refuses 300 bytes and more for the question, 100 for an answer, 1331 in all: said before it is sent. */
    @Test
    fun theQuestionMeetsItsAnswersInAHollowCorner() = draw(null, 390, 844, content = { Box(Modifier.width(390.dp)) { PollWriter(remember { PollDraft() }, sheetOf(0x9c3b3b, true), { _, _, _ -> }) {} } }, act = {
        val all = onNodeWithTag(Tags.PollComposer)
        val shot = all.captureToImage().toAwtImage()
        // Down the page just left of the answers: the question's colour goes on for a while, then the page's.
        val own = shot.getRGB(12 + 56 + 4, 40)
        val beside = (40 until shot.height).takeWhile { shot.getRGB(12 + 56 - 2, it) == own }.size
        val out = (40 until shot.height).takeWhile { shot.getRGB(12 + 56 - 14, it) == own }.size
        assertTrue("hollow: $out then $beside", beside - out in 3..12)
    })

    @Test
    fun aProfileKeepsItsMarginsInALowWindow() = draw(null, 1000, 500, content = { ProfilePane(profile, quiet, picture = face) }, act = {
        val card = onNodeWithTag(Tags.Profile).fetchSemanticsNode()
        assertEquals(32f, card.positionInRoot.y, 1f)
        assertEquals(500f - 32f, card.positionInRoot.y + card.size.height, 1f)
        val message = onNodeWithTag(Tags.ProfileMessage).fetchSemanticsNode()
        assertTrue("the first action is cut", message.positionInRoot.y + message.size.height <= 500f - 32f && message.boundsInRoot.height == message.size.height.toFloat())
    })

    @Test
    fun aPollTooLongIsSaidAndNotSent() {
        var sent = 0
        val draft = PollDraft("Samedi ?", listOf("Oui", "é".repeat(51)))
        draw(null, 390, 844, strings = English, act = {
            onNodeWithTag(Tags.Submit).assertIsNotEnabled()
            onNodeWithText(English.groupPage.tooLong).assertExists()
            onNodeWithTag(Tags.pollOption(1)).performTextReplacement("Non")
            onNodeWithText(English.groupPage.tooLong).assertDoesNotExist()
            onNodeWithTag(Tags.Submit).performClick()
        }) { PollComposerContent({ _, _, _ -> sent++ }, {}, draft) }
        assertEquals(1, sent)
    }

    @Test
    fun aPollClosedWaitsLikeADraft() {
        val work = ChatWork()
        work.poll = PollDraft("Saturday?", listOf("Yes", "No"))
        var posted: String? = null
        val chat = Conversation(climbing, emptyList(), withheld = false, sending = false, members = members)
        draw(null, 390, 844, strings = English, act = {
            onNodeWithTag(Tags.PollClose).performClick()
            onNodeWithTag(Tags.MessageField).assertExists()
            onNodeWithTag(Tags.ComposerTray).performClick()
            onNodeWithTag(Tags.PollComposer).performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("Saturday?").assertExists()
            onNodeWithTag(Tags.Submit).performClick()
        }) { ConversationScreen(chat, ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, work = work, createPoll = { q, _, _ -> posted = q })) }
        assertEquals("Saturday?", posted)
        assertEquals(null, work.poll ?: work.pollKept)
    }

    @Test
    fun enterGoesFromAnswerToAnswer() = draw(null, 390, 844, strings = English, act = {
        onNodeWithTag(Tags.pollOption(1)).performClick()
        onNodeWithTag(Tags.pollOption(1)).performTextInput("No")
        onNodeWithTag(Tags.pollOption(1)).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithTag(Tags.pollOption(2)).assertIsFocused()
    }) { PollComposerContent({ _, _, _ -> }, {}, remember { PollDraft("Saturday?", listOf("Yes", "")) }) }

    @Test
    fun deletingTheAccount() = everywhere("supprimer-compte", wide = true) { DeleteAccountBottomSheet(DeleteAccountSheet(), DeleteAccountActions({ it.close() }, {})) }
}
