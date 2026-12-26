package com.getqxchat.ui

import androidx.compose.ui.graphics.toArgb
import com.getqxchat.ui.screens.mapPalette
import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.colorScheme
import com.getqxchat.ui.theme.extraColors
import com.getqxchat.ui.theme.mcu.contrastRatio
import org.junit.Test
import org.junit.Assert.assertTrue

class TorMapPaletteTest {
    @Test
    fun linksKeepThreeToOneOverLandAndSea() {
        for (accent in Accent.entries) for (dark in listOf(false, true)) for (level in Contrast.entries) {
            val p = mapPalette(colorScheme(dark, level, accent), extraColors(dark, level, accent).cardIn)
            for (i in 1..2) for (bg in listOf(p.land, p.sea)) {
                val r = contrastRatio(p.link(i).toArgb(), bg.toArgb())
                assertTrue("link $i $accent dark=$dark $level: $r", r >= 3.0)
            }
            assertTrue("segments share a colour: $accent dark=$dark", p.link(1) != p.link(2))
        }
    }
}
