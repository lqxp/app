package com.getqxchat.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import java.io.File
import javax.imageio.ImageIO

/**
 * The accessibility pass of X01/X03 over every screenshot state of the
 * and screens (each shot helper calls [assertAccessible]):
 * - every control a finger or TalkBack can activate has a name (a text, a
 *   content description or a state description);
 * - every such control is at least 48 x 48 dp to touch (LAWS: Material's
 *   touch target), its own size or its minimum interactive size;
 * - no text overflows its box without an ellipsis.
 * [A11yScaleTest] reruns the same states at font scale 2.0 ([A11y.fontScale]).
 */
object A11y {
    @Volatile var fontScale = 1f
    private val shots = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }

    /** Saves the scaled state, for review. */
    @OptIn(ExperimentalTestApi::class)
    internal fun shot(test: ComposeUiTest, name: String) {
        if (fontScale != 1f && shots != null) {
            ImageIO.write(test.onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(shots, "a11y-scale2-$name-app.png"))
        }
    }
}

/** Scales the text of [content] by [A11y.fontScale], as the system font size does. */
@Composable
fun A11yScale(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * A11y.fontScale)) { content() }
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertAccessible(screen: String) {
    waitForIdle()
    A11y.shot(this, screen)
    val problems = accessibilityProblems()
    if (problems.isNotEmpty()) throw AssertionError("$screen at font scale ${A11y.fontScale}:\n  " + problems.distinct().joinToString("\n  "))
}

/** No line ends inside a word, at any text size. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertWholeWords(screen: String) {
    val broken = mutableListOf<String>()
    for (root in onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()) visit(root) { node ->
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { get ->
            val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            get(laid)
            for (one in laid) for (line in 0 until one.lineCount - 1) {
                val text = one.layoutInput.text.text
                val at = one.getLineEnd(line)
                if (at in 1 until text.length && text[at - 1].isLetter() && text[at].isLetter() && "://" !in text) broken += text.substring(0, at) + "|" + text.substring(at)
            }
        }
    }
    if (broken.isNotEmpty()) throw AssertionError("$screen: words broken in two: ${broken.distinct().joinToString()}")
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.accessibilityProblems(): List<String> {
    val out = mutableListOf<String>()
    for (merged in listOf(true, false)) for (root in onAllNodes(isRoot(), useUnmergedTree = !merged).fetchSemanticsNodes(atLeastOneRootRequired = false)) {
        val dp = root.layoutInfo.density.density
        val rootBox = root.boundsInRoot
        visit(root) { node ->
            val c = node.config
            val clickable = SemanticsActions.OnClick in c
            val box = node.boundsInRoot
            // Off screen, or clipped by a scroll edge: seen once scrolled into view.
            val whole = box.width > 0f && box.height > 0f && box.left >= rootBox.left - 0.5f && box.top >= rootBox.top - 0.5f &&
                box.right <= rootBox.right + 0.5f && box.bottom <= rootBox.bottom + 0.5f
            // A link inside a text: TalkBack reads it from the text's own spans, and its target is the
            // line it sits in (WCAG 2.5.8 "inline").
            val inlineLink = c.any { it.key.name == "LinkTestMarker" }
            if (merged && clickable && whole && !inlineLink) {
                val name = label(node)
                if (name.isBlank()) out += "a control without a name at ${box.left.toInt()},${box.top.toInt()} (${c.getOrNull(SemanticsProperties.TestTag) ?: "no tag"}; ${c.joinToString { it.key.name }}; children ${node.children.size})"
                val touch = node.touchBoundsInRoot
                val w = maxOf(touch.width, node.size.width.toFloat()) / dp
                val h = maxOf(touch.height, node.size.height.toFloat()) / dp
                if (w < 47.5f || h < 47.5f) out += "\"${name.take(30)}\" is ${w.toInt()}x${h.toInt()} dp, under 48"
            }
            if (!merged && whole) c.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { get ->
                val results = mutableListOf<TextLayoutResult>()
                if (get(results)) for (r in results) {
                    val ellipsis = r.lineCount > 0 && r.isLineEllipsized(r.lineCount - 1)
                    if (ellipsis) continue
                    val p = r.multiParagraph
                    // A line dropped, a line wider than its box, or a box a quarter line too short: a clipped glyph.
                    val line = if (r.lineCount > 0) r.getLineBottom(0) - r.getLineTop(0) else 0f
                    // (The paragraph is laid out as wide as allowed; a line's own width is what must fit.)
                    val wide = (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1f }
                    val cut = p.didExceedMaxLines || wide || p.height - r.size.height > line / 4
                    if (cut) out += "text cut off: \"${r.layoutInput.text.text.take(30)}\" (${if (p.didExceedMaxLines) "lines dropped" else if (wide) "too wide" else "${(p.height - r.size.height).toInt()} px short"})"
                }
            }
        }
    }
    return out
}

private fun label(node: SemanticsNode): String {
    val c = node.config
    val parts = (c.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }) +
        listOfNotNull(c.getOrNull(SemanticsProperties.EditableText)?.text, c.getOrNull(SemanticsProperties.StateDescription))
    return parts.joinToString(" ").trim()
}

private fun visit(node: SemanticsNode, f: (SemanticsNode) -> Unit) {
    f(node)
    for (child in node.children) visit(child, f)
}
