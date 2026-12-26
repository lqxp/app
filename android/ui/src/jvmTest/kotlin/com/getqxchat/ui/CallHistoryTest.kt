package com.getqxchat.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onNodeWithContentDescription
import com.getqxchat.ui.i18n.places
import com.getqxchat.ui.screens.callhist.CallPeople
import com.getqxchat.ui.screens.callhist.CallPersonPage
import com.getqxchat.ui.screens.callhist.callSheet
import com.getqxchat.ui.screens.callhist.chosenCall
import com.getqxchat.ui.screens.callhist.shownCalls
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.CallLogEntry
import com.getqxchat.ui.core.CallOutcome
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.callhist.CallHistoryActions
import com.getqxchat.ui.screens.callhist.CallHistoryPane
import com.getqxchat.ui.screens.callhist.CallHistoryTags
import com.getqxchat.ui.screens.callhist.ClearCallLogContent
import com.getqxchat.ui.screens.callhist.callLine
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

// The call history: rows, call back, delete one, clear all after a
// question. Screenshots go to the directory named by qxp.shots
// (build/screenshots/callhist otherwise).
@OptIn(ExperimentalTestApi::class)
class CallHistoryTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/callhist").apply { mkdirs() }
    private val now = 1_767_270_600_000 // 12:30 UTC: two minutes earlier is the same day in every time zone in use
    private val ana = Contact(ContactId("a"), "Ana", verified = true)
    private val ben = Contact(ContactId("b"), "Ben", verified = false)
    private val cleo = Contact(ContactId("c"), "Cleo", verified = false, blocked = true)

    private fun entry(id: String, c: Contact, outcome: CallOutcome, outgoing: Boolean = false, video: Boolean = false, agoMs: Long = 60_000, durationMs: Long = 0, expiresMs: Long? = null) =
        CallLogEntry(CallId(id), c.id, outgoing, video, outcome, now - agoMs, durationMs, missed = outcome == CallOutcome.Missed, expiresMs = expiresMs)

    private val log = listOf(
        entry("1", ana, CallOutcome.Missed, video = true, agoMs = 120_000),
        entry("2", ben, CallOutcome.Talked, outgoing = true, agoMs = 3_600_000, durationMs = 754_000),
        entry("3", ana, CallOutcome.NoAnswer, outgoing = true, agoMs = 7_200_000, expiresMs = now + 3_600_000),
        entry("4", cleo, CallOutcome.Talked, agoMs = 90_000_000, durationMs = 61_000),
        entry("5", ben, CallOutcome.Declined, agoMs = 180_000_000),
    )

    /** The place as the app shows it on a phone: the list, or the person of the touched call. */
    @Composable
    private fun Place(entries: List<CallLogEntry>, actions: CallHistoryActions) {
        val people = CallPeople(listOf(ana, ben, cleo))
        var called by remember { mutableStateOf<Pair<String, String>?>(null) }
        val calls = shownCalls(entries, now)
        val open = called?.let { (id, with) -> chosenCall(calls, id, with) }
        if (open != null) CallPersonPage(open, calls, people, actions, Modifier.fillMaxSize().background(callSheet(open, people).colour), back = { called = null }, now = now)
        else CallHistoryPane(entries, people, actions, Modifier.fillMaxSize(), now = now) { called = it.id.raw to it.contact.raw }
    }

    private fun ComposeUiTest.pane(entries: List<CallLogEntry>, actions: CallHistoryActions = CallHistoryActions({ _, _ -> }, {}, {}, {})) = paneOf({ entries }, actions)

    private fun ComposeUiTest.paneOf(entries: () -> List<CallLogEntry>, actions: CallHistoryActions) =
        setContent { A11yScale { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { Place(entries(), actions) } } } }

    /** A sheet's content as it shows on a phone (the modal sheet itself is a second window the capture cannot take). */
    private fun ComposeUiTest.sheet(dark: Boolean = false, width: Dp = 390.dp, content: @Composable () -> Unit) =
        setContent { A11yScale {
            QxTheme(dark = dark, strings = English) {
                Surface(Modifier.width(width), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(top = 24.dp)) { content() }
                }
            }
        }}

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        assertAccessible("callhist-$name")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "callhist-$name-app.png"))
    }

    @Test
    fun aRowSaysWhatHappenedAndHowLong() {
        val s = English.callLog
        assertEquals("Missed video call · " + com.getqxchat.ui.screens.timeOfDay(now - 120_000), callLine(log[0], s, now))
        assertTrue(callLine(log[1], s, now).startsWith("Outgoing voice call · ") && callLine(log[1], s, now).endsWith(" · 12:34"))
        assertTrue(callLine(log[2], s, now).endsWith(" · No answer"))
        assertTrue(callLine(log[4], s, now).startsWith("Incoming voice call · ") && callLine(log[4], s, now).endsWith(" · Declined"))
    }

    @Test
    fun expiredEntriesAreNotShown() = runComposeUiTest {
        pane(log + entry("6", ana, CallOutcome.Missed, expiresMs = now - 1))
        onAllNodesWithTag(CallHistoryTags.Row).assertCountEquals(5)
    }

    @Test
    fun callBackPlacesTheSameKindAndABlockedContactCannotBeCalled() = runComposeUiTest {
        val placed = mutableListOf<Pair<String, Boolean>>()
        pane(log, CallHistoryActions({ c, video -> placed += c.displayName to video }, {}, {}, {}))
        onAllNodesWithTag(CallHistoryTags.CallBack).onFirst().performClick()
        assertEquals(listOf("Ana" to true), placed)
        onAllNodesWithTag(CallHistoryTags.CallBack)[3].assertIsNotEnabled()
    }

    @Test
    fun deletingOneAndClearingAllAskWhereTheyShould() = runComposeUiTest {
        val done = mutableListOf<String>()
        var entries by mutableStateOf(log)
        paneOf({ entries }, CallHistoryActions({ _, _ -> }, { id -> done += "delete ${id.raw}"; entries = entries.filter { it.id != id } }, { done += "clear"; entries = emptyList() }, {}))
        onAllNodesWithTag(CallHistoryTags.Row).onFirst().performClick()
        // Ana's page: her two calls; the first one, touched, opens.
        onAllNodesWithTag(CallHistoryTags.Entry).assertCountEquals(2)
        onNodeWithTag(CallHistoryTags.Delete).assertDoesNotExist()
        onAllNodesWithTag(CallHistoryTags.Entry).onFirst().performClick()
        onNodeWithTag(CallHistoryTags.Delete).performClick()
        waitForIdle()
        assertEquals(listOf("delete 1"), done)
        // Her page stays, on the call that is left; once that one goes too, the list is back.
        onAllNodesWithTag(CallHistoryTags.Entry).assertCountEquals(1)
        onAllNodesWithTag(CallHistoryTags.Entry).onFirst().performClick()
        onNodeWithTag(CallHistoryTags.Delete).performClick()
        waitForIdle()
        onNodeWithTag(CallHistoryTags.Person).assertDoesNotExist()
        onAllNodesWithTag(CallHistoryTags.Row).assertCountEquals(3)
        done.remove("delete 3")
        onNodeWithTag(CallHistoryTags.Clear).performClick()
        onNodeWithText(English.callLog.clearTitle).assertExists()
        onNodeWithText(English.callLog.cancel).performClick()
        waitForIdle()
        assertEquals(listOf("delete 1"), done)
        onNodeWithTag(CallHistoryTags.Clear).performClick()
        onNodeWithTag(CallHistoryTags.ClearYes).performClick()
        waitForIdle()
        assertEquals(listOf("delete 1", "clear"), done)
        onNodeWithText(English.places.noCall).assertExists()
    }

    @Test
    fun aGroupIsNotCalledBackAndTheRowStillSaysItAll() = runComposeUiTest {
        val lan = PlaceShots.lan
        setContent { QxTheme(dark = false, strings = English) { CallHistoryPane(listOf(entry("g", lan, CallOutcome.NoAnswer, outgoing = true)), CallPeople(listOf(lan)), CallHistoryActions({ _, _ -> }, {}, {}, {}), Modifier.size(390.dp, 844.dp), now = now) } }
        onNodeWithTag(CallHistoryTags.CallBack).assertDoesNotExist()
        onNodeWithContentDescription("LAN samedi, Outgoing voice call", substring = true).assertExists()
    }

    @Test
    fun theClearQuestionReads() = runComposeUiTest {
        sheet { ClearCallLogContent(English.callLog, {}, {}) }
        shot("clear-light-phone")
    }

    @Test
    fun theClearQuestionReadsInTheDark() = runComposeUiTest {
        sheet(dark = true) { ClearCallLogContent(English.callLog, {}, {}) }
        shot("clear-dark-phone")
    }
}
