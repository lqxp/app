package com.getqxchat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertTrue
import org.junit.Test

// Text outside any Surface must follow the theme in dark, not the black default.
@OptIn(ExperimentalTestApi::class)
class DarkTextTest {
    @Test
    fun bareTextIsReadableInDark() = runComposeUiTest {
        setContent {
            QxTheme(dark = true) {
                Box(Modifier.background(MaterialTheme.colorScheme.surface)) { Text("Settings", fontSize = 40.sp) }
            }
        }
        waitForIdle()
        assertTrue("text drawn dark on dark", contrastAtLeast45(onRoot().captureToImage()))
    }

    // Brightest pixel against the corner (background) must reach 4.5:1.
    private fun contrastAtLeast45(img: ImageBitmap): Boolean {
        val px = IntArray(img.width * img.height).also { img.readPixels(it) }
        fun lum(c: Int): Double {
            fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch((c shr 16) and 255) + 0.7152 * ch((c shr 8) and 255) + 0.0722 * ch(c and 255)
        }
        return (px.maxOf { lum(it) } + 0.05) / (lum(px[0]) + 0.05) >= 4.5
    }
}
