package com.getqxchat.ui.screens

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import com.getqxchat.ui.theme.MotionTokens
import com.getqxchat.ui.theme.QxReducedMotionScheme
import com.getqxchat.ui.theme.SpringToken
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The logo is the cube at rest: the cube shows only while something loads,
 * is locked or opens, and always ends as the logo or as the chat list.
 */
internal enum class CubeLook { Logo, Loading, Locked, Wrong, Waiting }

// ---- Motion: values that travel in time, all on one clock ----

/** How far a value has gone after `t` seconds, 0 to 1; there from [length] on. */
internal abstract class Ease(val length: Float) {
    abstract fun at(t: Float): Float
}

/** A spring of the design tokens; its length is where less than 1/10 000 is left. */
internal class SpringEase(token: SpringToken) : Ease(9.2f / (token.damping * sqrt(token.stiffness))) {
    private val decay = token.damping * sqrt(token.stiffness)
    private val turn = sqrt(token.stiffness) * sqrt(1 - token.damping * token.damping)
    override fun at(t: Float): Float = if (t <= 0f) 0f else 1 - exp(-decay * t) * (cos(turn * t) + decay / turn * sin(turn * t))
}

private class SwingEase(seconds: Float) : Ease(seconds) {
    override fun at(t: Float) = swing(t / length)
}

private class LinearEase(seconds: Float) : Ease(seconds) {
    override fun at(t: Float) = (t / length).coerceIn(0f, 1f)
}

/** Quick, then slower to the end. */
private class SettleEase(seconds: Float) : Ease(seconds) {
    override fun at(t: Float): Float = (1 - (t / length).coerceIn(0f, 1f)).let { 1 - it * it * it }
}

private val SlowSpatial = SpringEase(MotionTokens.ExpressiveSlowSpatial)
internal val DefaultSpatial = SpringEase(MotionTokens.ExpressiveDefaultSpatial)
private val FastSpatial = SpringEase(MotionTokens.ExpressiveFastSpatial)

private fun swing(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return if (t < 0.5f) 4 * t * t * t else 1 - 4 * (1 - t) * (1 - t) * (1 - t)
}

private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

/** One value on its way to [to]; its time starts at the first frame drawn after it was sent. */
private class Track(first: Float) {
    private var from = first
    var to = first
        private set
    private var ease: Ease = DefaultSpatial
    private var wait = 0f
    private var start = Double.NaN
    private var going = false

    fun at(now: Double): Float {
        if (!going) return to
        if (start.isNaN()) return from
        val t = (now - start).toFloat() - wait
        return if (t <= 0f) from else if (t >= ease.length) to else lerp(from, to, ease.at(t))
    }

    fun send(target: Float, how: Ease, now: Double, after: Float = 0f) {
        from = at(now); to = target; ease = how; wait = after; start = Double.NaN; going = true
    }

    fun set(value: Float) {
        from = value; to = value; going = false
    }

    /** The place it goes to moved with the layout: same journey, new end. */
    fun aim(value: Float) {
        to = value
    }

    /** True while it still travels at [now]. */
    fun step(now: Double): Boolean {
        if (!going) return false
        if (start.isNaN()) start = now
        if ((now - start).toFloat() - wait >= ease.length) going = false
        return going
    }
}

/** Where a page wants the cube or the logo, in pixels of the stage. */
internal class CubeSpotPlace {
    var x = 0f
    var y = 0f
    var size = 0f
    /** The cube stands alone in the middle of the window: it never travels from there over the next page. */
    var alone = false
}

/** The one cube of the window: pages say what it shows and where, it travels between them. */
internal class CubeStage {
    private val x = Track(0f)
    private val y = Track(0f)
    private val unit = Track(0f)
    private val yaw = Track(YAW)
    private val mix = Track(0f)
    private val flat = Track(1f)
    private val logo = Track(1f)
    private val red = Track(0f)
    private val dim = Track(0f)
    private val seen = Track(0f)
    private val turns = Array(7) { Track(0f) }
    private val all = listOf(x, y, unit, yaw, mix, flat, logo, red, dim, seen) + turns
    private val cube = CubeDrawing()

    /** Reduced motion: no turning and no travel, only fades. */
    var still = false
    var look: CubeLook? = null
        private set
    /** Nothing was ever drawn: the app is starting. */
    var fresh = true
        private set
    var coordinates: LayoutCoordinates? = null
    private var holder: CubeSpotPlace? = null
    private var journey = false
    /** The last place claimed was [CubeSpotPlace.alone]; kept after it is released. */
    private var alone = false
    private var now = 0.0
    private var resting = true
    private var nextTurn = Double.NaN
    private var turned = 0
    private var kick = Double.NaN

