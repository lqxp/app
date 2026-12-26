package com.getqxchat.ui.state

/** Where a face stands in a box: its centre, its diameter, and the width its name has. */
data class FacePlace(val x: Float, val y: Float, val d: Float, val name: Float)

/**
 * [m] faces in rows, the shorter row first; fewer when not even [least] is left for each: the last place then
 * says how many are not shown.
 */
fun faceRows(x0: Float, y0: Float, x1: Float, y1: Float, m: Int, scale: Float = 1f, most: Float = 124f, least: Float = 64f): List<FacePlace> {
    if (m <= 0) return emptyList()
    val w = x1 - x0
    val h = y1 - y0
    val label = 12 + 14.5f * scale * 1.35f
    var n = m
    var best: Triple<Float, Int, Int>?
    while (true) {
        best = null
        for (r in 1..n) {
            val cols = (n + r - 1) / r
            // The largest that fits; the bound comes after, so that few people still spread over the page.
            val d = minOf(w / cols - 14, h / r - label - 6)
            if (w / cols >= 78 * maxOf(1f, scale * .8f) && d > (best?.first ?: -1f) + 1) best = Triple(d, r, cols)
        }
        if (n == 1 || best != null && minOf(best.first, most) >= least) break
        n--
    }
    val (fits, rows, cols) = best ?: Triple((h - label).coerceIn(minOf(24f, most), most), 1, 1)
    val d = minOf(fits, most)
    val row = minOf(h / rows, d + label + 34)
    val top = y0 + (h - row * rows) / 2
    return (0 until rows).flatMap { j ->
        val here = n / rows + if (j >= rows - n % rows) 1 else 0
        val cell = if (here >= cols - 1) w / here else w / cols
        (0 until here).map { i -> FacePlace(x0 + w / 2 + (i - (here - 1) / 2f) * cell, top + row * j + (row - label) / 2, d, cell - 8) }
    }
}

/**
 * The places of [n] people in a box of dp: they depend on the box and on the number, on nothing else.
 * Our own face takes [corner] at the lower right: where it would cover somebody, both sides give way.
 * With [large] the first is the one who speaks; when nobody is known to speak all are alike.
 */
fun facePlaces(x0: Float, y0: Float, x1: Float, y1: Float, n: Int, large: Boolean, scale: Float = 1f, corner: Float = 0f): List<FacePlace> {
    val all = places(x0, y0, x1, y1, n, large, scale)
    val line = 16 * scale * 1.35f
    return if (corner == 0f || all.none { it.x + it.d / 2 > x1 - corner && it.y + it.d / 2 + line > y1 - corner - line }) all
    else places(x0 + corner, y0, x1 - corner, y1, n, large, scale)
}

private fun places(x0: Float, y0: Float, x1: Float, y1: Float, n: Int, large: Boolean, scale: Float): List<FacePlace> {
    val w = x1 - x0
    val h = y1 - y0
    val label = 12 + 16 * scale * 1.35f
    return when {
        n == 1 -> listOf(FacePlace(x0 + w / 2, y0 + (h - label) / 2, minOf(w * .62f, h - label - 30, 340f).coerceAtLeast(24f), w - 20))
        !large -> faceRows(x0, y0, x1, y1, n, scale, 220f)
        w < h * 1.15f -> {
            val d = minOf(w * .46f, h * .31f, 200f)
            listOf(FacePlace(x0 + w / 2, y0 + d / 2 + 14, d, w - 20)) + faceRows(x0, y0 + d + label + 24, x1, y1, n - 1, scale)
        }
        h < 420 -> {
            val d = minOf(h - label - 24, w * .3f)
            listOf(FacePlace(x0 + w * .21f, y0 + (h - label) / 2, d, w * .42f)) + faceRows(x0 + w * .44f, y0, x1, y1, n - 1, scale)
        }
        else -> {
            val under = n - 3
            val d = minOf(w * .28f, h * .42f, 350f)
            val b = if (under <= 0) 0f else minOf(130f, h * .27f)
            val upper = h - if (b > 0) b + label + 18 else 0f
            val cy = y0 + upper / 2 - label / 2 + 8
            val side = minOf(d * .72f, w * .2f)
            listOf(FacePlace(x0 + w / 2, cy, d, w * .34f), FacePlace(x0 + w * .18f, cy, side, w * .3f), FacePlace(x1 - w * .18f, cy, side, w * .3f)).take(n) +
                if (under > 0) faceRows(x0 + 20, y1 - b - label - 12, x1 - 20, y1, under, scale, b, 56f) else emptyList()
        }
    }
}
