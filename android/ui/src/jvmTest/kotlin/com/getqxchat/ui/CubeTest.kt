package com.getqxchat.ui

import androidx.compose.ui.ImageComposeScene
import com.getqxchat.ui.screens.CubeLook
import com.getqxchat.ui.screens.CubeSpotPlace
import com.getqxchat.ui.screens.CubeStage
import com.getqxchat.ui.screens.SpringEase
import com.getqxchat.ui.screens.cubeInk
import com.getqxchat.ui.theme.MotionTokens
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The one cube of the window, on its own clock. */
class CubeTest {
    init {
        // Drawing works once a scene was made in this process; no other test may have run before this one.
        ImageComposeScene(1, 1) {}.close()
    }

    private fun place(at: Float) = CubeSpotPlace().apply { x = at; y = at; size = 100f }

    /** Draws at 60 images a second until nothing moves; how long that took, in seconds. */
    private fun CubeStage.settle(from: Double = 100.0, limit: Double = 4.0): Double {
        var t = from
        while (step((t * 1e9).toLong())) {
            t += 1 / 60.0
            assertTrue("still moving after $limit s", t - from < limit)
        }
        return t - from
    }

    @Test
    fun itTurnsRedByWayOfGreyNeverViolet() {
        for (part in 0..4) for (i in 0..100) {
            val ink = cubeInk(part, i / 100f, 0f)
            val (r, g, b) = listOf(ink shr 16 and 255, ink shr 8 and 255, ink and 255)
            assertTrue("part $part at $i %: $r $g $b", minOf(r, b) - g <= 22)
        }
        assertEquals("half way is the grey of the wait", cubeInk(0, 0f, 1f), cubeInk(0, 0.5f, 0f))
    }

    @Test
    fun aLogoAtRestDrawsNothingMore() {
        val stage = CubeStage()
        stage.claim(place(50f), CubeLook.Logo)
        assertTrue(stage.settle() < 0.3)
        assertFalse(stage.looping)
        assertFalse(stage.step(200_000_000_000))
        val wakes = stage.wakes
        stage.claim(place(50f).also { stage.claim(it, CubeLook.Logo) }, CubeLook.Logo)
        assertTrue("a new page wakes it, and it rests again", stage.wakes > wakes && stage.settle(300.0) < 1.6)
    }

    @Test
    fun aLoadingCubeTurnsUntilItIsToldOtherwiseThenLandsAsTheLogo() {
        val stage = CubeStage()
        stage.claim(place(50f), CubeLook.Loading)
        for (i in 0..600) stage.step(((100 + i / 60.0) * 1e9).toLong())
        assertTrue(stage.looping)
        stage.claim(place(20f), CubeLook.Logo)
        assertFalse(stage.looping)
        // Solved, flat and round at 0.83 s; the travel ends softly after it.
        assertTrue(stage.settle(110.1) < 1.5)
    }

    @Test
    fun reducedMotionNeverTurnsNorTravels() {
        val stage = CubeStage().apply { still = true }
        stage.claim(place(50f), CubeLook.Logo)
        stage.settle()
        stage.claim(place(90f), CubeLook.Logo)
        assertTrue("it is there at once", stage.settle(110.0) < 0.3)
        stage.type(1)
        assertFalse("a digit turns nothing", stage.step(120_000_000_000))
    }

    @Test
    fun theSpringsAreTheTokensAndEndWhereTheyShould() {
        for (token in listOf(MotionTokens.ExpressiveSlowSpatial, MotionTokens.ExpressiveDefaultSpatial, MotionTokens.ExpressiveFastSpatial)) {
            val ease = SpringEase(token)
            assertEquals(0f, ease.at(0f), 0f)
            assertTrue(abs(ease.at(ease.length) - 1) < 0.001f)
        }
    }
}
