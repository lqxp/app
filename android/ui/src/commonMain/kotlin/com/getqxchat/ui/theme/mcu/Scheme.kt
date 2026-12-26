/*
 * Copyright 2022-2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Ported to Kotlin from material-color-utilities 0.4.0 (TypeScript)
 */
package com.getqxchat.ui.theme.mcu

/**
 * ARGB of a SchemeTonalSpot (spec 2025, phone) for [seed], then success and warning harmonised toward the
 * seed, in the order of `com.getqxchat.ui.theme.Role`. [contrastLevel] is -1..1; the semantic colours use
 * the standard, medium (>= 0.5) or high (>= 1) tone set.
 */
fun schemeRoles(seed: Int, dark: Boolean, contrastLevel: Double): IntArray {
    val s = Scheme(Hct.fromInt(seed), dark, contrastLevel)
    val c = Colors
    val roles = listOf(
        c.primary, c.onPrimary, c.primaryContainer, c.onPrimaryContainer,
        c.secondary, c.onSecondary, c.secondaryContainer, c.onSecondaryContainer,
        c.tertiary, c.onTertiary, c.tertiaryContainer, c.onTertiaryContainer,
        c.error, c.onError, c.errorContainer, c.onErrorContainer,
        c.surface, c.surfaceDim, c.surfaceBright, c.onSurface, c.onSurfaceVariant,
        c.surfaceContainerLowest, c.surfaceContainerLow, c.surfaceContainer,
        c.surfaceContainerHigh, c.surfaceContainerHighest,
        c.outline, c.outlineVariant, c.inverseSurface, c.inverseOnSurface, c.inversePrimary,
        c.scrim, c.shadow,
    ).map { it.getArgb(s) }
    val level = if (contrastLevel >= 1.0) 2 else if (contrastLevel >= 0.5) 1 else 0
    val tones = (if (dark) SEMANTIC_TONES_DARK else SEMANTIC_TONES_LIGHT)[level]
    val semantic = listOf(SUCCESS, WARNING).flatMap { color ->
        val palette = TonalPalette.fromInt(harmonize(color, seed))
        tones.map { palette.tone(it) }
    }
    return (roles + semantic).toIntArray()
}

private const val SUCCESS = 0xFF1E8E3E.toInt()
private const val WARNING = 0xFFE37400.toInt()

// Tones of colour, on colour, container, on container; per contrast standard, medium, high.
private val SEMANTIC_TONES_LIGHT = listOf(
    listOf(40.0, 100.0, 90.0, 30.0), listOf(30.0, 100.0, 85.0, 15.0), listOf(20.0, 100.0, 70.0, 0.0),
)
private val SEMANTIC_TONES_DARK = listOf(
    listOf(80.0, 20.0, 30.0, 90.0), listOf(85.0, 10.0, 25.0, 100.0), listOf(90.0, 0.0, 20.0, 100.0),
)

/**
 * DynamicScheme with the SchemeTonalSpot roles (spec 2025, platform phone) over QxChat's own palettes:
 * primary keeps the seed's hue at chroma 48 at most, secondary is that hue at chroma 8, tertiary is the
 * complement at chroma 22, moved out of the violet band (stock TonalSpot turns a blue seed lavender).
 * Only hue and chroma of each palette are read.
 */
internal class Scheme(source: Hct, val isDark: Boolean, val contrastLevel: Double) {
    val primary = TonalPalette(source.hue, minOf(source.chroma, 48.0))
    val secondary = TonalPalette(source.hue, 8.0)
    val tertiary = TonalPalette(outOfViolet((source.hue + 180.0) % 360.0), 22.0)
    val neutral = TonalPalette(source.hue, 5.0)
    val error = TonalPalette(
        piecewiseHue(
            source.hue,
            doubleArrayOf(0.0, 3.0, 13.0, 23.0, 33.0, 43.0, 153.0, 273.0, 360.0),
            doubleArrayOf(12.0, 22.0, 32.0, 12.0, 22.0, 32.0, 22.0, 12.0),
        ),
        60.0,
    )
}

private const val VIOLET_FROM = 265.0
private const val VIOLET_TO = 335.0

