package com.getqxchat.ui.screens

import com.getqxchat.ui.theme.fullInk
import com.getqxchat.ui.theme.surfaceSheet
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.places
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark

object PeopleTags {
    const val Search = "people-search"
    const val List = "people-list"
    const val Row = "people-row"
    const val Person = "people-person"
    const val Message = "people-message"
    const val Call = "people-call"
    const val Video = "people-video"
}

class PeopleActions(val message: (Contact) -> Unit, val call: (Contact, video: Boolean) -> Unit, val add: () -> Unit)

/** The people of [contacts], without the groups, by name whatever the accents. */
fun peopleOf(contacts: List<Contact>): List<Contact> = contacts.filter { it.group == null }.sortedBy { foldAccents(it.displayName).lowercase() }

/** The people whose name has [query]. */
fun peopleNamed(people: List<Contact>, query: String): List<Contact> {
    val q = foldAccents(query.trim()).lowercase()
    return if (q.isEmpty()) people else people.filter { q in foldAccents(it.displayName).lowercase() }
}

/** The friends of this account; beside their page ([compact] false) the [chosen] one runs into it. */
@Composable
fun PeoplePane(people: List<Contact>, pictures: Map<ContactId, Picture>, colours: Map<ContactId, Int>, actions: PeopleActions, modifier: Modifier, compact: Boolean, chosen: Contact?, open: (Contact) -> Unit) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(people, query) { peopleNamed(people, query) }
    Column(modifier) {
        PlaceTitle(s.ui.navPeople, compact, start = if (compact) 20.dp else 22.dp, size = 28) {
            if (people.isNotEmpty()) TitleIcon(QxIcons.PersonAdd, s.ui.addContact, onClick = actions.add)
        }
        if (people.isEmpty()) {
            val inner = if (compact) Modifier else Modifier.padding(end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surface)
            Box(inner.fillMaxSize()) { Nobody(actions.add) }
            return@Column
        }
        SearchField(query, { query = it }, s.places.searchPeople, Modifier.testTag(PeopleTags.Search), place = Modifier.padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 5.dp), height = 48.dp, size = 15)
        if (shown.isEmpty()) {
            Text(
                s.places.nobodyNamed, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = familyType(17, 631), color = scheme.onSurface,
            )
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize().testTag(PeopleTags.List), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(contentType = "name") {
                Text(s.places.friends, Modifier.padding(start = 20.dp, end = 14.dp, top = 9.dp, bottom = 8.dp).semantics { heading() }, style = familyType(14, 550), color = scheme.onSurfaceVariant)
            }
            items(shown, key = { it.id.raw }, contentType = { "person" }) { c ->
                PersonRow(c, pictures[c.id], if (!compact && c.id == chosen?.id) pageSheet(c, pictures[c.id], colours[c.id]) else null, compact) { open(c) }
            }
        }
    }
}

@Composable
private fun PersonRow(c: Contact, picture: Picture?, sheet: Sheet?, compact: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink = sheet?.ink ?: scheme.onSurface
    val runOn = remember { Path() }
    val end = if (sheet != null || compact) 0.dp else Round
    val start = if (compact) 0.dp else Round
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                if (sheet == null) return@drawBehind
                runOn.rewind()
                runOn.runsIntoPage(8.dp.toPx(), 0f, size.width, size.height, Round.toPx(), Hollow.toPx())
                drawPath(runOn, sheet.colour)
            }
            .padding(start = if (compact) 0.dp else 8.dp, end = if (compact || sheet != null) 0.dp else 12.dp)
            .clip(RoundedCornerShape(start, end, end, start)).rowClick(sheet != null, ink, onClick = onClick).semantics(mergeDescendants = true) { if (sheet != null) selected = true }
            .testTag(PeopleTags.Row).heightIn(min = if (sheet != null) 68.dp else 60.dp).padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Face(c.displayName, picture, 44.dp, ground = sheet?.colour ?: androidx.compose.ui.graphics.Color.Unspecified)
        Text(c.displayName, Modifier.weight(1f, fill = false), style = familyType(17, 631, 1.2f), color = ink, maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1, overflow = TextOverflow.Ellipsis)
        Trust(c, ink)
    }
}

