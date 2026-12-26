package com.getqxchat.ui

import com.getqxchat.ui.i18n.pages
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import com.getqxchat.ui.screens.CallTags
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallMember
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val club = Contact(ContactId("g"), "Climbing club", verified = false, group = Group(3, GroupRole.Owner, false, false, 0))
private val bob = Contact(ContactId("b"), "Bob", verified = false)
private val settings = SettingsState(
    "grace", "0".repeat(30), 1,
    AccountSettings(PrivacyProfile.Standard, true, false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
    DeviceSettings(true, 500),
)
private val none = ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})

@OptIn(ExperimentalTestApi::class)
class FourthPassTest {
    private fun ComposeUiTest.screen(width: Int = 390, platform: PlatformFeatures = PlatformFeatures(), content: @Composable () -> Unit) = setContent {
        QxTheme(dark = true, strings = English) {
            CompositionLocalProvider(LocalPlatform provides platform) { Surface(Modifier.size(width.dp, 844.dp)) { content() } }
        }
    }

    private fun SemanticsNodeInteraction.lines(): Int {
        val layouts = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single().lineCount
    }

    private fun Rect.overlaps(o: Rect) = left < o.right && o.left < right && top < o.bottom && o.top < bottom

    @Test
    fun theVoicePlayButtonIsAFilledCircleOfAtLeast40dp() = runComposeUiTest {
        val player = object : VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = awaitCancellation()
        }
        val voice = Message(MessageId("v"), false, null, 1_767_225_600_000, Delivery.Received, kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 7_000, ByteArray(8)))
        val open = Conversation(bob, listOf(voice), withheld = false, sending = false, attachments = mapOf(voice.id to AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000)))
        screen(platform = PlatformFeatures(voicePlayer = player)) { ConversationScreen(open, none) }
        val button = onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).assertIsEnabled()
        val b = button.getBoundsInRoot()
        assertTrue("play button ${b.right - b.left} wide", b.right - b.left >= 40.dp && b.bottom - b.top >= 40.dp)
    }

    @Test
    fun theVoiceMemoIsOneRowAndItsWaveformSeeks() = runComposeUiTest {
        val player = object : VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = awaitCancellation()
        }
        val voice = Message(MessageId("v"), false, null, 1_767_225_600_000, Delivery.Received, kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 7_000, ByteArray(8)))
        val open = Conversation(bob, listOf(voice), withheld = false, sending = false, attachments = mapOf(voice.id to AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000)))
        screen(platform = PlatformFeatures(voicePlayer = player)) { ConversationScreen(open, none) }
        val play = onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).getBoundsInRoot()
        val wave = onNodeWithTag(Tags.Waveform, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("waveform beside the button, not above it", wave.left >= play.right && wave.bottom > play.top && wave.top < play.bottom)
        onNodeWithTag(Tags.Waveform, useUnmergedTree = true).performTouchInput { click(center) }
        onNodeWithText("0:03 / 0:07", useUnmergedTree = true).assertExists()
    }

    @Test
    fun theComposerPlaceholderStaysOnOneLine() = runComposeUiTest {
        screen { ConversationScreen(Conversation(club, emptyList(), withheld = false, sending = false), none) }
        // The drawing shortens it to "Message", for the eye alone: on a second line the field would grow past 48.
        val field = onNodeWithTag(Tags.MessageField).getBoundsInRoot()
        assertEquals(48f, (field.bottom - field.top).value, 0.5f)
        // Who it goes to is still said to a screen reader.
        onNodeWithTag(Tags.MessageField).assert(androidx.compose.ui.test.hasContentDescription(English.ui.messageTo("Climbing club")))
    }

    @Test
    fun theHeaderStatusStaysOnOneLine() = runComposeUiTest {
        // Nothing stands under the name of someone not verified: the page asks to verify them instead. The longest line left is a changed key.
        screen { ConversationScreen(Conversation(bob.copy(keyChanged = true), emptyList(), withheld = false, sending = false), none) }
        assertEquals(1, onNodeWithText(English.talk.keyChanged, useUnmergedTree = true).lines())
    }

    @Test
    fun deleteAccountAsksForItAndNothingWithoutAnActionIsShown() = runComposeUiTest {
        var asked = 0
        screen { SettingsSectionScreen(SettingsSection.Profile, settings, SettingsActions({}, {}, {}, deleteAccount = { asked++ }), back = null) }
        onNodeWithTag(Tags.DeleteAccountRow).performScrollTo().performClick()
        assertEquals(1, asked)
        // What has no action yet is not there.
        onNodeWithTag(Tags.setting("PR14")).assertDoesNotExist()
    }

    @Test
    fun anIncomingCallHasOneSetOfControls() = runComposeUiTest {
        val call = CallState(bob.id, "Bob", CallKind.Voice, CallStage.Incoming)
        screen { CallScreen(call, "Grace", CallActions({}, {}, {}, {}, {}, {}, {})) }
        // Decline and Accept are the only controls: no swipe pill doubles them.
        onAllNodes(hasClickAction()).assertCountEquals(2)
        onAllNodesWithTag(Tags.Decline).assertCountEquals(1)
        onAllNodesWithTag(Tags.Accept).assertCountEquals(1)
    }

    /** The drawing of a ringing call has no notice: it is said before our own calls and in the call's security sheet. */
    @Test
    fun whoeverAnswersFindsThatSpeechTimingShows() = runComposeUiTest {
        var call by mutableStateOf(CallState(bob.id, "Bob", CallKind.Voice, CallStage.Incoming))
        screen { CallScreen(call, "Grace", CallActions({}, {}, {}, {}, {}, {}, {})) }
        onNodeWithText(English.calls.dtxNotice).assertDoesNotExist()
        onNodeWithTag(Tags.Accept).assertIsDisplayed()
        call = call.copy(stage = CallStage.Active)
        waitForIdle()
        onNodeWithTag(com.getqxchat.ui.screens.CallTags.Security).performClick()
        onNodeWithText(English.calls.dtxNotice).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aRingingCallCanBeAnsweredOnAShortScreenWithoutScrolling() = runComposeUiTest {
        val call = CallState(bob.id, "Bob", CallKind.Voice, CallStage.Incoming)
        screen(width = 640) { Box(Modifier.size(640.dp, 360.dp)) { CallScreen(call, "Grace", CallActions({}, {}, {}, {}, {}, {}, {})) } }
        onNodeWithTag(Tags.Accept).assertIsDisplayed()
        onNodeWithTag(Tags.Decline).assertIsDisplayed()
    }

    @Test
    fun theMarksOfAPersonStayOffTheirFace() = runComposeUiTest {
        val call = CallState(bob.id, "Design team", CallKind.Video, CallStage.Active, others = listOf(
            CallMember("Ben Dubois", verified = false, micOn = false),
            CallMember("Sofia Kowalska", verified = false, weakConnection = true),
        ))
        screen { CallScreen(call, "Grace", CallActions({}, {}, {}, {}, {}, {}, {})) }
        val ben = onNodeWithTag(CallTags.face("Ben Dubois"), useUnmergedTree = true).getBoundsInRoot()
        val muted = onAllNodesWithContentDescription(English.calls.peerMuted, useUnmergedTree = true)[0].getBoundsInRoot()
        val sofia = onNodeWithTag(CallTags.face("Sofia Kowalska"), useUnmergedTree = true).getBoundsInRoot()
        val weak = onNodeWithContentDescription(English.ui.slowConnection, useUnmergedTree = true).getBoundsInRoot()
        fun r(b: androidx.compose.ui.unit.DpRect) = Rect(b.left.value, b.top.value, b.right.value, b.bottom.value)
        assertFalse("mute mark over Ben's avatar", r(muted).overlaps(r(ben)))
        assertFalse("weak signal over Sofia's avatar", r(weak).overlaps(r(sofia)))
    }

    /** The profile has no tabs any more: what one can do is on it, whole, or in its menu. */
    @Test
    fun everythingOfAProfileIsWholeOnAPhone() = runComposeUiTest {
        screen { ProfileSheetContent(ContactProfile(bob, links = listOf("https://example.org/bob")), ProfileActions({}, {}, {}, {}, {}, {})) }
        val p = English.profile
        for (label in listOf(p.links, p.noteToSelf, p.compare, p.message)) {
            val node = onNodeWithText(label, useUnmergedTree = true)
            val b = node.getBoundsInRoot()
            assertTrue("$label ends at ${b.right}", b.right <= 390.dp)
            val layouts = mutableListOf<TextLayoutResult>()
            node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            // Sub-pixel rounding may flag a text that fits: a cut is more than a pixel short.
            layouts.single().let { val need = it.multiParagraph.intrinsics.maxIntrinsicWidth; assertTrue("$label is cut: needs $need, has ${it.size.width}", it.lineCount == 1 && need - it.size.width <= 1f) }
        }
    }

    @Test
    fun theWifiOnlyChoiceFitsItsSegment() = runComposeUiTest {
        screen { SettingsSectionScreen(SettingsSection.Devices, settings, SettingsActions({}, {}, {}), back = null, subject = "download") }
        val label = English.pages.onWifi
        assertEquals(1, onNodeWithText(label, useUnmergedTree = true).lines())
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        layouts.single().let { assertTrue("\"$label\" is cut", it.lineCount == 1 && it.multiParagraph.intrinsics.maxIntrinsicWidth - it.size.width <= 1f) }
    }
}