    /** Each change starts the clock again; it stops by itself at rest. */
    var wakes by mutableIntStateOf(0)
        private set
    private var frame by mutableLongStateOf(0L)
    val looping get() = !nextTurn.isNaN()

    fun claim(place: CubeSpotPlace, wanted: CubeLook) {
        if (holder === place && look == wanted) return
        // From the middle of the window it does not travel over the page that follows: it is gone, and there.
        val leaves = alone && !place.alone
        alone = place.alone
        if (leaves) unit.set(0f)
        val before = look.takeIf { !leaves && (holder != null || seen.at(now) > 0.01f) }
        val moved = holder !== place
        holder = place
        look = wanted
        show(wanted, before)
        if (moved) {
            journey = before != null && !still
            if (place.size > 0f) go(place)
        }
        wakes++
    }

    fun release(place: CubeSpotPlace) {
        if (holder !== place) return
        holder = null
        nextTurn = Double.NaN
        kick = Double.NaN
        seen.send(0f, LinearEase(0.16f), now)
        wakes++
    }

    /** The layout moved [place]: a travelling cube changes its end, a resting one stays with its page. */
    fun placed(place: CubeSpotPlace) {
        if (holder !== place) return
        if (fresh || journey || unit.to == 0f) {
            go(place)
        } else {
            x.aim(place.x)
            y.aim(place.y)
            unit.aim(unitOf(place))
        }
        wakes++
    }

    private fun unitOf(place: CubeSpotPlace) = place.size / if (look == CubeLook.Logo) LOGO_UNITS else CUBE_UNITS

    private fun go(place: CubeSpotPlace) {
        val size = unitOf(place)
        if (journey) {
            // A cube solves itself where it stands, then leaves as a flat face.
            val after = if (look == CubeLook.Logo && flat.at(now) < 1f) 0.32f else 0f
            x.send(place.x, SlowSpatial, now, after)
            y.send(place.y, SlowSpatial, now, after)
            unit.send(size, SlowSpatial, now, after)
        } else {
            x.set(place.x)
            y.set(place.y)
            if (fresh && look == CubeLook.Loading && !still) {
                unit.set(size * 0.55f)
                unit.send(size, SlowSpatial, now)
            } else {
                unit.set(size)
            }
        }
        journey = false
        fresh = false
    }

    private fun show(wanted: CubeLook, before: CubeLook?) {
        val snap = still || before == null
        fun Track.to(value: Float, how: Ease, after: Float = 0f) = if (snap) set(value) else send(value, how, now, after)
        val same = (before == CubeLook.Logo) == (wanted == CubeLook.Logo)
        if (before == null || still && !same) {
            seen.set(0f)
            seen.send(1f, LinearEase(if (fresh) 0.05f else 0.2f), now)
        } else {
            seen.set(1f)
        }
        nextTurn = Double.NaN
        kick = Double.NaN
        red.send(if (wanted == CubeLook.Wrong) 1f else 0f, LinearEase(0.12f), now)
        dim.send(if (wanted == CubeLook.Waiting) 1f else 0f, LinearEase(0.3f), now)
        if (wanted == CubeLook.Logo) {
            for (t in turns) t.to(0f, SwingEase(0.12f))
            mix.to(0f, LinearEase(0.4f))
            flat.to(1f, SwingEase(0.35f), 0.2f)
            logo.to(1f, SwingEase(0.25f), if (before == CubeLook.Logo) 0f else 0.58f)
            return
        }
        logo.to(0f, SwingEase(0.16f))
        flat.to(0f, SwingEase(0.35f), 0.1f)
        when (wanted) {
            CubeLook.Loading -> {
                if (fresh && !still) {
                    yaw.set(1.5f)
                    yaw.send(YAW, SettleEase(1.5f), now)
                }
                if (still) mix.set(0f) else mix.to(3f, LinearEase(0.6f), 0.25f)
                turned = 0
                nextTurn = now + if (snap) 0.3 else 0.8
            }
            CubeLook.Wrong -> if (still || before == null) mix.set(3f) else {
                // The lock gives a little, then springs back.
                mix.send(2.55f, SwingEase(0.16f), now)
                kick = now + 0.18
            }
            else -> {
                mix.to(3f, LinearEase(0.6f))
                if (wanted == CubeLook.Locked) for (t in turns) t.to(0f, SwingEase(0.25f))
            }
        }
    }

