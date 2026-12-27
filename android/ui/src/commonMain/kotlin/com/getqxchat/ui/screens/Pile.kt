@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import com.getqxchat.ui.i18n.verifying
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.problemOf
import com.getqxchat.ui.theme.FamilyIcons
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.sheetOf
import com.getqxchat.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// Discussions without anybody yet: coloured sheets, one always open. Our code, our link, a friend's
// link, a friend's short code, and QxChat's announcements where there are any.

/** What the pile asks for. Each throws a [CoreFailure]. */
class PileActions(
    /** Our invitation link: the same one until somebody used it. */
    val link: suspend () -> String = { throw CoreFailure.Network },
    val qr: (String) -> QrMatrix = { QrMatrix(0, emptyList()) },
    val newCode: suspend () -> InviteCode = { throw CoreFailure.Network },
    /** Adds whoever made it and opens the chat. */
    val useCode: suspend (String) -> Unit = { throw CoreFailure.Network },
    val useLink: suspend (String) -> Unit = { throw CoreFailure.Network },
    val now: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
)

internal enum class PileSheet(val seed: Int, val icon: ImageVector) {
    Mine(0x00695c, QxIcons.QrCode), Share(0x8a6417, QxIcons.Share), Link(0xc4402f, QxIcons.Link), Code(0x37474f, QxIcons.Key), QxChat(0x1c71d8, QxIcons.Campaign);

    /** Opens in place; QxChat leads to its channel instead. */
    val opens get() = this != QxChat
}

private fun sheetsOf(hasChannel: Boolean) = PileSheet.entries.filter { it.opens || hasChannel }

/** The colour the pile ends in, which the phone's bar goes on with. */
@Composable
internal fun pileGround(hasChannel: Boolean): Color = sheetOf(sheetsOf(hasChannel).last().seed, MaterialTheme.isDark).colour

/** What the sheets know; kept while the page is there. */
@Stable
private class PileState(val actions: PileActions, val copy: (String) -> Unit) {
    var link by mutableStateOf<String?>(null)
    var qr by mutableStateOf<QrMatrix?>(null)
    var failure by mutableStateOf<CoreFailure?>(null)
    var copied by mutableStateOf(false)

    suspend fun load() {
        while (link == null) {
            try {
                val made = actions.link()
                qr = actions.qr(made)
                link = made
                failure = null
            } catch (f: CoreFailure) {
                failure = f
                delay(RETRY_MS)
            }
        }
    }

    fun copyLink() = link?.let { copy(it); copied = true }
}

private const val RETRY_MS = 5_000L

@Composable
internal fun Pile(state: Phase.Chats, actions: ChatsActions, modifier: Modifier, compact: Boolean) {
    val s = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    val pile = remember(actions.pile) { PileState(actions.pile) { clipboard.setText(AnnotatedString(it)) } }
    // Back on the network, it asks again at once.
    LaunchedEffect(pile, state.connection) { pile.load() }
    val typing by keyboardOpen()
    BoxWithConstraints(modifier) {
        val short = typing && maxHeight < 420.dp
        Column(Modifier.fillMaxSize().testTag(Tags.EmptyChats)) {
            // With the keyboard on a small phone the sheet has the whole height.
            if (!short) Box(Modifier.padding(top = if (compact) 0.dp else 12.dp, end = if (compact) 0.dp else 12.dp)) {
                ChatsTitle(compact, start = if (compact) 20.dp else 24.dp) {
                    actions.saved?.let { TitleIcon(QxIcons.Star, s.verifying.kept, Tags.SavedMessages, it) }
                    if (compact) MyButton(state, actions.openSettings)
                }
            }
            if (hasNotices(state)) Notices(state, actions)
            if (!short) Spacer(Modifier.height(if (compact) 11.dp else 8.dp))
            Ways(pile, state.hasChannel, actions.openAnnouncements, compact, Modifier.weight(1f))
        }
    }
}

/**
 * The same ways once there are friends (U8), for "new chat" and "add a contact": the bands of the empty page,
 * under a head with what a group needs.
 */
