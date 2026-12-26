package com.getqxchat.ui.screens.markdown

import com.getqxchat.ui.screens.LocalDrawsEmoji
import com.getqxchat.ui.screens.drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.getqxchat.ui.screens.sheetHere
import com.getqxchat.ui.screens.search.LocalFoundWords
import com.getqxchat.ui.screens.search.MarkedText
import com.getqxchat.ui.screens.search.withFound
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.theme.LocalMessageStyle
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.extraColors

object MdTags {
    const val Code = "md-code"
    const val CopyCode = "md-copy-code"
    const val Spoiler = "md-spoiler"
    const val Table = "md-table"
    const val LinkSheet = "md-link-sheet"
    const val OpenLink = "md-open-link"
}

/** A rendered inline formula: the room it takes in the line, and what to draw there. */
class InlineMath(val width: TextUnit, val height: TextUnit, val content: @Composable () -> Unit)

/**
 * The one hook the `math` line plugs into. Provide it with
 * `CompositionLocalProvider(LocalRichRenderers provides RichRenderers(...))`; a null slot means
 * "show the source as code", which is what the renderer does today.
 *
 * - [mathInline]: for the source of an inline formula, its size and drawing, or null to show it as code.
 *   Not composable: it only measures; [InlineMath.content] draws.
 * - [mathBlock]: draws a `$$ ... $$` block from its source.
 * - [diagram]: draws a diagram (`mermaid` fence) from its language and source.
 */
class RichRenderers(
    val mathInline: ((source: String) -> InlineMath?)? = null,
    val mathBlock: (@Composable (source: String) -> Unit)? = null,
    val diagram: (@Composable (lang: String, source: String) -> Unit)? = null,
)

val LocalRichRenderers = staticCompositionLocalOf { RichRenderers() }

/** The last line of a message's text, where its time may stand beside it; written while the text is measured. */
class LastLine { var layout: androidx.compose.ui.text.TextLayoutResult? = null }

val LocalLastLine = androidx.compose.runtime.compositionLocalOf<LastLine?> { null }

private class Look(
    val content: Color,
    val codeBg: Color,
    val hidden: Color,
    val shown: Color,
    val known: (String) -> Boolean,
    val revealed: Set<Inline.Spoiler>,
    val reveal: (Inline.Spoiler) -> Unit,
    val openLink: (String) -> Unit,
    val spoilerLabel: String,
    val rich: RichRenderers,
    val draws: (String) -> Boolean,
)

/** What an inline build leaves besides the text: the screen reader text and the inline formulas. */
private class Built(val text: AnnotatedString, val said: String, val inline: Map<String, InlineTextContent>)

private fun build(nodes: List<Inline>, look: Look): Built {
    val said = StringBuilder()
    val inline = LinkedHashMap<String, InlineTextContent>()
    val text = buildAnnotatedString {
        fun go(list: List<Inline>) {
            for (n in list) when (n) {
                is Inline.Text -> drawable(n.v, look.draws).let { append(it); said.append(it) }
                Inline.Br -> { append('\n'); said.append('\n') }
                is Inline.Strong -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { go(n.c) }
                is Inline.Em -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { go(n.c) }
                is Inline.Del -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { go(n.c) }
                is Inline.Code -> { withStyle(SpanStyle(background = look.codeBg)) { append(n.v) }; said.append(n.v) }
                is Inline.MathInline -> {
                    val m = look.rich.mathInline?.invoke(n.v)
                    if (m != null) {
                        inline["m:${n.v}"] = InlineTextContent(Placeholder(m.width, m.height, PlaceholderVerticalAlign.TextCenter)) { m.content() }
                        appendInlineContent("m:${n.v}", n.v)
                    } else {
                        withStyle(SpanStyle(background = look.codeBg)) { append(n.v) }
                    }
                    said.append(n.v)
                }
                is Inline.Mention -> {
                    val on = look.known(n.v.lowercase())
                    if (on) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("@${n.v}") } else append("@${n.v}")
                    said.append("@${n.v}")
                }
                is Inline.Link -> {
                    val link = LinkAnnotation.Clickable(
                        tag = n.href,
                        styles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium)),
                    ) { look.openLink(n.href) }
                    withLink(link) { go(n.c) }
                }
                is Inline.Spoiler -> if (n in look.revealed) {
                    withStyle(SpanStyle(background = look.shown)) { go(n.c) }
                } else {
                    val bar = "█".repeat(flatLength(n.c).coerceIn(3, 24))
                    val link = LinkAnnotation.Clickable(tag = "spoiler", styles = TextLinkStyles(SpanStyle(color = look.hidden))) { look.reveal(n) }
                    withLink(link) { append(bar) }
                    said.append(look.spoilerLabel)
                }
            }
        }
        go(nodes)
    }
    return Built(text, said.toString(), inline)
}

