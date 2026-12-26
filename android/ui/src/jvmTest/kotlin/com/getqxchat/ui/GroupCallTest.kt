package com.getqxchat.ui

import com.getqxchat.ui.i18n.callPage
import com.getqxchat.ui.screens.CallTags
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CallPeer
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.ShareTags
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallLayout
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.ScreenPreset
import com.getqxchat.ui.state.ShareProblem
import com.getqxchat.ui.state.membersOf
import com.getqxchat.ui.state.peerPlays
import com.getqxchat.ui.state.presenter
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

// K03 + K04 in the app: the members of a group call come from the core's
// peers; a member whose call keys were refused plays nothing (no sound, no
// camera, no screen) whatever its flags say; a shared screen goes large;
// the share flow has its setup, asking, live and problem states.
// Screenshots go to the directory named by qxp.shots.
@OptIn(ExperimentalTestApi::class)
class GroupCallTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/groupcall").apply { mkdirs() }

    @Test
    fun aRefusedMemberPlaysNothingWhateverItsFlagsSay() {
        val peers = listOf(
            CallPeer(1, "Ana", verified = true, microphone = true, camera = true),
            CallPeer(2, "Ben", verified = true, microphone = true, camera = true, screen = true),
            CallPeer(3, null, verified = false, microphone = true),
        )
        val members = membersOf(peers, refused = setOf(2))
        val ben = members.single { it.peer == 2 }
        assertTrue(ben.keyChanged)
        assertFalse(ben.verified || ben.micOn || ben.cameraOn || ben.sharing)
        // Not yet announced: no media either, but no alarm.
        val third = members.single { it.peer == 3 }
        assertFalse(third.keyChanged || third.micOn || third.verified)
        assertEquals("", third.name)
        val ana = members.single { it.peer == 1 }
        assertTrue(ana.verified && ana.micOn && ana.cameraOn)
        // The refused screen is never the presenter.
        assertNull(call(members).presenter)
    }

    @Test
    fun tilesKeepThePeerOrder() {
        val peers = listOf(
            CallPeer(5, "Eve", verified = true),
            CallPeer(2, "Ben", verified = true),
            CallPeer(9, "Ivo", verified = true),
        )
        val members = membersOf(peers, refused = emptySet())
        assertEquals(listOf(2, 5, 9), members.map { it.peer })
    }

    @Test
    fun aSharedScreenGoesLarge() {
        val members = membersOf(listOf(CallPeer(1, "Ana", true), CallPeer(2, "Ben", true, screen = true)), emptySet())
        assertEquals(2, call(members).presenter?.peer)
    }

    @Test
    fun aOneToOneRefusedPeerIsMutedToo() {
        val c = CallState(ContactId("b"), "Bob", CallKind.Video, CallStage.Active, peerRefused = true)
        assertFalse(c.peerPlays)
        assertTrue(c.copy(peerRefused = false).peerPlays)
    }

    private fun call(members: List<com.getqxchat.ui.state.CallMember>, layout: CallLayout = CallLayout.Gallery) =
        CallState(ContactId("g"), "Standup", CallKind.Video, CallStage.Active, groupCall = true, others = members, layout = layout, elapsedSec = 321)

    private val crew = membersOf(
        listOf(
            CallPeer(1, "Ana Morel", true, microphone = true, camera = true),
            CallPeer(2, "Ben Dubois", true, microphone = true),
            CallPeer(3, "Sofia Kowalska", true, microphone = true, camera = true),
            CallPeer(4, "Noah Weber", false),
        ),
        refused = setOf(3),
    )

    private class Recorder {
        var state by mutableStateOf<CallState?>(null)
        var started: ScreenPreset? = null
        var stopped = 0
        val actions = CallActions(
            toggleMic = {}, toggleCamera = {}, setTransport = {}, place = {}, accept = {}, hangUp = {}, close = {},
            // As the model does: the button opens the sheet, or stops a running share.
            toggleSharing = { if (state?.sharing == true) stopped++ else state = state?.copy(shareSheet = true) },
            startSharing = { started = it },
            update = { change -> state = state?.let(change) },
        )
    }

    private fun ComposeUiTest.screen(r: Recorder, dark: Boolean = false, strings: Strings = English, size: DpSize = DpSize(390.dp, 844.dp), share: Boolean = true) =
        setContent {
            QxTheme(dark = dark, strings = strings) {
                CompositionLocalProvider(LocalPlatform provides PlatformFeatures(screenShare = share)) {
                    Surface(Modifier.size(size)) { r.state?.let { CallScreen(it, "Alice", r.actions) } }
                }
            }
        }

    @Test
    fun theRefusedMemberSaysItsMediaIsBlocked() = runComposeUiTest {
        val r = Recorder().apply { state = call(crew) }
        screen(r, size = DpSize(1280.dp, 800.dp))
        onNodeWithText(English.groupCall.mediaBlocked).assertIsDisplayed()
        onNodeWithText("Sofia Kowalska", substring = true).assertIsDisplayed()
    }

    @Test
    fun theShareSheetStartsWithTheChosenQuality() = runComposeUiTest {
        val r = Recorder().apply { state = call(crew) }
        screen(r)
        onNodeWithTag(CallTags.More).performClick()
        waitForIdle()
        onNodeWithTag(ShareTags.Button).performClick()
        waitForIdle()
        assertTrue(r.state!!.shareSheet)
        onNodeWithText(English.groupCall.preset(ScreenPreset.P720)).performClick()
        onNodeWithTag(ShareTags.Start).performClick()
        waitForIdle()
        assertEquals(ScreenPreset.P720, r.started)
    }

    @Test
    fun whileSharingTheBarStopsIt() = runComposeUiTest {
        val r = Recorder().apply { state = call(crew).copy(sharing = true) }
        screen(r)
        onNodeWithText(English.callPage.youShare).assertIsDisplayed()
        onNodeWithText(English.groupCall.notSentYet).assertIsDisplayed()
        onNodeWithTag(ShareTags.Stop).performClick()
        assertEquals(1, r.stopped)
    }

    @Test
    fun aProblemShowsInTheSheet() = runComposeUiTest {
        val r = Recorder().apply { state = call(crew).copy(shareSheet = true, shareProblem = ShareProblem.Refused) }
        screen(r)
        onNodeWithText(English.groupCall.problem(ShareProblem.Refused)).assertIsDisplayed()
    }

    @Test
    fun askingTheSystemDisablesStart() = runComposeUiTest {
        val r = Recorder().apply { state = call(crew).copy(shareSheet = true, shareAsking = true) }
        screen(r)
        onNodeWithTag(ShareTags.Start).assertIsNotEnabled()
    }

    @Test
    fun aPlatformWithoutCaptureOffersNoShare() = runComposeUiTest {
        val r = Recorder().apply { state = call(crew) }
        screen(r, share = false)
        onNodeWithTag(CallTags.More).performClick()
        waitForIdle()
        onNodeWithTag(ShareTags.Button).assertDoesNotExist()
    }

    @Test
    fun anotherMembersScreenIsNamed() = runComposeUiTest {
        val members = crew.map { if (it.peer == 1) it.copy(sharing = true) else it }
        val r = Recorder().apply { state = call(members) }
        screen(r)
        onAllNodesWithText(English.groupCall.screenOf("Ana Morel"))[0].assertIsDisplayed()
    }

    private fun shot(name: String, state: CallState, dark: Boolean, strings: Strings = English, desktop: Boolean = false) = runComposeUiTest {
        val r = Recorder().apply { this.state = state }
        screen(r, dark, strings, if (desktop) DpSize(1280.dp, 800.dp) else DpSize(390.dp, 844.dp))
        waitForIdle()
        val file = File(shots, "$name-${if (desktop) "desktop" else "phone"}-${if (dark) "dark" else "light"}.png")
        // A sheet is a window of its own, the last root.
        ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun shots() {
        val presenting = crew.map { if (it.peer == 1) it.copy(sharing = true) else it }
        val states = mapOf(
            "gallery" to call(crew),
            "speaker" to call(crew, CallLayout.Speaker),
            "alone" to call(emptyList()),
            "presenter" to call(presenting),
            "share-setup" to call(crew).copy(shareSheet = true),
            "share-asking" to call(crew).copy(shareSheet = true, shareAsking = true),
            "share-live" to call(crew).copy(sharing = true),
            "share-refused" to call(crew).copy(shareSheet = true, shareProblem = ShareProblem.Refused),
            "share-denied" to call(crew).copy(shareSheet = true, shareProblem = ShareProblem.Denied),
            "share-lost" to call(crew).copy(shareSheet = true, shareProblem = ShareProblem.Lost),
            "share-failed" to call(crew).copy(shareSheet = true, shareProblem = ShareProblem.Failed),
        )
        for ((name, s) in states) for (dark in listOf(false, true)) for (desktop in listOf(false, true)) shot(name, s, dark, desktop = desktop)
        for ((tag, strings) in listOf("fr" to French, "es" to Spanish, "ru" to Russian, "pl" to Polish)) {
            shot("gallery-$tag", states.getValue("gallery"), dark = false, strings = strings)
            shot("share-setup-$tag", states.getValue("share-setup"), dark = true, strings = strings)
            shot("share-live-$tag", states.getValue("share-live"), dark = false, strings = strings)
        }
    }
}
