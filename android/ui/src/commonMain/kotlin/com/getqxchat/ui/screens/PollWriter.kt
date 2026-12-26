package com.getqxchat.ui.screens

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.semantics.error
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.state.PollDraft
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet

/** Most poll options the core takes. */
private const val MAX_POLL_OPTIONS = 10

/** Bytes, as the core counts them: the question, one answer, the whole poll. */
private const val MAX_QUESTION = 300
private const val MAX_ANSWER = 100
private const val MAX_POLL = 1_331

/**
 * Writes a poll in the shape it will have: a question and 2 to 10 answers on the page's colour, whose spine
 * runs down into the bar. It stands where messages are written.
 */
@Composable
fun PollComposerContent(post: (String, List<String>, Boolean) -> Unit, onDismiss: () -> Unit, draft: PollDraft = remember { PollDraft() }) = PollWriter(draft, sheetHere(), post, onDismiss)

@Composable
internal fun PollWriter(draft: PollDraft, page: Sheet, post: (String, List<String>, Boolean) -> Unit, close: () -> Unit) {
    val s = LocalStrings.current
    val g = s.groups
    val t = s.groupPage
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    val own = remember(scheme, dark) { surfaceSheet(scheme.surfaceContainerHigh, scheme.onSurface, dark) }
    val options = draft.options
    val written = options.filter { it.isNotBlank() }
    fun bytes(text: String) = text.trim().encodeToByteArray().size
    val questionLong = bytes(draft.question) > MAX_QUESTION
    val allLong = bytes(draft.question) + written.sumOf(::bytes) > MAX_POLL
    val long = questionLong || allLong || options.any { bytes(it) > MAX_ANSWER }
    val ready = draft.question.isNotBlank() && written.size >= 2 && !long
    val rows = remember { mutableStateMapOf<Int, FocusRequester>() }
    var next by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(next) { next?.let { withFrameNanos { }; runCatching { rows[it]?.requestFocus() }; next = null } }
    fun add(at: Int) { if (options.size < MAX_POLL_OPTIONS) { options.add(at, ""); next = at } }
    @Composable
    fun field(text: String, change: (String) -> Unit, label: String, tag: String, modifier: Modifier, big: Boolean, wrong: Boolean, go: () -> Unit, back: () -> Boolean = { false }) = BasicTextField(
        text, change, modifier.testTag(tag).semantics { contentDescription = label; if (wrong) error(t.tooLong) }.onPreviewKeyEvent { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.Enter || e.key == Key.NumPadEnter -> { go(); true }
                e.key == Key.Backspace && text.isEmpty() -> back()
                else -> false
            }
        },
        textStyle = familyType(if (big) 19 else 16, if (big) 700 else 550, 1.3f).copy(color = if (wrong) scheme.error else own.ink), cursorBrush = SolidColor(own.ink), maxLines = if (big) 4 else 1, singleLine = !big,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { go() }),
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = 48.dp).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text(label, Modifier.clearAndSetSemantics {}, color = own.quiet, style = familyType(if (big) 19 else 16, if (big) 700 else 550, 1.3f))
                inner()
            }
        },
    )
    val large = LocalDensity.current.fontScale > 1.3f
    // The keyboard takes half of a phone: what is said to voters then waits after the answers.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val head = @Composable {
        Row(Modifier.fillMaxWidth().hollowUnder(own.colour).background(own.colour, RoundedCornerShape(topStart = Round, topEnd = Round, bottomStart = Round)).padding(start = WriterSpine + 14.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            field(draft.question, { draft.question = it }, g.question, Tags.PollQuestion, Modifier.weight(1f), big = true, wrong = questionLong, go = { next = 0 })
            BarIcon(QxIcons.Close, s.close, Tags.PollClose, own, onClick = close)
        }
    }
    val note = @Composable { Text(g.notAnonymous, Modifier.padding(horizontal = 8.dp), color = page.quiet, style = familyType(13, 550, 1.3f)) }
    Column(Modifier.fillMaxWidth().testTag(Tags.PollComposer).background(page.colour).imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // What closes it stays in view; the answers scroll. Large text leaves no room for that.
        if (!large) head()
        Column(Modifier.weight(1f, fill = false).layout { m, c -> val gap = 10.dp.roundToPx(); val p = m.measure(c); layout(p.width, (p.height - gap).coerceAtLeast(0)) { p.place(0, -gap) } }.verticalScroll(rememberScrollState())) {
            if (large) Box(Modifier.padding(top = 10.dp)) { head() }
            options.forEachIndexed { i, o ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(WriterSpine), contentAlignment = Alignment.Center) { Icon(if (draft.multi) QxIcons.CheckBoxBlank else QxIcons.Circle, null, Modifier.size(24.dp), tint = if (bytes(o) > MAX_ANSWER) scheme.error else page.ink) }
                    Row(Modifier.weight(1f).background(own.colour).heightIn(min = 48.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val focus = remember { FocusRequester() }
                        rows[i] = focus
                        field(
                            o, { options[i] = it }, g.option(i + 1), Tags.pollOption(i), Modifier.weight(1f).focusRequester(focus), big = false, wrong = bytes(o) > MAX_ANSWER,
                            go = { if (i + 1 < options.size) next = i + 1 else if (o.isNotBlank()) add(i + 1) },
                            back = { if (options.size > 2) { options.removeAt(i); next = (i - 1).coerceAtLeast(0); true } else false },
                        )
                        if (options.size > 2) BarIcon(QxIcons.Close, "${t.removeAnswer} (${i + 1})", Tags.pollOption(i) + "-remove", own) { options.removeAt(i) }
                    }
                }
            }
            val more = options.size < MAX_POLL_OPTIONS
            Row(Modifier.fillMaxWidth().then(if (more) Modifier.clickable(role = Role.Button) { add(options.size) }.testTag(Tags.PollAdd) else Modifier), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(WriterSpine), contentAlignment = Alignment.Center) { if (more) Icon(QxIcons.Add, null, Modifier.size(24.dp), tint = page.ink) }
                Box(Modifier.weight(1f).background(own.colour, RoundedCornerShape(bottomStart = Round, bottomEnd = Round)).heightIn(min = if (more) 48.dp else Round).padding(horizontal = 14.dp, vertical = if (more) 10.dp else 0.dp), contentAlignment = Alignment.CenterStart) {
                    if (more) Text(t.addAnswer, color = own.quiet, style = familyType(16, 550, 1.3f))
                }
            }
            if (typing) Box(Modifier.padding(top = 10.dp)) { note() }
        }
        if (long) Text(t.tooLong, Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = page.ink, style = familyType(15, 631, 1.3f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(page.hollow).toggleable(draft.multi, role = Role.Switch) { draft.multi = it }.semantics { contentDescription = g.multi }.testTag(Tags.PollMulti).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(if (draft.multi) QxIcons.CheckBoxBlank else QxIcons.Circle, null, Modifier.size(22.dp), tint = page.ink)
                Text(if (draft.multi) t.severalAnswers else t.oneAnswer, color = page.ink, style = familyType(15, 631, 1.25f))
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (ready) page.ink else page.hollow).clickable(enabled = ready, role = Role.Button) { close(); post(draft.question.trim(), options.toList(), draft.multi) }.testTag(Tags.Submit),
                contentAlignment = Alignment.Center,
            ) { Icon(QxIcons.Send, g.post, Modifier.size(24.dp), tint = if (ready) page.colour else page.quiet) }
        }
        // Said before anybody votes: who chose what is seen.
        if (!typing) note()
    }
}

private val WriterSpine = 56.dp

/** Hollow where the question meets the answers under it. */
private fun Modifier.hollowUnder(colour: Color): Modifier = drawBehind {
    val h = Hollow.toPx()
    val ltr = layoutDirection == LayoutDirection.Ltr
    val x = if (ltr) WriterSpine.toPx() else size.width - WriterSpine.toPx()
    val out = if (ltr) x - h else x + h
    drawPath(Path().apply { moveTo(out, size.height); lineTo(x, size.height); lineTo(x, size.height + h); quadraticTo(x, size.height, out, size.height); close() }, colour)
}
