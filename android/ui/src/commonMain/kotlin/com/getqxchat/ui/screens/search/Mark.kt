package com.getqxchat.ui.screens.search

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The words looked for, over the message a hit opened; null everywhere else. */
internal val LocalFoundWords = compositionLocalOf<String?> { null }

/** The tag of a range [MarkedText] sets on a ground. */
const val FoundMark = "found"

/** This text with the words of [query] written in [ink], ready for the ground [MarkedText] draws. */
internal fun AnnotatedString.withFound(query: String?, ink: Color): AnnotatedString {
    if (query == null) return this
    val found = foundRanges(text, query)
    if (found.isEmpty()) return this
    return AnnotatedString.Builder(this).apply {
        for (r in found) {
            addStyle(SpanStyle(color = ink), r.first, r.last + 1)
            addStringAnnotation(FoundMark, "", r.first, r.last + 1)
        }
    }.toAnnotatedString()
}

/** A [Text] whose [FoundMark] ranges lie on [ground], corners of 4 as on the web (a span's background has none). */
@Composable
internal fun MarkedText(
    text: AnnotatedString, ground: Color, modifier: Modifier = Modifier, style: TextStyle = TextStyle.Default, color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Unspecified, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
    inlineContent: Map<String, InlineTextContent> = emptyMap(), onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val marks = text.getStringAnnotations(FoundMark, 0, text.length)
    Text(
        text,
        if (marks.isEmpty()) modifier else modifier.drawBehind {
            val t = layout ?: return@drawBehind
            val shown = if (t.lineCount > 0) t.getLineEnd(t.lineCount - 1, visibleEnd = true) else 0
            for (m in marks) for (line in 0 until t.lineCount) {
                val from = maxOf(m.start, t.getLineStart(line))
                val to = minOf(m.end, t.getLineEnd(line, visibleEnd = true), shown)
                if (from >= to) continue
                val boxes = (from until to).map(t::getBoundingBox)
                // 2 to each side, painted only: the words do not move.
                val left = boxes.minOf { it.left } - 2.dp.toPx()
                val right = boxes.maxOf { it.right } + 2.dp.toPx()
                drawRoundRect(ground, Offset(left, t.getLineTop(line)), Size(right - left, t.getLineBottom(line) - t.getLineTop(line)), CornerRadius(4.dp.toPx()))
            }
        },
        color = color, style = style, textAlign = textAlign, maxLines = maxLines, overflow = overflow, inlineContent = inlineContent,
        onTextLayout = { layout = it; onTextLayout(it) },
    )
}
