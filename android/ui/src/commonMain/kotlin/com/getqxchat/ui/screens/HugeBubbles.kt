package com.getqxchat.ui.screens

import androidx.compose.material3.rememberSliderState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.pages
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.sheetOf

// A page of the settings: one subject is open as a huge bubble, the others wait at the edges.
// Sizes and rules:

/** The colours of the pages: every one goes through the family's rule. */
internal enum class Seed(val rgb: Int) {
    Security(0x00695c), Notifications(0x8a6417), Devices(0x55702a), Calm(0x37474f), About(0x1c71d8), Blue(0x2f6299), Red(0x9c3b3b), Rose(0x8c2f42),
}

@Composable
internal fun Seed.sheet(): Sheet {
    val dark = MaterialTheme.isDark
    return remember(this, dark) { sheetOf(rgb, dark) }
}

/** One thing a page changes. */
internal class Subject(
    val key: String,
    /** On its pill. */
    val name: String,
    val seed: Seed,
    /** The line at the top of the open bubble; null when what is in it says it. */
    val title: String? = null,
    /** Beside the name on the pill: a sign, or a small piece of the real thing. */
    val sign: (@Composable () -> Unit)? = null,
    /** The sign stands after the name. */
    val signLast: Boolean = false,
    val height: Dp = 54.dp,
    /** The real thing that changes, above the choices on a phone and beside them on a computer. */
    val shown: (@Composable (Modifier) -> Unit)? = null,
    /** Further choices, behind "Plus". */
    val more: (@Composable ColumnScope.() -> Unit)? = null,
    val body: @Composable ColumnScope.() -> Unit,
)

/** Where the open line of the list stands on a computer, so that the page's bubble is one surface with it. */
@Stable
class OpenLine { var top by mutableFloatStateOf(Float.NaN); var bottom by mutableFloatStateOf(Float.NaN) }

private val PageRound = 24.dp
private val Between = 15.dp

/** Behind the clock too: the colour goes on above the page. */
internal fun Modifier.headBehindClock(colour: Color): Modifier = drawBehind { drawRect(colour, Offset(0f, -120.dp.toPx()), Size(size.width, 120.dp.toPx() + 1f)) }

/** The open bubble a page came from, held by the edge under the clock. */
internal fun Modifier.headSurface(colour: Color): Modifier = headBehindClock(colour)
    .drawWithCache {
        val r = Round.toPx()
        val h = Hollow.toPx()
        val path = Path().apply {
            moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - r)
            quadraticTo(size.width, size.height, size.width - r, size.height)
            lineTo(h, size.height); quadraticTo(0f, size.height, 0f, size.height + h); close()
        }
        val left = layoutDirection == LayoutDirection.Ltr
        onDrawBehind { if (left) drawPath(path, colour) else scale(-1f, 1f, Offset(size.width / 2, size.height / 2)) { drawPath(path, colour) } }
    }

/** The page's name: the open bubble it came from, held by the edge, with the way back. */
@Composable
internal fun PageHead(title: String, sheet: Sheet, back: (() -> Unit)?) = Box(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth(0.95f).headSurface(sheet.colour)
            .heightIn(min = 68.dp).padding(start = if (back == null) 24.dp else 6.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        back?.let { IconButton(it) { Icon(QxIcons.Back, LocalStrings.current.actionBack, tint = sheet.ink) } }
        WholeWords(title, Modifier.padding(start = 6.dp).semantics { heading() }, color = sheet.ink, style = familyType(22, 700, 1.2f))
    }
}

/** A page of [subjects]; [open] is the key of the large one. [wide]: beside the list on a computer, tied to its [line] and of its colour, [page]. */
@Composable
internal fun HugeBubbles(subjects: List<Subject>, open: String?, setOpen: (String) -> Unit, wide: Boolean, page: Sheet, line: OpenLine, modifier: Modifier = Modifier) {
    val current = subjects.firstOrNull { it.key == open } ?: subjects.first()
    var more by rememberSaveable { mutableStateOf<String?>(null) }
    if (wide) Tabs(subjects, current, { setOpen(it.key) }, more == current.key, { more = current.key }, page, line, modifier)
    else Stack(subjects, current, { more = null; setOpen(it.key) }, more == current.key, { more = current.key }, page, modifier)
}