private fun flatLength(nodes: List<Inline>): Int = nodes.sumOf {
    when (it) {
        is Inline.Text -> it.v.length
        is Inline.Code -> it.v.length
        is Inline.MathInline -> it.v.length
        is Inline.Mention -> it.v.length + 1
        Inline.Br -> 1
        is Inline.Strong -> flatLength(it.c)
        is Inline.Em -> flatLength(it.c)
        is Inline.Del -> flatLength(it.c)
        is Inline.Spoiler -> flatLength(it.c)
        is Inline.Link -> flatLength(it.c)
    }
}

@Composable
private fun InlineText(nodes: List<Inline>, look: Look, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = LocalMessageStyle.current, align: TextAlign = TextAlign.Unspecified, last: LastLine? = null) {
    val built = remember(nodes, look.revealed, look.known, look.content) { build(nodes, look) }
    val hasSpoiler = built.said != built.text.text
    val sheet = sheetHere()
    val found = LocalFoundWords.current
    MarkedText(
        remember(built, found, sheet) { built.text.withFound(found, sheet.colour) }, sheet.ink,
        modifier = if (hasSpoiler) modifier.testTag(MdTags.Spoiler).semantics { contentDescription = built.said } else modifier,
        style = style,
        textAlign = align,
        inlineContent = built.inline,
        onTextLayout = { last?.layout = it },
    )
}

/**
 * A message written in the Markdown subset, drawn natively (no HTML, no web view). Colours follow
 * the surrounding content colour; code blocks sit on their own surface. A link opens nothing on
 * the first tap: it shows the whole address, and only "Open link" calls [openUrl].
 * [isMember] tells, for a lowercase name (spaces as underscores), whether a mention names a known member.
 */
@Composable
fun MarkdownView(
    blocks: List<Block>,
    modifier: Modifier = Modifier,
    isMember: (String) -> Boolean = { false },
    openUrl: (String) -> Unit = LocalUriHandler.current.let { handler -> { handler.openUri(it) } },
) {
    val scheme = MaterialTheme.colorScheme
    val s = LocalStrings.current.md
    val content = LocalContentColor.current
    var revealed by remember { mutableStateOf(emptySet<Inline.Spoiler>()) }
    var pending by remember { mutableStateOf<String?>(null) }
    val rich = LocalRichRenderers.current
    val look = Look(
        content = content,
        codeBg = content.copy(alpha = 0.14f),
        hidden = content.copy(alpha = 0.4f),
        shown = content.copy(alpha = 0.14f),
        known = isMember,
        revealed = revealed,
        reveal = { revealed = revealed + it },
        openLink = { pending = it },
        spoilerLabel = s.spoilerHidden,
        rich = rich,
        draws = LocalDrawsEmoji.current,
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
        val last = LocalLastLine.current
        blocks.forEachIndexed { i, b -> if (b is Block.P) InlineText(b.c, look, last = last.takeIf { i == blocks.lastIndex }) else BlockView(b, look) }
    }
    pending?.let { url ->
        QxSheet(onDismiss = { pending = null }) {
            Column(Modifier.padding(horizontal = SpaceTokens.XLarge, vertical = SpaceTokens.Large).testTag(MdTags.LinkSheet), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
                Text(s.linkAddress, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Text(url, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()))
                Button({ pending = null; openUrl(url) }, Modifier.testTag(MdTags.OpenLink)) { Text(s.linkOpen) }
            }
        }
    }
}

