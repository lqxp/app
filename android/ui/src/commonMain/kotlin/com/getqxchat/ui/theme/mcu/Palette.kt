/*
 * Copyright 2021 Google LLC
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

import kotlin.math.min

/** Tones of one hue and chroma. */
class TonalPalette internal constructor(val hue: Double, val chroma: Double) {
    fun tone(tone: Double): Int =
        if (tone == 99.0 && isYellowHue(hue)) averageArgb(tone(98.0), tone(100.0))
        else Hct.from(hue, chroma, tone).toInt()

    private fun averageArgb(argb1: Int, argb2: Int): Int {
        val red = jsRound((redFromArgb(argb1) + redFromArgb(argb2)) / 2.0).toInt()
        val green = jsRound((greenFromArgb(argb1) + greenFromArgb(argb2)) / 2.0).toInt()
        val blue = jsRound((blueFromArgb(argb1) + blueFromArgb(argb2)) / 2.0).toInt()
        return argbFromRgb(red, green, blue)
    }

    companion object {
        fun fromInt(argb: Int): TonalPalette {
            val hct = Hct.fromInt(argb)
            return TonalPalette(hct.hue, hct.chroma)
        }
    }
}

/** Blend.harmonize: rotates [designColor]'s hue up to 15 degrees toward [sourceColor]'s. */
internal fun harmonize(designColor: Int, sourceColor: Int): Int {
    val fromHct = Hct.fromInt(designColor)
    val toHct = Hct.fromInt(sourceColor)
    val rotationDegrees = min(differenceDegrees(fromHct.hue, toHct.hue) * 0.5, 15.0)
    val outputHue = sanitizeDegreesDouble(fromHct.hue + rotationDegrees * rotationDirection(fromHct.hue, toHct.hue))
    return Hct.from(outputHue, fromHct.chroma, fromHct.tone).toInt()
}
