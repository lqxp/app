package com.getqxchat.ui

import com.getqxchat.ui.screens.peopleOf
import com.getqxchat.ui.screens.PeopleActions
import com.getqxchat.ui.screens.PeoplePane
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.i18n.groupRest
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.screens.saved.SavedTags
import com.getqxchat.ui.screens.PeopleTags
import com.getqxchat.ui.screens.GroupRestTags
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.core.AdminAction
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupAbout
import com.getqxchat.ui.core.GroupLogEntry
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.InviteLink
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.MemberListFingerprint
import com.getqxchat.ui.core.MemberSafety
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.GroupSubject
import com.getqxchat.ui.screens.NewGroupActions
import com.getqxchat.ui.screens.NewGroupPage
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.subjectsOf
import com.getqxchat.ui.state.GroupPolicy
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.NewGroupMode
import com.getqxchat.ui.state.NewGroupSheet
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A group's page and the page that makes one: who sees which line, and the pictures of the drawings. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class GroupPageTest {
    private fun m(id: String, name: String, role: GroupRole? = null, me: Boolean = false, verified: Boolean = false, muted: Boolean = false) =
        GroupMember(MemberId(id), name, role, me, if (muted) Long.MAX_VALUE else null, verified)

    private fun lan(role: GroupRole?, members: Int = 4, name: String = "LAN à Brest") = Contact(ContactId("g"), name, verified = false, group = Group(members, role, removed = false, locked = false, slowModeSeconds = 0))
    private val few = listOf(m("me", "Snayz", GroupRole.Owner, me = true), m("c", "Clearnet", GroupRole.Admin, verified = true), m("k", "kisakay", GroupRole.Moderator), m("i", "ips"))
    private val many = few + listOf("Maëlys Le Bihan", "Erwan Kerhervé", "Gwenn Tanguy", "iHorizon", "Karim Abgrall", "Nolwenn Caradec", "Nora Riou", "Titouan Kerhervé", "Tugdual Cadiou").mapIndexed { i, n -> m("x$i", n, muted = i == 1) } + (1..187).map { m("y$it", "Membre $it") }
    private val policy = GroupPolicy(locked = false, slowModeSeconds = 0, timer = ExpiryTimer.Week1)
    private val links = listOf(InviteLink("l1", 5, 0, approval = true, expiresDay = 20_818), InviteLink("l2", 0, 3, approval = false, expiresDay = 20_818))
    private val requests = listOf(JoinRequest("r1", "Yann Le Bihan"), JoinRequest("r2", "Soazig Morvan"))
    private val about = GroupAbout("Le 19, dans la salle du fond.", null, hasImage = false, mayEdit = true)
    private val log = listOf(GroupLogEntry(1_798_000_000_000, MemberId("me"), AdminAction.RoleChanged(MemberId("c"), GroupRole.Admin)), GroupLogEntry(1_798_100_000_000, MemberId("c"), AdminAction.SettingsChanged))
    private val full = GroupSheet(few, requests, log, policy = policy, links = links, about = about, fingerprint = MemberListFingerprint(listOf("acorn", "basin", "cobalt", "dune", "ember", "fjord"), 4))
    private val none = GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, setImage = {})

    @Test
    fun eachRoleSeesItsLinesAndNothingLocked() {
        fun of(role: GroupRole?, waiting: Int = 2, removed: Boolean = false) = subjectsOf(Group(4, role, removed, locked = false, slowModeSeconds = 0), waiting, policy = true)
        assertEquals(GroupSubject.entries - GroupSubject.Leave, of(GroupRole.Owner))
        assertEquals(GroupSubject.entries.toList(), of(GroupRole.Admin))
        assertEquals(GroupSubject.entries - GroupSubject.Requests, of(GroupRole.Admin, waiting = 0))
        assertEquals(listOf(GroupSubject.Group, GroupSubject.Members, GroupSubject.Media, GroupSubject.Leave), of(null, waiting = 0))
        assertEquals(of(null, waiting = 0), of(GroupRole.Moderator, waiting = 0))
        assertEquals(listOf(GroupSubject.Group, GroupSubject.Members, GroupSubject.Media), of(GroupRole.Admin, removed = true))
    }

    @Test
    fun oneWhoWaitsIsAcceptedByTheMainButtonAndTheLineGoes() = runDesktopComposeUiTest(1440, 900) {
        val said = mutableListOf<String>()
        var state by mutableStateOf(full.copy(requests = requests.take(1)))
        val actions = GroupActions({}, {}, { r, yes -> said += "$r $yes"; state = state.copy(requests = emptyList()) }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(1440.dp, 900.dp)) { GroupPage(lan(GroupRole.Owner), state, emptyList(), actions, compact = false) } } }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Requests)).performClick()
        waitForIdle()
        assertEquals("one yes for one person", 1, onAllNodesWithText(French.groups.accept).fetchSemanticsNodes().size)
        onNodeWithText(French.groupRest.acceptAll).assertDoesNotExist()
        onNodeWithText(French.groups.accept).performClick()
        waitForIdle()
        assertEquals(listOf("r1 true"), said)
        onNodeWithTag(Tags.groupSubject(GroupSubject.Requests)).assertDoesNotExist()
        onNodeWithTag(Tags.GroupAboutField).assertIsDisplayed()
    }

    @Test
    fun onlyTheRowsInSightAreMadeAndTheSearchFindsTheLast() = runDesktopComposeUiTest(390, 844) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { GroupPage(lan(null, 200), GroupSheet(many, emptyList(), emptyList()), emptyList(), none) } } }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performClick()
        waitForIdle()
        onNodeWithTag(Tags.member("y187")).assertDoesNotExist()
        onNodeWithTag(com.getqxchat.ui.screens.GroupRestTags.Search).performTextInput("membre 187")
        waitForIdle()
        onNodeWithTag(Tags.member("y187")).assertIsDisplayed()
    }

    @Test
    fun aNameThatIsTooLongIsSaidBeforeItIsSent() = runDesktopComposeUiTest(390, 844) {
        val made = mutableListOf<String>()
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { NewGroupPage(NewGroupSheet(NewGroupMode.Create), NewGroupActions({ made += it }, {}, {})) } } }
        onNodeWithTag(Tags.GroupField).performTextInput("é".repeat(33))
        waitForIdle()
        onNodeWithText(French.groupPage.nameTooLong).assertIsDisplayed()
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        onNodeWithTag(Tags.GroupField).performTextReplacement("é".repeat(32))
        waitForIdle()
        onNodeWithText(French.groupPage.nameTooLong).assertDoesNotExist()
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals(1, made.size)
    }

    private var keyboard by mutableStateOf(false)
    private val insets = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = 24)
        override val navigationBars = PlatformInsets(bottom = 48)
        override val systemBars = PlatformInsets(top = 24, bottom = 48)
        override val ime = PlatformInsets(getBottom = { if (keyboard) 330 else 0 })
    }

    /** The field that is written in stays above the keyboard; its button is there, or one scroll away on a small phone. */
    private fun above(tag: String, button: String?, content: @Composable () -> Unit, reach: ComposeUiTest.() -> Unit = {}) {
        for ((w, h, text) in listOf(Triple(390, 844, 1f), Triple(320, 640, 1f), Triple(320, 640, 2f))) {
            keyboard = false
            runDesktopComposeUiTest(w, h) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, text), LocalPlatformWindowInsets provides insets) {
                        QxTheme(dark = true, strings = French) { Surface(Modifier.size(w.dp, h.dp)) { content() } }
                    }
                }
                reach()
                waitForIdle()
                // A field at the head of its page has nothing to scroll.
                runCatching { onNodeWithTag(tag).performScrollTo() }
                onNodeWithTag(tag).performClick()
                keyboard = true
                waitForIdle(); mainClock.advanceTimeBy(1_000); waitForIdle()
                for (t in listOfNotNull(tag, button)) {
                    runCatching { onNodeWithTag(t).performScrollTo() }
                    val b = onNodeWithTag(t).assertIsDisplayed().getBoundsInRoot()
                    assertTrue("${w}x$h x$text $t: $b", b.bottom.value <= h - 330f + 1f)
                }
            }
        }
    }

    @Test
    fun theNameOfANewGroupStaysAboveTheKeyboard() = above(Tags.GroupField, Tags.Submit, { PlaceShots.App(phase().copy(newGroup = NewGroupSheet(NewGroupMode.Create))) })

    @Test
    fun theDescriptionStaysAboveTheKeyboard() = above(Tags.GroupAboutField, Tags.GroupAboutSave, { PlaceShots.App(phase(open = lan(GroupRole.Owner)).copy(group = full)) }) { onNodeWithTag(Tags.GroupAboutLine).performClick() }

    @Test
    fun theSearchFieldsStayAboveTheKeyboard() {
        above(GroupRestTags.Search, null, { PlaceShots.App(phase(open = lan(GroupRole.Owner)).copy(group = full)) }) { go(GroupSubject.Members) }
        above(PeopleTags.Search, null, {
            AdaptiveHome(Destination.People, {}, {}, { m, _ -> PeoplePane(peopleOf(PlaceShots.people), emptyMap(), emptyMap(), PeopleActions({}, { _, _ -> }, {}), m, true, null) {} }, null)
        })
        above(SavedTags.Field, null, { PlaceShots.App(phase(), saved = listOf(Message(MessageId("a"), false, "14 rue des Goélands", 1_766_400_000_000, Delivery.Received, chat = PlaceShots.clearnet.id, saved = true))) }) {
            onNodeWithTag(Tags.ChatRows).performScrollToNode(hasTestTag(Tags.SavedMessages))
            onNodeWithTag(Tags.SavedMessages).performClick()
            waitForIdle()
            onNodeWithTag(SavedTags.Find).performClick()
        }
    }

    private fun ComposeUiTest.go(k: GroupSubject, member: String? = null) {
        onNodeWithTag(Tags.groupSubject(k)).performScrollTo().performClick()
        waitForIdle()
        if (member != null) onNodeWithTag(Tags.member(member)).performClick()
    }

    @Composable
    private fun App(state: GroupSheet, role: GroupRole? = GroupRole.Owner, members: Int = 4, name: String = "LAN à Brest") = PlaceShots.App(phase(open = lan(role, members, name)).copy(group = state))

    @Test
    fun onAComputer() {
        for (dark in listOf(true, false)) {
            shoot("groupe-demandes", 1440, 900, dark, act = { go(GroupSubject.Requests) }) { App(full) }
            shoot("groupe-membres", 1440, 900, dark, act = { go(GroupSubject.Members, "i") }) { App(full.copy(members = many), members = 200) }
        }
        shoot("groupe-groupe", 1440, 900, true) { App(full) }
        shoot("groupe-inviter", 1440, 900, true, act = { go(GroupSubject.Invite) }) { App(full.copy(link = "https://qxchat.example/app/join#group=exemple-exemple-exemple-exemple-exemple")) }
        shoot("groupe-droits", 1440, 900, true, act = { go(GroupSubject.Rights) }) { App(full) }
        shoot("groupe-messages", 1440, 900, true, act = { go(GroupSubject.Messages) }) { App(full) }
        shoot("groupe-simple", 1440, 900, true) { App(GroupSheet(few, emptyList(), emptyList(), policy = policy, about = GroupAbout(about.description, null, false, mayEdit = false)), role = null) }
        shoot("groupe-erreur", 1440, 900, true, act = { go(GroupSubject.Messages) }) { App(full.copy(problem = Problem.Network)) }
        shoot("groupe-mots", 1440, 900, true, act = { go(GroupSubject.Members, "i") }) { App(full.copy(safety = MemberSafety(MemberId("i"), "0123456789".repeat(6), listOf("acorn", "basin", "cobalt", "dune", "ember", "fjord", "glade", "harbor")))) }
        shoot("groupe-demandes", 1000, 640, true, act = { go(GroupSubject.Requests) }) { App(full) }
        shoot("groupe-membres", 1440, 900, true, text = 2f, act = { go(GroupSubject.Members, "i") }) { App(full) }
    }

    @Test
    fun onAPhone() {
        for (dark in listOf(true, false)) {
            shoot("groupe", 390, 844, dark) { App(full) }
            shoot("groupe-demandes", 390, 844, dark, act = { go(GroupSubject.Requests) }) { App(full) }
        }
        shoot("groupe-simple", 390, 844, true) { App(GroupSheet(few, emptyList(), emptyList(), policy = policy), role = null) }
        shoot("groupe-membres", 390, 844, true, act = { go(GroupSubject.Members) }) { App(full.copy(members = many), members = 200) }
        shoot("groupe-membre", 390, 844, true, act = { go(GroupSubject.Members, "i") }) { App(full) }
        shoot("groupe-inviter", 390, 844, true, act = { go(GroupSubject.Invite) }) { App(full) }
        shoot("groupe-groupe", 390, 844, true, act = { onNodeWithTag(Tags.GroupAboutLine).performClick() }) { App(full) }
        shoot("groupe-erreur", 390, 844, true, act = { go(GroupSubject.Rights) }) { App(full.copy(problem = Problem.Network)) }
        shoot("groupe-nom-long", 390, 844, true) { App(full, name = "Bureau de l’association des parents d’élèves") }
        shoot("groupe", 390, 844, true, text = 2f) { App(full) }
        shoot("groupe-membre", 390, 844, true, text = 2f, act = { go(GroupSubject.Members, "i") }) { App(full) }
        shoot("groupe", 320, 640, true) { App(full) }
        shoot("groupe-demandes", 320, 640, true, text = 2f, act = { go(GroupSubject.Requests) }) { App(full) }
        shoot("groupe-russe", 320, 640, true, strings = Russian) { App(full) }
    }

    @Test
    fun aNewOne() {
        val make = NewGroupSheet(NewGroupMode.Create)
        for ((w, h) in listOf(390 to 844, 1440 to 900)) {
            for (dark in listOf(true, false)) shoot("nouveau-groupe", w, h, dark, act = { onNodeWithTag(Tags.GroupField).performTextInput("LAN à Brest") }) { PlaceShots.App(phase().copy(newGroup = make)) }
            shoot("nouveau-groupe-erreur", w, h, true) { PlaceShots.App(phase().copy(newGroup = make.copy(problem = Problem.MissingFields))) }
            shoot("nouveau-groupe-attente", w, h, true) { PlaceShots.App(phase().copy(newGroup = make.copy(work = Work.Running))) }
        }
        shoot("nouveau-groupe", 320, 640, true, text = 2f, act = { onNodeWithTag(Tags.GroupField).performTextInput("Les anciens du club photo de Landerneau") }) { PlaceShots.App(phase().copy(newGroup = make)) }
        shoot("rejoindre-groupe", 390, 844, true) { PlaceShots.App(phase().copy(newGroup = NewGroupSheet(NewGroupMode.Join, preview = com.getqxchat.ui.core.GroupLinkPreview("Club photo", community = false, approval = true, uses = 5, expiresDay = 20_818)))) }
    }
}
