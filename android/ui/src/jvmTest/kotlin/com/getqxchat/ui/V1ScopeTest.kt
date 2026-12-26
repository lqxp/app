package com.getqxchat.ui

import com.getqxchat.ui.screens.GroupSubject
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.VoiceBitrate
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.screens.BadgeKind
import com.getqxchat.ui.screens.badgeName
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.GroupRestTags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.EnglishTree
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsList
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.searchSettings
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.SettingsCatalog
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.V1Scope
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// What v1 shows, with the default scope: the hidden entries are absent, the kept ones present.
@OptIn(ExperimentalTestApi::class)
class V1ScopeTest {
    private val settings = SettingsState(
        "ana", "0".repeat(30), 1,
        AccountSettings(PrivacyProfile.Standard, true, false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        DeviceSettings(true, 500),
    )

    private fun ComposeUiTest.screen(scope: V1Scope = V1Scope(), content: @Composable () -> Unit) = setContent {
        CompositionLocalProvider(LocalV1Scope provides scope) {
            QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 2200.dp)) { content() } }
        }
    }

    private fun found(id: String) = searchSettings(EnglishTree.label(id), listOf(EnglishTree)).any { it.id == id }

    @Test
    fun hiddenRowsAreNotSearchableAndKeptRowsAre() {
        for (id in listOf("PR10", "PR11", "SE50", "SE51", "SE52", "SE57", "CT09", "CT10", "CT11", "CT12", "GR20", "GR23", "KR01", "KR02", "KR08", "KR11")) assertFalse(id, found(id))
        for (id in listOf("SE32", "SE33", "SE54", "NW02", "KR03", "KR04")) assertTrue(id, found(id))
        // The simple Tor switch stays, on by default.
        assertEquals(1, SettingsCatalog.single { it.id == "NW02" }.default)
    }

    @Test
    fun thePrivacyPageHasNoDuressRowsAndKeepsTheLock() = runComposeUiTest {
        screen { SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}), back = null, subject = "lock") }
        for (id in listOf("SE50", "SE51", "SE52", "SE57")) onNodeWithTag(Tags.setting(id)).assertDoesNotExist()
        for (id in listOf("SE32", "SE33")) onNodeWithTag(Tags.setting(id)).assertExists()
        onNodeWithTag(Tags.subject("duress")).assertDoesNotExist()
    }

    @Test
    fun theMenuHasNoAdminPageAndKeepsTheRest() = runComposeUiTest {
        screen { SettingsList("Ana", "ana", null, {}, SettingsActions({}, {}, {}), admin = true) }
        onNodeWithTag(Tags.section(SettingsSection.Admin)).assertDoesNotExist()
        onNodeWithTag(Tags.section(SettingsSection.Privacy)).assertExists()
    }

    @Test
    fun theFullScopeStillOpensTheAdminPage() = runComposeUiTest {
        screen(V1Scope.Full) { SettingsList("Ana", "ana", null, {}, SettingsActions({}, {}, {}), admin = true) }
        onNodeWithTag(Tags.section(SettingsSection.Admin)).assertExists()
    }

    @Test
    fun theBadgesPageShowsOnlyTheThreeTrustStates() = runComposeUiTest {
        screen { SettingsSectionScreen(SettingsSection.Badges, settings, SettingsActions({}, {}, {}), back = {}) }
        onAllNodesWithTag(Tags.BadgeCard).assertCountEquals(3)
    }

    /** The duress check above can fail: with the full scope the same page draws these rows. */
    @Test
    fun theFullScopeStillDrawsTheDuressRows() = runComposeUiTest {
        screen(V1Scope.Full) { SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}), back = null) }
        onNodeWithTag(Tags.subject("duress")).performScrollTo().performClick()
        for (id in listOf("SE50", "SE51", "SE52")) onNodeWithTag(Tags.setting(id)).assertExists()
    }

    private val member = GroupMember(MemberId("ana"), "Ana", null, me = false, mutedUntilMs = null, badges = listOf("early-user"))
    private val group = Contact(ContactId("g"), "Climbing", verified = false, group = Group(2, null, removed = false, locked = false, slowModeSeconds = 0))

    private fun ComposeUiTest.groupInfo(shown: List<String>, calls: MutableList<String> = mutableListOf()) {
        val sheet = GroupSheet(listOf(member), emptyList(), emptyList(), ownBadges = listOf("early-user", "seniority"), shownBadges = shown)
        val actions = GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, badge = { b, on -> calls += "$b $on" })
        screen { GroupPage(group, sheet, emptyList(), actions) }
        onNodeWithTag(Tags.GroupAboutLine).performClick()
    }

    @Test
    fun aGroupOffersNoBadgeAndShowsNoMemberBadge() = runComposeUiTest {
        groupInfo(shown = emptyList())
        onNodeWithTag(GroupRestTags.Badges).assertDoesNotExist()
        onNodeWithText(English.ui.badgeName(BadgeKind.EarlyUser), substring = true).assertDoesNotExist()
    }

    @Test
    fun aBadgeAlreadyShownToAGroupCanOnlyBeWithdrawn() = runComposeUiTest {
        val calls = mutableListOf<String>()
        groupInfo(shown = listOf("early-user"), calls)
        onNodeWithText(English.ui.badgeName(BadgeKind.Seniority)).assertDoesNotExist()
        onNodeWithText(English.ui.badgeName(BadgeKind.EarlyUser)).performScrollTo().performClick()
        assertEquals(listOf("early-user false"), calls)
    }

    @Test
    fun theAttachmentTrayHasNoWhiteboard() = runComposeUiTest {
        // What this device cannot do has no line in the tray: the file needs its picker.
        screen {
            CompositionLocalProvider(com.getqxchat.ui.screens.LocalPlatform provides com.getqxchat.ui.screens.PlatformFeatures(pickFile = { null })) {
                ConversationScreen(
                    Conversation(Contact(ContactId("b"), "Bob", verified = true), emptyList(), withheld = false, sending = false),
                    ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, sendFile = {}),
                )
            }
        }
        onNodeWithTag(Tags.ComposerTray).performClick()
        onNodeWithText(English.ui.file).assertExists()
        onNodeWithText(English.ui.whiteboard).assertDoesNotExist()
    }
}
