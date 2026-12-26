package com.getqxchat.ui.screens.callhist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.CallLogEntry
import com.getqxchat.ui.core.CallOutcome
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.CallLogStrings
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.places
import com.getqxchat.ui.screens.rowClick
import com.getqxchat.ui.screens.Face
import com.getqxchat.ui.screens.Hollow
import com.getqxchat.ui.screens.PlaceTitle
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.screens.Round
import com.getqxchat.ui.screens.SheetButton
import com.getqxchat.ui.screens.TitleIcon
import com.getqxchat.ui.screens.dateLabel
import com.getqxchat.ui.screens.familyType
import com.getqxchat.ui.screens.localDay
import com.getqxchat.ui.screens.longDay
import com.getqxchat.ui.screens.pageSheet
import com.getqxchat.ui.screens.runsIntoPage
import com.getqxchat.ui.screens.timeOfDay
import com.getqxchat.ui.state.callDuration
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.fullInk
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet
import com.getqxchat.ui.theme.tabular

object CallHistoryTags {
    const val List = "call-history-list"
    const val Row = "call-history-row"
    const val CallBack = "call-history-call-back"
    const val Person = "call-history-person"
    const val Entry = "call-history-entry"
    const val Delete = "call-history-delete"
    const val Clear = "call-history-clear"
    const val ClearYes = "call-history-clear-yes"
}

class CallHistoryActions(
    val callBack: (Contact, video: Boolean) -> Unit,
    val delete: (CallId) -> Unit,
    val clear: () -> Unit,
    val startFromChats: () -> Unit,
    val message: (Contact) -> Unit = {},
)

/** Who the calls are with, and how their chat looks. */
class CallPeople(val contacts: List<Contact>, val pictures: Map<ContactId, Picture> = emptyMap(), val colours: Map<ContactId, Int> = emptyMap()) {
    private val byId = contacts.associateBy { it.id }
    fun of(e: CallLogEntry): Contact? = byId[e.contact]
}

/** The line a screen reader says: missed, incoming or outgoing, when, then the talk time or why nobody talked. */
fun callLine(e: CallLogEntry, s: CallLogStrings, now: Long): String {
    val day = if (localDay(e.startedMs) == localDay(now)) timeOfDay(e.startedMs) else "${dateLabel(e.startedMs)}, ${timeOfDay(e.startedMs)}"
    val tail = when (e.outcome) {
        CallOutcome.Talked -> callDuration((e.durationMs / 1000).toInt())
        CallOutcome.Missed -> null
        else -> s.outcome(e.outcome)
    }
    return listOfNotNull(s.kind(e.missed, e.outgoing, e.video), day, tail).joinToString(" · ")
}

/** What the row shows: why nobody talked when there is a reason, else the kind of call. */
private fun shortLine(e: CallLogEntry, s: CallLogStrings) =
    if (e.missed || e.outcome == CallOutcome.Talked || e.outcome == CallOutcome.Missed) s.kind(e.missed, e.outgoing, e.video) else s.outcome(e.outcome)

private fun arrow(e: CallLogEntry): ImageVector = if (e.missed) QxIcons.CallMissed else if (e.outgoing) QxIcons.CallMade else QxIcons.CallReceived

/** Calls that no timer has erased. */
fun shownCalls(entries: List<CallLogEntry>, now: Long) = entries.filter { it.expiresMs == null || it.expiresMs > now }

/** The call [id] whose person is shown; once it is deleted, the last one with the same [contact]; null when none is left. */
fun chosenCall(shown: List<CallLogEntry>, id: String, contact: String): CallLogEntry? =
    shown.firstOrNull { it.id.raw == id } ?: shown.firstOrNull { it.contact.raw == contact }

internal fun dayName(s: Strings, ms: Long, now: Long): String = when (localDay(now) - localDay(ms)) {
    0L -> s.places.today
    1L -> s.pile.yesterday
    else -> longDay(ms, now).replaceFirstChar { it.titlecase() }
}

/** An active contact can be called back, as from the chat's header. A group cannot: a history calls people. */
private fun callable(c: Contact?) = c != null && c.group == null && !c.blocked

/** The surface of the person: their page's, or that of their name once they left the contacts. */
@Composable
internal fun callSheet(e: CallLogEntry, people: CallPeople): Sheet {
    val c = people.of(e)
    return if (c != null) pageSheet(c, people.pictures[c.id], people.colours[c.id]) else chatSheet(LocalStrings.current.callLog.unknown, null, null, MaterialTheme.isDark)
}

/**
 * The calls of this device, newest first, under their day. A row opens its person; on a computer
 * ([compact] false) the [chosen] one runs into that person's page beside the list.
 */
