package com.getqxchat.ui.screens.search

import androidx.compose.ui.graphics.vector.ImageVector
import com.getqxchat.ui.theme.Picture
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.SearchHit
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.places
import com.getqxchat.ui.screens.rowClick
import com.getqxchat.ui.screens.BarIcon
import com.getqxchat.ui.screens.CubeLook
import com.getqxchat.ui.screens.CubeSpot
import com.getqxchat.ui.screens.Face
import com.getqxchat.ui.screens.Hollow
import com.getqxchat.ui.screens.PlaceTitle
import com.getqxchat.ui.screens.Round
import com.getqxchat.ui.screens.SheetButton
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.alarmSheet
import com.getqxchat.ui.screens.dayMark
import com.getqxchat.ui.screens.rowTime
import com.getqxchat.ui.screens.familyType
import com.getqxchat.ui.screens.heldByEdge
import com.getqxchat.ui.screens.localDay
import com.getqxchat.ui.screens.pageSheet
import com.getqxchat.ui.screens.runsIntoPage
import com.getqxchat.ui.screens.timeOfDay
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet
import com.getqxchat.ui.theme.tabular

object SearchTags {
    const val Page = "search-page"
    const val Field = "search-field"
    const val Hit = "search-hit"
    const val Name = "search-name"
    const val Face = "search-face"
    const val Piece = "search-piece"
    const val More = "search-more"
    const val None = "search-none"
    const val Again = "search-again"
    const val Bar = "search-bar"
    const val Older = "search-older"
    const val Newer = "search-newer"
}

/** The chats a search looks through, newest first, and how each looks. */
class SearchChats(
    val chats: List<Contact>, val pictures: Map<ContactId, Picture> = emptyMap(), val colours: Map<ContactId, Int> = emptyMap(),
    /** Our own name and picture, for the face of what we wrote. */
    val me: String? = null, val myPicture: Picture? = null,
) {
    private val byId = chats.associateBy { it.id }
    fun of(id: ContactId): Contact? = byId[id]
}

class SearchActions(
    /** Limits the search to one chat, or null: to none. */
    val within: (ContactId?) -> Unit,
    val openChat: (Contact) -> Unit,
    /** Opens the hit at this place of the list. */
    val open: (Int) -> Unit,
    val close: () -> Unit,
)

/** The chats whose name has a word that starts as one of [query] does. */
fun chatsNamed(chats: List<Contact>, query: String): List<Contact> =
    if (!searchable(query)) emptyList() else chats.filter { c -> snippet(c.displayName, query, Int.MAX_VALUE).any { it.hit } }

@Composable
private fun sheetOf(c: Contact?, chats: SearchChats): Sheet {
    val scheme = MaterialTheme.colorScheme
    return if (c != null) pageSheet(c, chats.pictures[c.id], chats.colours[c.id]) else surfaceSheet(scheme.surfaceContainerHigh, scheme.onSurface, MaterialTheme.isDark)
}

/**
 * The search: names of chats, then messages, the found words marked. A page of its own on a phone
 * ([compact]); on a computer it has the list's place and the hit that is read ([at]) runs into its chat.
 */
