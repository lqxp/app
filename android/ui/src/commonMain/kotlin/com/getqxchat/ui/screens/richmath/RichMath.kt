package com.getqxchat.ui.screens.richmath

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.markdown.InlineMath
import com.getqxchat.ui.screens.markdown.RichRenderers
import com.getqxchat.ui.res.Res
import com.getqxchat.ui.res.katex_ams_regular
import com.getqxchat.ui.res.katex_caligraphic_regular
import com.getqxchat.ui.res.katex_fraktur_bold
import com.getqxchat.ui.res.katex_fraktur_regular
import com.getqxchat.ui.res.katex_main_bold
import com.getqxchat.ui.res.katex_main_bolditalic
import com.getqxchat.ui.res.katex_main_italic
import com.getqxchat.ui.res.katex_main_regular
import com.getqxchat.ui.res.katex_math_bolditalic
import com.getqxchat.ui.res.katex_math_italic
import com.getqxchat.ui.res.katex_sansserif_bold
import com.getqxchat.ui.res.katex_sansserif_italic
import com.getqxchat.ui.res.katex_sansserif_regular
import com.getqxchat.ui.res.katex_script_regular
import com.getqxchat.ui.res.katex_size1_regular
import com.getqxchat.ui.res.katex_size2_regular
import com.getqxchat.ui.res.katex_size3_regular
import com.getqxchat.ui.res.katex_size4_regular
import com.getqxchat.ui.res.katex_typewriter_regular
import com.getqxchat.ui.theme.snPro
import org.jetbrains.compose.resources.Font

/*
 * Math formulas and Mermaid-style diagrams drawn natively (no
 * web engine). Formulas: RaTeX lays them out in Rust (layoutMath), Compose
 * draws the glyphs with the bundled KaTeX fonts, which appear nowhere else.
 * Diagrams: Diagram.kt parses and lays them out, labels in SN Pro.
 * Nothing here opens a connection or runs code from the message; every
 * drawing has a "Source" toggle, and a refused one shows its source with a
 * short note saying why.
 */

/** Formulas are drawn a little larger than the text around them, as KaTeX does. */
private const val MATH_SCALE = 1.15f

/** What a Markdown node asks to draw. */
enum class RichKind { MathInline, MathBlock, Diagram }

@Composable
private fun katexFamilies(): Map<MathFace, FontFamily> {
    val fonts = listOf(
        MathFace.AmsRegular to Font(Res.font.katex_ams_regular),
        MathFace.CaligraphicRegular to Font(Res.font.katex_caligraphic_regular),
        MathFace.FrakturRegular to Font(Res.font.katex_fraktur_regular),
        MathFace.FrakturBold to Font(Res.font.katex_fraktur_bold),
        MathFace.MainBold to Font(Res.font.katex_main_bold),
        MathFace.MainBoldItalic to Font(Res.font.katex_main_bolditalic),
        MathFace.MainItalic to Font(Res.font.katex_main_italic),
        MathFace.MainRegular to Font(Res.font.katex_main_regular),
        MathFace.MathBoldItalic to Font(Res.font.katex_math_bolditalic),
        MathFace.MathItalic to Font(Res.font.katex_math_italic),
        MathFace.SansSerifBold to Font(Res.font.katex_sansserif_bold),
        MathFace.SansSerifItalic to Font(Res.font.katex_sansserif_italic),
        MathFace.SansSerifRegular to Font(Res.font.katex_sansserif_regular),
        MathFace.ScriptRegular to Font(Res.font.katex_script_regular),
        MathFace.Size1Regular to Font(Res.font.katex_size1_regular),
        MathFace.Size2Regular to Font(Res.font.katex_size2_regular),
        MathFace.Size3Regular to Font(Res.font.katex_size3_regular),
        MathFace.Size4Regular to Font(Res.font.katex_size4_regular),
        MathFace.TypewriterRegular to Font(Res.font.katex_typewriter_regular),
    )
    return remember(fonts) { fonts.associate { (face, font) -> face to FontFamily(font) } }
}

@Composable
private fun emPx(fontSize: TextUnit): Float = with(LocalDensity.current) {
    (if (fontSize.isSpecified) fontSize else 16.sp).toPx() * MATH_SCALE
}

/** Draws a laid-out formula at the current text size, in the current content colour. */
@Composable
fun MathCanvas(drawing: MathDrawing, label: String, modifier: Modifier = Modifier, fontSize: TextUnit = LocalTextStyle.current.fontSize) {
    val families = katexFamilies()
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val em = emPx(fontSize)
    val color = LocalContentColor.current
    val density = LocalDensity.current
    val w = with(density) { (drawing.width * em).toFloat().toDp() }
    val h = with(density) { ((drawing.height + drawing.depth) * em).toFloat().toDp() }
    Canvas(modifier.size(w, h).clipToBounds().semantics { contentDescription = label }) {
        drawMath(drawing, em, color, families, measurer)
    }
}

/**
 * Draws a formula scaled to fill its box (an inline placeholder sized in em,
 * see [inlineMathSize]).
 */
