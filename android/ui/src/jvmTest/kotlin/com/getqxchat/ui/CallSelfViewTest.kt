package com.getqxchat.ui

import com.getqxchat.ui.screens.CallTags
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.SelfCorner
import com.getqxchat.ui.core.Verification
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.SelfViewTags
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.nearestCorner
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

// K07 + K08 in the app: the self view is hideable, shown again, movable to
// a corner (drag or accessibility action), and the header of a 1:1 call
// says verified only when the contact is verified and its call keys are
// bound to its MLS leaf; refused keys say "key changed". Screenshots go to
// the directory named by qxp.shots (build/screenshots/callview otherwise).
@OptIn(ExperimentalTestApi::class)
class CallSelfViewTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/callview").apply { mkdirs() }

    private fun active(contactVerified: Boolean = false) =
        CallState(ContactId("b"), "Bob", CallKind.Video, CallStage.Active, elapsedSec = 42, contactVerified = contactVerified)

    @Test
    fun theHeaderSaysVerifiedOnlyForAVerifiedContactWhoseKeysWereBound() {
        assertEquals(Verification.Automatic, active(contactVerified = true).peerTrust)
        assertEquals(Verification.Verified, active(contactVerified = true).copy(peerAnnounced = true).peerTrust)
        assertEquals(Verification.Automatic, active().copy(peerAnnounced = true).peerTrust)
        // A refusal wins over everything, even a verified contact announced earlier.
        assertEquals(Verification.KeyChanged, active(contactVerified = true).copy(peerAnnounced = true, peerRefused = true).peerTrust)
        assertEquals(Verification.KeyChanged, active().copy(peerRefused = true).peerTrust)
    }

    @Test
    fun aDropGoesToTheNearestCorner() {
        assertEquals(SelfCorner.TopStart, nearestCorner(10f, 10f, 400f, 800f, rtl = false))
        assertEquals(SelfCorner.TopEnd, nearestCorner(390f, 10f, 400f, 800f, rtl = false))
        assertEquals(SelfCorner.BottomStart, nearestCorner(10f, 790f, 400f, 800f, rtl = false))
        assertEquals(SelfCorner.BottomEnd, nearestCorner(390f, 790f, 400f, 800f, rtl = false))
        // Right to left: the start is on the right.
        assertEquals(SelfCorner.TopStart, nearestCorner(390f, 10f, 400f, 800f, rtl = true))
    }

    private class Recorder {
        var state by mutableStateOf<CallState?>(null)
        val actions = CallActions(
            toggleMic = {}, toggleCamera = {}, setTransport = {}, place = {}, accept = {}, hangUp = {}, close = {},
            update = { change -> state = state?.let(change) },
        )
    }

    private fun ComposeUiTest.screen(r: Recorder, dark: Boolean = false, strings: Strings = English, size: DpSize = DpSize(390.dp, 844.dp)) =
        setContent {
            QxTheme(dark = dark, strings = strings) {
                Surface(Modifier.size(size)) { r.state?.let { CallScreen(it, "Alice", r.actions) } }
            }
        }

    @Test
    fun aHiddenSelfViewCanBeShownAgain() = runComposeUiTest {
        val r = Recorder().apply { state = active() }
        screen(r)
        onNodeWithTag(CallTags.More).performClick()
        waitForIdle()
        onNodeWithTag(SelfViewTags.Hide).performClick()
        waitForIdle()
        assertTrue(r.state!!.selfViewHidden)
        onNodeWithTag(SelfViewTags.Tile).assertDoesNotExist()
        onNodeWithTag(CallTags.More).performClick()
        waitForIdle()
        onNodeWithTag(SelfViewTags.Show).performClick()
        waitForIdle()
        assertEquals(false, r.state!!.selfViewHidden)
        onNodeWithTag(SelfViewTags.Tile).assertIsDisplayed()
    }

    @Test
    fun theSelfViewMovesWithAnAccessibilityAction() = runComposeUiTest {
        val r = Recorder().apply { state = active() }
        screen(r)
        val actions = onNodeWithTag(SelfViewTags.Tile).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        // The three other corners, never the one it is in.
        assertEquals(3, actions.size)
        val top = actions.first { it.label == English.callView.moveTo(true, true) }
        top.action()
        waitForIdle()
        assertEquals(SelfCorner.TopStart, r.state!!.selfCorner)
    }

    @Test
    fun theHeaderShowsTheVerificationState() = runComposeUiTest {
        val r = Recorder().apply { state = active(contactVerified = true).copy(peerAnnounced = true) }
        screen(r)
        onNodeWithTag(CallTags.Security).performClick()
        waitForIdle()
        onNodeWithText(English.calls.postQuantum + " · " + English.ui.verified, substring = true).assertIsDisplayed()
        r.state = r.state!!.copy(peerRefused = true)
        waitForIdle()
        onNodeWithText(English.ui.keyChanged, substring = true).assertIsDisplayed()
    }

    private fun shot(name: String, state: CallState, dark: Boolean, strings: Strings = English, desktop: Boolean = false) = runComposeUiTest {
        val r = Recorder().apply { this.state = state }
        screen(r, dark, strings, if (desktop) DpSize(1280.dp, 800.dp) else DpSize(390.dp, 844.dp))
        waitForIdle()
        val file = File(shots, "$name-${if (desktop) "desktop" else "phone"}-${if (dark) "dark" else "light"}.png")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun shots() {
        val states = mapOf(
            "auto" to active(),
            "verified" to active(contactVerified = true).copy(peerAnnounced = true),
            "changed" to active().copy(peerRefused = true),
            "top-start" to active().copy(selfCorner = SelfCorner.TopStart),
            "hidden" to active().copy(selfViewHidden = true),
        )
        for ((name, s) in states) for (dark in listOf(false, true)) for (desktop in listOf(false, true)) shot(name, s, dark, desktop = desktop)
        shot("verified-fr", states.getValue("verified"), dark = false, strings = French)
        shot("hidden-fr", states.getValue("hidden"), dark = true, strings = French)
    }
}
