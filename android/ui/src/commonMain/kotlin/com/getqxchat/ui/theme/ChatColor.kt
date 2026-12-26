package com.getqxchat.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import com.getqxchat.ui.theme.mcu.contrastRatio
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// The colour of a chat: taken from its picture, held where the text on it always reads.
// The web computes the same values: chat-colors.json is checked on both sides.

/** Side of the reduced picture the colour is read from. */
const val CHAT_COLOUR_SIDE = 32

private const val HUES = 24

private fun linear(v: Int): Double = if (v <= 10) v / 3294.6 else ((v / 255.0 + 0.055) / 1.055).pow(2.4)

private val Linear = DoubleArray(256, ::linear)

internal class Lab(val l: Double, val a: Double, val b: Double)

internal fun lab(rgb: Int): Lab {
    val r = Linear[rgb shr 16 and 255]
    val g = Linear[rgb shr 8 and 255]
    val b = Linear[rgb and 255]
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    return Lab(
        0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
        1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
        0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
    )
}

private fun channel(v: Double): Int =
    (255 * (if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055).coerceIn(0.0, 1.0)).roundToInt()

private fun rgb(l: Double, a: Double, b: Double): Int {
    val x = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val y = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val z = (l - 0.0894841775 * a - 1.291485548 * b).pow(3)
    return (channel(4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z) shl 16) or
        (channel(-1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z) shl 8) or
        channel(-0.0041960863 * x - 0.7034186147 * y + 1.707614701 * z)
}

/** How far apart two colours look (OKLab); under 0.10 a line parts them. */
fun colourDistance(a: Color, b: Color): Double {
    val x = lab(a.toRgb())
    val y = lab(b.toRgb())
    return hypot(hypot(x.l - y.l, x.a - y.a), x.b - y.b)
}

private fun Color.toRgb() = ((red * 255).roundToInt() shl 16) or ((green * 255).roundToInt() shl 8) or (blue * 255).roundToInt()

/**
 * The colour of a picture from its [pixels] (ARGB, 32 x 32): the mean of the hue that holds the most
 * colour, if at least 6 % of the pixels have it, else the mean of all; null when all are transparent.
 */
fun pictureColour(pixels: IntArray): Int? {
    // Per hue: chroma, L, a, b, count.
    val hues = Array(HUES) { DoubleArray(5) }
    val all = DoubleArray(4)
    for (p in pixels) {
        if (p ushr 24 < 128) continue
        val c = lab(p)
        all[0] += c.l; all[1] += c.a; all[2] += c.b; all[3] += 1.0
        val chroma = hypot(c.a, c.b)
        if (chroma < 0.02 || c.l <= 0.12 || c.l >= 0.97) continue
        val turn = (atan2(c.b, c.a) / (2 * PI)).let { if (it < 0) it + 1 else it }
        val h = hues[(turn * HUES).toInt().coerceAtMost(HUES - 1)]
        h[0] += chroma; h[1] += c.l; h[2] += c.a; h[3] += c.b; h[4] += 1.0
    }
    if (all[3] == 0.0) return null
    val best = hues.maxBy { it[0] }
    if (best[4] > 0 && best[4] >= 0.06 * all[3]) return rgb(best[1] / best[4], best[2] / best[4], best[3] / best[4])
    return rgb(all[0] / all[3], all[1] / all[3], all[2] / all[3])
}

/** [colour] (RGB) as a surface that carries text: no violet, dark enough for white or light enough for black. */
fun sheetColour(colour: Int, dark: Boolean): Int {
    val c = lab(colour)
    val chroma = hypot(c.a, c.b)
    val degrees = (atan2(c.b, c.a) * 180 / PI).let { if (it < 0) it + 360 else it }
    var a = c.a
    var b = c.b
    if (degrees > 275 && degrees < 350) {
        val hue = (if (degrees < 312) 255 else 15) * PI / 180
        a = chroma * cos(hue)
        b = chroma * sin(hue)
    }
    val keep = if (chroma > 0) minOf(1.0, (if (dark) 0.12 else 0.07) / chroma) else 0.0
    return rgb(if (dark) c.l.coerceIn(0.34, 0.43) else 0.87, a * keep, b * keep)
}

/**
 * Ground and ink (ARGB) of a code on [colour]: a light tint and a near black of its hue, never
 * violet; white and black where the two would be under 7 to 1.
 */
fun qrColours(colour: Int): Pair<Int, Int> {
    val hue = lab(sheetColour(colour, dark = false)).let { atan2(it.b, it.a) }
    val chroma = lab(colour).let { minOf(hypot(it.a, it.b), 0.09) }
    fun tone(l: Double, c: Double) = 0xff000000.toInt() or rgb(l, c * cos(hue), c * sin(hue))
    val ground = tone(0.865, chroma)
    val ink = tone(0.22, minOf(chroma, 0.045))
    return if (contrastRatio(ground, ink) >= 7) ground to ink else -1 to 0xff000000.toInt()
}