@Composable
internal fun InvitePage(
    state: Phase.Chats, actions: PileActions, close: () -> Unit, newGroup: () -> Unit, joinGroup: () -> Unit, compact: Boolean, modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    val pile = remember(actions) { PileState(actions) { clipboard.setText(AnnotatedString(it)) } }
    LaunchedEffect(pile, state.connection) { pile.load() }
    val c = newGroupSheet(false)
    val typing by keyboardOpen()
    BoxWithConstraints(modifier) {
        val short = typing && maxHeight < 560.dp
        // On a phone the buttons lie on the page's ground; the last band's colour is only for the bar under it.
        Column(Modifier.fillMaxSize().then(if (compact) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier).testTag(Tags.InvitePage)) {
            if (!short) {
                PageHead(s.inviteTitle, c, close)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { SheetButton(s.groups.newGroup, c, full = false, modifier = Modifier.testTag(Tags.NewGroup), onClick = newGroup) }
                    Box(Modifier.weight(1f)) { SheetButton(s.groups.joinGroup, c, full = false, onClick = joinGroup) }
                }
            }
            Ways(pile, hasChannel = false, openChannel = {}, compact = compact, modifier = Modifier.weight(1f))
        }
    }
}

/** The bands: stacked on a phone, side by side where a computer has the room. */
@Composable
private fun Ways(pile: PileState, hasChannel: Boolean, openChannel: () -> Unit, compact: Boolean, modifier: Modifier) {
    var openName by rememberSaveable { mutableStateOf(PileSheet.Mine.name) }
    val open = PileSheet.valueOf(openName)
    val tap: (PileSheet) -> Unit = {
        when {
            !it.opens -> openChannel()
            it == open -> openName = PileSheet.Mine.name
            else -> openName = it.name
        }
    }
    val sheets = sheetsOf(hasChannel)
    BoxWithConstraints(
        modifier.fillMaxWidth()
            .then(if (compact) Modifier else Modifier.padding(end = PageMargin, bottom = PageMargin).clip(RoundedCornerShape(PageCorner))),
    ) {
        val measurer = rememberTextMeasurer()
        val word = familyType(21, 700)
        val density = LocalDensity.current
        val names = sheets.map { headingOf(it, false, true) }
        val closed = remember(names, density) {
            val widest = names.maxOf { n -> n.split(' ').maxOf { measurer.measure(it, word).size.width } }
            maxOf(168.dp, with(density) { widest.toDp() } + 44.dp)
        }
        if (!compact && maxWidth - closed * (sheets.size - 1) >= 440.dp) Beside(sheets, open, tap, pile, maxWidth, closed)
        else Stacked(sheets, open, tap, pile, if (compact) Dp.Unspecified else 560.dp)
    }
}

/** Whether the on-screen keyboard is open. */
@Composable
private fun keyboardOpen(): State<Boolean> {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    return remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
}

/** A field with its error and its button: while one is written in, all of it stays above the keyboard. */
@Composable
private fun InSight(modifier: Modifier, error: String?, content: @Composable ColumnScope.() -> Unit) {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val sight = remember { BringIntoViewRequester() }
    var written by remember { mutableStateOf(false) }
    LaunchedEffect(written, error, ime, density) {
        if (written) snapshotFlow { ime.getBottom(density) }.collectLatest {
            withFrameNanos {}
            sight.bringIntoView()
            // Too long for the page, with large text on a small phone: the field, its first part, whole; the rest by scrolling.
            if (error != null) sight.bringIntoView(Rect(0f, 0f, 1f, with(density) { maxOf(60.dp, 40.sp.toDp()).toPx() }))
        }
    }
    Column(modifier.bringIntoViewRequester(sight).onFocusChanged { written = it.hasFocus }, content = content)
}

@Composable
private fun headingOf(sheet: PileSheet, open: Boolean, wide: Boolean): String {
    val s = LocalStrings.current.pile
    val share = LocalPlatform.current.shareText != null && !wide
    return when (sheet) {
        PileSheet.Mine -> if (open) s.scanMe else s.myCode
        PileSheet.Share -> if (open) s.linkOnce else if (share) s.shareLink else s.copyLink
        PileSheet.Link -> s.pasteLink
        PileSheet.Code -> s.shortCode
        PileSheet.QxChat -> LocalStrings.current.appName
    }
}