/** A hue in the violet band moves 10 degrees past its nearer edge. */
internal fun outOfViolet(hue: Double): Double = when {
    hue < VIOLET_FROM || hue > VIOLET_TO -> hue
    hue - VIOLET_FROM < VIOLET_TO - hue -> VIOLET_FROM - 10.0
    else -> (VIOLET_TO + 10.0) % 360.0
}

private fun piecewiseHue(sourceHue: Double, hueBreakpoints: DoubleArray, hues: DoubleArray): Double {
    val size = minOf(hueBreakpoints.size - 1, hues.size)
    for (i in 0 until size) {
        if (sourceHue >= hueBreakpoints[i] && sourceHue < hueBreakpoints[i + 1]) return sanitizeDegreesDouble(hues[i])
    }
    return sourceHue
}

internal class ContrastCurve(val low: Double, val normal: Double, val medium: Double, val high: Double) {
    fun get(contrastLevel: Double): Double = when {
        contrastLevel <= -1.0 -> low
        contrastLevel < 0.0 -> lerp(low, normal, (contrastLevel - (-1)) / 1)
        contrastLevel < 0.5 -> lerp(normal, medium, (contrastLevel - 0) / 0.5)
        contrastLevel < 1.0 -> lerp(medium, high, (contrastLevel - 0.5) / 0.5)
        else -> high
    }
}

private fun curve(defaultContrast: Double): ContrastCurve = when (defaultContrast) {
    1.5 -> ContrastCurve(1.5, 1.5, 3.0, 5.5)
    3.0 -> ContrastCurve(3.0, 3.0, 4.5, 7.0)
    4.5 -> ContrastCurve(4.5, 4.5, 7.0, 11.0)
    6.0 -> ContrastCurve(6.0, 6.0, 7.0, 11.0)
    7.0 -> ContrastCurve(7.0, 7.0, 11.0, 21.0)
    9.0 -> ContrastCurve(9.0, 9.0, 11.0, 21.0)
    11.0 -> ContrastCurve(11.0, 11.0, 21.0, 21.0)
    21.0 -> ContrastCurve(21.0, 21.0, 21.0, 21.0)
    else -> ContrastCurve(defaultContrast, defaultContrast, 7.0, 21.0)
}

/**
 * DynamicColor with the 2025 colour calculation. [pairedContainer] stands for the only ToneDeltaPair
 * TonalSpot uses on phone: ToneDeltaPair(container, this, 5, 'relative_lighter', true, 'farther').
 */
internal class DynamicColor(
    val palette: (Scheme) -> TonalPalette,
    tone: ((Scheme) -> Double)? = null,
    val isBackground: Boolean = false,
    val chromaMultiplier: (Scheme) -> Double = { 1.0 },
    val background: ((Scheme) -> DynamicColor)? = null,
    val contrastCurve: (Scheme) -> ContrastCurve? = { null },
    val pairedContainer: (() -> DynamicColor)? = null,
) {
    val tone: (Scheme) -> Double = tone ?: { s -> background?.invoke(s)?.getTone(s) ?: 50.0 }

    fun getArgb(s: Scheme): Int {
        val palette = palette(s)
        return Hct.from(palette.hue, palette.chroma * chromaMultiplier(s), getTone(s)).toInt()
    }

    fun getTone(s: Scheme): Double {
        var answer = tone(s)
        pairedContainer?.let {
            val refTone = it().getTone(s)
            answer = if (s.isDark) clampDouble(refTone + 5, 100.0, answer) else clampDouble(0.0, refTone - 5, answer)
        }
        val bg = background?.invoke(s) ?: return answer
        val curve = contrastCurve(s) ?: return answer
        val bgTone = bg.getTone(s)
        val desiredRatio = curve.get(s.contrastLevel)
        if (Contrast.ratioOfTones(bgTone, answer) < desiredRatio || s.contrastLevel < 0) {
            answer = foregroundTone(bgTone, desiredRatio)
        }
        if (isBackground) answer = if (answer >= 57) clampDouble(65.0, 100.0, answer) else clampDouble(0.0, 49.0, answer)
        return answer
    }
}