@Composable
fun SearchPage(
    model: SearchModel, within: Contact?, chats: SearchChats, whoOf: (SearchHit) -> String, actions: SearchActions,
    modifier: Modifier = Modifier, compact: Boolean = true, at: Int? = null, now: Long = kotlin.time.Clock.System.now().toEpochMilliseconds(),
) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    val ui by model.state.collectAsState()
    var query by remember(model) { mutableStateOf(ui.query) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(model) { if (at == null) runCatching { focus.requestFocus() } }
    val whole = sheetOf(within, chats)
    val coloured = compact && within != null
    val field = if (coloured) whole else Sheet(scheme.surface, scheme.onSurface, scheme.onSurfaceVariant, scheme.surfaceContainerHigh)
    val named = remember(chats, query, within) { if (within == null) chatsNamed(chats.chats, query) else emptyList() }
    fun write(text: String) { query = text; model.setQuery(text) }
    val keys = Modifier.onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            Key.Escape -> { if (query.isNotEmpty()) write("") else actions.close(); true }
            Key.Backspace -> if (query.isEmpty() && within != null) { actions.within(null); true } else false
            Key.DirectionDown -> if (!compact && ui.hits.isNotEmpty()) { actions.open(minOf((at ?: -1) + 1, ui.hits.lastIndex)); true } else false
            Key.DirectionUp -> if (!compact && at != null && at > 0) { actions.open(at - 1); true } else false
            Key.Enter -> if (ui.hits.isNotEmpty() && !compact) { actions.open(at ?: 0); true } else false
            else -> false
        }
    }
    Column(modifier.imePadding().testTag(SearchTags.Page)) {
        if (!compact) PlaceTitle(s.ui.navChats, false, start = 22.dp, size = 28) {}
        Row(Modifier.fillMaxWidth().padding(start = if (compact) 4.dp else 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (compact) BarIcon(QxIcons.Back, s.actionBack, "", field, onClick = actions.close)
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(field.hollow).heightIn(min = if (compact) 52.dp else 48.dp).padding(start = if (compact) 10.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!compact) Icon(QxIcons.Search, null, Modifier.size(22.dp), tint = field.quiet)
                if (within != null) {
                    // The chat it is limited to; touched, it goes.
                    Row(
                        Modifier.widthIn(max = 150.dp).clip(RoundedCornerShape(18.dp)).background(field.colour).clickable(role = Role.Button) { actions.within(null) }
                            .semantics(mergeDescendants = true) { contentDescription = s.places.searchEverywhere(within.displayName) }.testTag(SearchTags.Piece).heightIn(min = 36.dp).padding(start = 5.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Face(within.displayName, chats.pictures[within.id], 26.dp, group = within.group != null)
                        Text(within.displayName, Modifier.clearAndSetSemantics {}, style = familyType(15, 631), color = field.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val style = familyType(16, 467)
                BasicTextField(
                    query, ::write, Modifier.weight(1f).padding(start = if (compact && within == null) 6.dp else 0.dp).focusRequester(focus).then(keys).testTag(SearchTags.Field).semantics { contentDescription = s.md.searchPlaceholder },
                    textStyle = style.copy(color = field.ink), singleLine = true, cursorBrush = SolidColor(field.ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { inner ->
                        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(s.places.searchPeople, Modifier.clearAndSetSemantics {}, style = style, color = field.quiet, maxLines = 1)
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty() || !compact) BarIcon(QxIcons.Close, if (query.isNotEmpty()) s.pile.clearSearch else s.md.searchClose, "", field) { if (query.isNotEmpty()) write("") else actions.close() }
            }
        }
        val under = if (coloured) Modifier.padding(top = 8.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(scheme.surface) else Modifier
        Box(Modifier.weight(1f).fillMaxWidth().then(under)) {
            when {
                ui.status == SearchStatus.Failed -> Failed(s.md.searchFailed) { model.setQuery(query) }
                query.isBlank() -> if (within == null) LastChats(chats, actions.within)
                ui.status == SearchStatus.Loading && ui.hits.isEmpty() && named.isEmpty() -> CubeSpot(CubeLook.Loading, 44.dp, Modifier.align(Alignment.Center).testTag(Tags.Working))
                ui.status == SearchStatus.Done && ui.hits.isEmpty() && named.isEmpty() -> Text(
                    s.md.searchNone.removeSuffix("."), Modifier.align(Alignment.Center).padding(24.dp).testTag(SearchTags.None).semantics { liveRegion = LiveRegionMode.Polite },
                    style = familyType(21, 700), color = scheme.onSurface, textAlign = TextAlign.Center,
                )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
                    items(named, key = { "n${it.id.raw}" }, contentType = { "name" }) { c -> NameRow(c, sheetOf(c, chats), chats.pictures[c.id], query, compact) { actions.openChat(c) } }
                    itemsIndexed(ui.hits, key = { _, h -> "${h.contact.raw}:${h.message.id.raw}" }, contentType = { _, _ -> "hit" }) { i, h ->
                        val sheet = sheetOf(chats.of(h.contact), chats)
                        if (coloured) {
                            val new = i == 0 || localDay(ui.hits[i - 1].message.sentAtMs) != localDay(h.message.sentAtMs)
                            Cut(h, ui.searched, sheet, whoOf(h).takeIf { within?.group != null && !h.message.fromMe }, new) { actions.open(i) }
                        } else {
                            HitRow(h, ui.searched, chats, within != null, whoOf(h), sheet, compact, i == at, now) { actions.open(i) }
                        }
                    }
                    if (ui.capped) item { Text(s.md.searchCapped(SEARCH_MAX_OFFSET), Modifier.padding(20.dp), style = familyType(15, 467), color = scheme.onSurfaceVariant) }
                    // The next page comes by itself once the end is in sight.
                    if (ui.more) item(contentType = "more") {
                        LaunchedEffect(ui.hits.size) { model.more() }
                        Box(Modifier.fillMaxWidth().padding(12.dp).testTag(SearchTags.More), contentAlignment = Alignment.Center) { CubeSpot(CubeLook.Loading, 30.dp) }
                    }
                }
            }
            // Said once the typing stops, not drawn.
            if (ui.status == SearchStatus.Done && ui.hits.isNotEmpty()) Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = s.places.found(ui.hits.size, ui.more) })
        }
    }
}

/** A reading failed: the whole place says so, and offers it again. */
@Composable
internal fun Failed(text: String, modifier: Modifier = Modifier, label: String = LocalStrings.current.places.again, icon: ImageVector = QxIcons.Search, again: () -> Unit) {
    val red = alarmSheet(MaterialTheme.isDark)
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(red.colour).verticalScroll(rememberScrollState()).padding(20.dp).semantics { liveRegion = LiveRegionMode.Assertive },
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Text(text, style = familyType(22, 700, 1.2f), color = red.ink)
        SheetButton(label, red, icon, modifier = Modifier.testTag(SearchTags.Again), onClick = again)
    }
}

/** Before a word is typed: the last chats. One that is touched limits the search to it. */
@Composable
private fun LastChats(chats: SearchChats, within: (ContactId) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
    // Only whole faces, as many as their names leave room for.
    val cell = 66.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.7f)
    val count = (maxWidth / cell).toInt().coerceIn(1, 5)
    Row(Modifier.fillMaxWidth()) {
        for (c in chats.chats.take(count)) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(Round)).clickable(role = Role.Button) { within(c.id) }.testTag(SearchTags.Face).padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Face(c.displayName, chats.pictures[c.id], 52.dp, group = c.group != null)
                Text(c.displayName, style = familyType(12, 631), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        repeat(count - chats.chats.size) { Box(Modifier.weight(1f)) }
    }
}

/** [text] with the words of [query] marked; [MarkedText] draws their ground. */
private fun marked(text: String, query: String, ink: Color, width: Int, who: String? = null): AnnotatedString = buildAnnotatedString {
    if (who != null) withStyle(SpanStyle(fontWeight = FontWeight(700))) { append("$who : ") }
    for (p in snippet(text, query, width)) if (p.hit) { pushStringAnnotation(FoundMark, ""); withStyle(SpanStyle(color = ink, fontWeight = FontWeight(700))) { append(p.text) }; pop() } else append(p.text)
}

@Composable
private fun NameRow(c: Contact, sheet: Sheet, picture: Picture?, query: String, compact: Boolean, onClick: () -> Unit) {
    val s = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = if (compact) 8.dp else 12.dp, bottom = 4.dp).clip(RoundedCornerShape(Round)).background(sheet.colour)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.testTag(SearchTags.Name).heightIn(min = 70.dp).padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Face(c.displayName, picture, 52.dp, group = c.group != null, ground = sheet.colour)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MarkedText(remember(c.displayName, query, sheet) { marked(c.displayName, query, sheet.colour, Int.MAX_VALUE) }, sheet.ink, style = familyType(17, 700, 1.2f), color = sheet.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            c.group?.let { Text(s.groups.members(it.members), style = familyType(14, 550), color = sheet.ink) }
        }
    }
}

