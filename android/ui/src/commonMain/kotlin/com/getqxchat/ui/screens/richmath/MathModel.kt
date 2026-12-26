package com.getqxchat.ui.screens.richmath

/** Why a formula or a diagram shows its source instead of a drawing. */
enum class RichRefusal { TooLong, TooComplex, Unsupported, TooBig, Empty, TooMany }

/** The KaTeX fonts, in the order of `qxp_richmath::MathFont`. */
enum class MathFace {
    AmsRegular, CaligraphicRegular, FrakturRegular, FrakturBold, MainBold, MainBoldItalic, MainItalic, MainRegular,
    MathBoldItalic, MathItalic, SansSerifBold, SansSerifItalic, SansSerifRegular, ScriptRegular,
    Size1Regular, Size2Regular, Size3Regular, Size4Regular, TypewriterRegular,
}

sealed interface PathOp {
    data class MoveTo(val x: Double, val y: Double) : PathOp
    data class LineTo(val x: Double, val y: Double) : PathOp
    data class CubicTo(val x1: Double, val y1: Double, val x2: Double, val y2: Double, val x: Double, val y: Double) : PathOp
    data class QuadTo(val x1: Double, val y1: Double, val x: Double, val y: Double) : PathOp
    data object Close : PathOp
}

/** One drawing step of a formula, in em from its top-left corner; a glyph's `y` is its baseline. */
sealed interface MathOp {
    data class Glyph(val x: Double, val y: Double, val scale: Double, val face: MathFace, val code: Int) : MathOp
    data class Line(val x: Double, val y: Double, val width: Double, val thickness: Double, val dashed: Boolean) : MathOp
    data class Rect(val x: Double, val y: Double, val width: Double, val height: Double) : MathOp
    data class Shape(val x: Double, val y: Double, val path: List<PathOp>, val fill: Boolean) : MathOp
}

/** A laid-out formula: `height` above the baseline, `depth` below, in em. */
data class MathDrawing(val ops: List<MathOp>, val width: Double, val height: Double, val depth: Double)

sealed interface MathResult {
    data class Drawn(val drawing: MathDrawing) : MathResult
    data class Refused(val why: RichRefusal) : MathResult
}

/**
 * Lays out TeX on the device through the Rust library (RaTeX, bounded by
 * qxp-richmath): no JavaScript, no web engine, no network.
 */
internal expect fun layoutMath(tex: String, display: Boolean): MathResult