/** The ground of a sheet: round where it lies over the one before, with the family's line there. */
private fun Modifier.sheetGround(colour: Color, line: Color?, side: Boolean, path: Path) = drawBehind {
    val r = Round.toPx()
    val e = if (line == null) 0f else 0.75.dp.toPx()
    fun edge() {
        path.rewind()
        if (side) {
            path.moveTo(r, size.height - e)
            path.quadraticTo(e, size.height - e, e, size.height - r)
            path.lineTo(e, r)
            path.quadraticTo(e, e, r, e)
        } else {
            path.moveTo(e, r)
            path.quadraticTo(e, e, r, e)
            path.lineTo(size.width - r, e)
            path.quadraticTo(size.width - e, e, size.width - e, r)
        }
    }
    edge()
    if (side) { path.lineTo(size.width, 0f); path.lineTo(size.width, size.height) } else { path.lineTo(size.width, size.height); path.lineTo(0f, size.height) }
    path.close()
    drawPath(path, colour)
    if (line != null) {
        edge()
        drawPath(path, line, style = Stroke(1.5.dp.toPx()))
    }
}

/** The sheets over one another, each going on to the bottom under the next. */
@Composable
private fun Stacked(sheets: List<PileSheet>, open: PileSheet, tap: (PileSheet) -> Unit, pile: PileState, column: Dp) {
    val dark = MaterialTheme.isDark
    val ink = if (dark) Color.White else Color.Black
    val scroll = rememberScrollState()
    val typing by keyboardOpen()
    // The keyboard gone, the pile lies where it lay before.
    var rest by remember { mutableStateOf(0) }
    LaunchedEffect(typing) { if (typing) rest = scroll.value else if (scroll.value != rest) scroll.animateScrollTo(rest) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val scope = rememberCoroutineScope()
    val tops = remember(sheets) { sheets.map { Animatable(Float.NaN) } }
    val at = sheets.indexOf(open)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val view = maxHeight
        Layout(
            modifier = Modifier.fillMaxSize().clipToBounds().verticalScroll(scroll),
            content = {
                sheets.forEachIndexed { i, sheet ->
                    val c = remember(sheet, dark) { sheetOf(sheet.seed, dark) }
                    val path = remember { Path() }
                    Box(Modifier.sheetGround(c.colour, if (i == 0) null else ink.copy(alpha = 0.26f), false, path))
                    Heading(sheet, sheet == open, c, pile, tap)
                    // The sheet that closes keeps its content until the next one covers it.
                    Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.TopCenter) {
                        Kept(sheet == open) { Body(sheet, c, pile, wide = false, Modifier.widthIn(max = column).fillMaxWidth()) }
                    }
                }
            },
        ) { parts, constraints ->
            val w = constraints.maxWidth
            val h = view.roundToPx()
            val fold = { i: Int, p: Int -> maxOf(p, parts[3 * i + 1].maxIntrinsicHeight(w)) }
            val shown = sheets.indices.filter { !(typing && it > at) }
            // The tallest folds that leave the open sheet its room.
            val p = listOf(66, 60, 56).map { it.dp.roundToPx() }.let { all -> all.firstOrNull { q -> h - shown.sumOf { fold(it, q) } >= 280.dp.roundToPx() } ?: all.last() }
            val folds = sheets.indices.map { fold(it, p) }
            val left = h - shown.sumOf { folds[it] } - 16.dp.roundToPx()
            val need = parts[3 * at + 2].minIntrinsicHeight(w)
            val body = maxOf(left, need)
            val total = maxOf(h, h - left + body)
            var y = 0
            val goals = sheets.indices.map { i -> y.also { y += folds[i] + if (i == at) body + 16.dp.roundToPx() else 0 } }
            val placed = sheets.indices.map { i ->
                val isOpen = i == at
                Triple(
                    parts[3 * i].measure(Constraints.fixed(w, maxOf(total - minOf(goals[i], total), folds[i]) + h)),
                    parts[3 * i + 1].measure(Constraints.fixed(w, folds[i])),
                    parts[3 * i + 2].measure(if (isOpen) Constraints.fixed(w, body) else Constraints(minWidth = w, maxWidth = w, maxHeight = body)),
                )
            }
            layout(w, total) {
                sheets.indices.forEach { i ->
                    val top = tops[i]
                    val goal = goals[i].toFloat()
                    if (top.value.isNaN()) scope.launch { top.snapTo(goal) }
                    else if (top.targetValue != goal) scope.launch { if (top.targetValue != goal) top.animateTo(goal, spec) }
                    // The last sheet stays over the bar, however far the pile goes.
                    val last = i == sheets.lastIndex && !typing && i != at
                    val now = if (last && total > h) (h - folds[i] + scroll.value).toFloat() else if (top.value.isNaN()) goal else top.value
                    val (ground, head, content) = placed[i]
                    ground.placeWithLayer(0, 0) { translationY = now }
                    head.placeWithLayer(0, 0) { translationY = now }
                    content.placeWithLayer(0, folds[i]) { translationY = now }
                }
            }
        }
    }
}

