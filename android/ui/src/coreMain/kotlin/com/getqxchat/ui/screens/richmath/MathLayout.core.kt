package com.getqxchat.ui.screens.richmath

import com.getqxchat.core.MathItem
import com.getqxchat.core.MathOutcome
import com.getqxchat.core.MathRefusal
import com.getqxchat.core.PathStep
import com.getqxchat.core.layoutMath as ffiLayoutMath

// The formula layout of qxp-richmath, through UniFFI (Android and desktop).
internal actual fun layoutMath(tex: String, display: Boolean): MathResult =
    when (val r = ffiLayoutMath(tex, display)) {
        is MathOutcome.Refused -> MathResult.Refused(
            when (r.why) {
                MathRefusal.TOO_LONG -> RichRefusal.TooLong
                MathRefusal.TOO_COMPLEX -> RichRefusal.TooComplex
                MathRefusal.UNSUPPORTED -> RichRefusal.Unsupported
            },
        )
        is MathOutcome.Drawn -> MathResult.Drawn(
            MathDrawing(r.layout.items.map(::op), r.layout.width, r.layout.height, r.layout.depth),
        )
    }

private fun op(i: MathItem): MathOp = when (i) {
    // Same order on both sides; RichMathTest checks that the names match.
    is MathItem.Glyph -> MathOp.Glyph(i.x, i.y, i.scale, MathFace.entries[i.font.ordinal], i.code.toInt())
    is MathItem.Line -> MathOp.Line(i.x, i.y, i.width, i.thickness, i.dashed)
    is MathItem.Rect -> MathOp.Rect(i.x, i.y, i.width, i.height)
    is MathItem.Path -> MathOp.Shape(
        i.x,
        i.y,
        i.steps.map { s ->
            when (s) {
                is PathStep.MoveTo -> PathOp.MoveTo(s.x, s.y)
                is PathStep.LineTo -> PathOp.LineTo(s.x, s.y)
                is PathStep.CubicTo -> PathOp.CubicTo(s.x1, s.y1, s.x2, s.y2, s.x, s.y)
                is PathStep.QuadTo -> PathOp.QuadTo(s.x1, s.y1, s.x, s.y)
                PathStep.Close -> PathOp.Close
            }
        },
        i.fill,
    )
}
