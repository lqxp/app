package com.getqxchat.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.MotionTokens
import com.getqxchat.ui.theme.QxMotionScheme
import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.extraColors
import com.getqxchat.ui.theme.colorScheme
import com.getqxchat.ui.theme.typography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokensTest {
    @Test
    fun motionSchemeIsMaterialsExpressiveScheme() {
        val ours = QxMotionScheme
        val material = MotionScheme.expressive()
        assertEquals(material.defaultSpatialSpec<Float>(), ours.defaultSpatialSpec<Float>())
        assertEquals(material.fastSpatialSpec<Float>(), ours.fastSpatialSpec<Float>())
        assertEquals(material.slowSpatialSpec<Float>(), ours.slowSpatialSpec<Float>())
        assertEquals(material.defaultEffectsSpec<Float>(), ours.defaultEffectsSpec<Float>())
        assertEquals(material.fastEffectsSpec<Float>(), ours.fastEffectsSpec<Float>())
        assertEquals(material.slowEffectsSpec<Float>(), ours.slowEffectsSpec<Float>())
        val standard = MotionScheme.standard()
        assertEquals(standard.defaultSpatialSpec<Float>(), MotionTokens.StandardDefaultSpatial.spec<Float>())
        assertEquals(standard.fastSpatialSpec<Float>(), MotionTokens.StandardFastSpatial.spec<Float>())
        assertEquals(standard.slowSpatialSpec<Float>(), MotionTokens.StandardSlowSpatial.spec<Float>())
    }

    @Test
    fun effectsSpringsNeverOvershoot() {
        for (spec in listOf(QxMotionScheme.defaultEffectsSpec<Float>(), QxMotionScheme.fastEffectsSpec(), QxMotionScheme.slowEffectsSpec())) {
            assertEquals(1f, (spec as SpringSpec<Float>).dampingRatio)
        }
        assertTrue((QxMotionScheme.fastSpatialSpec<Float>() as SpringSpec<Float>).dampingRatio < 1f)
    }

    @Test
    fun cornerScaleMatchesTheVerifiedValues() {
        val scale = listOf(
            CornerTokens.None, CornerTokens.ExtraSmall, CornerTokens.Small, CornerTokens.Medium, CornerTokens.Large,
            CornerTokens.LargeIncreased, CornerTokens.ExtraLarge, CornerTokens.ExtraLargeIncreased, CornerTokens.ExtraExtraLarge,
        )
        assertEquals(listOf(0, 4, 8, 12, 16, 20, 28, 32, 48).map { it.dp }, scale)
    }

    @Test
    fun typeScaleUsesTheSnProWeightsOfTheSpec() {
        val t = typography(FontFamily.Default)
        assertEquals(57.sp, t.displayLarge.fontSize)
        assertEquals(64.sp, t.displayLarge.lineHeight)
        assertEquals(FontWeight(411), t.displayLarge.fontWeight)
        assertEquals(FontWeight(467), t.bodyLarge.fontWeight)
        assertEquals(FontWeight(550), t.bodyLargeEmphasized.fontWeight)
        assertEquals(FontWeight(550), t.titleMedium.fontWeight)
        assertEquals(FontWeight(631), t.titleMediumEmphasized.fontWeight)
        assertEquals(FontWeight(631), t.labelSmallEmphasized.fontWeight)
        assertEquals(FontWeight(550), t.headlineSmallEmphasized.fontWeight)
        assertEquals(0.15.sp, t.bodyLarge.letterSpacing)
        assertEquals(0.sp, t.headlineMedium.letterSpacing)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return hi / lo
    }

    private fun textPairs(c: ColorScheme) = mapOf(
        "onPrimary/primary" to (c.onPrimary to c.primary),
        "onPrimaryContainer/primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
        "onSecondaryContainer/secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
        "onTertiaryContainer/tertiaryContainer" to (c.onTertiaryContainer to c.tertiaryContainer),
        "onErrorContainer/errorContainer" to (c.onErrorContainer to c.errorContainer),
        "onSurface/surface" to (c.onSurface to c.surface),
        "onSurface/surfaceContainerHigh" to (c.onSurface to c.surfaceContainerHigh),
        "onSurfaceVariant/surface" to (c.onSurfaceVariant to c.surface),
        "error/surface" to (c.error to c.surface),
        "primary/surface" to (c.primary to c.surface),
    )

    /** WCAG 2.2 SC 1.4.3: 4.5:1 for text, in both themes and every contrast level; 7:1 at high contrast. */
    @Test
    fun textRolesMeetWcagContrast() {
        for (accent in Accent.entries) for (dark in listOf(false, true)) for (level in Contrast.entries) {
            val minimum = if (level == Contrast.High) 7.0 else 4.5
            val extra = extraColors(dark, level, accent)
            val pairs = textPairs(colorScheme(dark, level, accent)) + mapOf(
                "onSuccessContainer/successContainer" to (extra.onSuccessContainer to extra.successContainer),
                "onWarningContainer/warningContainer" to (extra.onWarningContainer to extra.warningContainer),
            )
            for ((name, pair) in pairs) {
                val ratio = contrast(pair.first, pair.second)
                assertTrue("$name $accent dark=$dark $level: $ratio", ratio >= minimum)
            }
        }
    }

    @Test
    fun schemesComeFromTheSeed() {
        assertEquals(0xFF2090EAL, Accent.Blue.seed)
        val light = colorScheme(false, Contrast.Standard)
        assertNotEquals(light.primary, colorScheme(true, Contrast.Standard).primary)
        assertNotEquals(light.primary, colorScheme(false, Contrast.High).primary)
        // Tonal spot keeps the seed's hue: blue dominates the primary role.
        assertTrue(light.primary.blue > light.primary.red)
    }

    @Test
    fun everyLanguageHasEveryString() {
        val all = mapOf("en" to English, "fr" to French, "es" to Spanish, "ru" to Russian, "pl" to Polish)
        for ((lang, s) in all) {
            val texts = Strings::class.java.declaredFields.filter { it.type == String::class.java }.map { f ->
                f.isAccessible = true
                f.get(s) as String
            }
            assertTrue(lang, texts.size > 50)
            assertTrue("$lang has a blank string", texts.none { it.isBlank() })
            assertTrue(lang, Problem.entries.all { s.problem(it).isNotBlank() })
            assertTrue(lang, s.provingWork(42).contains("42"))
            assertTrue(lang, s.codeExpires(9, 5).contains("9:05"))
        }
        // A translated language does not fall back to English text.
        for (s in listOf(French, Spanish, Russian, Polish)) assertNotEquals(English.tagline, s.tagline)
        assertEquals(French, Strings.forLanguage("fr-CA"))
        assertEquals(Polish, Strings.forLanguage("pl-PL"))
        assertEquals(English, Strings.forLanguage("de"))
    }
}
