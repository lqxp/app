package com.getqxchat.desktop

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import java.awt.GraphicsEnvironment
import java.util.Locale
import kotlin.math.roundToInt

/** Frame start and end of the conversation draw, in System.nanoTime(). */
class FrameProbe(capacity: Int) {
    val starts = LongArray(capacity)
    val drawEnds = LongArray(capacity)
    var count = 0
    val frames = mutableIntStateOf(0)

    fun drawn() {
        if (count > 0 && drawEnds[count - 1] == 0L) drawEnds[count - 1] = System.nanoTime()
    }
}

/**
 * Scrolls [list] at a constant [pxPerSecond] for [seconds], one step per frame, and prints the
 * frame interval and work-time percentiles. A frame "drops" when its interval spans more than
 * one 60 Hz period (16.7 ms), whatever the display rate.
 */
suspend fun runScrollBench(list: LazyListState, probe: FrameProbe, seconds: Int, pxPerSecond: Float) {
    val hz = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.displayMode.refreshRate
        .takeIf { it > 0 } ?: 60
    // Warm-up frames are not counted: the first ones compose the visible rows for the first time.
    repeat(30) { withFrameNanos { } }
    val end = System.nanoTime() + seconds * 1_000_000_000L
    var last = System.nanoTime()
    var done = false
    // Everything happens inside the frame callback: its continuation may only run after this frame's draw.
    while (!done) {
        withFrameNanos {
            val now = System.nanoTime()
            if (now > end || probe.count == probe.starts.size) {
                done = true
                return@withFrameNanos
            }
            probe.starts[probe.count] = now
            probe.drawEnds[probe.count] = 0L
            probe.count++
            probe.frames.intValue = probe.count
            list.dispatchRawDelta(pxPerSecond * (now - last) / 1e9f)
            last = now
        }
    }
    withFrameNanos { }
    report(probe, hz, list.firstVisibleItemIndex)
}

private fun report(probe: FrameProbe, hz: Int, reachedRow: Int) {
    val n = probe.count
    val intervals = DoubleArray(n - 1) { (probe.starts[it + 1] - probe.starts[it]) / 1e6 }.sorted()
    val work = (0 until n).filter { probe.drawEnds[it] > 0 }.map { (probe.drawEnds[it] - probe.starts[it]) / 1e6 }.sorted()
    val period = 1000.0 / 60
    val dropped = intervals.sumOf { maxOf(0, (it / period).roundToInt() - 1) }
    fun p(xs: List<Double>, q: Double) = if (xs.isEmpty()) Double.NaN else xs[((xs.size - 1) * q).roundToInt()]
    println(
        "bench frames=$n display_hz=$hz reached_row=$reachedRow " +
            "interval_ms p50=%.2f p95=%.2f p99=%.2f max=%.2f ".format(Locale.ROOT, p(intervals, .5), p(intervals, .95), p(intervals, .99), intervals.last()) +
            "work_ms p50=%.2f p95=%.2f p99=%.2f max=%.2f ".format(Locale.ROOT, p(work, .5), p(work, .95), p(work, .99), work.lastOrNull() ?: Double.NaN) +
            "dropped_at_60hz=$dropped over_25ms=${intervals.count { it > 25 }}",
    )
}
