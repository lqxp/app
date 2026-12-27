package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.PollOption
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.screens.search.SearchActions
import com.getqxchat.ui.screens.search.SearchChats
import com.getqxchat.ui.screens.search.SearchPage
import com.getqxchat.ui.screens.search.SearchModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.PollCard
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.ChatPreview
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val ana = MemberId("ana")
private val leo = MemberId("leo")
private val members = listOf(
    GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
    GroupMember(ana, "Ana Morel", null, me = false, mutedUntilMs = null),
    GroupMember(leo, "Léo Martin", null, me = false, mutedUntilMs = null),
)
private val club = Contact(ContactId("g"), "Climbing club", verified = false, group = Group(3, GroupRole.Owner, false, false, 0))
private fun poll(multi: Boolean) = Poll(
    "Saturday?", listOf(PollOption("Crag", listOf(ana, leo)), PollOption("Gym", emptyList())),
    multi = multi, closed = false, voters = 2, ownChoices = 0, canClose = true,
)
private val names: (MemberId) -> String = { id -> members.firstOrNull { it.id == id }?.name ?: "?" }

/** The bugs the owner found on the group screens, each pinned. */
@OptIn(ExperimentalTestApi::class)
class OwnerReviewTest {
    private fun ComposeUiTest.screen(platform: PlatformFeatures = PlatformFeatures(), content: @Composable () -> Unit) = setContent {
        QxTheme(dark = true, strings = English) {
            CompositionLocalProvider(LocalPlatform provides platform) { Surface(Modifier.size(390.dp, 844.dp)) { content() } }
        }
    }

    private fun role(r: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, r)