private fun mix(a: Int, b: Int, part: Double): Int {
    fun one(shift: Int) = ((a shr shift and 255) * part + (b shr shift and 255) * (1 - part)).roundToInt() shl shift
    return one(16) or one(8) or one(0)
}

/** A coloured surface and what is written on it: [ink] for names, [quiet] for the rest, [hollow] for what is set into it. */
@Immutable
data class Sheet(val colour: Color, val ink: Color, val quiet: Color, val hollow: Color)

fun sheetOf(colour: Int, dark: Boolean): Sheet {
    val sheet = sheetColour(colour, dark)
    val ink = if (dark) 0xffffff else 0
    return Sheet(
        opaque(sheet), opaque(ink), opaque(mix(ink, sheet, if (dark) 0.82 else 0.74)),
        opaque(if (dark) mix(0, sheet, 0.26) else mix(0xffffff, sheet, 0.55)),
    )
}

/** [part] percent of the ink, and more where that would not be read: 4.5 to 1. */
private fun quietOn(ink: Int, sheet: Int, part: Int): Int =
    (part..100).asSequence().map { mix(ink, sheet, it / 100.0) }.firstOrNull { contrastRatio(opaque(it).toArgb(), opaque(sheet).toArgb()) >= 4.5 } ?: ink

/** Any [colour] of the theme with [ink] on it, as a sheet of the same family. */
fun surfaceSheet(colour: Color, ink: Color, dark: Boolean): Sheet {
    val sheet = colour.toRgb()
    return Sheet(
        opaque(sheet), opaque(ink.toRgb()), opaque(quietOn(ink.toRgb(), sheet, if (dark) 82 else 74)),
        opaque(if (dark) mix(0, sheet, 0.26) else mix(0xffffff, sheet, 0.55)),
    )
}

private fun opaque(rgb: Int) = Color(0xff000000.toInt() or rgb)

/** amber, blue, green, olive, rose, slate, teal, copper: the web's order. */
private val AvatarColours = intArrayOf(0x653e00, 0x0b497c, 0x255023, 0x4e4807, 0x763037, 0x3b4950, 0x00504b, 0x733510)

/** The colour of someone without a picture, from their name; the same one as on the web. */
fun nameColour(name: String): Int {
    var hash = 0u
    var i = 0
    while (i < name.length) {
        val c = name[i++]
        val code = if (c.isHighSurrogate() && i < name.length && name[i].isLowSurrogate()) {
            0x10000 + ((c.code - 0xd800) shl 10) + (name[i++].code - 0xdc00)
        } else {
            c.code
        }
        hash = hash * 31u + code.toUInt()
    }
    return AvatarColours[(hash % AvatarColours.size.toUInt()).toInt()]
}

/** [pixels] of a [width] x [height] picture reduced to 32 x 32, each the mean of the ones it covers. */
internal fun reduced(pixels: IntArray, width: Int, height: Int): IntArray = IntArray(CHAT_COLOUR_SIDE * CHAT_COLOUR_SIDE) { i ->
    val x0 = i % CHAT_COLOUR_SIDE * width / CHAT_COLOUR_SIDE
    val y0 = i / CHAT_COLOUR_SIDE * height / CHAT_COLOUR_SIDE
    val x1 = maxOf(x0 + 1, (i % CHAT_COLOUR_SIDE + 1) * width / CHAT_COLOUR_SIDE)
    val y1 = maxOf(y0 + 1, (i / CHAT_COLOUR_SIDE + 1) * height / CHAT_COLOUR_SIDE)
    var r = 0; var g = 0; var b = 0; var shown = 0
    for (y in y0 until y1) for (x in x0 until x1) {
        val p = pixels[y * width + x]
        if (p ushr 24 < 128) continue
        shown++
        r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
    }
    // Mostly transparent: nothing there.
    if (shown * 2 < (x1 - x0) * (y1 - y0)) 0 else 0xff000000.toInt() or (r / shown shl 16) or (g / shown shl 8) or (b / shown)
}

/** A picture ready to be drawn, and its colour; made once, away from the screen's thread. */
@Immutable
class Picture(val image: ImageBitmap) {
    val colour: Int? = IntArray(image.width * image.height).let { image.readPixels(it); pictureColour(reduced(it, image.width, image.height)) }
}

/** The surface of a chat named [name]: the colour [chosen] by hand, else its [picture]'s, else its name's. */
fun chatSheet(name: String, picture: Picture?, chosen: Int?, dark: Boolean): Sheet = sheetOf(chosen ?: picture?.colour ?: nameColour(name), dark)

/** Whether the theme drawn is a dark one. */
val MaterialTheme.isDark: Boolean
    @Composable @ReadOnlyComposable get() = colorScheme.surface.luminance() < 0.5f

/** The strongest contrast on the theme: white on dark, black on light. */
val MaterialTheme.fullInk: Color
    @Composable @ReadOnlyComposable get() = if (isDark) Color.White else Color.Black
