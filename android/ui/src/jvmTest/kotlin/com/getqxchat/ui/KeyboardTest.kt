package com.getqxchat.ui

import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.imePadding
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.screens.DeleteAccountActions
import com.getqxchat.ui.screens.DeleteAccountContent
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.screens.NewGroupActions
import com.getqxchat.ui.screens.NewGroupPage
import com.getqxchat.ui.screens.OwnProfileActions
import com.getqxchat.ui.screens.OwnProfileEditor
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.DeleteAccountSheet
import com.getqxchat.ui.state.NewGroupMode
import com.getqxchat.ui.state.NewGroupSheet
import com.getqxchat.ui.state.PollDraft
import com.getqxchat.ui.state.ChatWork
import com.getqxchat.ui.core.OwnProfile
import com.getqxchat.ui.core.GroupAbout
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.i18n.pages
import com.getqxchat.ui.state.BackupState
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsActions
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.PileActions
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.search.SearchActions
import com.getqxchat.ui.screens.search.SearchChats
import com.getqxchat.ui.screens.search.SearchPage
import com.getqxchat.ui.screens.search.SearchModel
import com.getqxchat.ui.screens.search.SearchTags
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The on-screen keyboard, 330 dp high, never covers the field that is written in, its error or its
// button: at 390 dp, at 320 dp, and there with the text twice as large. Nor does a page lie
// under the clock (24 dp) or the three buttons (48 dp) of the phone.
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class KeyboardTest {
    private var keyboard by mutableStateOf(false)
    private val insets = object : PlatformWindowInsets {
        override val statusBars = PlatformInsets(top = CLOCK)
        override val navigationBars = PlatformInsets(bottom = BUTTONS)
        override val systemBars = PlatformInsets(top = CLOCK, bottom = BUTTONS)
        override val ime = PlatformInsets(getBottom = { if (keyboard) KEYS else 0 })
    }

    private fun phones(content: @Composable () -> Unit, act: ComposeUiTest.(height: Float) -> Unit) {
        for ((w, h, text) in listOf(Triple(390, 844, 1f), Triple(320, 640, 1f), Triple(320, 640, 2f))) {
            keyboard = false
            runDesktopComposeUiTest(w, h) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, text), LocalPlatformWindowInsets provides insets) {
                        QxTheme(dark = true, strings = French) { Surface(Modifier.size(w.dp, h.dp)) { content() } }
                    }
                }
                waitForIdle()
                try { act(h.toFloat()) } catch (e: AssertionError) { throw AssertionError("${w}x$h, text x$text: ${e.message}", e) }
            }
        }
    }

    private fun ComposeUiTest.open(yes: Boolean) { keyboard = yes; waitForIdle(); mainClock.advanceTimeBy(1_000); waitForIdle() }

    /** Whole, and above the keyboard. */
    private fun SemanticsNodeInteraction.above(height: Float) {
        assertIsDisplayed()
        val n = fetchSemanticsNode()
        val whole = n.size.height
        val seen = n.boundsInRoot
        assertTrue("bottom ${seen.bottom}, keyboard at ${height - KEYS}", seen.bottom <= height - KEYS + 0.5f)
        assertTrue("$seen shows ${seen.height} of $whole", seen.height >= whole - 1f)
    }

    private fun phase(contacts: List<Contact>) = Phase.Chats("Snayz", contacts, Connection.Online, false, emptyList(), null, null, null, null, hasChannel = true)

    @Composable
    private fun Home(contacts: List<Contact>, pile: PileActions = refusing) {
        val state = phase(contacts)
        val actions = ChatsActions({}, {}, {}, { _, _ -> }, search = {}, saved = {}, pile = pile)
        AdaptiveHome(Destination.Chats, {}, {}, { m, _ -> ChatList(state, actions, m, true) }, null, whole = contacts.isEmpty())
    }

    private val refusing = PileActions(
        link = { "https://qxchat.example/#/join?invite=Zk3vPq8sTn5yBc1xLw7eRj4uMg9hAd2f" }, qr = { QrMatrix(1, listOf(true)) },
        newCode = { InviteCode("8QXT-3M7C", 581_000) }, useCode = { throw CoreFailure.NotFound }, useLink = { throw CoreFailure.Invalid }, now = { 0 },
    )

    private fun pileField(sheet: String, field: String, typed: String, error: String) = phones({ Home(emptyList()) }) { h ->
        // On a small phone with large text the pile is longer than the page; its last sheet lies over the end.
        if (h < 700) onNodeWithTag(Tags.EmptyChats).performTouchInput { swipeUp() }
        waitForIdle()
        onNodeWithTag(Tags.PileSheet + sheet).performClick()
        mainClock.advanceTimeBy(1_000)
        val before = onNodeWithTag(Tags.PileSheet + sheet).fetchSemanticsNode().boundsInRoot
        onNodeWithTag(field).performClick()
        open(true)
        onNodeWithTag(field).above(h)
        onNodeWithTag(field).performTextInput(typed)
        open(true)
        onNodeWithTag(Tags.Submit).above(h)
        onNodeWithTag(Tags.Submit).performClick()
        open(true)
        onNodeWithTag(field).above(h)
        val top = onNodeWithTag(field).fetchSemanticsNode().positionInRoot.y
        val end = onNodeWithTag(Tags.Submit).fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
        // All three at once where they fit; else the page scrolls to each.
        val fits = end - top <= h - KEYS - CLOCK
        assertTrue("$end - $top", fits || h < 700)
        if (!fits) onNodeWithText(error).performScrollTo()
        if (fits) onNodeWithText(error).above(h) else onNodeWithText(error).assertIsDisplayed()
        if (!fits) onNodeWithTag(Tags.Submit).performScrollTo()
        onNodeWithTag(Tags.Submit).above(h)
        // Closed again, the sheet lies where it was.
        open(false)
        onNodeWithTag(field).assertIsDisplayed()
        assertEquals(before.top, onNodeWithTag(Tags.PileSheet + sheet).fetchSemanticsNode().boundsInRoot.top, 1f)
        onNodeWithTag(Tags.NavBar).assertIsDisplayed()
    }

    @Test
    fun aFriendsLink() = pileField("Link", Tags.LinkField, "https://example.org", French.pile.notALink)

    @Test
    fun aShortCode() = pileField("Code", Tags.CodeField, "8QXT-3M7C", French.pile.wrongCode)

    @Test
    fun theSearchOfTheList() = phones({ Home((1..30).map { Contact(ContactId("$it"), "Ami $it", verified = false) }) }) { h ->
        onNodeWithTag(Tags.ChatRows).performTouchInput { swipeDown() }
        waitForIdle()
        onNodeWithTag(Tags.Search).performClick()
        open(true)
        onNodeWithTag(Tags.Search).above(h)
        // The rows end above the keyboard as well, so the last one can be reached.
        onNodeWithTag(Tags.ChatRows).above(h)
        val top = onNodeWithTag(Tags.Search).fetchSemanticsNode().boundsInRoot.top
        open(false)
        assertEquals(top, onNodeWithTag(Tags.Search).fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test
    fun theSearchInMessages() {
        val model = SearchModel(CoroutineScope(Dispatchers.Unconfined), null, debounceMs = 0) { _, _, _, _ -> emptyList() }
        phones({ SearchPage(model, null, SearchChats(emptyList()), { "" }, SearchActions({}, {}, {}, {})) }) { h ->
            open(true)
            onNodeWithTag(SearchTags.Field).performTextInput("chat")
            waitForIdle()
            onNodeWithTag(SearchTags.Field).above(h)
            onNodeWithTag(SearchTags.None).above(h)
        }
    }

    @Test
    fun theMessageField() {
        val chat = Conversation(Contact(ContactId("b"), "Clearnet", verified = true), emptyList(), withheld = false, sending = false)
        val actions = ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {})
        phones({ AdaptiveHome(Destination.Chats, {}, {}, { _, _ -> }, { m, _ -> ConversationScreen(chat, actions, m) }) }) { h ->
            val rest = onNodeWithTag(Tags.MessageField).fetchSemanticsNode().boundsInRoot
            onNodeWithTag(Tags.MessageField).performClick()
            open(true)
            onNodeWithTag(Tags.MessageField).performTextInput("Salut")
            open(true)
            onNodeWithTag(Tags.MessageField).above(h)
            onNodeWithTag(Tags.SendButton).above(h)
            // Straight on the keyboard: its height is counted once.
            val field = onNodeWithTag(Tags.MessageField).fetchSemanticsNode().boundsInRoot
            assertEquals(rest.bottom - (KEYS - BUTTONS), field.bottom, 1f)
            open(false)
            assertEquals(rest.bottom, onNodeWithTag(Tags.MessageField).fetchSemanticsNode().boundsInRoot.bottom, 1f)
        }
    }

    /** Whole, between the clock and the three buttons. */
    private fun SemanticsNodeInteraction.clear(height: Float) {
        assertIsDisplayed()
        val n = fetchSemanticsNode()
        val at = n.positionInRoot.y
        assertTrue("top $at, the clock ends at $CLOCK", at >= CLOCK - 0.5f)
        assertTrue("bottom ${at + n.size.height}, the buttons begin at ${height - BUTTONS}", at + n.size.height <= height - BUTTONS + 0.5f)
    }

    @Test
    fun theWordsOfABackup() = phones({
        val account = AccountSettings(PrivacyProfile.Standard, typing = false, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16)
        AdaptiveHome(Destination.Settings, {}, {}, { _, _ -> }, { m, _ -> SettingsSectionScreen(SettingsSection.Devices, SettingsState("snayz", "221543766162011716104842590948", 1, account, DeviceSettings(notificationsEnabled = true, mediaCacheMb = 340), backup = BackupState(enabled = false, lastVersion = null)), SettingsActions({}, {}, {}), back = {}, modifier = m, subject = "words") })
    }) { h ->
        onNodeWithTag(Tags.Restore).performScrollTo().performClick()
        open(true)
        onNodeWithTag(Tags.Restore).performTextInput("acorn basin")
        waitForIdle()
        onNodeWithTag(Tags.Restore).above(h)
        onNodeWithText(French.pages.restore).performScrollTo().above(h)
    }

    private val climbers = Contact(ContactId("g"), "Escalade", verified = false, group = Group(2, GroupRole.Owner, removed = false, locked = false, slowModeSeconds = 0))

    /** [field] is written in, and [button] can be reached: both above the keyboard. */
    private fun ComposeUiTest.writes(h: Float, field: String, button: String, typed: String = "Salut") {
        onNodeWithTag(field).performScrollTo().performClick()
        open(true)
        onNodeWithTag(field).performTextInput(typed)
        waitForIdle()
        onNodeWithTag(field).above(h)
        onNodeWithTag(button).performScrollTo().above(h)
    }

    @Test
    fun aPoll() {
        val chat = Conversation(climbers, emptyList(), withheld = false, sending = false)
        phones({ AdaptiveHome(Destination.Chats, {}, {}, { _, _ -> }, { m, _ -> ConversationScreen(chat, remember { ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {}, work = ChatWork().apply { poll = PollDraft("Samedi ?", listOf("Oui", "")) }) }, m) }) }) { h ->
            onNodeWithTag(Tags.pollOption(1)).performClick()
            open(true)
            onNodeWithTag(Tags.pollOption(1)).performTextInput("Non")
            waitForIdle()
            onNodeWithTag(Tags.pollOption(1)).above(h)
            onNodeWithTag(Tags.Submit).above(h)
        }
    }

    @Test
    fun ourOwnProfile() = phones({
        OwnProfileEditor(OwnProfileActions({ OwnProfile("Snayz") }, {}, { null }, {}), Modifier.imePadding().verticalScroll(rememberScrollState()))
    }) { h -> writes(h, Tags.OwnProfileBio, Tags.OwnProfileSave) }

    @Test
    fun aNewGroup() = phones({ Box(contentAlignment = Alignment.BottomCenter) { NewGroupPage(NewGroupSheet(NewGroupMode.Create), NewGroupActions({}, {}, {}), Modifier.imePadding()) } }) { h -> writes(h, Tags.GroupField, Tags.Submit) }

    @Test
    fun theWordsOfAGroup() = phones({
        GroupPage(climbers, GroupSheet(emptyList(), emptyList(), emptyList(), about = GroupAbout(null, null, hasImage = false, mayEdit = true)), listOf(climbers), GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}), Modifier.imePadding())
    }) { h ->
        onNodeWithTag(Tags.GroupAboutLine).performClick()
        writes(h, Tags.GroupAboutField, Tags.GroupAboutSave)
    }

    @Test
    fun thePasswordThatDeletesTheAccount() = phones({ Box(contentAlignment = Alignment.BottomCenter) { DeleteAccountContent(DeleteAccountSheet(), DeleteAccountActions({ it.close() }, {})) } }) { h -> writes(h, Tags.Password, Tags.Submit) }

    @Test
    fun aNoteOnAProfile() = phones({ ProfileSheetContent(ContactProfile(Contact(ContactId("b"), "Clearnet", verified = true)), ProfileActions({}, {}, {}, {}, {}, {}), Modifier.imePadding()) }) { h -> writes(h, Tags.ProfileNote, Tags.ProfileMessage) }

    @Test
    fun theConversationLiesBetweenTheBars() {
        val chat = Conversation(Contact(ContactId("b"), "Clearnet", verified = true), emptyList(), withheld = false, sending = false)
        val actions = ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {})
        phones({ AdaptiveHome(Destination.Chats, {}, {}, { _, _ -> }, { m, _ -> ConversationScreen(chat, actions, m) }) }) { h ->
            onNodeWithText("Clearnet").clear(h)
            for (tag in listOf(Tags.ComposerTray, Tags.MessageField, Tags.SendButton)) onNodeWithTag(tag).clear(h)
        }
    }

    @Test
    fun theListsLieBetweenTheBars() {
        phones({ Home((1..30).map { Contact(ContactId("$it"), "Ami $it", verified = false) }) }) { h -> onNodeWithText(French.ui.navChats, useUnmergedTree = true).clearTop(); onNodeWithTag(Tags.NavBar).assertIsDisplayed() }
        phones({ Home(emptyList()) }) { _ -> onNodeWithText(French.ui.navChats, useUnmergedTree = true).clearTop() }
        for (place in listOf(Destination.Settings, Destination.Calls, Destination.Channels)) {
            phones({ AdaptiveHome(place, {}, {}, { m, _ -> Box(m) { Box(Modifier.fillMaxSize().testTag("page")) } }, null) }) { h ->
                onNodeWithTag("page").clear(h)
                // Counted once: the page begins right under the clock.
                assertEquals(CLOCK.toFloat(), onNodeWithTag("page").fetchSemanticsNode().positionInRoot.y, 0.5f)
            }
        }
    }

    @Test
    fun aWideWindowLiesBetweenTheBars() = runDesktopComposeUiTest(900, 700) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalPlatformWindowInsets provides insets) {
                QxTheme(dark = true, strings = French) { AdaptiveHome(Destination.Settings, {}, {}, { m, _ -> Box(m.testTag("page")) }, null) }
            }
        }
        onNodeWithTag("page").clear(700f)
    }

    private fun SemanticsNodeInteraction.clearTop() = fetchSemanticsNode().positionInRoot.y.let { assertTrue("top $it", it >= CLOCK - 0.5f) }

    private companion object {
        const val KEYS = 330
        const val CLOCK = 24
        const val BUTTONS = 48
    }
}