    /** One layer turns for the [n]th digit or letter typed: something was typed, never what. */
    fun type(n: Int) {
        if (still || n < 1) return
        val t = turns[ORDER[(n - 1) % 7]]
        t.send(t.to.roundToInt() + if (n % 2 == 0) -1f else 1f, DefaultSpatial, now)
        wakes++
    }

    /** Moves everything to [nanos]; false once nothing moves any more. */
    fun step(nanos: Long): Boolean {
        val time = nanos / 1e9
        if (resting) {
            // No frame was drawn since: what waits counts from this one.
            nextTurn += time - now
            kick += time - now
        }
        now = time
        if (now >= kick) {
            kick = Double.NaN
            mix.send(3f, FastSpatial, now)
        }
        if (now >= nextTurn) {
            if (still) {
                dim.send(if (turned % 2 == 0) 0.7f else 0f, SwingEase(0.6f), now)
                nextTurn = now + 0.7
            } else {
                turns[ORDER[turned % 7]].send((((turned / 7) and 1) xor 1).toFloat(), DefaultSpatial, now)
                nextTurn = now + 0.13
            }
            turned++
        }
        var moving = !kick.isNaN()
        for (i in all.indices) if (all[i].step(now)) moving = true
        frame = nanos
        resting = !moving && !looping
        return moving
    }

    val alpha: Float get() = if (frame >= 0) seen.at(now) else 0f

    fun DrawScope.draw() {
        // Reading the frame is what draws again at the next one.
        val u = if (frame >= 0) unit.at(now) else 0f
        if (u <= 0f || seen.at(now) <= 0f) return
        val asLogo = logo.at(now)
        if (asLogo > 0f) return with(cube) { face(x.at(now), y.at(now), u * FLAT, asLogo) }
        val f = flat.at(now)
        for (i in 0 until 7) cube.twist[i] = turns[i].at(now)
        with(cube) {
            cube(
                x.at(now), y.at(now), u * lerp(1f, FLAT, f), yaw.at(now) * (1 - f), PITCH * (1 - f), ROLL * (1 - f), lerp(26f, 200f, f),
                mix.at(now), red.at(now), dim.at(now),
            )
        }
    }

    private companion object {
        const val YAW = 0.45f
        const val PITCH = 0.5f
        const val ROLL = 0.08f
        /** The flat face is drawn a little smaller: it comes no nearer. */
        const val FLAT = 0.86f
        const val LOGO_UNITS = 7 * FLAT
        /** The cube, turned as it stands, fits a square of this many cells. */
        const val CUBE_UNITS = 10.4f
        /** The layer that turns for each thing typed, far from the last one. */
        val ORDER = intArrayOf(3, 0, 5, 1, 6, 2, 4)
    }
}

// ---- Drawing ----

private const val FRONT = 0
private const val TOP = 1
private const val SIDE = 2
private const val PAPER = 3
private const val GROUND = 4

private val Blue = intArrayOf(0x2090EA, 0x7CBCFF, 0x0D5A99, 0xF7F9FF, 0x0A2A47)
private val Red = intArrayOf(0xD9524D, 0xFA8A85, 0x871F21, 0xFFF1F0, 0x3D0D0E)
private val Grey = intArrayOf(0x4A5665, 0x6D7A8A, 0x2F3842, 0xAEB8C4, 0x191E25)
private const val LOGO_BLUE = 0x1C71D8

/** The logo's bubble on the 7 x 7 cells of the front. */
private val Bubble = arrayOf(".......", ".#####.", ".#####.", ".#####.", ".#####.", "..#....", ".......")
/** How each layer turns in the three moves that mix the cube, and around which axis. */
private val Turns = arrayOf(floatArrayOf(1f, -1f, 1f, 0f, -1f, 1f, -1f), floatArrayOf(-1f, 1f, 1f, -1f, 0f, 1f, -1f), floatArrayOf(1f, -1f, 0f, 1f, 1f, -1f, 1f))
private val Axis = intArrayOf(1, 0, 2)
private const val CELLS = 218 // 7³ less the 5³ inside
private const val HALF_PI = (PI / 2).toFloat()

