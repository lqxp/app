package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.clearnet
import com.getqxchat.ui.PlaceShots.ihorizon
import com.getqxchat.ui.PlaceShots.ips
import com.getqxchat.ui.PlaceShots.kisakay
import com.getqxchat.ui.PlaceShots.lan
import com.getqxchat.ui.PlaceShots.long
import com.getqxchat.ui.PlaceShots.pictures
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.screens.saved.KeptChat
import com.getqxchat.ui.screens.saved.KeptPage
import com.getqxchat.ui.screens.saved.SavedTags
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Test

/** The kept messages, and a voice memo heard outside its chat. */
@OptIn(ExperimentalTestApi::class)
class KeptAndVoiceTest {
    private val t0 = 1_766_400_000_000
    private fun kept(id: String, chat: Contact, text: String?, day: Int = 0, who: String? = null, kind: MessageKind = MessageKind.Text) =
        Message(MessageId(id), false, text, t0 - day * 86_400_000L, Delivery.Received, kind = kind, chat = chat.id, saved = true, senderName = who)
    private val six = listOf(
        kept("a", clearnet, "14 rue des Goélands"), kept("b", lan, "la salle ouvre à 9 h", 1, "kisakay"),
        kept("c", ips, null, 1, kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 42_000)),
        kept("d", kisakay, "le véto est au 3, sonner deux fois", 10), kept("e", ihorizon, "le film s’appelle Aftersun", 18),
        kept("f", long, "Rendez-vous devant la capitainerie du port de Douarnenez, côté phare, et n’oublie pas les clés du hangar ni la remorque", 40),
    )

    @Test
    fun aFailedReadCanBeAskedAgain() = runDesktopComposeUiTest(390, 844) {
        var again = 0
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { KeptPage(null, true, { KeptChat(null) }, { "" }, {}, {}, again = { again++ }) } } }
        onNodeWithTag(com.getqxchat.ui.screens.search.SearchTags.Again).performClick()
        assertEquals(1, again)
    }

    @Test
    fun aKeptMessageIsFoundByItsWordsOrItsChat() = runDesktopComposeUiTest(390, 844) {
        setContent {
            QxTheme(dark = true, strings = French) {
                Surface(Modifier.size(390.dp, 844.dp)) {
                    KeptPage(six, false, { id -> KeptChat(PlaceShots.people.first { it.id == id }) }, { it.senderName.orEmpty() }, {}, {})
                }
            }
        }
        onNodeWithTag(SavedTags.Find).performClick()
        onNodeWithTag(SavedTags.Field).performTextInput("veto")
        onAllNodesWithTag(SavedTags.Hit).assertCountEquals(1)
        onNodeWithTag(SavedTags.Field).performTextInput("zz")
        onNodeWithTag(SavedTags.Empty).assertIsDisplayed()
        // The arrow leaves the search first, then the page.
        onNodeWithTag(SavedTags.Back).performClick()
        onAllNodesWithTag(SavedTags.Hit).assertCountEquals(6)
    }

    private val memo = Message(MessageId("v"), false, null, t0, Delivery.Received, kind = MessageKind.Attachment(FileKind.Voice, 21_000, null, 42_000, waveform = ByteArray(64) { (it * 37).toByte() }))
    private val heard = mapOf(memo.id to AttachmentShown.Voice(List(2100) { ByteArray(40) }, 42_000))
    private val platform = PlatformFeatures(voicePlayer = object : VoicePlayer {
        override suspend fun play(frames: List<ByteArray>, from: Int, speed: Float, progress: (Int) -> Unit) { progress(900); awaitCancellation() }
    })
    private fun ComposeUiTest.playThenLeave(leave: () -> Unit) {
        onNodeWithTag(Tags.PlayVoice, useUnmergedTree = true).performClick()
        onNodeWithTag(Tags.MiniPlayer).assertDoesNotExist()
        leave()
        waitForIdle()
    }

    @Test
    fun aMemoGoesOnInAnotherChatUntilItIsStopped() = runDesktopComposeUiTest(1280, 800) {
        val inIps = phase(open = ips, messages = listOf(memo)).let { it.copy(open = it.open?.copy(attachments = heard)) }
        var state by mutableStateOf<Phase.Chats>(inIps)
        setContent { CompositionLocalProvider(LocalPlatform provides platform) { QxTheme(dark = true, strings = French) { Surface(Modifier.size(1280.dp, 800.dp)) { PlaceShots.App(state) } } } }
        playThenLeave { state = phase(open = kisakay) }
        onNodeWithTag(Tags.MiniPlayer).assertIsDisplayed()
        onNodeWithText("0:18 sur 0:42", useUnmergedTree = true).assertExists()
        // Paused from there it stays, to go on; back in its chat it is the bubble's again.
        onNodeWithTag(Tags.PauseVoice).performClick()
        onNodeWithTag(Tags.MiniPlayer).assertIsDisplayed()
        onNodeWithTag(Tags.PauseVoice).performClick()
        state = inIps
        waitForIdle()
        onNodeWithTag(Tags.MiniPlayer).assertDoesNotExist()
        state = phase()
        waitForIdle()
        onNodeWithTag(Tags.StopVoice).performClick()
        onNodeWithTag(Tags.MiniPlayer).assertDoesNotExist()
    }

    @Test
    fun pictures() {
        for (dark in listOf(true, false)) for ((w, h) in listOf(390 to 844, 1280 to 800)) {
            shoot("gardes", w, h, dark, act = { openKept(); waitForIdle() }) { PlaceShots.App(phase(), saved = six) }
            var state by mutableStateOf<Phase.Chats>(phase(open = ips, messages = listOf(memo)).let { it.copy(open = it.open?.copy(attachments = heard)) })
            shoot("vocal-ailleurs", w, h, dark, platform = platform, act = { playThenLeave { state = phase(open = kisakay, messages = listOf(Message(MessageId("m"), false, "le chat dort encore sur le clavier", t0, Delivery.Received))) } }) { PlaceShots.App(state) }
        }
        shoot("gardes", 390, 844, true, text = 2f) { KeptPage(six, false, { id -> KeptChat(PlaceShots.people.first { it.id == id }, pictures[id]) }, { it.senderName.orEmpty() }, {}, {}) }
        shoot("gardes-vide", 390, 844, true) { KeptPage(emptyList(), false, { KeptChat(null) }, { "" }, {}, {}) }
        shoot("gardes-panne", 390, 844, true) { KeptPage(null, true, { KeptChat(null) }, { "" }, {}, {}) }
    }

    private fun ComposeUiTest.openKept() {
        onNodeWithTag(Tags.ChatRows).performScrollToNode(hasTestTag(Tags.SavedMessages))
        onNodeWithTag(Tags.SavedMessages).performClick()
    }
}
