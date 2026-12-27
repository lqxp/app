package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.core.qrMatrix
import com.getqxchat.ui.PlaceShots.ihorizon
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.verifying
import com.getqxchat.ui.screens.KeyQuestionSheet
import com.getqxchat.ui.screens.SafetyActions
import com.getqxchat.ui.screens.SafetyContent
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.VerifyFaces
import com.getqxchat.ui.screens.VerifyTags
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifying somebody, in the chat's place: the two ways, the answers, and the pictures of the drawings. */
@OptIn(ExperimentalTestApi::class)
class VerifyPageTest {
    private val words = listOf("harbor", "velvet", "tundra", "glimpse", "cobalt", "ripple", "meadow", "lantern")
    private val qr = qrMatrix("qxp-safety-number-test-code").let { QrMatrix(it.size.toInt(), it.dark) }
    private val asked = SafetySheet(ihorizon.id, "iHorizon", "037091241860546353920716938181671579799593942561037527958581", "QXSN:AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI", qr, words = words, key = "k")

    @Test
    fun wordsThatDifferAreSaidInRedThenComparedAgainOnRequest() = runDesktopComposeUiTest(390, 844) {
        var state by mutableStateOf(asked)
        val said = mutableListOf<String>()
        val actions = SafetyActions({ said += "match" }, { said += "close" }, noMatch = { said += "no"; state = state.copy(mismatch = true) }, block = { said += "block" })
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { SafetyContent(state, actions) } } }
        // Without a scanner the way read aloud is the open one.
        onNodeWithTag(Tags.SafetyWords).assertIsDisplayed()
        onNodeWithTag(VerifyTags.Different).performScrollTo().performClick()
        onNodeWithTag(Tags.SafetyMismatch).assertIsDisplayed()
        onNodeWithTag(Tags.SafetyMatch).assertDoesNotExist()
        onNodeWithText(French.verifying.compareInPerson).performClick()
        onNodeWithTag(Tags.SafetyMatch).assertExists()
        // Different once more: said once more.
        onNodeWithTag(VerifyTags.Different).performScrollTo().performClick()
        onNodeWithTag(Tags.SafetyMismatch).assertIsDisplayed()
        onNodeWithTag(VerifyTags.Block).performClick()
        assertEquals(listOf("no", "no", "block"), said)
    }

    @Test
    fun pictures() {
        fun app(safety: SafetySheet): @androidx.compose.runtime.Composable () -> Unit = { PlaceShots.App(phase(open = ihorizon).copy(safety = safety)) }
        val scan = SafetyActions({}, {}, scan = {})
        val faces = VerifyFaces(null, PlaceShots.pictures[ihorizon.id], "Snayz", PlaceShots.picture(0x2a5a80))
        for (dark in listOf(true, false)) for ((w, h) in listOf(390 to 844, 1280 to 800)) {
            shoot("verifier", w, h, dark, content = app(asked))
            shoot("verifier-differents", w, h, dark, content = app(asked.copy(mismatch = true)))
            // The green page comes only once the core says verified, in the chat's place.
            var state by mutableStateOf(phase(open = ihorizon).copy(safety = asked))
            shoot("verifier-juste", w, h, dark, act = {
                onNodeWithTag(Tags.SafetyMatch).performScrollTo().performClick()
                state = state.copy(safety = null)
                waitForIdle()
                onNodeWithTag(VerifyTags.Matched).assertDoesNotExist()
                state = state.copy(contacts = state.contacts.map { if (it.id == ihorizon.id) it.copy(verified = true) else it })
                waitForIdle()
                onNodeWithTag(VerifyTags.Matched).assertExists()
            }) { PlaceShots.App(state) }
        }
        shoot("verifier-code", 390, 844, true) { SafetyContent(asked, scan, faces) }
        shoot("verifier-code", 390, 844, false) { SafetyContent(asked, scan, faces) }
        shoot("verifier-code", 800, 900, true) { SafetyContent(asked, scan, faces) }
        shoot("verifier-rechange", 390, 844, true, content = app(asked.copy(changedAgain = true)))
        shoot("verifier-chiffres", 390, 844, true, act = { onNodeWithTag(Tags.ShowNumbers).performScrollTo().performClick() }, content = app(asked))
        shoot("verifier", 390, 844, true, text = 2f, content = app(asked))
        shoot("verifier-differents", 390, 844, true, text = 2f, content = app(asked.copy(mismatch = true)))
        shoot("verifier-russe", 320, 640, true, strings = Russian, content = app(asked))
        shoot("cle-changee", 390, 844, true) { KeyQuestionSheet("iHorizon", {}) {} }
    }
}
