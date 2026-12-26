package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.PairingActions
import com.getqxchat.ui.screens.PairingContent
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.PairingSheet
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Linking a device: the code to scan, then the same short code picked on one device and confirmed on the other. */
@OptIn(ExperimentalTestApi::class)
class PairingScreenTest {
    private val calls = mutableListOf<String>()
    private val actions = PairingActions(
        offer = { calls += "offer" }, choose = { calls += "choose $it" },
        join = { calls += "join $it" }, confirm = { calls += "confirm" }, close = {},
    )

    private fun content(state: PairingSheet) = @androidx.compose.runtime.Composable {
        QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 900.dp)) { PairingContent(state, actions) } }
    }

    @Test
    fun theAccountDeviceShowsItsCodeThenPicksTheShortOne() = runComposeUiTest {
        setContent(content(PairingSheet.Offer(code = "QX-7F3K-PQ2M", qr = null, codes = listOf("4721", "0913", "5560"))))
        onNodeWithText("QX-7F3K-PQ2M").assertExists()
        onNodeWithText("0913").performClick()
        assertEquals(listOf("choose 1"), calls)
    }

    @Test
    fun theNewDeviceTypesTheCodeThenConfirmsTheSameShortCode() = runComposeUiTest {
        setContent(content(PairingSheet.Join(shortCode = null)))
        onNodeWithTag(Tags.PairCode).performTextInput("QX-7F3K-PQ2M")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals(listOf("join QX-7F3K-PQ2M"), calls)
    }

    @Test
    fun theNewDeviceConfirmsOnlyAfterComparing() = runComposeUiTest {
        setContent(content(PairingSheet.Join(shortCode = "0913")))
        onNodeWithText("0913").assertExists()
        onNodeWithTag(Tags.PairConfirm).performClick()
        assertEquals(listOf("confirm"), calls)
    }
}
