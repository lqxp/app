package com.getqxchat.ui

import com.getqxchat.ui.screens.GroupSubject
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.runtime.CompositionLocalProvider
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.V1Scope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupLinkPreview
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.groupRest
import com.getqxchat.ui.screens.BadgeKind
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.badgeName
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.GroupRestTags
import com.getqxchat.ui.screens.NewGroupActions
import com.getqxchat.ui.screens.NewGroupPage
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.GroupPolicy
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.NewGroupMode
import com.getqxchat.ui.state.NewGroupSheet
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The group rows in the app: the calls switch, the badges a group
// sees, accepting every request at once, the member search and the invite
// link preview. Screenshots go to the directory named by qxp.shots.
@OptIn(ExperimentalTestApi::class)
class GroupRestTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/grouprest").apply { mkdirs() }
    private val ana = MemberId("ana")
    private val ben = MemberId("ben")
    private val members = listOf(
        GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
        GroupMember(ana, "Ana Morel", null, me = false, mutedUntilMs = null),
        GroupMember(ben, "Ben", null, me = false, mutedUntilMs = null),
    )
    private fun group(role: GroupRole?) = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(3, role, removed = false, locked = false, slowModeSeconds = 0))
    private val requests = listOf(JoinRequest("r1", "Dana"), JoinRequest("r2", "Eli"))
    private val ownerSheet = GroupSheet(
        members, requests, emptyList(),
        policy = GroupPolicy(locked = false, slowModeSeconds = 0, timer = ExpiryTimer.Off, callsEnabled = false),
        ownBadges = listOf("early-user", "seniority"), shownBadges = listOf("early-user"),
    )

    private fun ComposeUiTest.screen(strings: Strings = English, dark: Boolean = false, content: @Composable () -> Unit) =
        setContent { CompositionLocalProvider(LocalV1Scope provides V1Scope.Full) { QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(390.dp, 2200.dp)) { content() } } } }

    private fun ComposeUiTest.back() { onNodeWithContentDescription(English.actionBack).performClick(); waitForIdle() }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "rest-$name-app.png"))
    }

    private fun actions(calls: MutableList<String>) = GroupActions(
        {}, {}, { r, a -> calls += "decide $r $a" }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {},
        calls = { calls += "calls $it" }, badge = { b, on -> calls += "badge $b $on" },
    )

    @Test
    fun theOwnerTurnsCallsOnShowsABadgeAndAcceptsEveryone() = runComposeUiTest {
        val calls = mutableListOf<String>()
        screen { GroupPage(group(GroupRole.Owner), ownerSheet, emptyList(), actions(calls)) }
        shot("group-owner")
        onNodeWithTag(Tags.groupSubject(GroupSubject.Requests)).performScrollTo().performClick()
        onNodeWithText(English.groupRest.acceptAll).performScrollTo().performClick()
        back()
        onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).performScrollTo().performClick()
        onNodeWithTag(GroupRestTags.Calls).performScrollTo().performClick()
        back()
        onNodeWithTag(Tags.GroupAboutLine).performClick()
        onNodeWithText(English.ui.badgeName(BadgeKind.Seniority)).performScrollTo().performClick()
        assertEquals(listOf("decide r1 true", "decide r2 true", "calls true", "badge seniority true"), calls)
    }

    @Test
    fun aPlainMemberHasNoCallsSwitchAndAThirdBadgeIsRefused() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val full = GroupSheet(members, emptyList(), emptyList(), ownBadges = listOf("early-user", "seniority", "staff"), shownBadges = listOf("early-user", "seniority"))
        screen(French, dark = true) { GroupPage(group(null), full, emptyList(), actions(calls)) }
        for (k in listOf(GroupSubject.Requests, GroupSubject.Invite, GroupSubject.Rights, GroupSubject.Messages)) onNodeWithTag(Tags.groupSubject(k)).assertDoesNotExist()
        onNodeWithTag(Tags.GroupAboutLine).performClick()
        onNodeWithTag(GroupRestTags.Calls).assertDoesNotExist()
        onNodeWithTag(GroupRestTags.AcceptAll).assertDoesNotExist()
        shot("group-member-dark-fr")
        // Two shown: the third chip is disabled, a click does nothing.
        onNodeWithText(French.ui.badgeName(BadgeKind.Staff)).performScrollTo().performClick()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun theMemberSearchKeepsMatchingNames() = runComposeUiTest {
        screen { GroupPage(group(GroupRole.Owner), ownerSheet, emptyList(), actions(mutableListOf())) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(GroupRestTags.Search).performTextReplacement("ana")
        onNodeWithTag(Tags.member(ana.raw)).assertExists()
        onNodeWithTag(Tags.member(ben.raw)).assertDoesNotExist()
        shot("member-search")
        onNodeWithTag(GroupRestTags.Search).performTextReplacement("zzz")
        onNodeWithTag(GroupRestTags.NoMatch).assertExists()
        shot("member-search-none")
    }

    @Test
    fun aLinkShowsItsGroupBeforeJoining() = runComposeUiTest {
        val previewed = mutableListOf<String>()
        val preview = GroupLinkPreview("Book club", community = false, approval = true, uses = 5, expiresDay = 20_500)
        var sheet by mutableStateOf(NewGroupSheet(NewGroupMode.Join))
        screen { NewGroupPage(sheet, NewGroupActions({}, {}, {}, preview = { previewed += it })) }
        onNodeWithTag(GroupRestTags.Preview).assertDoesNotExist()
        onNodeWithTag(Tags.GroupField).performTextReplacement("https://x/#/join?invite=group=abc")
        assertEquals(listOf("https://x/#/join?invite=group=abc"), previewed)
        sheet = sheet.copy(preview = preview)
        onNodeWithTag(GroupRestTags.Preview).assertExists()
        onNodeWithText("Book club").assertExists()
        shot("join-preview")
    }
}
