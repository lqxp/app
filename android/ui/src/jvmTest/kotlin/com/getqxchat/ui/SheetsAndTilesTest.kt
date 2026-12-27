@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.screens.QxSheet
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
}
