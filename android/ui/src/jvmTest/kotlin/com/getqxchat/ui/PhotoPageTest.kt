package com.getqxchat.ui

import org.junit.Assert.assertTrue
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Offset
import com.getqxchat.ui.screens.Tags
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.photo
import com.getqxchat.ui.screens.PhotoPage
import com.getqxchat.ui.screens.PhotoTags
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.chatSheet
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import org.junit.Assert.assertEquals
import org.junit.Test

/** The photo viewer: its zoom keeps to its bounds, a failed save is said, and the pictures of the drawing. */
@OptIn(ExperimentalTestApi::class)
class PhotoPageTest {
    private fun image(w: Int, h: Int) = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().apply {
            paint = GradientPaint(0f, 0f, Color(0x1f5f7a), w.toFloat(), h.toFloat(), Color(0xe0a458)); fillRect(0, 0, w, h)
            color = Color(0x203040); fillOval(w / 3, h / 3, w / 3, h / 3)
        }.dispose()
    }.toComposeImageBitmap()

    @Test
    fun theZoomKeepsToItsBoundsAndComesBackAtOnce() = runDesktopComposeUiTest(390, 844) {
        var saved = 0
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { PhotoPage(image(300, 200), "chat.jpg", 1_800_000, chatSheet("kisakay", null, null, true), { saved++; false }, {}) } } }
        onNodeWithTag(Tags.PhotoSheet).assertIsFocused()
        repeat(2) { onNodeWithTag(PhotoTags.Less).performClick() }
        onNodeWithTag(PhotoTags.Value).assertTextEquals("50\u00a0%")
        onNodeWithTag(PhotoTags.Less).assertIsNotEnabled()
        repeat(10) { onNodeWithTag(PhotoTags.More).performClick() }
        onNodeWithTag(PhotoTags.Value).assertTextEquals("300\u00a0%")
        onNodeWithTag(PhotoTags.More).assertIsNotEnabled()
        onNodeWithTag(PhotoTags.Value).performClick()
        onNodeWithTag(PhotoTags.Value).assertTextEquals("100\u00a0%")
        onNodeWithTag(PhotoTags.Save).performClick()
        onNodeWithText(French.photo.notSaved).assertExists()
        assertEquals(1, saved)
    }

    /** Also once the photo is larger than its panel, where a finger scrolls it. */
    @Test
    fun twoFingersZoomWithinTheSameBounds() = runDesktopComposeUiTest(390, 844) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { PhotoPage(image(300, 600), "chat.jpg", 1_800_000, chatSheet("kisakay", null, null, true), { true }, {}) } } }
        fun percent() = onNodeWithTag(PhotoTags.Value).fetchSemanticsNode().config[SemanticsProperties.Text].single().text.filter(Char::isDigit).toInt()
        fun fingers(from: Float, to: Float) {
            onNodeWithTag(Tags.PhotoSheet).performTouchInput {
                val c = center
                pinch(Offset(c.x, c.y - from), Offset(c.x, c.y - to), Offset(c.x, c.y + from), Offset(c.x, c.y + to))
            }
            waitForIdle()
        }
        fingers(60f, 120f)
        val once = percent()
        assertTrue("$once", once in 150..210)
        fingers(60f, 90f)
        val twice = percent()
        assertTrue("$once then $twice", twice > once + 20)
        repeat(3) { fingers(60f, 200f) }
        assertEquals(300, percent())
        repeat(4) { fingers(200f, 60f) }
        assertEquals(50, percent())
    }

    @Test
    fun aSizeIsSaidInTheLanguage() {
        assertEquals("1,8\u00a0Mo", French.photo.size(1_812_345))
        assertEquals("340\u00a0ko", French.photo.size(340_200))
        assertEquals("12\u00a0МБ", Russian.photo.size(12_300_000))
    }

    @Test
    fun pictures() {
        val long = "Photo de famille à la plage de Kerhornaouen, été 2026 (1).jpg"
        for (dark in listOf(true, false)) for ((w, h) in listOf(390 to 844, 1440 to 900))
            shoot("photo", w, h, dark) { PhotoPage(image(1200, 800), "chat-sur-le-clavier.jpg", 1_800_000, chatSheet("kisakay", null, null, dark), { true }, {}) }
        shoot("photo-haute", 390, 844, true, act = { repeat(3) { onNodeWithTag(PhotoTags.More).performClick() } }) { PhotoPage(image(600, 1400), long, 340_000, chatSheet("Clearnet", null, null, true), { true }, {}) }
        shoot("photo-long", 390, 844, true, text = 2f) { PhotoPage(image(1200, 800), long, 340_000, chatSheet("Clearnet", null, null, true), { true }, {}) }
        shoot("photo", 320, 640, true) { PhotoPage(image(1200, 800), long, 340_000, chatSheet("Clearnet", null, null, true), null, {}) }
    }
}
