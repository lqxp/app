package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.screens.CubeHost
import com.getqxchat.ui.screens.CubeLook
import com.getqxchat.ui.screens.CubeSpot
import com.getqxchat.ui.screens.LoadingCube
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The page that follows a wait (the 24 words) is never under the cube. */
class CubeOverPageTest {
    @Test
    fun theLoadingCubeHasLeftTheMiddleWhenTheNextPageShows() {
        var waiting by mutableStateOf(true)
        val scene = ImageComposeScene(400, 800) {
            CubeHost {
                if (waiting) LoadingCube() else Box(Modifier.fillMaxSize(), Alignment.TopEnd) { CubeSpot(CubeLook.Logo, 42.dp) }
            }
        }
        var frame = 0L
        /** How many points of the middle of the window are painted. */
        fun middle(): Int {
            val image = scene.render(frame * 16_666_667L).toComposeImageBitmap().toPixelMap()
            frame++
            return (100 until 300 step 4).sumOf { x -> (300 until 500 step 4).count { y -> image[x, y].alpha > 0f } }
        }
        try {
            var painted = 0
            repeat(90) { painted = middle() }
            assertTrue("the wait shows the cube", painted > 0)
            waiting = false
            middle()
            repeat(90) { assertEquals("frame $it after the page came: the cube is over it", 0, middle()) }
        } finally {
            scene.close()
        }
    }
}