@Composable
private fun Stack(subjects: List<Subject>, current: Subject, open: (Subject) -> Unit, more: Boolean, showMore: () -> Unit, page: Sheet, modifier: Modifier) {
    val scroll = rememberScrollState()
    val tops = remember { mutableStateMapOf<String, Int>() }
    val margin = with(LocalDensity.current) { Between.roundToPx() }
    // Opened further, the bubble comes up under the head.
    LaunchedEffect(more) { if (more) tops[current.key]?.let { scroll.animateScrollTo(it - margin) } }
    Column(modifier.fillMaxSize().verticalScroll(scroll).padding(top = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(Between)) {
        subjects.forEachIndexed { i, one ->
            key(one.key) {
                val atEnd = i % 2 == 0
                val large = one === current
                // The chat it shows and the choices under it are one surface.
                val sheet = if (large && one.shown != null) page else one.seed.sheet()
                Box(Modifier.fillMaxWidth().onPlaced { tops[one.key] = it.positionInParent().y.toInt() }, contentAlignment = if (atEnd) Alignment.TopEnd else Alignment.TopStart) {
                    Box(Modifier.heldByEdge(sheet.colour, Round, atEnd).animateContentSize(MaterialTheme.motionScheme.slowSpatialSpec())) {
                        CompositionLocalProvider(LocalSheet provides sheet) {
                            if (large) Large(one, more, showMore, Modifier.fillMaxWidth(0.95f))
                            else Waiting(one, sheet, Modifier.widthIn(max = 480.dp)) { open(one) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Large(one: Subject, more: Boolean, showMore: () -> Unit, modifier: Modifier) = Column(modifier.testTag(Tags.subject(one.key))) {
    one.shown?.invoke(Modifier.fillMaxWidth().height(228.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.7f)))
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { Inside(one, more, showMore) }
}

@Composable
private fun ColumnScope.Inside(one: Subject, more: Boolean, showMore: () -> Unit) {
    one.title?.let { SubjectTitle(it) }
    one.body(this)
    one.more?.let { if (more) it() else MoreButton(showMore) }
}

@Composable
internal fun SubjectTitle(text: String) = WholeWords(text, Modifier.semantics { heading() }, color = sheetHere().ink, style = familyType(20, 550, 1.25f))

@Composable
private fun Waiting(one: Subject, sheet: Sheet, modifier: Modifier, tab: Boolean = false, open: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    Row(
        modifier.clip(RoundedCornerShape(Round)).clickable(touches, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = open).ring(touches, sheet.ink, Round)
            .semantics { expand { open(); true } }.testTag(Tags.subject(one.key)).heightIn(min = one.height).padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // A tab is narrow: its name has the room first, its sign what is left.
        val sign: @Composable () -> Unit = { one.sign?.let { if (tab) Box(Modifier.weight(1f, fill = false)) { it() } else it() } }
        if (!one.signLast) sign()
        WholeWords(one.name, if (tab) Modifier else Modifier.weight(1f, fill = false), color = sheet.ink, style = familyType(18, 631, 1.2f))
        if (one.signLast) sign()
    }
}

/** On a computer the other subjects hang from the upper edge and stand on the lower one; the open one is beside its line. */
@Composable
private fun Tabs(subjects: List<Subject>, current: Subject, open: (Subject) -> Unit, more: Boolean, showMore: () -> Unit, sheet: Sheet, line: OpenLine, modifier: Modifier) {
    val others = subjects.filter { it !== current }
    val above = others.take((others.size + 1) / 2)
    val below = others.drop(above.size)
    BoxWithConstraints(modifier.fillMaxSize()) { Column(Modifier.fillMaxSize()) {
        // A small window: the picture above its choices, as on a phone.
        val beside = this@BoxWithConstraints.maxWidth >= 720.dp
        TabRow(above, open, hanging = true)
        CompositionLocalProvider(LocalSheet provides sheet) {
            BesideLine(sheet, line, Modifier.weight(1f).fillMaxWidth().padding(top = if (above.isEmpty()) 8.dp else 16.dp, bottom = if (below.isEmpty()) 8.dp else 16.dp, end = 8.dp), whole = beside && current.shown != null) {
                val shown = current.shown
                if (shown != null && !beside) Column(Modifier.verticalScroll(rememberScrollState())) { Large(current, more, showMore, Modifier.fillMaxWidth()) }
                else if (shown == null) {
                    Column(Modifier.widthIn(max = 590.dp).testTag(Tags.subject(current.key)).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Inside(current, more, showMore)
                    }
                } else {
                    Row(Modifier.fillMaxSize().testTag(Tags.subject(current.key)), verticalAlignment = Alignment.CenterVertically) {
                        shown(Modifier.weight(1f).widthIn(max = 546.dp).fillMaxHeight().padding(start = 16.dp, bottom = 16.dp))
                        Column(Modifier.width(340.dp).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 24.dp, top = 22.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { Inside(current, more, showMore) }
                    }
                }
            }
        }
        TabRow(below, open, hanging = false)
    } }
}

/** One surface as large as its content, centred on the open line of the list and joined to it. */
@Composable
internal fun BesideLine(sheet: Sheet, line: OpenLine, modifier: Modifier, whole: Boolean = false, content: @Composable () -> Unit) {
    var top by remember { mutableFloatStateOf(0f) }
    Box(modifier.onGloballyPositioned { top = it.positionInRoot().y }) {
        var y by remember { mutableFloatStateOf(0f) }
        Box(
            Modifier.layout { measurable, room ->
                val p = measurable.measure(room.copy(minWidth = 0, minHeight = if (whole) room.maxHeight else 0))
                val middle = (line.top + line.bottom) / 2 - top
                val at = if (middle.isNaN()) 0f else (middle - p.height / 2f).coerceIn(0f, (room.maxHeight - p.height).toFloat().coerceAtLeast(0f))
                layout(p.width, p.height) { y = at; p.place(0, at.toInt()) }
            }.drawBehind {
                val r = PageRound.toPx()
                // Straight where the line comes in.
                val high = if (line.top.isNaN()) r else (line.top - top - y).coerceIn(0f, r)
                val low = if (line.bottom.isNaN()) r else (size.height - (line.bottom - top - y)).coerceIn(0f, r)
                val path = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(high), CornerRadius(r), CornerRadius(r), CornerRadius(low))) }
                if (layoutDirection == LayoutDirection.Ltr) drawPath(path, sheet.colour) else scale(-1f, 1f) { drawPath(path, sheet.colour) }
            },
        ) { content() }
    }
}

@Composable
private fun TabRow(tabs: List<Subject>, open: (Subject) -> Unit, hanging: Boolean) {
    if (tabs.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = if (hanging) Alignment.Top else Alignment.Bottom) {
        for (one in tabs) key(one.key) {
            val sheet = one.seed.sheet()
            Box(
                Modifier.weight(1f, fill = false).drawWithCache {
                    val path = Path().apply { moveTo(-Hollow.toPx(), 0f); tab(0f, size.width, size.height, Round.toPx(), Hollow.toPx()); close() }
                    onDrawBehind { if (hanging) drawPath(path, sheet.colour) else scale(1f, -1f) { drawPath(path, sheet.colour) } }
                },
            ) { CompositionLocalProvider(LocalSheet provides sheet) { Waiting(one, sheet, Modifier.heightIn(min = 72.dp), tab = true) { open(one) } } }
        }
    }
}

/** The ring the keyboard's focus draws. */
@Composable
internal fun Modifier.ring(touches: MutableInteractionSource, ink: Color, corner: Dp): Modifier {
    val focused = keyboardFocus(touches)
    return drawWithContent { drawContent(); if (focused?.value == true) focusRing(ink, corner) }
}

/** What a group of choices is about. */
@Composable
internal fun SmallTitle(text: String) = Text(text, Modifier.padding(top = 4.dp).semantics { heading() }, color = sheetHere().quiet, style = familyType(16, 550, 1.3f))

/** A sentence that explains. */
@Composable
internal fun Says(text: String, strong: Boolean = false) = Text(text, color = sheetHere().ink, style = familyType(if (strong) 18 else 16, if (strong) 700 else 550, 1.4f))

/** One of several: the chosen one is the full one. As many beside each other as fit, [columns] at most; the last line fills up. */
@Composable
internal fun <T> Choices(values: List<T>, selected: T?, name: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, columns: Int = 2, enabled: Boolean = true, icon: ((T) -> ImageVector?)? = null) {
    val sheet = sheetHere()
    Layout(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        content = {
            for (v in values) {
                val on = v == selected
                val touches = remember { MutableInteractionSource() }
                val ink = if (on) sheet.colour else if (enabled) sheet.ink else sheet.quiet
                Row(
                    Modifier.clip(RoundedCornerShape(Round)).background(if (on) sheet.ink else sheet.hollow)
                        .selectable(on, touches, androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = Role.RadioButton) { onSelect(v) }
                        .ring(touches, ink, Round).heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    icon?.invoke(v)?.let { Icon(it, null, Modifier.size(24.dp), tint = ink) }
                    Text(name(v), color = ink, style = familyType(17, 631, 1.2f), textAlign = TextAlign.Center)
                }
            }
        },
    ) { parts, room ->
        val gap = 10.dp.roundToPx()
        val width = room.maxWidth
        fun share(n: Int) = (width - gap * (n - 1)) / n
        val widest = parts.maxOfOrNull { it.maxIntrinsicWidth(56.dp.roundToPx()) } ?: 0
        val n = (minOf(columns, parts.size) downTo 1).firstOrNull { widest <= share(it) } ?: 1
        val rows = parts.chunked(n).map { row ->
            val each = share(row.size)
            val high = row.maxOf { it.minIntrinsicHeight(each) }
            row.map { it.measure(androidx.compose.ui.unit.Constraints.fixed(each, high)) }
        }
        layout(width, rows.sumOf { it.first().height } + gap * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            for (row in rows) {
                row.forEachIndexed { i, p -> p.placeRelative(i * (p.width + gap), y) }
                y += row.first().height + gap
            }
        }
    }
}

/** A value on a scale: a bar whose full end says it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> Bar(stops: List<T>, value: T, label: (T) -> String, onChange: (T) -> Unit, name: String, modifier: Modifier = Modifier) {
    val sheet = sheetHere()
    val at = stops.indexOf(value).coerceAtLeast(0)
    val style = familyType(16, 700, 1.2f)
    val measurer = rememberTextMeasurer()
    val words = stops.map(label)
    val density = LocalDensity.current
    val end = remember(words, density, style) { with(density) { words.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } + 24.dp }.coerceAtLeast(56.dp)
    val past = lerp(sheet.colour, sheet.ink, 0.3f)
    val touches = remember { MutableInteractionSource() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val state = rememberSliderState(at.toFloat(), (stops.size - 2).coerceAtLeast(0), 0f..stops.lastIndex.coerceAtLeast(1).toFloat())
    LaunchedEffect(at) { state.value = at.toFloat() }
    Slider(
        state,
        onValueChange = { v ->
            state.value = v
            stops[(v + 0.5f).toInt().coerceIn(0, stops.lastIndex)].let { if (it != value) onChange(it) }
        },
        interactionSource = touches,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(sheet.hollow).ring(touches, sheet.ink, 18.dp).semantics { contentDescription = name; stateDescription = label(value) },
        thumb = {
            Box(Modifier.width(end).heightIn(min = 50.dp).clip(RoundedCornerShape(18.dp)).background(sheet.ink), contentAlignment = Alignment.Center) {
                Text(label(value), color = sheet.colour, style = style, maxLines = 1)
            }
        },
        track = {
            Box(
                Modifier.fillMaxWidth().height(50.dp).drawBehind {
                    val last = stops.lastIndex.coerceAtLeast(1)
                    val half = end.toPx() / 2
                    val x = size.width * at / last
                    drawRect(past, Offset(if (rtl) size.width - x else -half, 0f), Size(x + half, size.height))
                    for (i in stops.indices) if (i != at) drawCircle(sheet.ink, 3.dp.toPx(), Offset((size.width * i / last).let { if (rtl) size.width - it else it }, size.height / 2))
                },
            )
        },
    )
}

/** One thing on or off, said in a sentence: a full disc with a tick, or an empty one. */
@Composable
internal fun Tick(text: String, on: Boolean, change: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val sheet = sheetHere()
    val touches = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).toggleable(on, touches, androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = Role.Switch, onValueChange = change)
            .ring(touches, sheet.ink, Round).heightIn(min = 56.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(46.dp).then(if (on) Modifier.background(sheet.ink, CircleShape) else Modifier.border(2.5.dp, sheet.quiet, CircleShape)), contentAlignment = Alignment.Center) {
            if (on) Icon(QxIcons.Check, null, Modifier.size(24.dp), tint = sheet.colour)
        }
        Text(text, Modifier.weight(1f), color = if (enabled) sheet.ink else sheet.quiet, style = familyType(17, 550, 1.3f))
    }
}

/** A line that leads further, or only says a value. */
@Composable
internal fun Way(text: String, icon: ImageVector?, modifier: Modifier = Modifier, value: String? = null, chevron: Boolean = true, go: (() -> Unit)? = null) {
    val sheet = sheetHere()
    val touches = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth()
            // Its light and its ring stand off the text, which stays on the page's edge.
            .layout { m, room -> val by = 10.dp.roundToPx(); val p = m.measure(room.offset(horizontal = 2 * by)); layout(p.width - 2 * by, p.height) { p.place(-by, 0) } }
            .clip(RoundedCornerShape(Hollow))
            .then(if (go == null) Modifier else Modifier.clickable(touches, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = go).ring(touches, sheet.ink, Hollow))
            .heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(24.dp), tint = sheet.ink) }
        // Under its name where the value has no room beside it.
        androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            WholeWords(text, Modifier.padding(end = 10.dp), color = sheet.ink, style = familyType(17, 631, 1.25f))
            value?.let { Text(it, color = sheet.quiet, style = familyType(16, 550, 1.3f)) }
        }
        if (go != null && chevron) Icon(QxIcons.ChevronRight, null, Modifier.size(22.dp), tint = sheet.ink)
    }
}