/** The sheets side by side, as on a computer. */
@Composable
private fun Beside(sheets: List<PileSheet>, open: PileSheet, tap: (PileSheet) -> Unit, pile: PileState, width: Dp, closed: Dp) {
    val dark = MaterialTheme.isDark
    val ink = if (dark) Color.White else Color.Black
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val at = sheets.indexOf(open)
    val wide = width - closed * (sheets.size - 1)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        sheets.forEachIndexed { i, sheet ->
            val c = remember(sheet, dark) { sheetOf(sheet.seed, dark) }
            val path = remember { Path() }
            val left = androidx.compose.animation.core.animateDpAsState(closed * i + if (i > at) wide - closed else 0.dp, spec)
            Box(
                Modifier.graphicsLayer { translationX = left.value.toPx() }.fillMaxSize()
                    .sheetGround(c.colour, if (i == 0) null else ink.copy(alpha = 0.26f), true, path),
            ) {
                Kept(sheet == open) {
                    BoxWithConstraints(Modifier.width(wide).fillMaxHeight().testTag(Tags.PileSheet + sheet.name)) {
                        val room = maxHeight
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = room).padding(vertical = 24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                            val mine = sheet == PileSheet.Mine
                            Column(Modifier.widthIn(max = minOf(if (mine) minOf(520.dp, maxOf(168.dp, room - 180.dp)) else 480.dp, wide - 48.dp)).fillMaxWidth(), Arrangement.spacedBy(26.dp)) {
                                val loaded = pile.link != null
                                Text(
                                    headingOf(sheet, if (mine || sheet == PileSheet.Share) loaded else true, true), Modifier.fillMaxWidth().semantics { heading() },
                                    color = c.ink, style = familyType(34, 700, 1.2f), textAlign = if (mine && loaded) TextAlign.Center else TextAlign.Start,
                                )
                                Body(sheet, c, pile, wide = true, Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                if (sheet != open) {
                    val share = sheet == PileSheet.Share
                    Column(
                        Modifier.width(closed).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                            if (share) pile.copyLink()
                            tap(sheet)
                        }.testTag(Tags.PileSheet + sheet.name).padding(start = 22.dp, top = 32.dp, end = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (sheet == PileSheet.QxChat) AppBadge(64.dp) else Icon(if (share) QxIcons.Copy else sheet.icon, null, Modifier.size(32.dp), tint = c.ink)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(headingOf(sheet, false, true), color = c.ink, style = familyType(21, 700, 1.2f))
                            if (sheet == PileSheet.QxChat) Text(LocalStrings.current.chat.announcements, color = c.quiet, style = familyType(15, 467))
                        }
                    }
                }
            }
        }
    }
}

/** Its [content] fades in as it opens and stays, out of reach, while the sheet is being covered. */
@Composable
private fun Kept(open: Boolean, content: @Composable () -> Unit) {
    var there by remember { mutableStateOf(open) }
    LaunchedEffect(open) { if (open) there = true else { delay(COVERED_MS); there = false } }
    if (!open && !there) return
    val seen = animateFloatAsState(if (open && there) 1f else if (open) 0f else 1f, MaterialTheme.motionScheme.defaultEffectsSpec())
    Box(Modifier.graphicsLayer { alpha = seen.value }.then(if (open) Modifier else Modifier.clearAndSetSemantics {})) { content() }
}

private const val COVERED_MS = 450L

@Composable
private fun Heading(sheet: PileSheet, open: Boolean, c: Sheet, pile: PileState, tap: (PileSheet) -> Unit) {
    val sentence = open && pile.link != null && (sheet == PileSheet.Mine || sheet == PileSheet.Share)
    val text = headingOf(sheet, sentence, false)
    Row(
        Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { tap(sheet) }.testTag(Tags.PileSheet + sheet.name)
            .semantics { heading() }.padding(start = 20.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (sheet == PileSheet.QxChat) {
            AppBadge(44.dp)
            Column(Modifier.weight(1f)) {
                Text(text, color = c.ink, style = familyType(17, 700))
                Text(LocalStrings.current.chat.announcements, color = c.quiet, style = familyType(14, 467))
            }
            // The whole sheet is the button; this shows where it leads.
            Icon(QxIcons.ChevronRight, null, Modifier.size(24.dp), tint = c.ink)
        } else {
            if (!sentence) Icon(sheet.icon, null, Modifier.size(24.dp), tint = c.ink)
            Text(text, Modifier.weight(1f), color = c.ink, style = familyType(18, 700, 1.2f))
        }
    }
}

/** QxChat's own mark, as its icon has it. */
@Composable
private fun AppBadge(size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Color(0xff1c71d8)), contentAlignment = Alignment.Center) {
    Icon(FamilyIcons.ChatsFill, null, Modifier.size(size * 0.6f), tint = Color.White)
}

@Composable
private fun Body(sheet: PileSheet, c: Sheet, pile: PileState, wide: Boolean, modifier: Modifier) = when (sheet) {
    PileSheet.Mine -> Mine(c, pile, modifier)
    PileSheet.Share -> Share(c, pile, modifier)
    PileSheet.Link -> FriendsLink(c, pile, modifier)
    PileSheet.Code -> ShortCode(c, pile, modifier)
    PileSheet.QxChat -> Unit
}

/** Why there is no link yet; nothing while it is simply being made. */
@Composable
private fun PileState.why(): String? = failure?.let {
    val s = LocalStrings.current
    if (it == CoreFailure.Network || it == CoreFailure.Busy) s.pile.codeComes else s.problem(problemOf(it))
}

@Composable
private fun Mine(c: Sheet, pile: PileState, modifier: Modifier) {
    val label = LocalStrings.current.pile.myCode
    val qr = pile.qr
    Layout(
        modifier = modifier,
        content = {
            if (qr != null) {
                QrCode(qr, Color(0xff000000.toInt() or PileSheet.Mine.seed), Modifier.semantics { contentDescription = label })
            } else {
                Box(Modifier.drawBehind { corners(c.ink) })
                Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                    pile.why()?.let {
                        Icon(QxIcons.WifiOff, null, Modifier.size(36.dp), tint = c.ink)
                        Text(it, color = c.ink, style = familyType(20, 700, 1.2f), textAlign = TextAlign.Center)
                    }
                }
            }
        },
        measurePolicy = SquareOf(168.dp),
    )
}

/** The first child in the largest square there is room for, at least [least] wide; the second in its middle. */
private class SquareOf(private val least: Dp) : androidx.compose.ui.layout.MeasurePolicy {
    override fun androidx.compose.ui.layout.MeasureScope.measure(measurables: List<androidx.compose.ui.layout.Measurable>, constraints: Constraints): androidx.compose.ui.layout.MeasureResult {
        val w = constraints.maxWidth
        val side = minOf(w, maxOf(least.roundToPx(), if (constraints.hasBoundedHeight) constraints.maxHeight else w))
        val square = measurables[0].measure(Constraints.fixed(side, side))
        val middle = measurables.getOrNull(1)?.measure(Constraints(maxWidth = side))
        val h = maxOf(side, middle?.height ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(w, h) {
            square.place((w - side) / 2, 0)
            middle?.place((w - middle.width) / 2, (side - middle.height) / 2)
        }
    }

    override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, width: Int) =
        maxOf(least.roundToPx(), measurables.getOrNull(1)?.minIntrinsicHeight(width) ?: 0)
}

/** The three squares every code has, while ours is not made. */
private fun DrawScope.corners(ink: Color) {
    val m = size.width / 41
    for ((x, y) in Eyes) {
        val o = Offset((4 + x) * m, (4 + y) * m)
        drawRect(ink, o + Offset(m / 2, m / 2), Size(6 * m, 6 * m), style = Stroke(m))
        drawRect(ink, o + Offset(2 * m, 2 * m), Size(3 * m, 3 * m))
    }
}

private val Eyes = listOf(0 to 0, 26 to 0, 0 to 26)

@Composable
private fun Waiting(c: Sheet, text: String, modifier: Modifier) = Column(modifier.padding(top = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    Icon(QxIcons.WifiOff, null, Modifier.size(40.dp), tint = c.ink)
    Text(text, color = c.ink, style = familyType(20, 631), textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Share(c: Sheet, pile: PileState, modifier: Modifier) {
    val s = LocalStrings.current.pile
    val share = LocalPlatform.current.shareText
    val link = pile.link
    if (link == null) {
        val f = pile.failure ?: return Box(modifier)
        return Waiting(c, if (f == CoreFailure.Network || f == CoreFailure.Busy) s.waiting else LocalStrings.current.problem(problemOf(f)), modifier)
    }
    Column(modifier) {
        Text(
            link, Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(c.hollow).padding(horizontal = 24.dp, vertical = 16.dp).testTag(Tags.PileLink),
            color = c.ink, style = familyType(17, 631, 1.35f),
        )
        Spacer(Modifier.height(10.dp))
        share?.let {
            SheetButton(s.shareLink, c, QxIcons.Share, onClick = { it(link) })
            Spacer(Modifier.height(8.dp))
        }
        val copied = pile.copied
        SheetButton(if (copied) s.linkCopied else s.copyLink, c, if (copied) QxIcons.Check else QxIcons.Copy, full = share == null, modifier = Modifier.testTag(Tags.CopyLink), onClick = { pile.copyLink() })
    }
}

@Composable
private fun FriendsLink(c: Sheet, pile: PileState, modifier: Modifier) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val send = {
        if (!busy && text.isNotBlank()) {
            scope.launch {
                busy = true
                wrong = try { pile.actions.useLink(text.trim()); null } catch (f: CoreFailure) {
                    when (f) {
                        CoreFailure.Invalid -> s.pile.notALink
                        CoreFailure.NotFound -> s.pile.wrongCode
                        else -> s.problem(problemOf(f))
                    }
                }
                busy = false
            }
        }
        Unit
    }
    InSight(modifier, wrong) {
        SheetField(text, { text = it; wrong = null }, s.pile.pasteLink, Tags.LinkField, c, QxIcons.Link, KeyboardType.Uri, error = wrong, done = send)
        wrong?.let { Wrong(it) }
        Spacer(Modifier.height(10.dp))
        SheetButton(s.ui.addContact, c, full = text.isNotBlank(), enabled = text.isNotBlank() && !busy, modifier = Modifier.testTag(Tags.Submit), onClick = send)
    }
}

@Composable
private fun ShortCode(c: Sheet, pile: PileState, modifier: Modifier) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf<InviteCode?>(null) }
    var left by remember { mutableStateOf(0L) }
    LaunchedEffect(mine) {
        val code = mine ?: return@LaunchedEffect
        do {
            left = ((code.expiresAtMs - pile.actions.now()) / 1000).coerceAtLeast(0)
            delay(1_000)
        } while (left > 0)
    }
    fun run(link: Boolean = false, work: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            wrong = try { work(); null } catch (f: CoreFailure) {
                if (link && f == CoreFailure.Invalid) s.pile.notALink else if (f == CoreFailure.NotFound || f == CoreFailure.Invalid) s.pile.wrongCode else s.problem(problemOf(f))
            }
            busy = false
        }
    }
    val make = { run { mine = pile.actions.newCode() } }
    val linked = isLink(text)
    val use = { if (text.isNotBlank()) run(isLink(text)) { if (isLink(text)) pile.actions.useLink(text.trim()) else pile.actions.useCode(text.trim()) } }
    InSight(modifier, wrong) {
        mine?.let { code ->
            if (text.isNotEmpty()) return@let
            if (left > 0 || code.expiresAtMs > pile.actions.now()) {
                Text(code.code, Modifier.testTag(Tags.InviteCode), color = c.ink, style = fitted(code.code, 54), maxLines = 1, softWrap = false)
                Text(s.pile.validFor("${left / 60}:${(left % 60).toString().padStart(2, '0')}"), color = c.quiet, style = familyType(17, 631).tabular())
                Spacer(Modifier.height(22.dp))
            } else {
                Text(s.pile.codeExpired, color = c.ink, style = familyType(20, 631), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Spacer(Modifier.height(16.dp))
                SheetButton(s.pile.newCode, c, enabled = !busy, modifier = Modifier.testTag(Tags.NewCode), onClick = make)
                Spacer(Modifier.height(22.dp))
            }
        }
        SheetField(text, { text = if (isLink(it)) it else it.uppercase(); wrong = null }, s.pile.typeCode, Tags.CodeField, c, null, KeyboardType.Ascii, if (text.isEmpty() || linked) 17 else 30, wrong, use)
        wrong?.let { Wrong(it) }
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SheetButton(if (linked) s.ui.addContact else if (busy) s.pile.checkingCode else s.pile.useCode, c, enabled = !busy, modifier = Modifier.testTag(Tags.Submit), onClick = use)
        } else if (mine == null) {
            Spacer(Modifier.height(10.dp))
            SheetButton(s.pile.newShortCode, c, enabled = !busy, modifier = Modifier.testTag(Tags.NewCode), onClick = make)
        }
    }
}