@Composable
fun MathFill(drawing: MathDrawing, label: String, modifier: Modifier = Modifier) {
    val families = katexFamilies()
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val color = LocalContentColor.current
    Canvas(modifier.fillMaxSize().clipToBounds().semantics { contentDescription = label }) {
        val em = if (drawing.width > 0) (size.width / drawing.width).toFloat() else 0f
        drawMath(drawing, em, color, families, measurer)
    }
}

/** Width and height of an inline formula in em of the surrounding text. */
fun inlineMathSize(d: MathDrawing): Pair<Float, Float> = (d.width * MATH_SCALE).toFloat() to ((d.height + d.depth) * MATH_SCALE).toFloat()

private fun DrawScope.drawMath(d: MathDrawing, em: Float, color: Color, families: Map<MathFace, FontFamily>, measurer: TextMeasurer) {
    for (op in d.ops) when (op) {
        is MathOp.Glyph -> {
            val family = families[op.face] ?: continue
            val style = TextStyle(fontFamily = family, fontSize = (em * op.scale.toFloat()).toSp(), color = color)
            val text = codePointText(op.code) ?: continue
            val layout = measurer.measure(text, style, softWrap = false)
            drawText(layout, color = color, topLeft = Offset(op.x.toFloat() * em, op.y.toFloat() * em - layout.firstBaseline))
        }
        is MathOp.Line -> {
            val t = (op.thickness * em).toFloat().coerceAtLeast(1f)
            val y = (op.y * em).toFloat()
            if (op.dashed) {
                drawLine(
                    color,
                    Offset((op.x * em).toFloat(), y),
                    Offset(((op.x + op.width) * em).toFloat(), y),
                    strokeWidth = t,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * t, 4 * t)),
                )
            } else {
                drawRect(color, Offset((op.x * em).toFloat(), y - t / 2), Size((op.width * em).toFloat(), t))
            }
        }
        is MathOp.Rect -> drawRect(color, Offset((op.x * em).toFloat(), (op.y * em).toFloat()), Size((op.width * em).toFloat(), (op.height * em).toFloat()))
        is MathOp.Shape -> {
            val ox = op.x
            val oy = op.y
            fun px(v: Double, o: Double) = ((o + v) * em).toFloat()
            val path = Path()
            for (s in op.path) when (s) {
                is PathOp.MoveTo -> path.moveTo(px(s.x, ox), px(s.y, oy))
                is PathOp.LineTo -> path.lineTo(px(s.x, ox), px(s.y, oy))
                is PathOp.CubicTo -> path.cubicTo(px(s.x1, ox), px(s.y1, oy), px(s.x2, ox), px(s.y2, oy), px(s.x, ox), px(s.y, oy))
                is PathOp.QuadTo -> path.quadraticTo(px(s.x1, ox), px(s.y1, oy), px(s.x, ox), px(s.y, oy))
                PathOp.Close -> path.close()
            }
            drawPath(path, color, style = if (op.fill) Fill else Stroke(width = 0.04f * em))
        }
    }
}

private fun codePointText(c: Int): String? = when (c) {
    in 0..0xD7FF, in 0xE000..0xFFFF -> c.toChar().toString()
    in 0x10000..0x10FFFF -> (c - 0x10000).let { charArrayOf((0xD800 + (it shr 10)).toChar(), (0xDC00 + (it and 0x3FF)).toChar()).concatToString() }
    else -> null
}

