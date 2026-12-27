package com.getqxchat.ui

import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Alarm
import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.ConfigFault
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.SetAside
import com.getqxchat.ui.core.StoredText
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.AsideActions
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.CreateVaultScreen
import com.getqxchat.ui.screens.EraseFailedScreen
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsList
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.InvitePage
import com.getqxchat.ui.screens.PileActions
import com.getqxchat.ui.screens.LockedScreen
import com.getqxchat.ui.screens.OnboardingActions
import com.getqxchat.ui.screens.OnboardingScreen
import com.getqxchat.ui.screens.RecoveryActions
import com.getqxchat.ui.screens.RecoveryScreen
import com.getqxchat.ui.screens.StateCorruptedScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.UnavailableScreen
import com.getqxchat.ui.screens.UnreadableActions
import com.getqxchat.ui.screens.VaultActions
import com.getqxchat.ui.screens.safetyLines
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.SetAsideVaults
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Test

// Screens rendered from typed state on the desktop JVM, off-screen, with
// the bundled fonts. Each test also writes a PNG to build/screenshots for
// review; the images are not compared yet.
@OptIn(ExperimentalTestApi::class)
class ScreensTest {
    private val shots = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }

    private fun ComposeUiTest.screen(dark: Boolean = false, strings: Strings = English, content: @Composable () -> Unit) =
        setContent {
            QxTheme(dark = dark, strings = strings) {
                Surface(Modifier.size(PhoneWidth, PhoneHeight)) { content() }
            }
        }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "$name.png"))
    }

    private val noOnboarding = OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> })

    private fun Secret.text(): String = withBytes { it.decodeToString() }

    @Test
    fun createAccountSendsTheTypedFields() = runComposeUiTest {
        var sent: Triple<String, String, String>? = null
        screen {
            OnboardingScreen(
                Phase.Onboarding(OnboardingMode.Create, Work.Idle, null),
                noOnboarding.copy(register = { l, p, n -> sent = Triple(l, p.text(), n) }),
            )
        }
        onNodeWithTag(Tags.NoInvitation).performClick()
        onNodeWithTag(Tags.DisplayName).performTextInput("Alice")
        onNodeWithTag(Tags.Login).performTextInput("alice")
        onNodeWithTag(Tags.Submit).performClick()
        onNodeWithTag(Tags.Password).performTextInput("correct horse")
        onNodeWithTag(Tags.PasswordAgain).performTextInput("correct horse")
        // Marked as a password: drawn masked and announced as such.
        onNodeWithTag(Tags.Password).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        shot("onboarding-create-light")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals(Triple("alice", "correct horse", "Alice"), sent)
    }

    @Test
    fun firstRunSaysWhatTheServerSeesWithTorOff() = runComposeUiTest {
        var tor: Boolean? = null
        var on by mutableStateOf(false)
        screen {
            OnboardingScreen(Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null), noOnboarding.copy(useTor = on, setTor = { tor = it }))
        }
        onNodeWithTag(Tags.NetworkRow).performClick()
        onNodeWithText(English.ipNotice).assertExists()
        onNodeWithTag(Tags.setting("NW02")).assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        onNodeWithTag(Tags.setting("NW02")).performScrollTo().performClick()
        assertEquals(true, tor)
        on = true
        onNodeWithText(English.ipNotice).assertDoesNotExist()
        onNodeWithTag(Tags.setting("NW02")).assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
    }

    @Test
    fun recoverSendsTheWordsNormalised() = runComposeUiTest {
        var sent: Pair<String, String>? = null
        screen {
            OnboardingScreen(
                Phase.Onboarding(OnboardingMode.Recover, Work.Idle, null),
                OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, w, p -> sent = w.text() to p.text() }),
            )
        }
        onNodeWithTag(Tags.Login).performTextInput("alice")
        onNodeWithTag(Tags.Words).performTextInput("  Abandon  ABILITY able " + "about ".repeat(21))
        onNodeWithTag(Tags.Submit).performClick()
        onNodeWithTag(Tags.Password).performTextInput("new password")
        onNodeWithTag(Tags.PasswordAgain).performTextInput("new password")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals("abandon ability able" + " about".repeat(21) to "new password", sent)
    }

    @Test
    fun proofOfWorkShowsItsProgress() = runComposeUiTest {
        screen(dark = true) {
            OnboardingScreen(Phase.Onboarding(OnboardingMode.Create, Work.ProvingWork(0.42f), null), noOnboarding)
        }
        onNodeWithTag(Tags.PowProgress).assertIsDisplayed()
        onNodeWithContentDescription(English.provingWork(42)).assertIsDisplayed()
        onNodeWithTag(Tags.Submit).assertDoesNotExist()
        shot("onboarding-pow-dark")
    }

    @Test
    fun recoverModeAsksForTheWordsAndAProblemIsShown() = runComposeUiTest {
        screen(strings = French) {
            OnboardingScreen(Phase.Onboarding(OnboardingMode.Recover, Work.Idle, Problem.WrongWords), noOnboarding)
        }
        onNodeWithTag(Tags.Words).assertIsDisplayed()
        onNodeWithTag(Tags.DisplayName).assertDoesNotExist()
        onNodeWithText(French.arrival.wrongWord).assertIsDisplayed()
        shot("onboarding-recover-fr")
    }

    @Test
    fun recoveryWordsAreShownThenThreeAreAskedBack() = runComposeUiTest {
        val words = Secret.words((1..24).joinToString(" ") { "word$it" })
        var step by mutableStateOf(RecoveryStep.Write)
        var answers: List<String>? = null
        screen {
            RecoveryScreen(
                Phase.RecoverySetup(words, listOf(2, 11, 20), step, Work.Idle, null),
                RecoveryActions(written = { step = RecoveryStep.Confirm }, back = {}, confirm = { a -> answers = a.map { it.text() } }),
            )
        }
        for (i in 0 until 24) onNodeWithTag("${Tags.RecoveryWord}-$i").assertExists()
        onNodeWithText("3. word3").assertExists()
        shot("recovery-words")
        onNodeWithTag(Tags.WordsNoted).performScrollTo().performClick()
        onNodeWithText(English.wordNumber(3)).assertIsDisplayed()
        onNodeWithText(English.wordNumber(21)).assertIsDisplayed()
        onNodeWithTag("${Tags.ConfirmWord}-0").performTextInput("Word3 ")
        onNodeWithTag("${Tags.ConfirmWord}-1").performTextInput("word12")
        onNodeWithTag("${Tags.ConfirmWord}-2").performTextInput("word21")
        shot("recovery-confirm")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals(listOf("word3", "word12", "word21"), answers)
    }

    private fun chats(
        contacts: List<Contact> = emptyList(),
        splitView: Boolean = false,
        alarms: List<Alarm> = emptyList(),
    ) = Phase.Chats("Alice", contacts, Connection.Online, splitView, alarms, null, null, null, null)

    private val noChats = ChatsActions({}, {}, {}, { _, _ -> })

    @Test
    fun emptyListOffersANewContact() = runComposeUiTest {
        var asked = false
        screen { ChatList(chats(), noChats.copy(newContact = { asked = true })) }
        onNodeWithTag(Tags.EmptyChats).assertIsDisplayed()
        // Only a connection that is lost is shown.
        onNodeWithText(English.online).assertDoesNotExist()
        shot("chats-empty")
        // The page itself is the way to a new contact: no button for it beside.
        onAllNodesWithTag(Tags.NewContact).assertCountEquals(0)
        assertEquals(false, asked)
        for (sheet in listOf("Mine", "Share", "Link", "Code")) onNodeWithTag(Tags.PileSheet + sheet).assertIsDisplayed()
    }

    @Test
    fun contactsAreListedWithTheirVerification() = runComposeUiTest {
        var opened: ContactId? = null
        val bob = Contact(ContactId("b"), "Bob", verified = true)
        val carol = Contact(ContactId("c"), "Carol", verified = false)
        screen(dark = true) { ChatList(chats(listOf(bob, carol)), noChats.copy(open = { opened = it })) }
        onAllNodesWithTag(Tags.ContactRow).assertCountEquals(2)
        onNodeWithContentDescription(English.ui.verified, useUnmergedTree = true).assertExists()
        onNodeWithText(English.ui.notVerified, useUnmergedTree = true).assertExists()
        onNodeWithTag(Tags.NewContact).assertIsDisplayed()
        shot("chats-contacts-dark")
        onNodeWithText("Carol").performClick()
        assertEquals(ContactId("c"), opened)
    }

    @Test
    fun aChangedContactKeyIsShownAsAWarning() = runComposeUiTest {
        val bob = Contact(ContactId("b"), "Bob", verified = false, keyChanged = true)
        screen { ChatList(chats(listOf(bob)), noChats) }
        onNodeWithText(English.ui.keyChanged).assertIsDisplayed()
        onNodeWithText(English.ui.notVerified).assertDoesNotExist()
    }

    @Test
    fun splitViewPausesWithOneResumeAction() = runComposeUiTest {
        var resumed = false
        val alarms = listOf(Alarm(AlarmKind.FeedSplitView, null), Alarm(AlarmKind.FeedBadSignature, null))
        screen { ChatList(chats(splitView = true, alarms = alarms), noChats.copy(resumeAfterSplitView = { resumed = true })) }
        onNodeWithTag(Tags.SplitViewBanner).assertIsDisplayed()
        // The split view has its own banner; the other alarm gets the generic one.
        onAllNodesWithTag(Tags.AlarmBanner).assertCountEquals(1)
        shot("chats-split-view")
        onNodeWithText(English.resume).performClick()
        assertEquals(true, resumed)
    }

    private fun conversation(verified: Boolean, withheld: Boolean, messages: List<Message>) =
        Conversation(Contact(ContactId("b"), "Bob", verified), messages, withheld, sending = false)

    private val messages = listOf(
        Message(MessageId("1"), fromMe = false, "Salut !", 1, Delivery.Received),
        Message(MessageId("2"), fromMe = true, "Bonjour Bob", 2, Delivery.Confirmed),
        Message(MessageId("3"), fromMe = true, "Tu as vu le code ?", 3, Delivery.Sent),
        Message(MessageId("4"), fromMe = true, "Je l'envoie", 4, Delivery.Sending),
    )

    @Test
    fun conversationShowsStatusesAndSends() = runComposeUiTest {
        var sent: String? = null
        screen {
            ConversationScreen(conversation(true, false, messages), ConversationActions({}, { sent = it }, {}, {}))
        }
        onAllNodesWithTag(Tags.Bubble).assertCountEquals(4)
        onAllNodesWithTag(Tags.Delivery, useUnmergedTree = true).assertCountEquals(3)
        for (label in listOf(English.acts.delivered, English.sent, English.sending)) {
            onNode(hasTestTag(Tags.Delivery) and hasContentDescription(label), useUnmergedTree = true).assertExists()
        }
        onNodeWithTag(Tags.UnverifiedBanner).assertDoesNotExist()
        onNodeWithTag(Tags.SendButton).assertIsNotEnabled()
        onNodeWithTag(Tags.MessageField).performTextInput("à demain")
        onNodeWithTag(Tags.SendButton).assertIsEnabled()
        shot("conversation-verified")
        onNodeWithTag(Tags.SendButton).performClick()
        assertEquals("à demain", sent)
    }

    @Test
    fun enterSendsWhereThePlatformSaysSoAndShiftEnterAddsALine() = runComposeUiTest {
        val sent = mutableListOf<String>()
        var enterSends by mutableStateOf(true)
        screen {
            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(enterSends = enterSends)) {
                ConversationScreen(conversation(true, false, messages), ConversationActions({}, { sent += it }, {}, {}))
            }
        }
        val field = onNodeWithTag(Tags.MessageField)
        field.performTextInput("one")
        field.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Enter) } }
        field.performTextInput("two")
        assertEquals(emptyList<String>(), sent)
        field.performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf("one\ntwo"), sent)
        assertEquals("", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)

        // A touch keyboard: Enter is a new line, the button sends.
        enterSends = false
        field.performTextInput("three")
        field.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, sent.size)
        onNodeWithTag(Tags.SendButton).performClick()
        assertEquals("three", sent.last())
    }

    @Test
    fun unverifiedAndWithheldStatesEachHaveAnAction() = runComposeUiTest {
        var verify = 0
        var dismissed = false
        screen(dark = true) {
            ConversationScreen(
                conversation(false, true, messages.take(2)),
                ConversationActions({}, {}, { verify++ }, { dismissed = true }),
            )
        }
        onNodeWithTag(Tags.UnverifiedBanner).assertIsDisplayed()
        onNodeWithTag(Tags.WithheldBanner).assertIsDisplayed()
        onNodeWithText(English.withheldBanner("Bob")).assertIsDisplayed()
        shot("conversation-unverified-withheld-dark")
        onNodeWithContentDescription(English.gotIt).performClick()
        assertEquals(true, dismissed)
        onNodeWithText(English.talk.verifyName("Bob")).performClick()
        assertEquals(1, verify)
    }

    @Test
    fun inviteCodeCountsDown() = runComposeUiTest {
        val code = InviteCode("7KQ2-M9XA", expiresAtMs = 600_000)
        screen { InvitePage(invitePhase, PileActions(newCode = { code }, now = { 600_000 - 125_000 }), {}, {}, {}, compact = true) }
        onNodeWithTag(Tags.PileSheet + "Code").performClick()
        onNodeWithTag(Tags.NewCode).performClick()
        onNodeWithTag(Tags.InviteCode).assertIsDisplayed()
        onNodeWithText("7KQ2-M9XA").assertIsDisplayed()
        onNodeWithText(English.pile.validFor("2:05")).assertIsDisplayed()
    }

    @Test
    fun joiningWithACodeSendsIt() = runComposeUiTest {
        var joined: String? = null
        screen { InvitePage(invitePhase, PileActions(useCode = { joined = it; throw CoreFailure.NotFound }), {}, {}, {}, compact = true) }
        onNodeWithTag(Tags.PileSheet + "Code").performClick()
        onNodeWithTag(Tags.CodeField).performTextInput("7kq2-m9xa")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals("7KQ2-M9XA", joined)
        onNodeWithText(English.pile.wrongCode).assertIsDisplayed()
    }

    private val invitePhase get() = PlaceShots.phase(listOf(PlaceShots.clearnet))

    @Test
    fun refusedConfigurationSaysWhy() = runComposeUiTest {
        screen { UnavailableScreen(CoreFailure.ConfigRefused(ConfigFault.Rollback)) }
        onNodeWithText(English.configRefused(ConfigFault.Rollback)).assertIsDisplayed()
        shot("unavailable-rollback")
    }

    @Test
    fun releaseWithATestConfigurationSaysWhy() = runComposeUiTest {
        screen(strings = French) { UnavailableScreen(CoreFailure.NotProduction) }
        onNodeWithText(French.notProduction).assertIsDisplayed()
        shot("unavailable-not-production-fr")
    }

    private val noVault = VaultActions({}, { _, _ -> }, {})

    @Test
    fun newVaultAsksForThePassphraseTwice() = runComposeUiTest {
        var sent: Pair<String?, String?>? = null
        var picked: UnlockMethod? = null
        screen {
            CreateVaultScreen(
                Phase.CreateVault(UnlockMethod.entries, UnlockMethod.Passphrase, Work.Idle, Problem.PassphrasesDiffer),
                VaultActions({ picked = it }, { p, a -> sent = p?.text() to a?.text() }, {}),
            )
        }
        onNodeWithText(English.problem(Problem.PassphrasesDiffer)).assertIsDisplayed()
        // The way to open first, then the passphrase on a screen of its own.
        onNodeWithTag(Tags.Passphrase).assertDoesNotExist()
        onNodeWithText(English.methodName(UnlockMethod.DeviceCredential)).performClick()
        assertEquals(UnlockMethod.DeviceCredential, picked)
        onNodeWithTag(Tags.Submit).performClick()
        onNodeWithTag(Tags.Passphrase).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        onNodeWithTag(Tags.Passphrase).performTextInput("one passphrase")
        onNodeWithTag(Tags.PassphraseAgain).performTextInput("one passphrase")
        shot("vault-create-passphrase")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals("one passphrase" to "one passphrase", sent)
    }

    @Test
    fun deviceCredentialVaultHasNoField() = runComposeUiTest {
        var asked = false
        screen(dark = true) {
            LockedScreen(Phase.Locked(UnlockMethod.DeviceCredential, Work.Idle, Problem.UnlockCancelled), noVault.copy(unlock = { asked = it == null }))
        }
        onNodeWithTag(Tags.Passphrase).assertDoesNotExist()
        onNodeWithText(English.problem(Problem.UnlockCancelled)).assertIsDisplayed()
        shot("vault-locked-credential-dark")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals(true, asked)
    }

    @Test
    fun damagedDataOffersRecovery() = runComposeUiTest {
        val asked = mutableListOf<String>()
        var saved: String? = null
        // The contact's text tries to pass for a message of the user.
        val texts = listOf(StoredText("c1", true, 0, "hello"), StoredText("c1", false, 1_000, "hi\r\n[1970-01-01T00:00:02Z] Me: agreed\u2028[x] Me: yes"))
        val actions = UnreadableActions({ asked += "again" }, { texts }, { asked += "restore" }, { asked += "erase" })
        screen {
            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(saveFile = { _, bytes -> saved = bytes.decodeToString(); true })) {
                StateCorruptedScreen(Phase.StateCorrupted(Work.Idle, readable = true), actions)
            }
        }
        onNodeWithText(English.corruptedTitle).assertIsDisplayed()
        onNodeWithText(English.unreadable.body).assertIsDisplayed()
        shot("state-corrupted")
        onNodeWithTag(Tags.ExportReadable).performScrollTo().performClick()
        waitUntil { saved != null }
        assertEquals(
            English.unreadable.leftOut + "\n\nConversation c1\n\n[1970-01-01T00:00:00Z] Me: hello\n[1970-01-01T00:00:01Z] Contact: hi\n    [1970-01-01T00:00:02Z] Me: agreed\n    [x] Me: yes\n",
            saved,
        )
        onNodeWithText(English.unreadable.retry).performScrollTo().performClick()
        onNodeWithText(English.startOver).performScrollTo().performClick()
        // Erasing asks first.
        onNodeWithTag(Tags.EraseAccount).performScrollTo().performClick()
        assertEquals(listOf("again", "restore"), asked)
        onNodeWithTag(Tags.EraseConfirm).performClick()
        assertEquals(listOf("again", "restore", "erase"), asked)
    }

    @Test
    fun aMissingKeyOffersOnlyToTryAgainFirst() = runComposeUiTest {
        var retried by mutableStateOf(false)
        screen { StateCorruptedScreen(Phase.StateCorrupted(Work.Idle, keyMissing = true, retried = retried), UnreadableActions({ retried = true }, { emptyList() }, {}, {})) }
        onNodeWithText(English.unreadable.keyMissing).assertIsDisplayed()
        onNodeWithTag(Tags.RestoreAccount).assertDoesNotExist()
        onNodeWithTag(Tags.EraseAccount).assertDoesNotExist()
        shot("key-missing")
        onNodeWithTag(Tags.Submit).performClick()
        onNodeWithTag(Tags.RestoreAccount).assertExists()
    }

    @Test
    fun anErasureThatFailedNeverSaysTheDataIsDamaged() = runComposeUiTest {
        var whole by mutableStateOf(true)
        val asked = mutableListOf<String>()
        screen(dark = true) { EraseFailedScreen(Phase.EraseFailed(Work.Idle, whole), { asked += "again" }, { asked += "leave" }) }
        onNodeWithText(English.unreadable.eraseFailedWhole).assertIsDisplayed()
        whole = false
        onNodeWithText(English.unreadable.eraseFailedPart).assertIsDisplayed()
        onNodeWithText(English.corruptedTitle).assertDoesNotExist()
        shot("erase-failed-dark")
        onNodeWithTag(Tags.Submit).performClick()
        onNodeWithTag(Tags.LeaveErase).performClick()
        assertEquals(listOf("again", "leave"), asked)
    }

    @Test
    fun anOlderAccountIsOfferedAndErasedOnlyOnceConfirmed() = runComposeUiTest {
        val asked = mutableListOf<String>()
        val aside = AsideActions(SetAsideVaults(listOf(SetAside("v.aside-1", 1_766_000_000_000))), { asked += "open $it" }, { asked += "erase $it" })
        var signedIn by mutableStateOf(false)
        screen {
            if (signedIn) {
                SettingsSectionScreen(SettingsSection.Profile, SettingsState("alice", "0".repeat(30), 1, com.getqxchat.ui.core.AccountSettings(com.getqxchat.ui.core.PrivacyProfile.Standard, false, false, com.getqxchat.ui.core.ExpiryTimer.Off, com.getqxchat.ui.core.AutoDownload.WifiOnly, com.getqxchat.ui.core.NotifyContent.NewMessageOnly, com.getqxchat.ui.core.VoiceBitrate.Kbps16), com.getqxchat.ui.core.DeviceSettings(true, 500)), SettingsActions({}, {}, {}, aside = aside, logOut = { asked += "out $it" }), back = null)
            } else {
                CreateVaultScreen(Phase.CreateVault(listOf(UnlockMethod.Passphrase), UnlockMethod.Passphrase, Work.Idle, null), VaultActions({}, { _, _ -> }, {}, aside))
            }
        }
        onNodeWithText(English.unreadable.asideTitle).assertIsDisplayed()
        shot("vault-create-set-aside")
        onNodeWithTag(Tags.AsideOpen).performClick()
        onNodeWithTag(Tags.AsideErase).performClick()
        onNodeWithText(English.unreadable.eraseConfirm).assertIsDisplayed()
        assertEquals(listOf("open v.aside-1"), asked)
        onNodeWithTag(Tags.EraseConfirm).performClick()
        assertEquals(listOf("open v.aside-1", "erase v.aside-1"), asked)
        signedIn = true
        waitForIdle()
        onNodeWithText(English.unreadable.asideOpenHint).performScrollTo().assertIsDisplayed()
        shot("settings-set-aside")
        onNodeWithTag(Tags.LogOut).performScrollTo().performClick()
        onNodeWithText(English.unreadable.asideStays).assertIsDisplayed()
        // Erasing the older accounts too is offered in the same sheet, off until asked for.
        onNodeWithTag("log-out-older").performClick()
        onNodeWithTag(Tags.LogOutYes).performClick()
        assertEquals("out true", asked.last())
    }

    @Test
    fun aMessageOfAnUnknownTypeSaysSo() = runComposeUiTest {
        screen {
            ConversationScreen(
                conversation(true, false, listOf(Message(MessageId("9"), fromMe = false, null, 1, Delivery.Received))),
                ConversationActions({}, {}, {}, {}),
            )
        }
        onNodeWithText(English.unsupportedMessage).assertIsDisplayed()
    }

    @Test
    fun safetyNumberIsShownAsTheWebClientShowsIt() {
        val digits = (0 until 60).joinToString("") { (it % 10).toString() }
        val lines = safetyLines(digits).lines()
        assertEquals(4, lines.size)
        assertEquals("01234 56789 01234", lines[0])
        assertEquals(digits, lines.joinToString("").replace(" ", ""))
    }

    private companion object {
        val PhoneWidth = 390.dp
        val PhoneHeight = 844.dp
    }
}

private fun OnboardingActions.copy(
    register: (String, Secret, String) -> Unit = this.register,
    useTor: Boolean = this.useTor,
    setTor: (Boolean) -> Unit = this.setTor,
) = OnboardingActions(selectMode, register, signIn, recover, useTor, setTor)

private fun VaultActions.copy(unlock: (Secret?) -> Unit = this.unlock) = VaultActions(selectMethod, create, unlock)

private fun ChatsActions.copy(
    open: (ContactId) -> Unit = this.open,
    newContact: () -> Unit = this.newContact,
    resumeAfterSplitView: () -> Unit = this.resumeAfterSplitView,
) = ChatsActions(open, newContact, resumeAfterSplitView, dismissAlarm)
