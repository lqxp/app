package com.getqxchat.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.res.sn_pro
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.Modifier
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.theme.QxTheme
import java.awt.image.BufferedImage
import org.junit.Assert.assertTrue
import org.junit.Test

// The desktop draws emoji with the bundled Noto Color Emoji (OFL),
// not a system font. Run by :ui:jvmEmojiFontTest with an empty fontconfig
// (qxp.noSystemFonts): there a line drawn before the app's theme has no
// emoji glyph at all, so colour in the app's line can only come from the bundle.
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class EmojiFontTest {
    private fun colours(image: BufferedImage): Int {
        val seen = HashSet<Int>()
        for (x in 0 until image.width step 2) for (y in 0 until image.height step 2) {
            val p = image.getRGB(x, y)
            val r = p shr 16 and 255
            val g = p shr 8 and 255
            val b = p and 255
            // Saturated pixels only: grey text and the white page do not count.
            if (maxOf(r, g, b) - minOf(r, g, b) > 60) seen += p
        }
        return seen.size
    }

    private fun coloursOf(content: @androidx.compose.runtime.Composable () -> Unit): Int {
        var n = 0
        runComposeUiTest {
            setContent { content() }
            waitForIdle()
            n = colours(onNodeWithTag("line").captureToImage().toAwtImage())
        }
        return n
    }

    @Test
    fun emojiComeFromTheBundledFont() {
        val noSystemFonts = System.getProperty("qxp.noSystemFonts") == "true"
        if (noSystemFonts) {
            // First, before the app's theme ever loads the emoji font: no colour can come from the system.
            val control = coloursOf { Text("Hi 😀🎉❤️", Modifier.testTag("line"), fontSize = 40.sp, fontFamily = FontFamily(Font(Res.font.sn_pro))) }
            assertTrue("emoji in colour without the bundled font ($control): system fonts leak in", control < 5)
        }
        val app = coloursOf {
            QxTheme(dark = false, strings = English) { Surface { Text("Hi 😀🎉❤️", Modifier.testTag("line"), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 40.sp)) } }
        }
        assertTrue("colours in the app's emoji: $app", app > 30)
    }
}