/** The two shapes of the logo's bubble, in its 16 x 16 drawing. */
internal const val BUBBLE_PATH =
    "M5.939 0C2.666 0 0.009 1.987 0.009 4.438c0 2.236 2.215 4.082 5.092 4.387L3.88 11.26l4.249-2.7C10.318 7.906 12 6.309 12 4.438 12 1.988 9.213 0 5.939 0Z" +
        "M15.947 8.89c0-1.124-1.062-2.288-2.289-2.868-.344 1.95-1.924 3.745-4.417 4.447l-1.187.642c.454.34 1.01.611 1.634.788l3.638 1.971-1.303-1.776c2.217-.225 3.924-1.571 3.924-3.204Z"

private fun between(a: Int, b: Int, k: Float): Int = part(a, b, k, 16) or part(a, b, k, 8) or part(a, b, k, 0)

private fun part(a: Int, b: Int, k: Float, shift: Int): Int =
    lerp((a shr shift and 0xFF).toFloat(), (b shr shift and 0xFF).toFloat(), k).roundToInt().coerceIn(0, 255) shl shift

/** One ink of the cube: blue to red by way of grey, so never violet; [dim] greys it. */
internal fun cubeInk(part: Int, red: Float, dim: Float): Int {
    val lit = if (red < 0.5f) between(Blue[part], Grey[part], red * 2) else between(Grey[part], Red[part], red * 2 - 1)
    return between(lit, Grey[part], dim)
}

private fun Int.ink() = Color(0xFF000000.toInt() or this)

/** The cube and its flat face. Everything a frame needs is here already: drawing makes no object. */
private class CubeDrawing {
    val twist = FloatArray(7)
    private val home = IntArray(CELLS * 3)
    /** Of each cell: its centre, then its three directions, as the eye sees them. */
    private val seen = FloatArray(CELLS * 12)
    private val cell = FloatArray(12)
    private val sine = Array(4) { FloatArray(7) }
    private val cosine = Array(4) { FloatArray(7) }
    private val order = IntArray(CELLS) { it }
    private val quadX = FloatArray(4)
    private val quadY = FloatArray(4)
    private val paths = Array(5) { Path() }
    private val inks = IntArray(5)
    private val clip = Path()

    /** The logo's bubble in a square of side 1. */
    private val bubble = PathParser().parsePathString(BUBBLE_PATH).toPath().apply {
        transform(Matrix().apply {
            scale(1 / 23.36f, 1 / 23.36f)
            translate(3.68f + 16f, 3.68f + 1f)
            scale(-1f, 1f)
        })
    }

    init {
        var n = 0
        for (x in -3..3) for (y in -3..3) for (z in -3..3) if (max(abs(x), max(abs(y), abs(z))) == 3) {
            home[n++] = x
            home[n++] = y
            home[n++] = z
        }
    }

    private fun turn(move: Int, axis: Int) {
        val layer = (cell[axis].roundToInt() + 3).coerceIn(0, 6)
        val s = sine[move][layer]
        val c = cosine[move][layer]
        if (s == 0f && c == 1f) return
        val a = (axis + 1) % 3
        val b = (axis + 2) % 3
        for (v in 0 until 12 step 3) {
            val x = cell[v + a]
            val y = cell[v + b]
            cell[v + a] = x * c - y * s
            cell[v + b] = x * s + y * c
        }
    }

    fun DrawScope.cube(x: Float, y: Float, unit: Float, yaw: Float, pitch: Float, roll: Float, far: Float, mix: Float, red: Float, dim: Float) {
        for (i in inks.indices) inks[i] = cubeInk(i, red.coerceIn(0f, 1f), dim.coerceIn(0f, 1f))
        // While a layer is between two places, the inside of the cube shows.
        var loose = false
        for (move in 0..3) {
            val done = if (move < 3) swing(mix - move) else 0f
            if (done > 0f && done < 1f) loose = true
            for (layer in 0 until 7) {
                var quarter = if (move < 3) Turns[move][layer] * done else twist[layer]
                if (move == 3) {
                    val whole = quarter.roundToInt().toFloat()
                    if (abs(quarter - whole) < 0.004f) quarter = whole else loose = true
                }
                sine[move][layer] = if (quarter == 0f) 0f else sin(quarter * HALF_PI)
                cosine[move][layer] = if (quarter == 0f) 1f else cos(quarter * HALF_PI)
            }
        }
        place(yaw, pitch, roll)
        if (loose) farthestFirst()
        for (p in paths) p.rewind()
        for (i in 0 until CELLS) {
            val one = order[i]
            for (axis in 0..2) for (side in -1..1 step 2) {
                val outer = home[one * 3 + axis] == 3 * side
                if (!outer && !loose) continue
                quad(one * 12, axis, side, 0.505f, 0.5f, x, y, unit, far)
                val facing = (quadX[1] - quadX[0]) * (quadY[2] - quadY[0]) - (quadY[1] - quadY[0]) * (quadX[2] - quadX[0])
                if (facing * side >= 0) continue
                val ground = paths[GROUND]
                ground.moveTo(quadX[0], quadY[0])
                for (k in 1..3) ground.lineTo(quadX[k], quadY[k])
                ground.close()
                if (loose) flush(GROUND)
                if (!outer) continue
                val ink = when {
                    axis == 0 -> SIDE
                    axis == 1 -> TOP
                    side < 0 && Bubble[home[one * 3 + 1] + 3][home[one * 3] + 3] == '#' -> PAPER
                    else -> FRONT
                }
                quad(one * 12, axis, side, 0.45f, 0.52f, x, y, unit, far)
                rounded(paths[ink])
                if (loose) flush(ink)
            }
        }
        // At rest no face covers another: five shapes draw it all.
        if (!loose) {
            flush(GROUND)
            for (ink in FRONT..PAPER) flush(ink)
        }
    }

