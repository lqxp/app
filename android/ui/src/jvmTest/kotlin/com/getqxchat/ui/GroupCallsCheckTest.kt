package com.getqxchat.ui

import com.getqxchat.ui.screens.GroupSubject
import com.getqxchat.ui.screens.Tags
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
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.MemberListFingerprint
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.groupRest
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.GroupRestTags
import com.getqxchat.ui.state.GroupPolicy
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// G14 calls for admins only (owners change it, plain members read it) and
// G13 the member-list check. Screenshots go to the directory named by
// qxp.shots.
@OptIn(ExperimentalTestApi::class)
class GroupCallsCheckTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/grouprest").apply { mkdirs() }
    private val members = listOf(
        GroupMember(MemberId("me"), "Grace", null, me = true, mutedUntilMs = null),
        GroupMember(MemberId("ana"), "Ana Morel", GroupRole.Owner, me = false, mutedUntilMs = null),
    )
    private val words = listOf("acorn", "basin", "cobalt", "dune", "ember", "fjord")
    private fun group(role: GroupRole?) = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(2, role, removed = false, locked = false, slowModeSeconds = 0))
    private fun sheet(on: Boolean, adminsOnly: Boolean, f: MemberListFingerprint? = MemberListFingerprint(words, 4)) = GroupSheet(
        members, emptyList(), emptyList(),
        policy = GroupPolicy(locked = false, slowModeSeconds = 0, timer = ExpiryTimer.Off, callsEnabled = on, callsAdminsOnly = adminsOnly),
        fingerprint = f,
    )

    private fun ComposeUiTest.screen(strings: Strings = English, dark: Boolean = false, content: @Composable () -> Unit) =
        setContent { QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(390.dp, 2200.dp)) { content() } } }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "fp-$name-app.png"))
    }

    private fun actions(calls: MutableList<String>) = GroupActions(
        {}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {},
        calls = { calls += "calls $it" }, callsAdminsOnly = { calls += "admins $it" },
    )

    @Test
    fun theOwnerSetsCallsForAdminsOnly() = runComposeUiTest {
        val calls = mutableListOf<String>()
        screen { GroupPage(group(GroupRole.Owner), sheet(on = true, adminsOnly = false), emptyList(), actions(calls)) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).performScrollTo().performClick()
        onNodeWithTag(GroupRestTags.CallsAdminsOnly).performScrollTo()
        shot("calls-owner")
        onNodeWithTag(GroupRestTags.CallsAdminsOnly).performClick()
        assertEquals(listOf("admins true"), calls)
    }

    @Test
    fun withCallsOffAdminsOnlyCannotBeChanged() = runComposeUiTest {
        val calls = mutableListOf<String>()
        screen(dark = true) { GroupPage(group(GroupRole.Owner), sheet(on = false, adminsOnly = false), emptyList(), actions(calls)) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).performScrollTo().performClick()
        onNodeWithTag(GroupRestTags.CallsAdminsOnly).performScrollTo().assertIsNotEnabled()
        shot("calls-off-owner-dark")
        onNodeWithTag(GroupRestTags.CallsAdminsOnly).performClick()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun aPlainMemberReadsTheCallsStateAndChangesNothing() {
        for ((strings, tag) in listOf(English to "en", French to "fr", Spanish to "es", Russian to "ru", Polish to "pl")) for (dark in listOf(false, true)) runComposeUiTest {
            val calls = mutableListOf<String>()
            screen(strings, dark) { GroupPage(group(null), sheet(on = true, adminsOnly = true), emptyList(), actions(calls)) }
            onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).assertDoesNotExist()
            onNodeWithTag(Tags.GroupAboutLine).performClick()
            onNodeWithText(strings.groupRest.callsAdminsOnly).assertExists()
            onNodeWithTag(GroupRestTags.Calls).performScrollTo().assertIsNotEnabled()
            onNodeWithTag(GroupRestTags.CallsAdminsOnly).assertIsNotEnabled()
            shot("calls-member-read-only-$tag${if (dark) "-dark" else ""}")
            onNodeWithTag(GroupRestTags.Calls).performClick()
            onNodeWithTag(GroupRestTags.CallsAdminsOnly).performClick()
            assertTrue(calls.isEmpty())
        }
    }

    @Test
    fun theMemberListCheckShowsSixWordsAndFollowsTheMembers() = runComposeUiTest {
        var shown by mutableStateOf(sheet(on = true, adminsOnly = false))
        screen { GroupPage(group(null), shown, emptyList(), actions(mutableListOf())) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(GroupRestTags.ListWords).assertDoesNotExist()
        onNodeWithTag(GroupRestTags.ListCheck).performScrollTo()
        shot("member-list-closed")
        onNodeWithTag(GroupRestTags.ListCheck).performClick()
        onNodeWithTag(GroupRestTags.ListWords).performScrollTo()
        for (w in words) onNodeWithText(w).assertExists()
        onNodeWithText(English.groupRest.listCheckEpoch(4)).assertExists()
        shot("member-list-words")
        // Someone joins: other words, another version.
        val next = listOf("gable", "hazel", "inlet", "jolly", "kayak", "lemon")
        shown = shown.copy(fingerprint = MemberListFingerprint(next, 5))
        for (w in next) onNodeWithText(w).assertExists()
        onNodeWithText(words[0]).assertDoesNotExist()
        onNodeWithText(English.groupRest.listCheckEpoch(5)).assertExists()
        shot("member-list-words-changed")
    }

    @Test
    fun noFingerprintNoCheck() = runComposeUiTest {
        screen { GroupPage(group(null), sheet(on = true, adminsOnly = false, f = null), emptyList(), actions(mutableListOf())) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member("ana")).assertExists()
        onNodeWithTag(GroupRestTags.ListCheck).assertDoesNotExist()
    }
}