@Composable
private fun ColumnScope.MoreButton(show: () -> Unit) {
    val sheet = sheetHere()
    val touches = remember { MutableInteractionSource() }
    Row(
        Modifier.align(Alignment.End).clip(RoundedCornerShape(Hollow)).clickable(touches, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = show).ring(touches, sheet.ink, Hollow)
            .testTag(Tags.More).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(LocalStrings.current.pages.more, color = sheet.ink, style = familyType(17, 631))
        Icon(QxIcons.ExpandMore, null, Modifier.size(22.dp), tint = sheet.ink)
    }
}

/** A question asked in a sheet: what happens, then the way back (focused first) and the act by its name. */
@Composable
internal fun AskSheet(title: String, says: List<String>, yes: String, onYes: () -> Unit, onDismiss: () -> Unit, tag: String, seed: Seed = Seed.Red, yesTag: String = "", more: @Composable () -> Unit = {}) {
    val sheet = seed.sheet()
    QxSheet(onDismiss, Modifier.testTag(tag), colour = sheet.colour) {
        val first = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
        CompositionLocalProvider(LocalSheet provides sheet) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WholeWords(title, Modifier.semantics { heading() }, color = sheet.ink, style = familyType(22, 700, 1.2f))
                for (one in says) Says(one)
                more()
                Spacer(Modifier.height(4.dp))
            }
            // Words may scroll; the two answers never leave the screen.
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(LocalStrings.current.pages.cancel, sheet, full = false, modifier = Modifier.focusRequester(first), onClick = onDismiss)
                SheetButton(yes, sheet, modifier = Modifier.testTag(yesTag), onClick = onYes)
            }
        }
    }
}

