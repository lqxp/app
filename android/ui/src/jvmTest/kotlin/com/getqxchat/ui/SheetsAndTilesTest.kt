@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SheetsAndTilesTest {
    /** The focus on a sheet's handle is round: a keyboard sees it, and no square stands behind the handle. */
    @Test
    fun theFocusOfASheetsHandleIsRound() = runComposeUiTest {
        setContent { QxTheme(dark = false) { QxSheet({}, colour = Color.White) { Box(Modifier.fillMaxWidth().height(200.dp)) } } }
        val handle = onNodeWithContentDescription("Drag handle")
        fun pixels() = handle.captureToImage().toPixelMap()
        val rest = pixels()
        handle.performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        handle.assertIsFocused()
        val focused = pixels()
        assertEquals("the corner is a square's", rest[1, 1], focused[1, 1])
        assertNotEquals("the focus is not seen", rest[focused.width / 2, focused.height / 4], focused[focused.width / 2, focused.height / 4])
    }

    /** Android builds the screen again on a change of theme: the tile keeps the message it showed. */
    @Test
    fun theAppearanceTileIsTheSameWhenTheScreenIsBuiltAgain() = runComposeUiTest {
        val message = Message(MessageId("m"), false, "I drew this, what do you think?", 1_767_225_600_000, Delivery.Received)
        var state by mutableStateOf(PlaceShots.phase(listOf(PlaceShots.clearnet), open = PlaceShots.clearnet, messages = listOf(message)))
        var generation by mutableStateOf(0)
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { PlaceShots.App(state, generation = generation) } } }
        waitForIdle()
        state = state.copy(open = null)
        fun tile(): List<Color> {
            onNodeWithTag(Tags.nav(Destination.Settings)).performClick()
            waitForIdle()
            val map = onNodeWithTag(Tags.section(SettingsSection.Appearance)).captureToImage().toPixelMap()
            return List(map.height) { y -> List(map.width) { x -> map[x, y] } }.flatten()
        }
        val before = tile()
        generation++
        waitForIdle()
        val after = tile()
        assertEquals(before.size, after.size)
        assertEquals("pixels that changed", 0, before.indices.count { before[it] != after[it] })
    }
}