/** A message that was found, under its chat's name; inside one chat, under its author's. */
@Composable
private fun HitRow(h: SearchHit, searched: String, chats: SearchChats, scoped: Boolean, who: String, sheet: Sheet, compact: Boolean, read: Boolean, now: Long, onClick: () -> Unit) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val chat = chats.of(h.contact)
    val title = if (scoped) who else chat?.displayName.orEmpty()
    val ink = if (read) sheet.ink else scheme.onSurface
    val quiet = if (read) sheet.quiet else scheme.onSurfaceVariant
    val runOn = remember { Path() }
    val end = if (compact || read) 0.dp else Round
    val start = if (compact) 0.dp else Round
    val sent = h.message.sentAtMs
    val text = remember(h, searched, sheet, read) { marked(h.message.text.orEmpty(), searched, if (read) sheet.colour else sheet.ink, 140, who.takeIf { !scoped && it.isNotEmpty() }) }
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                if (!read) return@drawBehind
                runOn.rewind()
                runOn.runsIntoPage(8.dp.toPx(), 0f, size.width, size.height, Round.toPx(), Hollow.toPx())
                drawPath(runOn, sheet.colour)
            }
            .padding(start = if (compact) 0.dp else 8.dp, end = if (compact || read) 0.dp else 12.dp)
            .clip(RoundedCornerShape(start, end, end, start)).rowClick(read, ink, s.md.searchOpen(title), onClick)
            .semantics(mergeDescendants = true) { if (read) selected = true }.testTag(SearchTags.Hit).heightIn(min = 72.dp).padding(start = 14.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        val ours = scoped && h.message.fromMe
        val face = if (ours) chats.myPicture else if (scoped && chat?.group != null) null else chats.pictures[h.contact]
        Face(chats.me.takeIf { ours } ?: title, face, 52.dp, group = !scoped && chat?.group != null, ground = if (read) sheet.colour else Color.Unspecified)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = familyType(16, 700, 1.2f), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(rowTime(LocalStrings.current, sent, localDay(now)), style = familyType(13, 550).tabular(), color = quiet, maxLines = 1)
            }
            MarkedText(text, if (read) sheet.ink else sheet.colour, style = familyType(15, 467, 1.35f), color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A cut of the chat itself: the message as it stands there, held by its edge, under its day. */
@Composable
private fun Cut(h: SearchHit, searched: String, sheet: Sheet, who: String?, day: Boolean, onClick: () -> Unit) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val mine = h.message.fromMe
    val on = if (mine) sheet else Sheet(scheme.surfaceContainerHigh, scheme.onSurface, scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
    val text = remember(h, searched, sheet, mine) { marked(h.message.text.orEmpty(), searched, if (mine) sheet.colour else sheet.ink, 280) }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (day) Text(dayMark(s, h.message.sentAtMs, localDay(kotlin.time.Clock.System.now().toEpochMilliseconds())), Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp), style = familyType(13, 550), color = scheme.onSurfaceVariant)
        Column(
            Modifier.align(if (mine) Alignment.End else Alignment.Start).widthIn(max = 320.dp).heldByEdge(on.colour, Round, mine).clip(RoundedCornerShape(if (mine) Round else 0.dp, if (mine) 0.dp else Round, if (mine) 0.dp else Round, if (mine) Round else 0.dp))
                .clickable(onClickLabel = s.md.searchOpen(who ?: s.chat.you), role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.testTag(SearchTags.Hit).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            who?.takeIf { it.isNotEmpty() }?.let { Text(it, style = familyType(14, 700), color = on.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            MarkedText(text, if (mine) sheet.ink else sheet.colour, style = familyType(16, 467, 1.375f), color = on.ink, maxLines = 8, overflow = TextOverflow.Ellipsis)
            Text(timeOfDay(h.message.sentAtMs), Modifier.align(Alignment.End), style = familyType(12, 550).tabular(), color = on.quiet)
        }
    }
}

/** Where one is among the hits, in the place of the message field: [older] and [newer] are null at either end. */
class Found(val words: String, val at: Int, val total: Int, val more: Boolean, val older: (() -> Unit)?, val newer: (() -> Unit)?, val close: () -> Unit)

@Composable
internal fun FoundBar(f: Found, sheet: Sheet, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Row(modifier.fillMaxWidth().padding(12.dp).testTag(SearchTags.Bar), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(sheet.hollow).heightIn(min = 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIcon(QxIcons.Close, s.md.searchClose, "", sheet, onClick = f.close)
            Text(f.words, Modifier.weight(1f), style = familyType(16, 550), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.places.place(f.at + 1, "${f.total}${if (f.more) "+" else ""}"), Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = familyType(14, 631).tabular(), color = sheet.ink)
            BarIcon(QxIcons.ExpandMore, s.places.newer, SearchTags.Newer, sheet, enabled = f.newer != null) { f.newer?.invoke() }
        }
        val on = f.older != null
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(if (on) sheet.ink else sheet.hollow).clickable(enabled = on, role = Role.Button) { f.older?.invoke() }.testTag(SearchTags.Older),
            contentAlignment = Alignment.Center,
        ) { Icon(QxIcons.ExpandMore, s.places.older, Modifier.size(24.dp).rotate(180f), tint = if (on) sheet.colour else sheet.quiet) }
    }
}
