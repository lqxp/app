package com.getqxchat.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The panel under the field of a phone, and while the keyboard takes the rest. */
private val PanelHeight = 356.dp
private val TypingHeight = 220.dp

/** Beside the field of a computer. */
internal val PanelWidth = 496.dp
internal val PanelMax = 476.dp
private val Cell = 50.dp
private val Strip = 56.dp
private const val RECENT = -1

/**
 * The emoji of a page: no box of its own, the [sheet]'s colour goes on under it. The search with the
 * skin tone at its end, the emoji of one group, and the groups as the tabs of a strip at the foot.
 */
@Composable
fun EmojiPicker(onPick: (String) -> Unit, modifier: Modifier = Modifier, sheet: Sheet = sheetHere(), height: Dp? = null, onSearch: (Boolean) -> Unit = {}) {
    val s = LocalStrings.current.chat
    val store = emojiPrefsStore()
    LaunchedEffect(store) { store.load() }
    val prefs by store.prefs
    val data = rememberEmojiData()
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(if (prefs.recent.isEmpty()) 0 else RECENT) }
    // The recents come from the core after the first frame: they open first once, as on the web.
    var firstRecents by remember { mutableStateOf(prefs.recent.isEmpty()) }
    LaunchedEffect(prefs.recent.isNotEmpty()) {
        if (firstRecents && prefs.recent.isNotEmpty()) {
            firstRecents = false
            if (category == 0) category = RECENT
        }
    }
    var tones by rememberSaveable { mutableStateOf(false) }
    val tone = SkinTones.getOrNull(prefs.tone - 1).orEmpty()
    val searching = query.isNotBlank()
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    // The recents of this opening stay in their place while one after the other is chosen.
    val draws = LocalDrawsEmoji.current
    val recents = remember(category, prefs.recent.isEmpty()) { prefs.recent.filter(draws) }
    val group = remember(data, category, tone, recents) {
        if (category == RECENT) recents else data?.groups?.get(EmojiCategory.entries[category])?.map { data.withTone(it, tone) }.orEmpty()
    }
    // Null while the words are compared, away from the screen's thread.
    val found by produceState<List<String>?>(null, data, query, tone) {
        value = if (data == null || query.isBlank()) null else withContext(Dispatchers.Default) { data.search(query).map { data.withTone(it, tone) } }
    }
    val shown = if (searching) found.orEmpty() else group
    val still = reducedMotion()
    val grow = remember(sheet.ink, still) { Swell(sheet.ink, still) }
    Column(modifier.fillMaxWidth().height(height ?: if (typing) TypingHeight else PanelHeight).testTag(Tags.EmojiPicker)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tones) {
                Row(Modifier.fillMaxWidth().clip(CircleShape).background(sheet.hollow).selectableGroup().semantics { contentDescription = s.skinTone }, horizontalArrangement = Arrangement.SpaceBetween) {
                    (listOf("") + SkinTones).forEachIndexed { i, t ->
                        Box(
                            Modifier.weight(1f, fill = false).size(48.dp).selectable(prefs.tone == i, null, grow, role = Role.RadioButton) { store.setTone(i); tones = false }
                                .drawBehind { if (prefs.tone == i) drawCircle(sheet.ink, size.minDimension / 2 - 1.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) }
                                .semantics { contentDescription = if (i == 0) s.skinToneDefault else data?.name(t) ?: t }.testTag(Tags.EmojiTone),
                            contentAlignment = Alignment.Center,
                        ) { Glyph(data?.withTone("✋", t) ?: "✋", 26.dp) }
                    }
                }
            } else {
                EmojiField(query, { query = it }, sheet, Modifier.weight(1f), onSearch)
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(sheet.hollow).clickable(null, grow, role = Role.Button) { tones = true }.semantics { contentDescription = s.skinTone }.testTag(Tags.EmojiTone + "s"),
                    contentAlignment = Alignment.Center,
                ) { Glyph(data?.withTone("✋", tone) ?: "✋", 26.dp) }
            }
        }
        if (searching && data != null && found?.isEmpty() == true) {
            Box(Modifier.weight(1f).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
                Text(s.noEmoji, Modifier.padding(16.dp), style = familyType(20, 700), color = sheet.ink)
            }
        } else {
            // Each group begins at its first emoji.
            key(category, searching) {
                LazyVerticalGrid(GridCells.Adaptive(Cell), Modifier.weight(1f).fillMaxWidth().clipToBounds(), rememberLazyGridState(), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "name") {
                        val name = if (searching) "" else if (category == RECENT) s.emojiRecent else s.emojiCategory(EmojiCategory.entries[category])
                        Text(name, Modifier.padding(start = 10.dp, top = 9.dp, bottom = 3.dp).semantics { heading() }, style = familyType(13, 631), color = sheet.ink)
                    }
                    items(shown, key = { it }, contentType = { "emoji" }) { e ->
                        Box(
                            Modifier.height(Cell).clickable(null, grow, role = Role.Button) { store.used(e); onPick(e) }.semantics { contentDescription = data?.name(e) ?: e }.testTag(Tags.EmojiCell),
                            contentAlignment = Alignment.Center,
                        ) { Glyph(e, 33.dp) }
                    }
                }
            }
        }
        if (!searching && !(typing && height == null)) Groups(category, prefs.recent.isNotEmpty(), sheet, grow) { category = it }
    }
}

