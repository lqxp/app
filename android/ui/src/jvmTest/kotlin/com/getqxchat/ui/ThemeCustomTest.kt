package com.getqxchat.ui

import androidx.compose.ui.graphics.toArgb
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.BubbleStyle
import com.getqxchat.ui.core.ChatTheme
import com.getqxchat.ui.core.ColorRole
import com.getqxchat.ui.core.ThemeJson
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.mcu.contrastRatio
import com.getqxchat.ui.theme.resolveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCustomTest {
    @Test
    fun themeFileRefusesAnythingBesideTheSchema() {
        val good = """{ "qxchatTheme": 1, "mode": "dark", "seed": "#7a3e9d" }"""
        assertEquals(0xFF7A3E9D.toInt(), ThemeJson.decode(good).seed)
        for (bad in listOf(
            """{ "qxchatTheme": 2 }""",
            """{ "mode": "dark" }""",
            """{ "qxchatTheme": 1, "mode": "sepia" }""",
            """{ "qxchatTheme": 1, "extra": true }""",
            """{ "qxchatTheme": 1, "textScale": 900 }""",
            """{ "qxchatTheme": 1, "seed": "red" }""",
            """{ "qxchatTheme": 1, "mode": "dark", "mode": "light" }""",
            """{ "qxchatTheme": 1, "bubbles": { "layout": { "x": { "y": 1 } } } }""",
            "{ \"qxchatTheme\": 1, \"mode\": \"d" + '\\' + "u0061rk\" }",
            """{ "qxchatTheme": 1 } trailing""",
            """{ "qxchatTheme": 1, "overrides": { "border": "#000000" } }""",
            "{ \"qxchatTheme\": 1, \"mode\": \"" + "x".repeat(ThemeJson.MAX_BYTES) + "\" }",
        )) {
            assertThrows(bad.take(60), ThemeJson.Invalid::class.java) { ThemeJson.decode(bad) }
        }
    }

    @Test
    fun aPictureWallpaperNeverLeavesTheDevice() {
        val a = Appearance(wallpaper = com.getqxchat.ui.core.ChatWallpaper(image = true, dim = 20))
        val text = ThemeJson.encode(a)
        assertTrue(text, "\"pattern\": \"none\"" in text)
        assertEquals(false, ThemeJson.decode(text).wallpaper.image)
        assertEquals(true, ThemeJson.decode(text, keep = a).wallpaper.image)
    }

    @Test
    fun theContrastGuardMovesAFailingColourToTheNearestPassingTone() {
        for (dark in listOf(false, true)) for (contrast in Contrast.entries) {
            val min = if (contrast == Contrast.High) 7.0 else 4.5
            // A pale primary under white-ish onPrimary (light) and a dark one under dark onPrimary (dark) both fail.
            val chosen = if (dark) 0xFF20304A.toInt() else 0xFFB8D4F0.toInt()
            val a = Appearance(overrides = mapOf(ColorRole.Primary to chosen), bubbles = BubbleStyle(own = 0xFF808080.toInt()))
            val r = resolveTheme(a, dark, contrast, null)
            val primary = r.scheme.primary.toArgb()
            assertTrue("$dark $contrast", contrastRatio(r.scheme.onPrimary.toArgb(), primary) >= min)
            assertNotEquals(chosen, primary)
            assertTrue(r.corrections.any { it.role == ColorRole.Primary && it.from == chosen && it.to == primary })
            assertTrue(contrastRatio(r.chat.onOwn.toArgb(), r.chat.own.toArgb()) >= min)
        }
    }

    @Test
    fun anySeedGivesAReadableScheme() {
        for (seed in listOf(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFF888888, 0xFF000000).map { it.toInt() }) {
            for (dark in listOf(false, true)) for (contrast in Contrast.entries) {
                val r = resolveTheme(Appearance(seed = seed, amoled = dark), dark, contrast, null, chat = ChatTheme())
                val min = if (contrast == Contrast.High) 7.0 else 4.5
                val s = r.scheme
                for ((fg, bg) in listOf(s.onPrimary to s.primary, s.onSurface to s.surface, s.onPrimaryContainer to s.primaryContainer, s.onSurface to s.surfaceContainerHigh)) {
                    assertTrue("${ThemeJson.hex(seed)} $dark $contrast", contrastRatio(fg.toArgb(), bg.toArgb()) >= min)
                }
                assertTrue(r.corrections.isEmpty())
            }
        }
    }
}