@Composable
fun CallHistoryPane(
    entries: List<CallLogEntry>,
    people: CallPeople,
    actions: CallHistoryActions,
    modifier: Modifier,
    now: Long = kotlin.time.Clock.System.now().toEpochMilliseconds(),
    compact: Boolean = true,
    chosen: CallLogEntry? = null,
    open: (CallLogEntry) -> Unit = {},
) {
    val all = LocalStrings.current
    val s = all.callLog
    var clearing by remember { mutableStateOf(false) }
    val shown = remember(entries, now) { shownCalls(entries, now) }
    val days = remember(shown) { shown.groupBy { localDay(it.startedMs) }.values.toList() }
    BoxWithConstraints(modifier) {
        val stacked = LocalDensity.current.fontScale > 1.3f || maxWidth < 360.dp
        Column(Modifier.fillMaxSize()) {
            PlaceTitle(all.ui.navCalls, compact, start = if (compact) 20.dp else 22.dp, size = 28) {
                if (shown.isNotEmpty()) TitleIcon(QxIcons.Delete, s.clearYes, CallHistoryTags.Clear) { clearing = true }
            }
            if (shown.isEmpty()) {
                val inner = if (compact) Modifier else Modifier.padding(end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface)
                Box(inner.fillMaxSize()) { NoCalls(actions.startFromChats) }
                return@Column
            }
            LazyColumn(Modifier.fillMaxSize().testTag(CallHistoryTags.List), contentPadding = PaddingValues(bottom = 16.dp)) {
                for (day in days) {
                    item(key = "day-${day.first().id.raw}", contentType = "day") {
                        Text(
                            dayName(all, day.first().startedMs, now), style = familyType(14, 631), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = if (compact) 14.dp else 22.dp, end = 14.dp, top = 6.dp, bottom = 8.dp).semantics { heading() },
                        )
                    }
                    items(day, key = { it.id.raw }, contentType = { "call" }) { e ->
                        CallRow(e, people, now, stacked, compact, open = !compact && e.id == chosen?.id, actions) { open(e) }
                    }
                    item(contentType = "gap") { Spacer(Modifier.heightIn(min = 10.dp)) }
                }
                if (compact) item(contentType = "note") {
                    Text(s.localOnly, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = familyType(13, 467, 1.4f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (clearing) {
        QxSheet({ clearing = false }) { ClearCallLogContent(s, confirm = { clearing = false; actions.clear() }, cancel = { clearing = false }) }
    }
}

@Composable
private fun NoCalls(start: () -> Unit) {
    val s = LocalStrings.current.places
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(QxIcons.Call, null, Modifier.size(44.dp), tint = scheme.onSurfaceVariant)
            Text(s.noCall, Modifier.padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 6.dp), style = familyType(21, 700), color = scheme.onSurface, textAlign = TextAlign.Center)
            Text(s.noCallHow, Modifier.padding(horizontal = 8.dp).padding(bottom = 20.dp), style = familyType(16, 467, 1.4f), color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            SheetButton(s.startCall, surfaceSheet(scheme.surface, MaterialTheme.fullInk, MaterialTheme.isDark), QxIcons.Call, modifier = Modifier.widthIn(max = 236.dp * maxOf(1f, LocalDensity.current.fontScale * 0.8f)), onClick = start)
        }
    }
}

@Composable
private fun CallRow(e: CallLogEntry, people: CallPeople, now: Long, stacked: Boolean, compact: Boolean, open: Boolean, actions: CallHistoryActions, onClick: () -> Unit) {
    val s = LocalStrings.current.callLog
    val scheme = MaterialTheme.colorScheme
    val c = people.of(e)
    val name = c?.displayName ?: s.unknown
    val sheet = if (open) callSheet(e, people) else null
    val ink = sheet?.ink ?: scheme.onSurface
    val quiet = sheet?.quiet ?: scheme.onSurfaceVariant
    val kind = sheet?.ink ?: if (e.missed) scheme.error else quiet
    val scale = LocalDensity.current.fontScale
    val runOn = remember { Path() }
    val button = compact && c != null && c.group == null
    val time: @Composable () -> Unit = { Text(timeOfDay(e.startedMs), style = familyType(13, 550).tabular(), color = quiet, maxLines = 1) }
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                if (sheet == null) return@drawBehind
                runOn.rewind()
                runOn.runsIntoPage(8.dp.toPx(), 0f, size.width, size.height, Round.toPx(), Hollow.toPx())
                drawPath(runOn, sheet.colour)
            }
            .padding(start = if (compact) 0.dp else 8.dp, end = if (compact || open) 0.dp else 8.dp)
            .clip(RoundedCornerShape(topStart = if (compact) 0.dp else Round, bottomStart = if (compact) 0.dp else Round, topEnd = if (compact || open) 0.dp else Round, bottomEnd = if (compact || open) 0.dp else Round))
            .rowClick(open, ink, onClick = onClick).semantics { contentDescription = "$name, ${callLine(e, s, now)}"; if (open) selected = true }
            .testTag(CallHistoryTags.Row).heightIn(min = 64.dp).padding(start = 13.dp, end = if (button) 10.dp else if (open) 24.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clearAndSetSemantics {}.padding(vertical = if (stacked) 7.dp else 0.dp), verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically) {
            Face(name, people.pictures[e.contact], 46.dp, group = c?.group != null, ground = sheet?.colour ?: Color.Unspecified)
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = familyType(17, if (e.missed) 700 else 631, 1.2f), color = ink, maxLines = if (stacked) 2 else 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(arrow(e), null, Modifier.size(17.dp * scale), tint = kind)
                    Text(shortLine(e, s), style = familyType(14, if (e.missed) 631 else 467), color = kind, maxLines = if (stacked) 3 else 1, overflow = TextOverflow.Ellipsis)
                }
                if (stacked) time()
            }
            if (!stacked) time()
        }
        if (button) {
            IconButton({ actions.callBack(c, e.video) }, Modifier.size(48.dp).testTag(CallHistoryTags.CallBack), enabled = callable(c)) {
                Icon(if (e.video) QxIcons.Videocam else QxIcons.Call, s.callBack(name, e.video), Modifier.size(24.dp), tint = if (callable(c)) ink else quiet.copy(alpha = 0.5f))
            }
        }
    }
}

