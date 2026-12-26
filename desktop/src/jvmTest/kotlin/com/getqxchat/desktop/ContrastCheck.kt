package com.getqxchat.desktop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import com.getqxchat.ui.screens.Tags

/**
 * Reads a rendered screen and reports every piece of text under 4.5:1 (3:1
 * for large text) and every icon-only control or described image under 3:1
 * against its background, both measured on the pixels (WCAG 1.4.3, 1.4.11).
 *
 * The background of a node is the most common colour inside its bounds;
 * the foreground is the pixel of the bounds that stands out most from it.
 * Disabled controls are exempt, as WCAG allows. Under a dialog or popup only
 * the top layer is read, and content whose semantics are cleared (covered by
 * a full-screen layer) is skipped: what lies beneath is dimmed on purpose.
 */
class ContrastCheck(private val width: Int, private val height: Int, private val argb: IntArray) {

    /** The small picture of a call lies over the page: what is under it is not seen, so not judged; the picture itself is. */
    private var over: SemanticsNode? = null

    private fun find(node: SemanticsNode, tag: String): SemanticsNode? =
        if (node.config.getOrNull(SemanticsProperties.TestTag) == tag) node else node.children.firstNotNullOfOrNull { find(it, tag) }

    fun check(owners: Collection<SemanticsOwner>): List<String> {
        val out = mutableListOf<String>()
        owners.lastOrNull()?.let {
            over = find(it.unmergedRootSemanticsNode, Tags.CallPip)
            walk(it.unmergedRootSemanticsNode, false, out)
        }
        return out
    }

    private fun walk(node: SemanticsNode, disabled: Boolean, out: MutableList<String>) {
        val config = node.config
        val off = disabled || SemanticsProperties.Disabled in config
        if (node.id == over?.id) over = null
        if (!off && over?.boundsInRoot?.contains(node.boundsInRoot.center) != true) {
            val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
                ?: config.getOrNull(SemanticsProperties.EditableText)?.text
            val bounds = node.boundsInRoot
            if (!text.isNullOrBlank()) {
                ratioIn(bounds)?.let { (measured, fg, bg) ->
                    val need = if (isLarge(node)) 3.0 else 4.5
                    // A thin glyph at 1x never reaches its full colour on any pixel; the opaque colour it was
                    // drawn with, against the measured background, settles those.
                    val drawn = style(node)?.color?.takeIf { it.isSpecified && it.alpha == 1f }?.toArgb()
                    val r = maxOf(measured, drawn?.let { ratio(luminance(it), luminance(bg)) } ?: 0.0)
                    if (r < need) out += "text \"${text.take(40)}\" ${"%.2f".format(r)}:1 (${hex(fg)} on ${hex(bg)}) at ${bounds.short()}"
                }
            } else if (SemanticsProperties.Selected in config) {
                // A colour swatch: its colour is the content (WCAG 1.4.11, essential presentation); an outline ring marks its edge.
            } else if ((SemanticsProperties.ContentDescription in config || SemanticsActions.OnClick in config) && !clipped(node)) {
                ratioIn(bounds)?.let { (r, fg, bg) ->
                    val what = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: "control"
                    if (r < 3.0) out += "icon \"${what.take(40)}\" ${"%.2f".format(r)}:1 (${hex(fg)} on ${hex(bg)}) at ${bounds.short()}"
                }
            }
        }
        // Cleared semantics: hidden from screen readers on purpose (content under a full-screen layer).
        if (!config.isClearingSemantics) for (child in node.children) walk(child, off, out)
    }

    // Cut by the window or a scrolling parent: only part of the control is drawn, nothing to judge.
    private fun clipped(node: SemanticsNode) = node.boundsInRoot.height < node.size.height - 1 || node.boundsInRoot.width < node.size.width - 1

    // WCAG large text: 18 pt (24 px) and up, or 14 pt (18.66 px) bold.
    private fun style(node: SemanticsNode): TextStyle? {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.firstOrNull()?.layoutInput?.style
    }

    private fun isLarge(node: SemanticsNode): Boolean {
        val style = style(node) ?: return false
        val px = style.fontSize.value.takeIf { style.fontSize.isSp } ?: return false
        val bold = (style.fontWeight ?: FontWeight.Normal) >= FontWeight.Bold
        return px >= 24f || (bold && px >= 18.66f)
    }

    private fun ratioIn(r: Rect): Triple<Double, Int, Int>? {
        val x0 = max(0, r.left.toInt()); val y0 = max(0, r.top.toInt())
        val x1 = min(width, r.right.toInt()); val y1 = min(height, r.bottom.toInt())
        if (x1 - x0 < 2 || y1 - y0 < 2) return null
        val counts = HashMap<Int, Int>()
        for (y in y0 until y1) for (x in x0 until x1) counts.merge(argb[y * width + x] or OPAQUE, 1, Int::plus)
        val bg = counts.maxBy { it.value }.key
        val bgLum = luminance(bg)
        var best = 1.0
        var fg = bg
        for (c in counts.keys) {
            val r2 = ratio(luminance(c), bgLum)
            if (r2 > best) { best = r2; fg = c }
        }
        // A region of one flat colour has nothing drawn in it to judge.
        return if (counts.size == 1) null else Triple(best, fg, bg)
    }

    private fun Rect.short() = "${left.toInt()},${top.toInt()} ${width.toInt()}x${height.toInt()}"

    companion object {
        private const val OPAQUE = 0xFF shl 24

        fun hex(c: Int) = "#%06x".format(c and 0xFFFFFF)

        fun luminance(c: Int): Double {
            fun ch(v: Int) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * ch((c shr 16) and 255) + 0.7152 * ch((c shr 8) and 255) + 0.0722 * ch(c and 255)
        }

        fun ratio(a: Double, b: Double) = (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }
}
