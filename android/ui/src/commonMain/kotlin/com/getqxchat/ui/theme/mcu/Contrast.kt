/*
 * Copyright 2022 Google LLC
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

import kotlin.math.abs

/** WCAG contrast ratio of two ARGB colours, 1..21. */
fun contrastRatio(a: Int, b: Int): Double = Contrast.ratioOfYs(yFromArgb(a), yFromArgb(b))

object Contrast {
    fun ratioOfTones(toneA: Double, toneB: Double): Double =
        ratioOfYs(yFromLstar(clampDouble(0.0, 100.0, toneA)), yFromLstar(clampDouble(0.0, 100.0, toneB)))

    internal fun ratioOfYs(y1: Double, y2: Double): Double {
        val lighter = if (y1 > y2) y1 else y2
        val darker = if (lighter == y2) y1 else y2
        return (lighter + 5.0) / (darker + 5.0)
    }

    /** Tone at least [ratio] lighter than [tone], or -1 if none exists. */
    fun lighter(tone: Double, ratio: Double): Double {
        if (tone < 0.0 || tone > 100.0) return -1.0
        val darkY = yFromLstar(tone)
        val lightY = ratio * (darkY + 5.0) - 5.0
        val realContrast = ratioOfYs(lightY, darkY)
        val delta = abs(realContrast - ratio)
        if (realContrast < ratio && delta > 0.04) return -1.0
        val returnValue = lstarFromY(lightY) + 0.4
        return if (returnValue < 0 || returnValue > 100) -1.0 else returnValue
    }

    /** Tone at least [ratio] darker than [tone], or -1 if none exists. */
    fun darker(tone: Double, ratio: Double): Double {
        if (tone < 0.0 || tone > 100.0) return -1.0
        val lightY = yFromLstar(tone)
        val darkY = ((lightY + 5.0) / ratio) - 5.0
        val realContrast = ratioOfYs(lightY, darkY)
        val delta = abs(realContrast - ratio)
        if (realContrast < ratio && delta > 0.04) return -1.0
        val returnValue = lstarFromY(darkY) - 0.4
        return if (returnValue < 0 || returnValue > 100) -1.0 else returnValue
    }

    fun lighterUnsafe(tone: Double, ratio: Double): Double = lighter(tone, ratio).let { if (it < 0.0) 100.0 else it }

    fun darkerUnsafe(tone: Double, ratio: Double): Double = darker(tone, ratio).let { if (it < 0.0) 0.0 else it }
}