    /** Turns every cell as its layers are, then as the cube stands. */
    private fun place(yaw: Float, pitch: Float, roll: Float) {
        val sy = sin(yaw)
        val cy = cos(yaw)
        val sp = sin(pitch)
        val cp = cos(pitch)
        val sr = sin(roll)
        val cr = cos(roll)
        for (i in 0 until CELLS) {
            for (v in 0 until 12) cell[v] = if (v < 3) home[i * 3 + v].toFloat() else if ((v - 3) % 4 == 0) 1f else 0f
            for (move in 0 until 3) turn(move, Axis[move])
            turn(3, 1)
            for (v in 0 until 12 step 3) {
                val x1 = cell[v] * cr - cell[v + 1] * sr
                val y1 = cell[v] * sr + cell[v + 1] * cr
                val z1 = y1 * sp + cell[v + 2] * cp
                seen[i * 12 + v] = x1 * cy + z1 * sy
                seen[i * 12 + v + 1] = y1 * cp - cell[v + 2] * sp
                seen[i * 12 + v + 2] = z1 * cy - x1 * sy
            }
        }
    }

    /** Hardly any cell changes places between two frames, so this insertion is quick. */
    private fun farthestFirst() {
        for (i in 1 until CELLS) {
            val one = order[i]
            val depth = seen[one * 12 + 2]
            var j = i - 1
            while (j >= 0 && seen[order[j] * 12 + 2] < depth) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = one
        }
    }

    private fun DrawScope.flush(ink: Int) {
        drawPath(paths[ink], inks[ink].ink())
        paths[ink].rewind()
    }

    /** The corners of one face, [half] a side wide and [out] from the middle of its cell. */
    private fun quad(at: Int, axis: Int, side: Int, half: Float, out: Float, x: Float, y: Float, unit: Float, far: Float) {
        val n = at + 3 + axis * 3
        val a = at + 3 + (axis + 1) % 3 * 3
        val b = at + 3 + (axis + 2) % 3 * 3
        for (k in 0..3) {
            val i = if (k == 0 || k == 3) -half else half
            val j = if (k < 2) -half else half
            val px = seen[at] + seen[n] * side * out + seen[a] * i + seen[b] * j
            val py = seen[at + 1] + seen[n + 1] * side * out + seen[a + 1] * i + seen[b + 1] * j
            val pz = seen[at + 2] + seen[n + 2] * side * out + seen[a + 2] * i + seen[b + 2] * j
            val scale = unit * far / (far + pz)
            quadX[k] = x + px * scale
            quadY[k] = y + py * scale
        }
    }

    private fun rounded(path: Path) {
        for (i in 0..3) {
            val before = (i + 3) % 4
            val after = (i + 1) % 4
            val sx = lerp(quadX[i], quadX[before], 0.2f)
            val sy = lerp(quadY[i], quadY[before], 0.2f)
            if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            path.quadraticTo(quadX[i], quadY[i], lerp(quadX[i], quadX[after], 0.2f), lerp(quadY[i], quadY[after], 0.2f))
        }
        path.close()
    }

