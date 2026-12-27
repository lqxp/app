package com.getqxchat.ui

import androidx.compose.ui.test.performClick
import com.getqxchat.ui.screens.GroupSubject
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getBoundsInRoot
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.core.Network
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Test

/** Every transient surface is a bottom sheet on every width, never a modal dialog; a group's page is a page. */
@OptIn(ExperimentalTestApi::class)
class AdaptiveSheetsTest {
    private val scope = CoroutineScope(Job())
    private val dir = Files.createTempDirectory("qxp-adaptive").toFile()
    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()
    private val model = AppModel(FileVault(dir, null), { it.openCore(config, Network.Offline) }, scope)

    @After
    fun stop() {
        scope.cancel()
        dir.deleteRecursively()
    }

    private val climbing = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(2, GroupRole.Owner, false, false, 0))
    private val members = listOf(
        GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
        GroupMember(MemberId("ana"), "Ana Morel", null, me = false, mutedUntilMs = null),
    )

    private fun phase() = Phase.Chats(
        "Grace", listOf(climbing), Connection.Online, false, emptyList(),
        open = Conversation(climbing, emptyList(), withheld = false, sending = false, members = members),
        invite = null, safety = null, problem = null,
        group = GroupSheet(members, emptyList(), emptyList()),
    )

    @Test
    fun aWideWindowShowsAGroupAsAPageBesideItsLines() = runComposeUiTest {
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(1440.dp, 900.dp)) { QxChatContent(phase(), model) } } }
        // A whole page, never a sheet.
        onAllNodes(isDialog()).assertCountEquals(0)
        onNodeWithTag(Tags.GroupInfo).assertExists()
        onNodeWithTag(Tags.GroupInfo + "-page").assertExists()
        // The member row draws the member's initials, not a generic icon.
        onNodeWithTag(Tags.groupSubject(com.getqxchat.ui.screens.GroupSubject.Members)).performClick()
        onNodeWithText("Ana Morel", useUnmergedTree = true).assertExists()
    }

    @Test
    fun theKerPageOfAComputerNeverAsksForAChat() {
        for (joined in listOf(false, true)) runComposeUiTest {
            val state = Phase.Chats("Grace", listOf(climbing), Connection.Online, false, emptyList(), null, null, null, null, hasChannel = joined)
            setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(1440.dp, 900.dp)) { QxChatContent(state, model) } } }
            onNodeWithText(English.ui.navChannels, useUnmergedTree = true).performClick()
            waitForIdle()
            onNodeWithText(English.ui.pickChat).assertDoesNotExist()
        }
    }

    @Test
    fun aPhoneShowsAGroupAsAPage() = runComposeUiTest {
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { QxChatContent(phase(), model) } } }
        val page = onNodeWithTag(Tags.GroupInfo).getBoundsInRoot()
        assertTrue("$page", page.right - page.left >= 390.dp - 1.dp)
        onNodeWithContentDescription("Drag handle", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aSheetStaysABottomSheetInAWideWindow() = runComposeUiTest {
        setContent {
            QxTheme(dark = false, strings = English) {
                androidx.compose.runtime.CompositionLocalProvider(com.getqxchat.ui.screens.LocalSheetShift provides 200.dp) {
                    Surface(Modifier.size(1440.dp, 900.dp)) { QxSheet({}, Modifier.testTag("sheet")) { Text("inside", Modifier.testTag("inside")) } }
                }
            }
        }
        onNodeWithTag("inside").assertExists()
        assertBottomSheet("sheet")
    }

    /**
     * A bottom sheet, not a centred dialog: at most 640 dp wide, with the
     * sheet's drag handle (Compose marks a sheet's modal layer as a dialog
     * too, so the layer alone tells nothing; the source scan of
     * NoModalDialogsTest keeps dialogs out).
     */
    private fun androidx.compose.ui.test.ComposeUiTest.assertBottomSheet(tag: String) {
        val sheet = onNodeWithTag(tag).getBoundsInRoot()
        assertTrue("wider than 640 dp: $sheet", sheet.right - sheet.left <= 640.dp + 1.dp)
        onNodeWithContentDescription("Drag handle", useUnmergedTree = true).assertExists()
    }

}
