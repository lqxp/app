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
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AdminAction
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupLogEntry
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.MemberSafety
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.groupTrust
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.GroupTrustTags
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Test

// Verification in a group, the badges a member proved and the names the
// admin log keeps. Screenshots go to the directory named by qxp.shots.
@OptIn(ExperimentalTestApi::class)
class GroupTrustTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/grouptrust").apply { mkdirs() }
    private val ana = MemberId("ana")
    private val ben = MemberId("ben")
    private val carol = MemberId("carol")
    private val members = listOf(
        GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
        GroupMember(ana, "Ana Morel", null, me = false, mutedUntilMs = null, verified = true, badges = listOf("early-user")),
        GroupMember(ben, "Ben", null, me = false, mutedUntilMs = null),
    )
    private val plain = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(3, null, removed = false, locked = false, slowModeSeconds = 0))
    private val words = listOf("acorn", "basin", "cobalt", "dune", "ember", "fjord", "glade", "harbor")
    private val safety = MemberSafety(ben, "0".repeat(60), words)
    private val log = listOf(GroupLogEntry(1_767_225_600_000, MemberId("me"), AdminAction.Banned(carol)))

    private fun ComposeUiTest.screen(strings: Strings = English, dark: Boolean = false, content: @Composable () -> Unit) =
        setContent { CompositionLocalProvider(LocalV1Scope provides V1Scope.Full) { QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(390.dp, 1400.dp)) { content() } } } }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "admin-$name-app.png"))
    }

    private fun actions(calls: MutableList<String>) = GroupActions(
        {}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {},
        verify = { calls += "verify ${it?.raw}" }, markVerified = { m, v -> calls += "mark ${m.raw} $v" },
    )

    @Test
    fun aPlainMemberOpensTheWordsAndMarksAMemberVerified() = runComposeUiTest {
        val calls = mutableListOf<String>()
        screen { GroupPage(plain, GroupSheet(members, emptyList(), log, logNames = mapOf(carol to "Carol")), listOf(plain), actions(calls)) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(GroupTrustTags.Summary).assertExists()
        onNodeWithText(English.groupTrust.summary(1, 2) + " " + English.groupTrust.nudge).assertExists()
        shot("trust-list")
        // The admin log names a member who was banned and left.
        onNodeWithContentDescription(English.actionBack).performClick()
        onNodeWithTag(Tags.GroupAboutLine).performClick()
        onNodeWithText(English.groups.logBanned("Carol")).performScrollTo()
        onNodeWithContentDescription(English.actionBack).performClick()
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member(ben.raw)).performClick()
        onNodeWithTag(GroupTrustTags.Verify).performClick()
        assertEquals(listOf("verify ben"), calls)
    }

    @Test
    fun theWordsAreComparedThenMatched() = runComposeUiTest {
        val calls = mutableListOf<String>()
        screen { GroupPage(plain, GroupSheet(members, emptyList(), emptyList(), safety = safety), listOf(plain), actions(calls)) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member(ben.raw)).performClick()
        onNodeWithTag(GroupTrustTags.Words).assertExists()
        onNodeWithText("harbor").assertExists()
        shot("trust-words")
        onNodeWithTag(GroupTrustTags.Match).performScrollTo().performClick()
        assertEquals(listOf("mark ben true"), calls)
    }

    @Test
    fun aVerifiedMemberCanBeUnmarkedAndShowsItsBadge() = runComposeUiTest {
        val calls = mutableListOf<String>()
        screen(French, dark = true) { GroupPage(plain, GroupSheet(members, emptyList(), emptyList(), safety = safety.copy(member = ana)), listOf(plain), actions(calls)) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member(ana.raw)).performClick()
        shot("trust-verified-dark-fr")
        onNodeWithTag(GroupTrustTags.Unverify).performScrollTo().performClick()
        assertEquals(listOf("mark ana false"), calls)
    }

    @Test
    fun wordsThatDoNotMatchTakeTheMarkAwayAndSayWhatToDo() = runComposeUiTest {
        val calls = mutableListOf<String>()
        var sheet by mutableStateOf(GroupSheet(members, emptyList(), emptyList(), safety = safety.copy(member = ana)))
        screen(French) { GroupPage(plain, sheet, listOf(plain), actions(calls)) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member(ana.raw)).performClick()
        onNodeWithTag(GroupTrustTags.Denied).assertDoesNotExist()
        onNodeWithTag(GroupTrustTags.NoMatch).performScrollTo().performClick()
        assertEquals(listOf("mark ana false"), calls)
        // As the model loads the group again: the words are closed, the advice stays, and the check can be done again.
        sheet = GroupSheet(members.map { it.copy(verified = false) }, emptyList(), emptyList())
        onNodeWithText(French.groupTrust.denied).performScrollTo().assertExists()
        shot("trust-no-match-fr")
        onNodeWithTag(GroupTrustTags.Verify).performClick()
        assertEquals(listOf("mark ana false", "verify ana"), calls)
    }
}