private fun foregroundTone(bgTone: Double, ratio: Double): Double {
    val lighterTone = Contrast.lighterUnsafe(bgTone, ratio)
    val darkerTone = Contrast.darkerUnsafe(bgTone, ratio)
    val lighterRatio = Contrast.ratioOfTones(lighterTone, bgTone)
    val darkerRatio = Contrast.ratioOfTones(darkerTone, bgTone)
    return if (jsRound(bgTone) < 60.0) {
        val negligibleDifference = kotlin.math.abs(lighterRatio - darkerRatio) < 0.1 && lighterRatio < ratio && darkerRatio < ratio
        if (lighterRatio >= ratio || lighterRatio >= darkerRatio || negligibleDifference) lighterTone else darkerTone
    } else {
        if (darkerRatio >= ratio || darkerRatio >= lighterRatio) darkerTone else lighterTone
    }
}

private fun tMaxC(palette: TonalPalette, lowerBound: Double = 0.0, upperBound: Double = 100.0): Double =
    clampDouble(lowerBound, upperBound, findBestToneForChroma(palette.hue, palette.chroma, 100.0, true))

private fun tMinC(palette: TonalPalette, lowerBound: Double = 0.0, upperBound: Double = 100.0): Double =
    clampDouble(lowerBound, upperBound, findBestToneForChroma(palette.hue, palette.chroma, 0.0, false))

private fun findBestToneForChroma(hue: Double, chroma: Double, startTone: Double, byDecreasingTone: Boolean): Double {
    var tone = startTone
    var answer = tone
    var bestCandidate = Hct.from(hue, chroma, answer)
    while (bestCandidate.chroma < chroma) {
        if (tone < 0 || tone > 100) break
        tone += if (byDecreasingTone) -1.0 else 1.0
        val newCandidate = Hct.from(hue, chroma, tone)
        if (bestCandidate.chroma < newCandidate.chroma) {
            bestCandidate = newCandidate
            answer = tone
        }
    }
    return answer
}

/** ColorSpecDelegateImpl2025 restricted to Variant.TONAL_SPOT on phone. */
private object Colors {
    private val neutral: (Scheme) -> TonalPalette = { it.neutral }
    private val highestSurface: (Scheme) -> DynamicColor = { s -> if (s.isDark) surfaceBright else surfaceDim }
    private val containerCurve: (Scheme) -> ContrastCurve? = { s -> if (s.contrastLevel > 0) curve(1.5) else null }

    private fun lightSurfaceTone(s: Scheme, yellow: Double, other: Double) = if (isYellowHue(s.neutral.hue)) yellow else other

    val surface = DynamicColor(neutral, { s -> if (s.isDark) 4.0 else lightSurfaceTone(s, 99.0, 98.0) }, isBackground = true)
    val surfaceDim = DynamicColor(
        neutral, { s -> if (s.isDark) 4.0 else lightSurfaceTone(s, 90.0, 87.0) }, isBackground = true,
        chromaMultiplier = { s -> if (s.isDark) 1.0 else 1.7 },
    )
    val surfaceBright = DynamicColor(
        neutral, { s -> if (s.isDark) 18.0 else lightSurfaceTone(s, 99.0, 98.0) }, isBackground = true,
        chromaMultiplier = { s -> if (s.isDark) 1.7 else 1.0 },
    )
    val surfaceContainerLowest = DynamicColor(neutral, { s -> if (s.isDark) 0.0 else 100.0 }, isBackground = true)
    val surfaceContainerLow = DynamicColor(
        neutral, { s -> if (s.isDark) 6.0 else lightSurfaceTone(s, 98.0, 96.0) }, isBackground = true,
        chromaMultiplier = { 1.25 },
    )
    val surfaceContainer = DynamicColor(
        neutral, { s -> if (s.isDark) 9.0 else lightSurfaceTone(s, 96.0, 94.0) }, isBackground = true,
        chromaMultiplier = { 1.4 },
    )
    val surfaceContainerHigh = DynamicColor(
        neutral, { s -> if (s.isDark) 12.0 else lightSurfaceTone(s, 94.0, 92.0) }, isBackground = true,
        chromaMultiplier = { 1.5 },
    )
    val surfaceContainerHighest = DynamicColor(
        neutral, { s -> if (s.isDark) 15.0 else lightSurfaceTone(s, 92.0, 90.0) }, isBackground = true,
        chromaMultiplier = { 1.7 },
    )
    val onSurface = DynamicColor(
        neutral, chromaMultiplier = { 1.7 }, background = highestSurface,
        contrastCurve = { s -> if (s.isDark) curve(11.0) else curve(9.0) },
    )
    val onSurfaceVariant = DynamicColor(
        neutral, chromaMultiplier = { 1.7 }, background = highestSurface,
        contrastCurve = { s -> if (s.isDark) curve(6.0) else curve(4.5) },
    )
    val outline = DynamicColor(neutral, chromaMultiplier = { 1.7 }, background = highestSurface, contrastCurve = { curve(3.0) })
    val outlineVariant = DynamicColor(neutral, chromaMultiplier = { 1.7 }, background = highestSurface, contrastCurve = { curve(1.5) })
    val inverseSurface = DynamicColor(neutral, { s -> if (s.isDark) 98.0 else 4.0 }, isBackground = true)
    val inverseOnSurface = DynamicColor(neutral, background = { inverseSurface }, contrastCurve = { curve(7.0) })
    val scrim = DynamicColor(neutral, { 0.0 })
    val shadow = DynamicColor(neutral, { 0.0 })