/** A code is letters, digits and dashes: anything with these is a link. */
private fun isLink(text: String) = text.any { it == '/' || it == '#' || it == '=' }

/** [text] at [size], or as large as a narrow phone allows: a code is never cut. */
@Composable
private fun fitted(text: String, size: Int): androidx.compose.ui.text.TextStyle {
    val z = LocalDensity.current.fontScale
    val style = familyType(size, 700, 1.25f)
    // About 0.66 of the size a letter, in the 288 dp a 320 dp phone leaves; the size does not grow with the text's.
    return remember(style, z, text) { style.copy(fontSize = style.fontSize * (minOf(1f, 288f / (0.66f * size * text.length)) / z), lineHeight = style.lineHeight / z) }
}

@Composable
private fun Wrong(text: String) = Text(
    text, Modifier.padding(start = 4.dp, top = 12.dp, end = 4.dp, bottom = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
    color = if (MaterialTheme.isDark) Color(0xffffd9d3) else Color(0xff7a130c), style = familyType(16, 631),
)

/** A button of a coloured sheet: [full] ink with the sheet's colour in it, or hollow. */
@Composable
internal fun SheetButton(text: String, c: Sheet, icon: ImageVector? = null, full: Boolean = true, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val strong = full && enabled
    val ink = if (strong) c.colour else if (enabled) c.ink else c.quiet
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (strong) c.ink else c.hollow)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.size(24.dp), tint = ink) }
        WholeWords(text, color = ink, style = familyType(16, 631, 1.2f).copy(textAlign = TextAlign.Center))
    }
}

/** A field set into a coloured sheet. */
@Composable
internal fun SheetField(
    text: String, onText: (String) -> Unit, label: String, tag: String, c: Sheet, icon: ImageVector? = null,
    keyboard: KeyboardType = KeyboardType.Text, size: Int = 17, error: String? = null, done: () -> Unit = {},
) {
    val capitals = keyboard == KeyboardType.Ascii
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(c.hollow).heightIn(min = 60.dp).padding(start = if (icon != null) 20.dp else 24.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(24.dp), tint = c.ink) }
        BasicTextField(
            text, onText, Modifier.weight(1f).testTag(tag).semantics { contentDescription = label; error?.let { error(it) } },
            textStyle = familyType(size, 631).copy(color = c.ink), singleLine = true, cursorBrush = SolidColor(c.ink),
            keyboardOptions = KeyboardOptions(
                capitalization = if (capitals) KeyboardCapitalization.Characters else KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = keyboard, imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { done() }),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 60.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(label, color = c.quiet, style = familyType(17, 631), modifier = Modifier.clearAndSetSemantics {})
                    inner()
                }
            },
        )
    }
}