/**
 * The person of [e]: call, video, message, and every call with them; one that is touched says how long it
 * lasted and can be deleted. [back] is null beside the list. Drawn on [callSheet].
 */
@Composable
fun CallPersonPage(
    e: CallLogEntry, entries: List<CallLogEntry>, people: CallPeople, actions: CallHistoryActions, modifier: Modifier, back: (() -> Unit)?,
    now: Long = kotlin.time.Clock.System.now().toEpochMilliseconds(),
) = BoxWithConstraints(modifier.testTag(CallHistoryTags.Person)) {
    val s = LocalStrings.current.callLog
    val sheet = callSheet(e, people)
    val c = people.of(e)
    val name = c?.displayName ?: s.unknown
    val wide = maxWidth >= 600.dp
    val scale = LocalDensity.current.fontScale
    val small = scale > 1.3f || maxHeight < 660.dp
    val calls = remember(entries, now, e.contact) { shownCalls(entries, now).filter { it.contact == e.contact } }
    val offers: List<Offer> = buildList {
        if (callable(c)) {
            add(Offer(QxIcons.Call, s.voiceCall) { actions.callBack(c!!, false) })
            add(Offer(QxIcons.Videocam, s.videoCall) { actions.callBack(c!!, true) })
        }
        if (c != null) add(Offer(QxIcons.Chat, LocalStrings.current.places.message) { actions.message(c) })
    }
    val face: @Composable (Dp) -> Unit = { Face(name, people.pictures[e.contact], it, group = c?.group != null, ground = sheet.colour) }
    if (wide) {
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = if (small) 20.dp else 48.dp, bottom = if (small) 20.dp else 32.dp), verticalAlignment = Alignment.CenterVertically) {
                face(if (small) 120.dp else 180.dp)
                Column(Modifier.weight(1f).padding(start = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(name, style = familyType(if (name.length < 20) 40 else 30, 700, 1.2f), color = sheet.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        offers.forEachIndexed { i, o -> OfferPill(o, sheet, full = i == 0) }
                    }
                }
            }
            History(calls, sheet, now, stacked = scale > 1.3f, row = 72.dp, actions.delete, Modifier.weight(1f))
        }
        return@BoxWithConstraints
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) {
            if (back != null) IconButton(back, Modifier.padding(start = 4.dp, top = 2.dp).size(48.dp)) { Icon(QxIcons.Back, LocalStrings.current.actionBack, Modifier.size(24.dp), tint = sheet.ink) }
            Box(Modifier.align(Alignment.TopCenter).padding(top = if (small) 14.dp else 59.dp)) { face(if (small) 92.dp else 150.dp) }
        }
        Text(
            name, Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp).semantics { heading() },
            style = familyType(if (name.length < 20) 30 else 24, 700, 1.2f), color = sheet.ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            offers.forEachIndexed { i, o ->
                Box(
                    Modifier.weight(1f).heightIn(min = 60.dp).clip(RoundedCornerShape(Round)).background(if (i == 0) sheet.ink else sheet.hollow)
                        .clickable(role = Role.Button, onClick = o.run).semantics { contentDescription = o.label },
                    contentAlignment = Alignment.Center,
                ) { Icon(o.icon, null, Modifier.size(26.dp), tint = if (i == 0) sheet.colour else sheet.ink) }
            }
        }
        History(calls, sheet, now, stacked = scale > 1.3f || this@BoxWithConstraints.maxWidth < 360.dp, row = 50.dp, actions.delete, Modifier.weight(1f).padding(12.dp))
    }
}

