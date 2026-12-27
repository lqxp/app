package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.CubeHost
import com.getqxchat.ui.screens.CubeLook
import com.getqxchat.ui.screens.CubeSpot
import com.getqxchat.ui.screens.LoadingCube
import com.getqxchat.ui.screens.RecoveryActions
import com.getqxchat.ui.screens.RecoveryScreen
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** After a wait the cube flies back to the logo's place, except over the page of the 24 words. */
class CubeOverPageTest {
    /** The points of the middle of the window: after 90 frames of [first], then in the first frame of [then]. */
    private fun middles(first: @Composable () -> Unit, then: @Composable () -> Unit): Pair<List<Color>, List<Color>> {
        var next by mutableStateOf(false)
        val scene = ImageComposeScene(400, 800) {
            QxTheme(dark = false, strings = English) { CubeHost { if (next) then() else first() } }
        }
        var frame = 0L
        fun middle(): List<Color> {
            val image = scene.render(frame++ * 16_666_667L).toComposeImageBitmap().toPixelMap()
            return (100 until 300 step 4).flatMap { x -> (300 until 500 step 4).map { y -> image[x, y] } }
        }
        try {
            var before = middle()
            repeat(90) { before = middle() }
            next = true
            return before to middle()
        } finally {
            scene.close()
        }
    }

    @Test
    fun nothingIsOverThe24WordsInTheirFirstFrame() {
        for (again in listOf(false, true)) {
            val words: @Composable () -> Unit = {
                val phase = Phase.RecoverySetup(Secret.words((1..24).joinToString(" ") { "word$it" }), listOf(2, 11, 20), RecoveryStep.Write, Work.Idle, null, false, again)
                Surface(Modifier.fillMaxSize()) { RecoveryScreen(phase, RecoveryActions({}, {}, {})) }
            }
            // The same page with no cube before it is the measure.
            assertEquals("again: $again", middles(words, words).second, middles({ LoadingCube() }, words).second)
        }
    }

    @Test
    fun onAnotherPageTheCubeStillFliesBackFromTheMiddle() {
        val (waiting, after) = middles({ LoadingCube() }) { Box(Modifier.fillMaxSize(), Alignment.TopEnd) { CubeSpot(CubeLook.Logo, 42.dp) } }
        assertTrue("the wait shows the cube", waiting.any { it.alpha > 0f })
        assertTrue("it is gone from the middle at once", after.any { it.alpha > 0f })
    }
}