    /** The flat face becoming the logo: its cells close up, its corners round off, the drawn bubble gives way to the real one. */
    fun DrawScope.face(x: Float, y: Float, cell: Float, progress: Float) {
        val side = 7 * cell
        val left = x - side / 2
        val top = y - side / 2
        if (progress < 1f) {
            val k = swing(progress)
            clip.rewind()
            corners(clip, left, top, side, lerp(cell * 0.16f, side / 2, k))
            clipPath(clip) {
                if (k > 0.5f) drawRect(LOGO_BLUE.ink(), Offset(left, top), Size(side, side))
                val gap = cell * 0.05f * (1 - (k * 2).coerceIn(0f, 1f)) - if (k > 0.5f) 0.3f else 0f
                val box = Size(cell - 2 * gap, cell - 2 * gap)
                val corner = CornerRadius(max(0f, gap * 3))
                val front = between(Blue[FRONT], LOGO_BLUE, k).ink()
                for (j in 0 until 7) for (i in 0 until 7) {
                    drawRoundRect(if (Bubble[j][i] == '#') Blue[PAPER].ink() else front, Offset(left + i * cell + gap, top + j * cell + gap), box, corner)
                }
            }
        }
        val real = ((progress - 0.55f) / 0.35f).coerceIn(0f, 1f)
        if (real <= 0f) return
        drawCircle(LOGO_BLUE.ink(), side / 2, Offset(x, y), alpha = real)
        withTransform({
            translate(left, top)
            scale(side, side, Offset.Zero)
        }) { drawPath(bubble, Color.White, alpha = real) }
    }

    private fun corners(path: Path, x: Float, y: Float, s: Float, r: Float) {
        val c = r * 0.4477f
        path.moveTo(x + r, y)
        path.lineTo(x + s - r, y)
        path.cubicTo(x + s - c, y, x + s, y + c, x + s, y + r)
        path.lineTo(x + s, y + s - r)
        path.cubicTo(x + s, y + s - c, x + s - c, y + s, x + s - r, y + s)
        path.lineTo(x + r, y + s)
        path.cubicTo(x + c, y + s, x, y + s - c, x, y + s - r)
        path.lineTo(x, y + r)
        path.cubicTo(x, y + c, x + c, y, x + r, y)
        path.close()
    }
}

// ---- In the layout ----

internal val LocalCubeStage = staticCompositionLocalOf<CubeStage?> { null }

/** False on a page that is on its way out: the cube already follows the next one. */
internal val LocalPageShown = compositionLocalOf { true }

/** The system or the user asks for no movement: things only fade. */
@Composable
internal fun reducedMotion(): Boolean = MaterialTheme.motionScheme === QxReducedMotionScheme

/** Draws the one cube over [content]: a coloured page would hide it. The window has one; a screen drawn alone makes its own. */
@Composable
internal fun CubeHost(content: @Composable () -> Unit) {
    if (LocalCubeStage.current != null) return content()
    val stage = remember { CubeStage() }
    stage.still = reducedMotion()
    Box(Modifier.fillMaxSize().onGloballyPositioned { stage.coordinates = it }) {
        LaunchedEffect(stage.wakes) {
            if (stage.wakes == 0) return@LaunchedEffect
            while (true) {
                val moving = if (stage.looping) withInfiniteAnimationFrameNanos { stage.step(it) } else withFrameNanos { stage.step(it) }
                if (!moving && !stage.looping) break
            }
        }
        CompositionLocalProvider(LocalCubeStage provides stage, content = content)
        Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = stage.alpha }.drawBehind { with(stage) { draw() } })
    }
}

/** Where this page wants the cube, [size] wide. [CubeHost] draws it, and it travels here from the last page. */
@Composable
internal fun CubeSpot(look: CubeLook, size: Dp, modifier: Modifier = Modifier, alone: Boolean = false) {
    val stage = LocalCubeStage.current ?: return
    val shown = LocalPageShown.current
    val place = remember { CubeSpotPlace() }
    place.alone = alone
    SideEffect { if (shown) stage.claim(place, look) else stage.release(place) }
    DisposableEffect(place) { onDispose { stage.release(place) } }
    Box(
        modifier.size(size).onGloballyPositioned { here ->
            val root = stage.coordinates?.takeIf { it.isAttached } ?: return@onGloballyPositioned
            val at = root.localPositionOf(here, Offset.Zero)
            val x = at.x + here.size.width / 2f
            val y = at.y + here.size.height / 2f
            if (x == place.x && y == place.y && here.size.width.toFloat() == place.size) return@onGloballyPositioned
            place.x = x
            place.y = y
            place.size = here.size.width.toFloat()
            stage.placed(place)
        },
    )
}