private class Offer(val icon: ImageVector, val label: String, val run: () -> Unit)

@Composable
private fun OfferPill(o: Offer, sheet: Sheet, full: Boolean) {
    val ink = if (full) sheet.colour else sheet.ink
    Row(
        Modifier.clip(RoundedCornerShape(26.dp)).background(if (full) sheet.ink else sheet.hollow).clickable(role = Role.Button, onClick = o.run).heightIn(min = 52.dp).padding(start = 19.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(o.icon, null, Modifier.size(22.dp), tint = ink)
        Text(o.label, style = familyType(16, 631), color = ink)
    }
}

/** Every call with one person, on the hollow of their sheet. */
@Composable
private fun History(calls: List<CallLogEntry>, sheet: Sheet, now: Long, stacked: Boolean, row: Dp, delete: (CallId) -> Unit, modifier: Modifier) {
    var touched by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(sheet.hollow), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
        items(calls, key = { it.id.raw }) { e ->
            HistoryLine(e, sheet, now, stacked, row, touched == e.id.raw, { touched = if (touched == e.id.raw) null else e.id.raw }) { delete(e.id) }
        }
    }
}

@Composable
private fun HistoryLine(e: CallLogEntry, sheet: Sheet, now: Long, stacked: Boolean, row: Dp, opened: Boolean, touch: () -> Unit, delete: () -> Unit) {
    val all = LocalStrings.current
    val s = all.callLog
    val day = dayName(all, e.startedMs, now)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(if (opened) lerp(sheet.hollow, sheet.ink, 0.12f) else Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).clickable(role = Role.Button, onClick = touch).semantics { contentDescription = callLine(e, s, now) }
                .testTag(CallHistoryTags.Entry).heightIn(min = row).padding(start = 15.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}.padding(vertical = if (stacked) 7.dp else 0.dp), verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically) {
                Icon(arrow(e), null, Modifier.size(22.dp), tint = sheet.ink)
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text(shortLine(e, s), style = familyType(16, if (e.missed) 700 else 550, 1.2f), color = sheet.ink)
                    if (stacked) Text("$day, ${timeOfDay(e.startedMs)}", style = familyType(14, 550).tabular(), color = sheet.quiet)
                }
                if (!stacked) {
                    Text(day, Modifier.padding(horizontal = 10.dp), style = familyType(if (row > 60.dp) 15 else 14, 467), color = sheet.quiet, maxLines = 1)
                    Text(timeOfDay(e.startedMs), style = familyType(if (row > 60.dp) 15 else 14, 550).tabular(), color = sheet.quiet, maxLines = 1)
                }
            }
        }
        if (opened) {
            val more = Modifier.padding(start = 50.dp, end = 16.dp, bottom = 4.dp)
            if (e.outcome == CallOutcome.Talked) Text(callDuration((e.durationMs / 1000).toInt()), more, style = familyType(14, 631).tabular(), color = sheet.ink)
            e.expiresMs?.let { Text(s.disappears(timeOfDay(it)), more, style = familyType(14, 550), color = sheet.ink) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).clickable(role = Role.Button, onClick = delete).testTag(CallHistoryTags.Delete).heightIn(min = 56.dp).padding(start = 15.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Icon(QxIcons.Delete, null, Modifier.size(22.dp), tint = sheet.ink)
                Text(s.delete, style = familyType(16, 631), color = sheet.ink)
            }
        }
    }
}

@Composable
fun ClearCallLogContent(s: CallLogStrings, confirm: () -> Unit, cancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(s.clearTitle, Modifier.padding(horizontal = 4.dp).semantics { heading() }, style = familyType(22, 700, 1.2f), color = scheme.onSurface)
        Text(s.clearBody, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp), style = familyType(16, 467, 1.4f), color = scheme.onSurfaceVariant)
        SheetButton(s.clearYes, Sheet(scheme.onError, scheme.error, scheme.error, scheme.error), QxIcons.Delete, modifier = Modifier.testTag(CallHistoryTags.ClearYes), onClick = confirm)
        SheetButton(s.cancel, surfaceSheet(scheme.surfaceContainerHigh, scheme.onSurface, dark).copy(hollow = scheme.surfaceContainerHighest), QxIcons.Back, full = false, onClick = cancel)
    }
}