    @Test
    fun aSingleChoicePollIsARadioListAndAMultiChoiceOneHasCheckboxes() = runComposeUiTest {
        screen { PollCard(poll(multi = false), names, {}, {}) }
        onAllNodes(role(Role.RadioButton), useUnmergedTree = true).assertCountEquals(2)
        onAllNodes(role(Role.Checkbox), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aMultiChoicePollHasCheckboxes() = runComposeUiTest {
        screen { PollCard(poll(multi = true), names, {}, {}) }
        onAllNodes(role(Role.Checkbox), useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun eachOptionHasOneBarItsCountAndItsVoters() = runComposeUiTest {
        // The author sees the results before voting; each option's share shows as a percent.
        screen { PollCard(poll(multi = false), names, {}, {}, mine = true) }
        onAllNodesWithTag(Tags.pollBar(0), useUnmergedTree = true).assertCountEquals(1)
        onAllNodesWithTag(Tags.pollBar(1), useUnmergedTree = true).assertCountEquals(1)
        onNodeWithText("100%", useUnmergedTree = true).assertExists()
        onNodeWithText("0%", useUnmergedTree = true).assertExists()
        // Votes are not anonymous: who chose an option shows, as on the web.
        onNodeWithContentDescription("Ana Morel", useUnmergedTree = true).assertExists()
        onNodeWithContentDescription("Léo Martin", useUnmergedTree = true).assertExists()
    }

    @Test
    fun ourOwnPollIsACardNotAColouredBubble() = runComposeUiTest {
        val mine = Message(MessageId("p"), true, null, 1_767_225_600_000, Delivery.Confirmed, kind = MessageKind.Poll("Saturday?"))
        val open = Conversation(club, listOf(mine), withheld = false, sending = false, polls = mapOf(mine.id to poll(false)), members = members)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithTag(Tags.PollCard, useUnmergedTree = true).assertExists()
        onAllNodesWithTag(Tags.Bubble).assertCountEquals(0)
    }

    @Test
    fun ourOwnPollCarriesOurNameAndFaceLikeEverywhereElse() = runComposeUiTest {
        val mine = Message(MessageId("p"), true, null, 1_767_225_600_000, Delivery.Confirmed, kind = MessageKind.Poll("Saturday?"))
        val open = Conversation(club, listOf(mine), withheld = false, sending = false, polls = mapOf(mine.id to poll(false)), members = members)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, myName = "Camille")) }
        onNodeWithText("Camille", useUnmergedTree = true).assertExists()
        onNodeWithText("CA", useUnmergedTree = true).assertExists()
        onNodeWithText("TO", useUnmergedTree = true).assertDoesNotExist()
    }

    /** U5b: a face never takes its initials from the word that stands for us ("You"). */
    @Test
    fun ourOwnVoteIsDrawnWithOurFace() = runComposeUiTest {
        val message = Message(MessageId("p"), false, null, 1_767_225_600_000, Delivery.Received, sender = ana, kind = MessageKind.Poll("Saturday?"))
        val voted = Poll("Saturday?", listOf(PollOption("Crag", listOf(MemberId("me"))), PollOption("Gym", emptyList())), multi = false, closed = true, voters = 1, ownChoices = 1, canClose = false)
        val open = Conversation(club, listOf(message), withheld = false, sending = false, polls = mapOf(message.id to voted), members = members)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, myName = "Camille")) }
        onNodeWithText("CA", useUnmergedTree = true).assertExists()
        onNodeWithText("YO", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun ourOwnMemoInTheMiniPlayerHasOurFace() = runComposeUiTest {
        val player = object : VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = awaitCancellation()
        }
        val voice = Message(MessageId("v"), true, null, 1_767_225_600_000, Delivery.Confirmed, kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 7_000, waveform = ByteArray(8)))
        val texts = List(60) { Message(MessageId("t$it"), false, "message $it", 1_767_225_700_000 + it, Delivery.Received, sender = leo) }
        val shown = mapOf(voice.id to AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000))
        var open by androidx.compose.runtime.mutableStateOf(Conversation(club, listOf(voice), withheld = false, sending = false, members = members, attachments = shown))
        screen(PlatformFeatures(voicePlayer = player)) { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, myName = "Camille")) }
        onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).performClick()
        open = open.copy(messages = listOf(voice) + texts)
        waitForIdle()
        onNodeWithTag(Tags.MiniPlayer).assertExists()
        onNodeWithText("CA", useUnmergedTree = true).assertExists()
        onNodeWithText("YO", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun ourOwnHitInASearchOfOneChatHasOurFace() = runComposeUiTest {
        val message = Message(MessageId("m"), true, "the power is back", 1_767_225_600_000, Delivery.Confirmed)
        val search = SearchModel(CoroutineScope(Dispatchers.Unconfined), null, debounceMs = 0) { _, _, _, _ -> listOf(SearchHit(club.id, message)) }
        search.setQuery("power")
        // A computer's rows; a phone's scoped page draws no face for our own.
        screen { SearchPage(search, club, SearchChats(listOf(club), me = "Camille"), { "You" }, SearchActions({}, {}, {}, {}), compact = false) }
        waitForIdle()
        onNodeWithText("CA", useUnmergedTree = true).assertExists()
        onNodeWithText("YO", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aVoiceMessagePlaysWithItsWaveformTimesAndSpeed() = runComposeUiTest {
        val played = mutableListOf<Float>()
        val player = object : VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) {
                played += speed
                progress(from + 100)
                awaitCancellation()
            }
        }
        val voice = Message(
            MessageId("v"), false, null, 1_767_225_600_000, Delivery.Received, sender = ana,
            kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 7_000, waveform = ByteArray(64) { (it * 4).toByte() }),
        )
        val open = Conversation(
            club, listOf(voice), withheld = false, sending = false, members = members,
            attachments = mapOf(voice.id to AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000)),
        )
        screen(PlatformFeatures(voicePlayer = player)) { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithTag(Tags.Waveform, useUnmergedTree = true).assertExists()
        onNodeWithText("0:00 / 0:07", useUnmergedTree = true).assertExists()
        onNodeWithTag(Tags.VoiceSpeed, useUnmergedTree = true).performClick()
        onNodeWithText("1.5x", useUnmergedTree = true).assertExists()
        onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).performClick()
        waitForIdle()
        assertEquals(listOf(1.5f), played)
        // 100 frames of 20 ms: two seconds in.
        onNodeWithText("0:02 / 0:07", useUnmergedTree = true).assertExists()
        onNodeWithContentDescription(English.account.pause, useUnmergedTree = true).assertExists()
    }

    @Test
    fun aPlayingMemoScrolledOutOfViewKeepsAMiniPlayer() = runComposeUiTest {
        val player = object : VoicePlayer {
            override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) = awaitCancellation()
        }
        val voice = Message(MessageId("v"), false, null, 1_767_225_600_000, Delivery.Received, sender = ana, kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 7_000, waveform = ByteArray(8)))
        val texts = List(60) { Message(MessageId("t$it"), it % 2 == 0, "message $it", 1_767_225_700_000 + it, Delivery.Received, sender = if (it % 2 == 0) null else leo) }
        val shown = mapOf(voice.id to AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000))
        var open by androidx.compose.runtime.mutableStateOf(Conversation(club, listOf(voice), withheld = false, sending = false, members = members, attachments = shown))
        screen(PlatformFeatures(voicePlayer = player)) { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).performClick()
        onNodeWithTag(Tags.MiniPlayer).assertDoesNotExist()
        // New messages arrive and the list follows them: the memo leaves the screen.
        open = open.copy(messages = listOf(voice) + texts)
        waitForIdle()
        onNodeWithTag(Tags.MiniPlayer).assertExists()
    }

    /** In a wide window the list stays beside the chat: the next chat opens in the same pane. */
    @Test
    fun textTypedInOneChatNeverReachesTheNextOne() = runComposeUiTest {
        fun chat(id: String) = Conversation(Contact(ContactId(id), id, verified = true), emptyList(), withheld = false, sending = false)
        var open by androidx.compose.runtime.mutableStateOf(chat("Ana"))
        var sent: String? = null
        screen(PlatformFeatures(enterSends = true)) { ConversationScreen(open, ConversationActions(back = null, send = { sent = it }, verify = {}, dismissWithheld = {})) }
        onNodeWithTag(Tags.MessageField).performTextInput("only for Ana")
        open = chat("Leo")
        waitForIdle()
        onAllNodesWithText("only for Ana").assertCountEquals(0)
        onNodeWithTag(Tags.MessageField).performTextInput("hi")
        onNodeWithTag(Tags.MessageField).performKeyInput { pressKey(Key.Enter) }
        assertEquals("hi", sent)
    }

    @Test
    fun aRecordingStopsWhenItsChatCloses() = runComposeUiTest {
        var microphone = false
        val recorder = object : VoiceRecorder {
            override suspend fun start(kbps: Int): Boolean { microphone = true; return true }
            override suspend fun stop(): RecordedVoice? { microphone = false; return null }
            override fun cancel() { microphone = false }
        }
        fun chat(id: String) = Conversation(Contact(ContactId(id), id, verified = true), emptyList(), withheld = false, sending = false)
        var open by androidx.compose.runtime.mutableStateOf(chat("Ana"))
        screen(PlatformFeatures(voiceRecorder = recorder)) { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, sendVoice = {})) }
        onNodeWithTag(Tags.SendButton).performClick()
        waitForIdle()
        assertTrue(microphone)
        open = chat("Leo")
        waitForIdle()
        assertFalse(microphone)
        onNodeWithTag(Tags.CancelRecording).assertDoesNotExist()
    }

    @Test
    fun aGroupRowShowsItsLastMessageNotItsMemberCount() = runComposeUiTest {
        val chats = Phase.Chats(
            "Grace", listOf(club), Connection.Online, false, emptyList(), null, null, null, null,
            previews = mapOf(club.id to ChatPreview("Count me in", fromMe = false, atMs = 1_767_225_600_000, sender = "Léo Martin", group = true)),
        )
        screen { ChatList(chats, ChatsActions({}, {}, {}, { _, _ -> })) }
        onNodeWithText("Léo Martin: Count me in", useUnmergedTree = true).assertExists()
        onNodeWithText(English.groups.members(3), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theMentionHintShowsOnlyWithTheMentionPicker() = runComposeUiTest {
        var sent: String? = null
        val open = Conversation(club, emptyList(), withheld = false, sending = false, members = members)
        screen { ConversationScreen(open, ConversationActions(back = null, send = { sent = it }, verify = {}, dismissWithheld = {})) }
        onNodeWithText(English.groups.mentionHint).assertDoesNotExist()
        onNodeWithTag(Tags.MessageField).performTextInput("hi @")
        onNodeWithText(English.groups.mentionHint).assertExists()
        onNodeWithTag(Tags.mention("Ana Morel")).performClick()
        onNodeWithText(English.groups.mentionHint).assertDoesNotExist()
        onNodeWithTag(Tags.SendButton).performClick()
        assertEquals("hi @Ana_Morel", sent)
        onAllNodesWithText("Grace").assertCountEquals(0)
    }
}
