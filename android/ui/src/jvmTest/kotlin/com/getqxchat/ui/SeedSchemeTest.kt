package com.getqxchat.ui

import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.SchemeTokens
import com.getqxchat.ui.theme.mcu.schemeRoles
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class SeedSchemeTest {
    @Test
    fun accentSeedsRebuildTheGeneratedSchemes() {
        for (accent in Accent.entries) {
            val table = when (accent) {
                Accent.Blue -> SchemeTokens.Blue
                Accent.Graphite -> SchemeTokens.Graphite
                Accent.Emerald -> SchemeTokens.Emerald
                Accent.Rose -> SchemeTokens.Rose
                Accent.Amber -> SchemeTokens.Amber
            }
            for (dark in 0..1) for ((i, level) in listOf(0.0, 0.5, 1.0).withIndex()) {
                val expected = table[dark][i].map { it.toInt() }.toIntArray()
                assertArrayEquals("$accent dark=$dark level=$level", expected, schemeRoles(accent.seed.toInt(), dark == 1, level))
            }
        }
    }

    // From material-color-utilities 0.4.0: DynamicScheme TONAL_SPOT (#b6309f, dark, 0.5, "2025") over the palettes of
    // (primary chroma <= 48, secondary 8, tertiary complement off violet), plus semantic().
    @Test
    fun randomSeedMatchesTheTypeScriptLibrary() {
        val expected = longArrayOf(
            0xFFFFADE6, 0xFF5F1952, 0xFFA85994, 0xFFFFFFFF, 0xFFD2C2CA, 0xFF3E3339, 0xFF7E7178, 0xFFFFFFFF,
            0xFFE9FFED, 0xFF3C5C48, 0xFFCFF4DA, 0xFF345440, 0xFFFF9DA8, 0xFF5F001C, 0xFFC44B5F, 0xFFFFFFFF,
            0xFF120D10, 0xFF120D10, 0xFF332930, 0xFFFFFFFF, 0xFFC5B4BD, 0xFF000000, 0xFF181116, 0xFF1F171C,
            0xFF261D22, 0xFF2D2329, 0xFF9E8F97, 0xFF7F7279, 0xFFFFF7F9, 0xFF3D363A, 0xFF843973, 0xFF000000,
            0xFF000000, 0xFFA7E66F, 0xFF0D2000, 0xFF214400, 0xFFFFFFFF, 0xFFFFC8B5, 0xFF380D00, 0xFF6E2200,
            0xFFFFFFFF,
        ).map { it.toInt() }.toIntArray()
        assertArrayEquals(expected, schemeRoles(0xFFB6309F.toInt(), true, 0.5))
    }
}
