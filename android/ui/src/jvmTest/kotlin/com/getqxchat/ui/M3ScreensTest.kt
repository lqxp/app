package com.getqxchat.ui

import com.getqxchat.ui.i18n.pages
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isRoot
import com.getqxchat.ui.screens.VerifyTags
import com.getqxchat.ui.i18n.callPage
import com.getqxchat.ui.screens.CallTags
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.V1Scope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.core.qrMatrix
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.Alarm
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.ChannelHealth
import com.getqxchat.ui.core.ChannelPost
import com.getqxchat.ui.core.ChannelRemoval
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.ChannelActions
import com.getqxchat.ui.screens.ChannelScreen
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.LockedScreen
import com.getqxchat.ui.screens.OnboardingActions
import com.getqxchat.ui.screens.OnboardingScreen
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.PreJoinContent
import com.getqxchat.ui.screens.RecoveryActions
import com.getqxchat.ui.screens.RecoveryScreen
import com.getqxchat.ui.screens.SafetyActions
import com.getqxchat.ui.screens.SafetyContent
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.VaultActions
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.CallTransport
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.ThreadView
import com.getqxchat.ui.state.ChannelView
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.BadgeKind
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.state.CallMember
import com.getqxchat.ui.state.CallLayout
import com.getqxchat.ui.state.CallPanel
import androidx.compose.ui.test.assertCountEquals
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The screens of the web client's M3 Expressive design (screens/p6s7,
// calls, media), rendered off-screen from typed state in light and dark.
// Each writes <name>-phone-<light|dark>.png to the directory named by the
// qxp.shots property (build/screenshots/android otherwise).
@OptIn(ExperimentalTestApi::class)
class M3ScreensTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }

    private fun ComposeUiTest.screen(dark: Boolean, strings: Strings = English, content: @Composable () -> Unit) =
        setContent {
            // Full scope: these screens also cover what v1 hides (see V1ScopeTest).
            CompositionLocalProvider(LocalV1Scope provides V1Scope.Full) {
                QxTheme(dark = dark, strings = strings) {
                    Surface(Modifier.size(390.dp, 844.dp)) { content() }
                }
            }
        }

    private fun ComposeUiTest.shot(name: String, dark: Boolean) {
        waitForIdle()
        // A sheet is a root of its own, over the page.
        ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(shots, "$name-phone-${if (dark) "dark" else "light"}.png"))
    }

    /** Renders [content] in light and dark, runs [check] on each, saves both. */
    private fun both(name: String, content: @Composable () -> Unit, check: ComposeUiTest.() -> Unit = {}) {
        for (dark in listOf(false, true)) runComposeUiTest {
            screen(dark, content = content)
            check()
            shot(name, dark)
        }
    }

    /** A bottom sheet over a dimmed screen, as the app shows it (the sheet's own window is not captured). */
    @Composable
    private fun SheetOver(behind: @Composable () -> Unit, sheet: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        behind()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)))
        Surface(
            Modifier.align(Alignment.BottomCenter),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) { Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) { sheet() } }
    }

    private val now = System.currentTimeMillis()
    private val bob = Contact(ContactId("b"), "Bob", verified = true)
    private val alice = Contact(ContactId("a"), "Alice", verified = false)

    private val thread = listOf(
        Message(MessageId("1"), true, "hello from Alice <b>not html</b>", now - 120_000, Delivery.Confirmed),
        Message(MessageId("2"), false, "hi Alice", now - 60_000, Delivery.Received),
        Message(MessageId("3"), true, "emoji 😀😁😆😅🤣😂🙂😉😊😇🥰😍🤩", now - 50_000, Delivery.Confirmed),
        Message(MessageId("4"), false, "a reply to Alice", now - 40_000, Delivery.Received, replyTo = Quote.Text(fromMe = true, "hello from Alice <b>not html</b>", truncated = false)),
        Message(
            MessageId("5"), true, "an edit test", now - 30_000, Delivery.Confirmed,
            reactions = listOf(Reaction("😄", 1, mine = false)), edited = true,
        ),
    )

    private fun chats(contacts: List<Contact> = emptyList(), alarms: List<Alarm> = emptyList()) =
        Phase.Chats("Grace", contacts, Connection.Online, false, alarms, null, null, null, null, hasChannel = true)

    private val noChats = ChatsActions({}, {}, {}, { _, _ -> })
    private val noOnboarding = OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> })

    @Composable
    private fun BobConversation(messages: List<Message> = thread, actions: ConversationActions = ConversationActions({}, {}, {}, {})) =
        ConversationScreen(Conversation(bob, messages, withheld = false, sending = false), actions)

    // Onboarding, recovery and lock: the screens before an account opens.

    @Test
    fun onboarding() {
        for (mode in OnboardingMode.entries) both("onboarding-${mode.name.lowercase()}", { OnboardingScreen(Phase.Onboarding(mode, Work.Idle, null), noOnboarding) })
    }

    @Test
    fun recovery() {
        val words = Secret.words((1..24).joinToString(" ") { "word$it" })
        val actions = RecoveryActions({}, {}, {})
        both("recovery-words", { RecoveryScreen(Phase.RecoverySetup(words, listOf(2, 11, 20), RecoveryStep.Write, Work.Idle, null), actions) })
        both("recovery-check", { RecoveryScreen(Phase.RecoverySetup(words, listOf(2, 11, 20), RecoveryStep.Confirm, Work.Idle, null), actions) })
    }

    @Test
    fun lockScreen() = both("lock-screen", { LockedScreen(Phase.Locked(UnlockMethod.Passphrase, Work.Idle, null), VaultActions({}, { _, _ -> }, {})) })

    // Chat list.

    @Test
    fun chatListEmpty() = both("chat-list-empty", { ChatList(chats(), noChats) }) {
        onNodeWithTag(Tags.EmptyChats).assertIsDisplayed()
        // The announcements are the last sheet.
        onNodeWithTag(Tags.PileSheet + "QxChat").assertIsDisplayed()
        onNodeWithText(English.chat.announcements, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun chatListWithContacts() = both("chat-list-with-contacts", { ChatList(chats(listOf(alice, bob)), noChats) })

    @Test
    fun backupRollbackAlarm() = both("alarm-backup-rollback", { ChatList(chats(alarms = listOf(Alarm(AlarmKind.BackupRollback, null))), noChats) }) {
        onNodeWithText(English.chat.alarm(com.getqxchat.ui.core.AlarmGroup.Backup)).assertIsDisplayed()
        onNodeWithText(English.chat.alarmTitle).assertIsDisplayed()
    }

    @Test
    fun settingsOpensFromTheList() = runComposeUiTest {
        var opened = false
        screen(false) { ChatList(chats(), ChatsActions({}, {}, {}, { _, _ -> }, openSettings = { opened = true })) }
        onNodeWithTag(Tags.SettingsButton).performClick()
        assertTrue(opened)
    }

    // Conversation: bubbles, replies, reactions, composer, emoji.

    @Test
    fun conversation() = both("conversation", { BobConversation(thread.take(2)) })

    @Test
    fun conversationRepliesAndReactions() = both("conversation-replies-and-reactions", { BobConversation() }) {
        onNodeWithTag(Tags.ReplyQuote, useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag(Tags.Reaction).assertIsDisplayed()
        onNodeWithText(English.chat.edited).assertIsDisplayed()
        onNodeWithText(English.chat.today).assertIsDisplayed()
    }

    @Test
    fun conversationThreads() = runComposeUiTest {
        val root = thread[0].copy(threadReplies = 1)
        val answer = thread[1]
        var open by mutableStateOf(Conversation(bob, listOf(root, answer), withheld = false, sending = false))
        var sent: Pair<String, MessageId>? = null
        screen(false) {
            ConversationScreen(open, ConversationActions({}, {}, {}, {}, openThread = { id ->
                open = open.copy(thread = ThreadView(id, listOf(root, answer)))
            }, reply = { text, id -> sent = text to id }))
        }
        onNodeWithTag(Tags.ThreadReplies).performClick()
        onNodeWithTag(Tags.ThreadPanel).assertIsDisplayed()
        assertAccessible("conversation-threads")
        onNodeWithTag(Tags.ThreadMessageField).performTextInput("in the thread")
        onNodeWithTag(Tags.ThreadSend).performClick()
        assertEquals("in the thread" to root.id, sent)
    }

    @Test
    fun emojiPicker() = both("emoji-picker", { BobConversation(thread.take(2)) }) {
        onNodeWithTag(Tags.EmojiButton).performClick()
        onNodeWithTag(Tags.EmojiPicker).assertIsDisplayed()
    }

    @Test
    fun pickingAnEmojiTypesIt() = runComposeUiTest {
        var sent: String? = null
        screen(false) { BobConversation(thread.take(1), ConversationActions({}, { sent = it }, {}, {})) }
        onNodeWithTag(Tags.MessageField).performTextInput("ok ")
        onNodeWithTag(Tags.EmojiButton).performClick()
        // The CLDR data loads off the main thread the first time.
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(Tags.EmojiSearch).performTextInput("grinning face")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.EmojiCell).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithTag(Tags.EmojiCell).onFirst().performClick()
        onNodeWithTag(Tags.SendButton).performClick()
        assertEquals("ok 😀", sent)
    }

    @Test
    fun aLongPressReactsOrReplies() = runComposeUiTest {
        var reaction: Pair<MessageId, String>? = null
        var reply: Pair<String, MessageId>? = null
        screen(false) {
            BobConversation(
                thread.take(2),
                ConversationActions({}, {}, {}, {}, react = { id, e -> reaction = id to e }, reply = { t, id -> reply = t to id }),
            )
        }
        onAllNodesWithTag(Tags.Bubble)[1].performTouchInput { longClick() }
        onNodeWithTag(Tags.QuickReactions).assertIsDisplayed()
        onNodeWithText("👍").performClick()
        assertEquals(MessageId("2") to "👍", reaction)

        onAllNodesWithTag(Tags.Bubble)[1].performTouchInput { longClick() }
        onNodeWithTag(Tags.ReplyAction).performClick()
        onNodeWithTag(Tags.ReplyBar).assertIsDisplayed()
        onNodeWithText(English.chat.replyingTo("Bob")).assertIsDisplayed()
        onNodeWithTag(Tags.MessageField).performTextInput("sure")
        onNodeWithTag(Tags.SendButton).performClick()
        assertEquals("sure" to MessageId("2"), reply)
    }

    @Test
    fun aDeletedMessageOffersNoReaction() = runComposeUiTest {
        screen(false) { BobConversation(listOf(Message(MessageId("9"), false, null, now, Delivery.Received, kind = com.getqxchat.ui.core.MessageKind.Deleted, reactions = listOf(Reaction("😄", 1, mine = false))))) }
        onNodeWithTag(Tags.Bubble).performTouchInput { longClick() }
        onNodeWithTag(Tags.MessageMenu).assertIsDisplayed()
        onNodeWithTag(Tags.QuickReactions).assertDoesNotExist()
        onNodeWithText("👍").assertDoesNotExist()
        onNodeWithText("😄", substring = true).assertDoesNotExist()
    }

    @Test
    fun whatOpeningTheAccountMendedIsSaidOnce() = runComposeUiTest {
        var dismissed = false
        screen(false) {
            ChatList(chats().copy(repairs = com.getqxchat.ui.core.StoreRepairs(2, 0, 1)), ChatsActions({}, {}, {}, { _, _ -> }, dismissRepairs = { dismissed = true }))
        }
        onNodeWithText(English.unreadable.repaired(2) + "\n" + English.unreadable.pages(1)).assertIsDisplayed()
        onNodeWithText(English.gotIt).performClick()
        assertEquals(true, dismissed)
    }

    @Test
    fun callButtonsAskForTheirKind() = runComposeUiTest {
        val asked = mutableListOf<CallKind>()
        screen(false) { BobConversation(thread.take(1), ConversationActions({}, {}, {}, {}, call = { asked += it })) }
        onNodeWithTag(Tags.VoiceCall).performClick()
        onNodeWithTag(Tags.VideoCall).performClick()
        assertEquals(listOf(CallKind.Voice, CallKind.Video), asked)
    }

    // Safety number.

    @Test
    fun safetyNumber() {
        val digits = "037091241860546353920716938181671579799593942561037527958581"
        both("safety-number", {
            SheetOver({ BobConversation(thread.take(2)) }) { SafetyContent(SafetySheet(bob.id, "Bob", digits, code, qr), SafetyActions({}, {}, scan = {})) }
        }) {
            onNodeWithTag(Tags.SafetyQr).assertIsDisplayed()
            onNodeWithTag(Tags.ScanCode).assertIsDisplayed()
            onNodeWithTag(VerifyTags.OnThePhone).performScrollTo().performClick()
            onNodeWithText("03709 12418 60546", substring = true).assertIsDisplayed()
        }
    }

    // The code's modules come from the bindings, as in the app.
    private val code = "qxp-safety-number-test-code"
    private val qr = qrMatrix(code).let { QrMatrix(it.size.toInt(), it.dark) }

    @Test
    fun safetyCodesThatDifferAreSaid() = runComposeUiTest {
        screen(false) { SafetyContent(SafetySheet(bob.id, "Bob", "0".repeat(60), mismatch = true), SafetyActions({}, {})) }
        onNodeWithTag(Tags.SafetyMismatch).assertIsDisplayed()
        // Without a scanner on the platform there is nothing to scan with.
        onNodeWithTag(Tags.ScanCode).assertDoesNotExist()
    }

    // Public channel.

    private val posts = listOf(
        ChannelPost(0, "QxChat team", 20_400, null, "Welcome to QxChat.", null),
        ChannelPost(1, "QxChat team", 20_401, 0, "", ChannelRemoval.Moderator),
        ChannelPost(2, "QxChat team", 20_402, null, "Version 2 is out.", null),
    )

    @Test
    fun channel() = both("channel", { ChannelScreen(ChannelView("Announcements", ChannelHealth.Ok, posts, Connection.Online), ChannelActions({}, {})) }) {
        onNodeWithText("Version 2 is out.").assertIsDisplayed()
        onNodeWithText(English.chat.removedBy(ChannelRemoval.Moderator)).assertIsDisplayed()
        onNodeWithText(English.chat.channelReadOnly).assertIsDisplayed()
    }

    @Test
    fun aChannelSplitViewOffersToReadAgain() = runComposeUiTest {
        var again = false
        screen(false) { ChannelScreen(ChannelView(null, ChannelHealth.SplitView, emptyList(), Connection.Offline), ChannelActions({ again = true }, {})) }
        onNodeWithText(English.chat.channelSplitView).assertIsDisplayed()
        onNodeWithText(English.chat.readAgain).performClick()
        assertTrue(again)
    }

    // Settings.

    private val settings = SettingsState(
        login = "bobf85753", identityKey = "221543766162011716104842590948", configNumber = 1,
        account = AccountSettings(
            PrivacyProfile.Standard, typing = true, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly,
            NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16,
        ),
        device = DeviceSettings(notificationsEnabled = false, mediaCacheMb = 500),
    )

    @Test
    fun settingsScreen() = both("settings", { SettingsScreen(settings, SettingsActions({}, {}, {})) })

    @Test
    fun everySettingsSection() {
        for (section in SettingsSection.entries) {
            both("settings-${section.name.lowercase()}", { SettingsSectionScreen(section, settings, SettingsActions({}, {}, {}), back = {}) })
        }
    }

    @Test
    fun aSectionOpensFromTheListAndGoesBack() = runComposeUiTest {
        screen(false) { SettingsScreen(settings, SettingsActions({}, {}, {})) }
        onNodeWithTag(Tags.section(SettingsSection.Privacy)).performClick()
        onNodeWithTag(Tags.ProfileGroup).assertIsDisplayed()
        onNodeWithContentDescription(English.actionBack).performClick()
        onNodeWithTag(Tags.section(SettingsSection.Privacy)).assertIsDisplayed()
    }

    @Test
    fun aProfileIsAskedOfTheCoreAndSwitchesChangeOneByOne() = runComposeUiTest {
        var changed: SettingsState? = null
        var profile: PrivacyProfile? = null
        var section by mutableStateOf(SettingsSection.Privacy)
        screen(false) { SettingsSectionScreen(section, settings, SettingsActions({ changed = it }, { profile = it }, {}), back = null) }
        // Maximum is asked first: what it does, then yes.
        onNodeWithText(English.settings.profile(PrivacyProfile.Maximum)).performClick()
        assertEquals(null, profile)
        onNodeWithTag(Tags.MaximumYes).performClick()
        assertEquals(PrivacyProfile.Maximum, profile)
        assertEquals(null, changed)
        section = SettingsSection.Calls
        onNodeWithText(English.pages.throughTor).performScrollTo().performClick()
        assertEquals(settings.copy(callTransport = CallTransport.Tor), changed)
        section = SettingsSection.Appearance
        onNodeWithText(English.pages.dark).performScrollTo().performClick()
        assertEquals(settings.copy(appearance = Appearance(ThemeChoice.Dark)), changed)
        onNodeWithTag(Tags.subject("colour")).performScrollTo().performClick()
        onNodeWithContentDescription(English.ui.accentName(Accent.Graphite)).performScrollTo().performClick()
        assertEquals(settings.copy(appearance = Appearance(accent = Accent.Graphite)), changed)
        onNodeWithTag(Tags.subject("dark")).performScrollTo().performClick()
        onNodeWithTag(Tags.More).performScrollTo().performClick()
        onNodeWithText(English.pages.contrastHigh).performScrollTo().performClick()
        assertEquals(settings.copy(appearance = Appearance(contrast = Contrast.High)), changed)
    }

    @Test
    fun badgesShowEveryBadgeWithItsState() = both("badges", { SettingsSectionScreen(SettingsSection.Badges, settings, SettingsActions({}, {}, {}), back = {}) }) {
        onAllNodesWithTag(Tags.BadgeCard).assertCountEquals(BadgeKind.entries.size)
        onNodeWithText(English.ui.trustNote).assertIsDisplayed()
    }

    // Calls (layout, transport).

    private fun call(kind: CallKind, stage: CallStage, transport: CallTransport = CallTransport.Direct) =
        CallState(bob.id, "Bob", kind, stage, transport, elapsedSec = 9)

    private class Recorder {
        val events = mutableListOf<String>()
        val actions = CallActions(
            toggleMic = { events += "mic" }, toggleCamera = { events += "camera" }, setTransport = { events += "transport:$it" },
            place = { events += "place" }, accept = { events += "accept" }, hangUp = { events += "hangUp" }, close = { events += "close" },
            openChat = { events += "chat" }, toggleSharing = { events += "share" }, update = { events += "update" },
        )
    }

    @Test
    fun preJoin() {
        for (kind in CallKind.entries) {
            both("call-prejoin-${kind.name.lowercase()}", {
                PreJoinContent(call(kind, CallStage.PreJoin), "Alice", Recorder().actions)
            }) {
                onNodeWithText(English.callPage.directLine("Bob")).assertIsDisplayed()
            }
        }
    }

    @Test
    fun preJoinOffersTorAndPlacesTheCall() = runComposeUiTest {
        val r = Recorder()
        screen(false) { PreJoinContent(call(CallKind.Voice, CallStage.PreJoin), "Alice", r.actions) }
        // The sentence on the rhythm of speech is in the call's security sheet, not here.
        onNodeWithText(English.calls.dtxNotice).assertDoesNotExist()
        onNodeWithText(English.settings.transportName(CallTransport.Tor)).performScrollTo().performClick()
        onNodeWithTag(Tags.CallNow).performScrollTo().performClick()
        assertEquals(listOf("transport:Tor", "place"), r.events)
    }

    @Test
    fun outgoing() = both("call-outgoing-voice", { CallScreen(call(CallKind.Voice, CallStage.Outgoing), "Alice", Recorder().actions) })

    @Test
    fun incoming() = both("call-incoming-video", { CallScreen(call(CallKind.Video, CallStage.Incoming), "Alice", Recorder().actions) }) {
        onNodeWithTag(Tags.Accept).assertIsDisplayed()
        onNodeWithTag(Tags.Decline).assertIsDisplayed()
    }

    @Test
    fun activeVoice() = both("call-active-voice", { CallScreen(call(CallKind.Voice, CallStage.Active), "Alice", Recorder().actions) }) {
        onNodeWithTag(CallTags.Security).performClick()
        waitForIdle()
        onNodeWithText(English.calls.serverSeesIp).assertIsDisplayed()
        // The pill also says how the other side was checked.
        onNodeWithText(English.calls.postQuantum + " · " + English.ui.checkedAutomatically).assertIsDisplayed()
    }

    @Test
    fun activeVideoPeerMuted() = both("call-active-video-peer-muted", {
        CallScreen(
            call(CallKind.Video, CallStage.Active).copy(peerMuted = true, weakConnection = true),
            "Alice", Recorder().actions,
        )
    })

    @Test
    fun activeOverTor() = both("call-active-video-tor", { CallScreen(call(CallKind.Video, CallStage.Active, CallTransport.Tor), "Alice", Recorder().actions) }) {
        onNodeWithTag(CallTags.Security).performClick()
        waitForIdle()
        onNodeWithText(English.calls.viaTor).assertIsDisplayed()
    }

    @Test
    fun docked() = both("call-active-docked", {
        Box(Modifier.fillMaxSize()) {
            BobConversation(thread.take(2))
            CallScreen(call(CallKind.Voice, CallStage.Active).copy(docked = true), "Alice", Recorder().actions)
        }
    })

    @Test
    fun ended() = both("call-ended", { CallScreen(call(CallKind.Voice, CallStage.Ended).copy(elapsedSec = 42), "Alice", Recorder().actions) }) {
        onNodeWithText("0:42").assertIsDisplayed()
    }

    @Test
    fun theControlBarDrivesTheCall() = runComposeUiTest {
        val r = Recorder()
        screen(false) { CallScreen(call(CallKind.Video, CallStage.Active), "Alice", r.actions) }
        onNodeWithTag(Tags.MicToggle).performClick()
        onNodeWithTag(Tags.CameraToggle).performClick()
        onNodeWithTag(Tags.HangUp).performClick()
        assertEquals(listOf("mic", "camera", "hangUp"), r.events)
        // Phones offer no screen share; the desktop does.
        onNodeWithTag(Tags.ShareScreen).assertDoesNotExist()
    }

    @Test
    fun theDesktopSharesTheScreenFromTheControlBar() = runComposeUiTest {
        val r = Recorder()
        var sharing by mutableStateOf(false)
        screen(false) {
            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(screenShare = true)) {
                CallScreen(call(CallKind.Video, CallStage.Active).copy(sharing = sharing), "Alice", r.actions)
            }
        }
        onNodeWithTag(CallTags.More).performClick()
        waitForIdle()
        onNodeWithText(English.calls.shareScreen).performClick()
        assertEquals(listOf("share"), r.events)
        sharing = true
        onNodeWithText(English.calls.stopSharing).assertIsDisplayed()
    }

    // Group calls: gallery, speaker, people panel, picture in picture, presenting.

    private val group = listOf(
        CallMember("Ana Morel", verified = true, speaking = true),
        CallMember("Ben Dubois", verified = false),
        CallMember("Léo Martin", verified = true, micOn = false, cameraOn = false),
        CallMember("Sofia Kowalska", verified = false, keyChanged = true, weakConnection = true),
        CallMember("Noah Weber", verified = false, micOn = false),
    )

    private fun groupCall() = call(CallKind.Video, CallStage.Active).copy(name = "Design team", others = group, elapsedSec = 1453)

    @Test
    fun groupGallery() = both("call-group-gallery", { CallScreen(groupCall(), "Alice", Recorder().actions) }) {
        onNodeWithText("Ana Morel").assertIsDisplayed()
        onNodeWithContentDescription(English.ui.slowConnection).assertExists()
    }

    @Test
    fun groupSpeaker() = both("call-group-speaker", { CallScreen(groupCall().copy(layout = CallLayout.Speaker), "Alice", Recorder().actions) })

    // A phone shows the panel as a sheet, in a window of its own the capture does not include; the desktop shots show the pane.
    @Test
    fun peoplePanel() = runComposeUiTest {
        screen(false) { CallScreen(groupCall().copy(panel = CallPanel.People), "Alice", Recorder().actions) }
        onNodeWithText("Raised hands").assertDoesNotExist()
        onNodeWithText(English.ui.keyChanged).assertExists()
    }

    @Test
    fun pictureInPicture() = both("call-pip", {
        Box(Modifier.fillMaxSize()) {
            BobConversation(thread.take(2))
            CallScreen(groupCall().copy(minimized = true), "Alice", Recorder().actions)
        }
    })

    @Test
    fun presenting() = both("call-presenting", {
        CompositionLocalProvider(LocalPlatform provides PlatformFeatures(screenShare = true)) {
            CallScreen(call(CallKind.Video, CallStage.Active).copy(sharing = true), "Alice", Recorder().actions)
        }
    }) { onNodeWithText(English.callPage.youShare).assertIsDisplayed() }

    @Test
    fun thePeopleButtonOpensThePanel() = runComposeUiTest {
        val r = Recorder()
        screen(false) { CallScreen(groupCall(), "Alice", r.actions) }
        onNodeWithTag(CallTags.More).performClick()
        waitForIdle()
        onNodeWithTag(Tags.PeoplePanel).performClick()
        assertEquals(listOf("update"), r.events)
    }

    // Verification by words, digits on request.

    @Test
    fun safetyWords() {
        val words = listOf("orbit", "maple", "tunnel", "violet", "harbor", "cactus", "lemon", "anchor")
        val digits = "037091241860546353920716938181671579799593942561037527958581"
        both("safety-words", { SafetyContent(SafetySheet(bob.id, "Bob", digits, code, qr, words = words), SafetyActions({}, {})) }) {
            onNodeWithTag(Tags.SafetyWords).assertIsDisplayed()
            onNodeWithText("harbor").assertIsDisplayed()
            onNodeWithTag(Tags.SafetyDigits).assertDoesNotExist()
            onNodeWithTag(Tags.ShowNumbers).performScrollTo().performClick()
            onNodeWithText("03709 12418 60546", substring = true).assertExists()
        }
    }

    // The composer tray and the message sheets.

    @Test
    fun composerTray() = runComposeUiTest {
        // A poll is for groups; a chat of two has no line for it.
        var open by androidx.compose.runtime.mutableStateOf(Conversation(bob, thread.take(2), withheld = false, sending = false))
        screen(false) { ConversationScreen(open, ConversationActions({}, {}, {}, {})) }
        onNodeWithTag(Tags.ComposerTray).performClick()
        onNodeWithText(English.ui.poll).assertDoesNotExist()
        open = open.copy(contact = com.getqxchat.ui.core.Contact(com.getqxchat.ui.core.ContactId("g"), "Climbing", verified = false, group = com.getqxchat.ui.core.Group(3, com.getqxchat.ui.core.GroupRole.Owner, removed = false, locked = false, slowModeSeconds = 0)))
        waitForIdle()
        if (onAllNodesWithText(English.ui.poll).fetchSemanticsNodes().isEmpty()) onNodeWithTag(Tags.ComposerTray).performClick()
        onNodeWithText(English.ui.poll).assertIsDisplayed()
    }

    @Test
    fun messageInfoOpensFromTheActions() = runComposeUiTest {
        screen(false) { BobConversation(thread.take(2)) }
        onAllNodesWithTag(Tags.Bubble)[0].performTouchInput { longClick() }
        onNodeWithText(English.ui.messageInfo).performClick()
        onNodeWithText(English.acts.delivered).assertIsDisplayed()
    }
}