@Composable
private fun BlockView(b: Block, look: Look) {
    when (b) {
        is Block.P -> InlineText(b.c, look)
        is Block.H -> {
            val t = MaterialTheme.typography
            val style = when (b.level) { 1 -> t.titleLarge; 2 -> t.titleMedium; 3 -> t.titleSmall; else -> LocalMessageStyle.current }
            InlineText(b.c, look, style = style.copy(fontWeight = FontWeight.Bold))
        }
        is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(look.content.copy(alpha = 0.5f)))
            Column(Modifier.padding(start = SpaceTokens.Small), verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) { b.c.forEach { BlockView(it, look) } }
        }
        is Block.Ul -> ListView(b.items, false, look)
        is Block.Ol -> ListView(b.items, true, look)
        is Block.Code -> CodeBlock(b.lang, b.v)
        is Block.MathBlock -> look.rich.mathBlock?.invoke(b.v) ?: CodeBlock("", b.v)
        is Block.Diagram -> look.rich.diagram?.invoke(b.lang, b.v) ?: CodeBlock("", b.v)
        is Block.Table -> TableView(b, look)
    }
}

@Composable
private fun ListView(items: List<List<Block>>, ordered: Boolean, look: Look) {
    Column(verticalArrangement = Arrangement.spacedBy(SpaceTokens.XXSmall)) {
        items.forEachIndexed { n, item ->
            Row {
                Text(if (ordered) "${n + 1}." else "•", Modifier.width(24.dp), style = LocalMessageStyle.current)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SpaceTokens.XXSmall)) { item.forEach { BlockView(it, look) } }
            }
        }
    }
}

/** Code on its own surface, colours only (the font stays SN Pro), with a Copy button. */
@Composable
private fun CodeBlock(lang: String, code: String) {
    val scheme = MaterialTheme.colorScheme
    val extra = MaterialTheme.extraColors
    val s = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    val colors = mapOf(
        TokenKind.Keyword to scheme.primary, TokenKind.String to scheme.tertiary, TokenKind.Comment to scheme.onSurfaceVariant,
        TokenKind.Number to scheme.secondary, TokenKind.Literal to extra.success, TokenKind.Type to extra.warning,
    )
    val text = remember(lang, code, colors) {
        buildAnnotatedString {
            for (t in highlight(lang, code)) {
                val c = colors[t.kind]
                if (c == null) append(t.text) else withStyle(SpanStyle(color = c)) { append(t.text) }
            }
        }
    }
    Surface(Modifier.fillMaxWidth().testTag(MdTags.Code), shape = MaterialTheme.shapes.medium, color = scheme.surface, contentColor = scheme.onSurface) {
        Column(Modifier.padding(start = SpaceTokens.Medium, top = SpaceTokens.XSmall, bottom = SpaceTokens.Small)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(lang, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ clipboard.setText(AnnotatedString(code)) }, Modifier.testTag(MdTags.CopyCode)) {
                    Icon(QxIcons.Copy, contentDescription = s.md.copyCode, Modifier.padding(SpaceTokens.XSmall))
                }
            }
            Box(Modifier.horizontalScroll(rememberScrollState()).padding(end = SpaceTokens.Medium)) {
                Text(text, style = LocalMessageStyle.current, softWrap = false)
            }
        }
    }
}

private val CellWidth = 128.dp

@Composable
private fun TableView(t: Block.Table, look: Look) {
    val edge = look.content.copy(alpha = 0.18f)
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag(MdTags.Table)) {
        Column {
            @Composable
            fun row(cells: List<List<Inline>>, head: Boolean) = Row(if (head) Modifier.background(edge) else Modifier) {
                t.align.indices.forEach { n ->
                    val align = when (t.align[n]) { Align.Center -> TextAlign.Center; Align.Right -> TextAlign.End; else -> TextAlign.Start }
                    val base = LocalMessageStyle.current
                    InlineText(
                        cells.getOrElse(n) { emptyList() }, look,
                        Modifier.width(CellWidth).padding(horizontal = SpaceTokens.Small, vertical = SpaceTokens.XSmall),
                        style = if (head) base.copy(fontWeight = FontWeight.Bold) else base, align = align,
                    )
                }
            }
            row(t.head, true)
            t.rows.forEach {
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(edge))
                row(it, false)
            }
        }
    }
}