/** A tick once compared, a warning when the key changed; nothing else is known. */
@Composable
private fun Trust(c: Contact, ink: androidx.compose.ui.graphics.Color) {
    val v = c.verification ?: return
    val good = v == com.getqxchat.ui.core.Verification.Verified
    Icon(if (good) QxIcons.Check else QxIcons.Warning, verificationLabel(v), Modifier.size(20.dp), tint = ink)
}

@Composable
private fun Nobody(add: () -> Unit) {
    val s = LocalStrings.current.ui
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(QxIcons.Group, null, Modifier.size(44.dp), tint = scheme.onSurfaceVariant)
            Text(s.noPeopleTitle, Modifier.padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 20.dp), style = familyType(21, 700), color = scheme.onSurface, textAlign = TextAlign.Center)
            SheetButton(s.addContact, surfaceSheet(scheme.surface, MaterialTheme.fullInk, MaterialTheme.isDark), QxIcons.PersonAdd, modifier = Modifier.widthIn(max = 236.dp * maxOf(1f, LocalDensity.current.fontScale * 0.8f)), onClick = add)
        }
    }
}

/** One friend, large, on their own colour: what one does with them is at the foot of the page. */
@Composable
fun PersonPage(c: Contact, picture: Picture?, colour: Int?, actions: PeopleActions, modifier: Modifier, back: (() -> Unit)?) = BoxWithConstraints(modifier.testTag(PeopleTags.Person)) {
    val s = LocalStrings.current
    val sheet = pageSheet(c, picture, colour)
    val scale = LocalDensity.current.fontScale
    val height = maxHeight
    val face = minOf(341.dp, maxWidth * 0.6f, (maxHeight - 260.dp * scale).coerceAtLeast(96.dp))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height).padding(start = 28.dp, end = 28.dp, top = 56.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Face(c.displayName, picture, face, Modifier.padding(start = 8.dp), ground = sheet.colour)
        Row(Modifier.padding(start = 8.dp, top = 28.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                c.displayName, Modifier.weight(1f, fill = false).semantics { heading() }, style = familyType(if (c.displayName.length < 20) 44 else 32, 700, 1.2f), color = sheet.ink,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Trust(c, sheet.ink)
        }
        Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(s.places.message, sheet, QxIcons.Chat, modifier = Modifier.testTag(PeopleTags.Message)) { actions.message(c) }
            // A blocked person is not called.
            if (!c.blocked) Joined(sheet, listOf(Half(s.callLog.voiceCall, PeopleTags.Call) { actions.call(c, false) }, Half(s.callLog.videoCall, PeopleTags.Video) { actions.call(c, true) }))
        }
    }
    if (back != null) BarIcon(QxIcons.Back, s.actionBack, "", sheet, Modifier.padding(4.dp), onClick = back)
}

/** One of several actions of the same weight that share a line. */
internal class Half(val text: String, val tag: String = "", val run: () -> Unit)

/** Actions side by side, joined: round outside, hollow where they meet; under each other when the text is large. */
@Composable
internal fun Joined(sheet: Sheet, halves: List<Half>, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 56.dp, round: androidx.compose.ui.unit.Dp = 28.dp) {
    val stacked = LocalDensity.current.fontScale > 1.3f
    val cell: @Composable (Modifier, Int) -> Unit = { m, i ->
        val first = if (i == 0) round else Hollow
        val last = if (i == halves.lastIndex) round else Hollow
        val shape = if (stacked) RoundedCornerShape(first, first, last, last) else RoundedCornerShape(first, last, last, first)
        Box(
            m.clip(shape).background(sheet.hollow).clickable(role = Role.Button, onClick = halves[i].run).testTag(halves[i].tag).heightIn(min = height).padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(halves[i].text, style = familyType(16, 631, 1.2f), color = sheet.ink, textAlign = TextAlign.Center) }
    }
    if (stacked) Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) { halves.indices.forEach { cell(Modifier.fillMaxWidth(), it) } }
    else Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) { halves.indices.forEach { cell(Modifier.weight(1f), it) } }
}