/** Source with the reason it is not drawn. */
@Composable
internal fun RefusedSource(source: String, why: RichRefusal) {
    val s = LocalStrings.current.richMath
    Column {
        Text(source, style = LocalTextStyle.current.copy(fontFamily = snPro()))
        Text(s.refused(why), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A formula (`$$…$$`, or `$…$` shown on its own) or a diagram, with a
 * Source toggle. Laid out once per source; refused input shows the source.
 */
@Composable
fun RichMathBlock(kind: RichKind, source: String, modifier: Modifier = Modifier) {
    val s = LocalStrings.current.richMath
    var showSource by rememberSaveable(source) { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = snPro())
    val result: Any = remember(kind, source) {
        when (kind) {
            RichKind.Diagram -> parseDiagram(source)
            else -> layoutMath(source, display = kind == RichKind.MathBlock)
        }
    }
    val refused = when (result) {
        is MathResult.Refused -> result.why
        is ParsedDiagram.Refused -> result.why
        else -> null
    }
    Column(modifier) {
        if (refused != null) {
            RefusedSource(source, refused)
            return@Column
        }
        if (showSource) {
            Text(source, style = LocalTextStyle.current.copy(fontFamily = snPro()))
        } else {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                when (result) {
                    is MathResult.Drawn -> MathCanvas(result.drawing, s.formula)
                    is ParsedDiagram.Ok -> DiagramCanvas(result.diagram, s.diagram, measurer, labelStyle)
                }
            }
        }
        // The bubble's text colour: primary would vanish on our own (primary) bubbles.
        TextButton(onClick = { showSource = !showSource }, contentPadding = PaddingValues(horizontal = 8.dp), colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
            Text(if (showSource) s.showDrawing else s.showSource, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DiagramCanvas(d: Diagram, label: String, measurer: TextMeasurer, style: TextStyle) {
    val density = LocalDensity.current
    val small = style.copy(fontSize = style.fontSize * 0.86f)
    val layout = remember(d, style, density) {
        // Layout units are dp; labels measured in px and converted.
        layoutDiagram(d) { with(density) { measurer.measure(it, style, softWrap = false).size.width.toDp().value } }
    }
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val nodeFill = MaterialTheme.colorScheme.surfaceContainerHigh
    val nodeStroke = MaterialTheme.colorScheme.outline
    val labelBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val text = LocalContentColor.current
    Canvas(Modifier.padding(vertical = 4.dp).size(layout.width.dp, layout.height.dp).clipToBounds().semantics { contentDescription = label }) {
        val k = density.density
        for (e in layout.edges) {
            val width = when (e.edge.line) {
                EdgeLine.Thick -> 3f
                else -> 1.4f
            } * k
            val effect = if (e.edge.line == EdgeLine.Dotted) PathEffect.dashPathEffect(floatArrayOf(3 * k, 3 * k)) else null
            val a = Offset(e.x1 * k, e.y1 * k)
            val b = Offset(e.x2 * k, e.y2 * k)
            drawLine(line, a, b, strokeWidth = width, pathEffect = effect)
            if (e.edge.arrow) arrowHead(a, b, line, 7 * k)
            if (e.edge.label.isNotEmpty()) {
                val m = measurer.measure(e.edge.label, small.copy(color = text), softWrap = false)
                val c = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
                drawRect(labelBg, Offset(c.x - m.size.width / 2f - 4 * k, c.y - m.size.height / 2f), Size(m.size.width + 8 * k, m.size.height.toFloat()))
                drawText(m, topLeft = Offset(c.x - m.size.width / 2f, c.y - m.size.height / 2f))
            }
        }
        for (n in layout.nodes) {
            val tl = Offset((n.x - n.w / 2) * k, (n.y - n.h / 2) * k)
            val sz = Size(n.w * k, n.h * k)
            val outline = Path().apply {
                when (n.node.shape) {
                    Shape.Circle -> addOval(Rect(tl, sz))
                    Shape.Diamond -> {
                        moveTo(n.x * k, tl.y)
                        lineTo(tl.x + sz.width, n.y * k)
                        lineTo(n.x * k, tl.y + sz.height)
                        lineTo(tl.x, n.y * k)
                        close()
                    }
                    Shape.Round -> addRoundRect(RoundRect(Rect(tl, sz), CornerRadius(sz.height / 2)))
                    Shape.Rect -> addRoundRect(RoundRect(Rect(tl, sz), CornerRadius(6 * k)))
                }
            }
            drawPath(outline, nodeFill)
            drawPath(outline, nodeStroke, style = Stroke(1.2f * k))
            val m = measurer.measure(n.node.label, style.copy(color = text, textAlign = TextAlign.Center), softWrap = false)
            drawText(m, topLeft = Offset(n.x * k - m.size.width / 2f, n.y * k - m.size.height / 2f))
        }
    }
}

private fun DrawScope.arrowHead(from: Offset, to: Offset, color: Color, size: Float) {
    val d = to - from
    val len = d.getDistance()
    if (len == 0f) return
    val u = d / len
    val n = Offset(-u.y, u.x)
    val base = to - u * size
    val head = Path().apply {
        moveTo(to.x, to.y)
        lineTo(base.x + n.x * size / 2, base.y + n.y * size / 2)
        lineTo(base.x - n.x * size / 2, base.y - n.y * size / 2)
        close()
    }
    drawPath(head, color)
}

/** Most formulas and diagrams drawn in one message; the rest show their source (as on the web). */
const val MAX_RICH_PER_MESSAGE = 40

/**
 * The renderers of one message, for `LocalRichRenderers`: the first
 * [MAX_RICH_PER_MESSAGE] distinct formulas and diagrams draw, the others
 * show their source. Inline layouts are kept, so a recomposition does not
 * lay them out again. [formula] is the screen reader label of a formula.
 */
fun messageRichRenderers(formula: String): RichRenderers {
    val seen = HashSet<String>()
    fun allowed(key: String) = key in seen || (seen.size < MAX_RICH_PER_MESSAGE && seen.add(key))
    val inline = HashMap<String, MathResult>()
    return RichRenderers(
        mathInline = { src ->
            if (!allowed("i$src")) null
            else (inline.getOrPut(src) { layoutMath(src, display = false) } as? MathResult.Drawn)?.drawing?.let { d ->
                val (w, h) = inlineMathSize(d)
                InlineMath(w.em, h.em) { MathFill(d, formula) }
            }
        },
        mathBlock = { src -> if (allowed("b$src")) RichMathBlock(RichKind.MathBlock, src) else RefusedSource(src, RichRefusal.TooMany) },
        diagram = { _, src -> if (allowed("d$src")) RichMathBlock(RichKind.Diagram, src) else RefusedSource(src, RichRefusal.TooMany) },
    )
}