/** A chat to choose among others: its face, its name, a disc that fills. */
@Composable
internal fun PickRow(c: com.getqxchat.ui.core.Contact, picture: com.getqxchat.ui.theme.Picture?, on: Boolean, tag: String, enabled: Boolean = true, note: String? = null, toggle: () -> Unit) {
    val sheet = sheetHere()
    val touches = remember { MutableInteractionSource() }
    val ink = if (enabled) sheet.ink else sheet.quiet
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).toggleable(on, touches, androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = Role.Checkbox) { toggle() }.ring(touches, sheet.ink, Round).testTag(tag)
            .heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Face(c.displayName, picture, 48.dp, group = c.group != null)
        Column(Modifier.weight(1f)) {
            Text(c.displayName, color = ink, style = familyType(17, 631, 1.25f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            note?.let { Text(it, color = sheet.quiet, style = familyType(14, 550, 1.3f)) }
        }
        Box(Modifier.size(28.dp).then(if (on) Modifier.background(sheet.ink, CircleShape) else Modifier.border(2.5.dp, if (enabled) sheet.ink else sheet.quiet.copy(alpha = 0.5f), CircleShape)), contentAlignment = Alignment.Center) {
            if (on) Icon(QxIcons.Check, null, Modifier.size(18.dp), tint = sheet.colour)
        }
    }
}