    val primary = DynamicColor(
        { it.primary }, { s -> if (s.isDark) 80.0 else tMaxC(s.primary) }, isBackground = true,
        background = highestSurface, contrastCurve = { curve(4.5) }, pairedContainer = { primaryContainer },
    )
    val onPrimary = DynamicColor({ it.primary }, background = { primary }, contrastCurve = { curve(6.0) })
    val primaryContainer = DynamicColor(
        { it.primary }, { s -> if (s.isDark) tMinC(s.primary, 35.0, 93.0) else tMaxC(s.primary, 0.0, 90.0) },
        isBackground = true, background = highestSurface, contrastCurve = containerCurve,
    )
    val onPrimaryContainer = DynamicColor({ it.primary }, background = { primaryContainer }, contrastCurve = { curve(6.0) })
    val inversePrimary = DynamicColor(
        { it.primary }, { s -> tMaxC(s.primary) }, background = { inverseSurface }, contrastCurve = { curve(6.0) },
    )

    val secondary = DynamicColor(
        { it.secondary }, { s -> if (s.isDark) 80.0 else tMaxC(s.secondary) }, isBackground = true,
        background = highestSurface, contrastCurve = { curve(4.5) }, pairedContainer = { secondaryContainer },
    )
    val onSecondary = DynamicColor({ it.secondary }, background = { secondary }, contrastCurve = { curve(6.0) })
    val secondaryContainer = DynamicColor(
        { it.secondary }, { s -> if (s.isDark) 25.0 else 90.0 },
        isBackground = true, background = highestSurface, contrastCurve = containerCurve,
    )
    val onSecondaryContainer = DynamicColor({ it.secondary }, background = { secondaryContainer }, contrastCurve = { curve(6.0) })

    val tertiary = DynamicColor(
        { it.tertiary }, { s -> if (s.isDark) tMaxC(s.tertiary, 0.0, 98.0) else tMaxC(s.tertiary) }, isBackground = true,
        background = highestSurface, contrastCurve = { curve(4.5) }, pairedContainer = { tertiaryContainer },
    )
    val onTertiary = DynamicColor({ it.tertiary }, background = { tertiary }, contrastCurve = { curve(6.0) })
    val tertiaryContainer = DynamicColor(
        { it.tertiary }, { s -> tMaxC(s.tertiary, 0.0, if (s.isDark) 93.0 else 100.0) },
        isBackground = true, background = highestSurface, contrastCurve = containerCurve,
    )
    val onTertiaryContainer = DynamicColor({ it.tertiary }, background = { tertiaryContainer }, contrastCurve = { curve(6.0) })

    val error = DynamicColor(
        { it.error }, { s -> if (s.isDark) tMinC(s.error, 0.0, 98.0) else tMaxC(s.error) }, isBackground = true,
        background = highestSurface, contrastCurve = { curve(4.5) }, pairedContainer = { errorContainer },
    )
    val onError = DynamicColor({ it.error }, background = { error }, contrastCurve = { curve(6.0) })
    val errorContainer = DynamicColor(
        { it.error }, { s -> if (s.isDark) tMinC(s.error, 30.0, 93.0) else tMaxC(s.error, 0.0, 90.0) },
        isBackground = true, background = highestSurface, contrastCurve = containerCurve,
    )
    val onErrorContainer = DynamicColor({ it.error }, background = { errorContainer }, contrastCurve = { curve(4.5) })
}