@Composable
private fun EmojiField(query: String, onQuery: (String) -> Unit, sheet: Sheet, modifier: Modifier, onSearch: (Boolean) -> Unit) {
    val s = LocalStrings.current
    val style = familyType(16, 467)
    Row(modifier.clip(CircleShape).background(sheet.hollow).heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(QxIcons.Search, null, Modifier.size(22.dp), tint = sheet.ink)
        BasicTextField(
            query, onQuery, Modifier.weight(1f).padding(start = 10.dp).onFocusChanged { onSearch(it.isFocused) }.testTag(Tags.EmojiSearch).semantics { contentDescription = s.chat.searchEmoji },
            textStyle = style.copy(color = sheet.ink), singleLine = true, cursorBrush = SolidColor(sheet.ink),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(s.chat.searchEmoji, Modifier.clearAndSetSemantics {}, style = style, color = sheet.quiet, maxLines = 1)
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) BarIcon(QxIcons.Close, s.pile.clearSearch, "", sheet) { onQuery("") }
    }
}

/** The groups: a strip of the hollow colour, the open one a tab that comes down from the page. */
@Composable
private fun Groups(open: Int, recents: Boolean, sheet: Sheet, grow: Swell, choose: (Int) -> Unit) {
    val s = LocalStrings.current.chat
    val data = rememberEmojiData()
    val tabs = remember(recents) { (if (recents) listOf(RECENT) else emptyList()) + EmojiCategory.entries.indices }
    val at = tabs.indexOf(open).coerceAtLeast(0)
    val place = remember(recents) { Animatable(at.toFloat()) }
    val still = reducedMotion()
    LaunchedEffect(at, recents) { if (still) place.snapTo(at.toFloat()) else place.animateTo(at.toFloat(), spring(0.95f, 400f)) }
    val path = remember { Path() }
    val below = WindowInsets.navigationBars
    BoxWithConstraints(
        // The strip goes on behind the system's own bar.
        Modifier.fillMaxWidth().height(Strip).drawBehind { drawRect(sheet.hollow, size = Size(size.width, size.height + below.getBottom(this))) },
    ) {
        val cell = maxOf(48.dp, minOf(Strip, maxWidth / tabs.size).let { if (it < 48.dp) Strip else it })
        Row(
            Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).drawBehind {
                val c = cell.toPx()
                path.rewind()
                path.moveTo(place.value * c - Hollow.toPx(), 0f)
                path.tab(place.value * c, (place.value + 1) * c, 50.dp.toPx(), Round.toPx(), Hollow.toPx())
                drawPath(path, sheet.colour)
            }.selectableGroup(),
        ) {
            for (t in tabs) {
                Box(
                    Modifier.width(cell).height(50.dp).selectable(t == open, null, grow, role = Role.Tab) { choose(t) }
                        .semantics { contentDescription = if (t == RECENT) s.emojiRecent else s.emojiCategory(EmojiCategory.entries[t]) }.testTag(Tags.EmojiTab),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t == RECENT) Icon(QxIcons.Pending, null, Modifier.size(24.dp), tint = sheet.ink)
                    else Glyph(data?.groups?.get(EmojiCategory.entries[t])?.firstOrNull().orEmpty(), 25.dp)
                }
            }
        }
    }
}

/** An emoji as the picture it is: [size] high whatever the text's size. */
@Composable
private fun Glyph(emoji: String, size: Dp) {
    val font = with(LocalDensity.current) { (size * 0.86f).toSp() }
    val base = familyType(16, 467)
    BasicText(emoji, Modifier.clearAndSetSemantics {}, style = remember(base, font) { TextStyle(fontFamily = base.fontFamily, fontSize = font, lineHeight = font * 1.2f) }, maxLines = 1, softWrap = false)
}

/** Under the finger the emoji grows; reached by the keyboard it has a ring. Nothing is made for it before that. */
private class Swell(private val ink: Color, private val still: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, ink, still)
    override fun equals(other: Any?) = other is Swell && other.ink == ink && other.still == still
    override fun hashCode() = ink.hashCode() * 31 + still.hashCode()

    private class Node(private val touches: InteractionSource, private val ink: Color, private val still: Boolean) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
        private val large = Animatable(1f)
        private var focused by mutableStateOf(false)

        override fun onAttach() {
            coroutineScope.launch {
                var growing: Job? = null
                touches.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> if (!still) growing = launch { large.animateTo(1.35f, tween(110)) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> { val g = growing; launch { g?.join(); large.animateTo(1f, tween(110)) } }
                        is FocusInteraction.Focus -> focused = currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard
                        is FocusInteraction.Unfocus -> focused = false
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            if (large.value == 1f) drawContent() else scale(large.value) { this@draw.drawContent() }
            if (focused) focusRing(ink, 14.dp)
        }
    }
}

/** The ground of the panel beside a computer's field: the page's colour, risen from its foot, hollow where it leaves the page. */
internal fun Modifier.risenFromFoot(colour: Color): Modifier = drawBehind {
    val r = Round.toPx()
    val h = Hollow.toPx()
    val path = Path().apply {
        moveTo(size.width, -h)
        quadraticTo(size.width, 0f, size.width - h, 0f)
        lineTo(r, 0f)
        quadraticTo(0f, 0f, 0f, r)
        lineTo(0f, size.height - h)
        quadraticTo(0f, size.height, -h, size.height)
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, colour)
    // The rounded corner of the messages would show through at the foot.
    drawRect(colour, Offset(size.width - r, size.height - r), Size(r, r))
}
