package com.getqxchat.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.getqxchat.ui.theme.lab
import com.getqxchat.ui.theme.mcu.contrastRatio
import com.getqxchat.ui.theme.nameColour
import com.getqxchat.ui.theme.pictureColour
import com.getqxchat.ui.theme.reduced
import com.getqxchat.ui.theme.sheetOf
import com.getqxchat.ui.theme.surfaceSheet
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The colour of a chat: the values of the table the web reads too, and its promises over 4,096 colours. */
class ChatColorTest {
    @Suppress("UNCHECKED_CAST")
    private val table = MiniJson(javaClass.getResource("/chat-colors.json")!!.readText()).read() as Map<String, Any?>

    private fun hex(c: Color) = "#" + (c.toArgb() and 0xffffff).toString(16).padStart(6, '0')
    private fun rgb(s: String) = s.drop(1).toInt(16)

    @Test
    @Suppress("UNCHECKED_CAST")
    fun `each picture of the shared table gives its colour and its two sheets`() {
        val cases = table["colors"] as List<Map<String, Any?>>
        assertTrue(cases.size >= 20)
        for (case in cases) {
            val name = case["name"] as String
            val pixels = (case["pixels"] as List<List<Any?>>).flatMap { (c, n) ->
                List((n as Number).toInt()) { if (c == null) 0 else 0xff000000.toInt() or rgb(c as String) }
            }
            val picked = pictureColour(pixels.toIntArray())!!
            assertEquals(name, case["picked"], hex(Color(picked)))
            for (dark in listOf(true, false)) {
                val want = case[if (dark) "dark" else "light"] as Map<String, String>
                val got = sheetOf(picked, dark)
                assertEquals("$name, dark $dark", want, mapOf("sheet" to hex(got.colour), "quiet" to hex(got.quiet), "hollow" to hex(got.hollow)))
            }
        }
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun `a name without a picture has the colour the web gives it`() {
        for ((name, colour) in table["names"] as Map<String, String>) assertEquals(name, rgb(colour), nameColour(name))
    }

    @Test
    fun `a picture without a pixel to show has no colour`() = assertEquals(null, pictureColour(IntArray(1024)))

    @Test
    fun `the time reads on a bubble of one's own colour`() {
        for (dark in listOf(true, false)) {
            val s = surfaceSheet(Color(0xff0f766e), Color.White, dark)
            assertTrue("dark $dark", contrastRatio(s.quiet.toArgb(), s.colour.toArgb()) >= 4.5)
        }
    }

    @Test
    fun `the time reads on every bubble one can choose, in either theme`() {
        for (v in 0 until 4096) for (dark in listOf(true, false)) {
            val own = 0xff000000.toInt() or (v shr 8 and 15) * 0x110000 or (v shr 4 and 15) * 0x1100 or (v and 15) * 0x11
            // The ink a chosen bubble gets: white or black, whichever reads better.
            val ink = if (contrastRatio(-1, own) >= contrastRatio(0xff000000.toInt(), own)) Color.White else Color.Black
            val s = surfaceSheet(Color(own), ink, dark)
            assertTrue("$v dark $dark", contrastRatio(s.quiet.toArgb(), s.colour.toArgb()) >= 4.5)
        }
    }

    @Test
    fun `text reads on every colour and none is violet`() {
        for (v in 0 until 4096) for (dark in listOf(true, false)) {
            val s = sheetOf((v shr 8 and 15) * 0x110000 or (v shr 4 and 15) * 0x1100 or (v and 15) * 0x11, dark)
            for ((ink, ground) in listOf(s.ink to s.colour, s.quiet to s.colour, s.ink to s.hollow, s.quiet to s.hollow)) {
                assertTrue("$v dark $dark", contrastRatio(ink.toArgb(), ground.toArgb()) >= 4.5)
            }
            // Violet: the hues 275 to 350, less what the rounding to whole colours moves.
            val c = lab(s.colour.toArgb())
            val hue = (Math.toDegrees(kotlin.math.atan2(c.b, c.a)) + 360) % 360
            assertTrue("$v dark $dark is violet: ${hex(s.colour)}", kotlin.math.hypot(c.a, c.b) < 0.02 || hue !in 277.0..347.0)
        }
    }

    @Test
    fun `a picture is reduced by the mean of the pixels it covers`() {
        val half = IntArray(64 * 64) { if (it % 2 == 0) 0xff000000.toInt() else 0xffffffff.toInt() }
        assertArrayEquals(IntArray(1024) { 0xff7f7f7f.toInt() }, reduced(half, 64, 64))
        // Smaller than the grid: each pixel is repeated.
        assertEquals(listOf(0xffff0000.toInt()), reduced(IntArray(4) { 0xffff0000.toInt() }, 2, 2).distinct())
    }
}
