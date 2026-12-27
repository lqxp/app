package com.getqxchat.ui.screens

import com.getqxchat.ui.theme.nameColour
import com.getqxchat.ui.i18n.groupTrust
import com.getqxchat.ui.i18n.groupRest
import com.getqxchat.ui.i18n.talk
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AdminAction
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.sheetOf
import com.getqxchat.ui.theme.tabular
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

/** What the page of a group is about, always in this order. */
enum class GroupSubject { Group, Members, Requests, Invite, Rights, Messages, Media, Leave }

/** The core's bound on a description, in bytes. */
const val MaxDescriptionBytes = 512

/** "Mute" on a member's page lasts until unmuted. */
private const val MUTE_UNTIL_UNMUTED = Long.MAX_VALUE

/** Badges one group sees at most (the core refuses a third). */
private const val MAX_SHOWN_BADGES = 2
private const val DAY_MS = 86_400_000L
private const val WAITING = 0x00695c

/** The lines [info]'s member sees: nothing locked is shown, and a request only while somebody waits. */
fun subjectsOf(info: Group, waiting: Int, policy: Boolean): List<GroupSubject> {
    if (info.removed) return listOf(GroupSubject.Group, GroupSubject.Members, GroupSubject.Media)
    val manages = manages(info.ownRole)
    return GroupSubject.entries.filter {
        when (it) {
            GroupSubject.Group, GroupSubject.Members, GroupSubject.Media -> true
            GroupSubject.Requests -> waiting > 0
            GroupSubject.Invite, GroupSubject.Rights -> manages
            GroupSubject.Messages -> manages && policy
            // The core lets no owner go: the group would have none.
            GroupSubject.Leave -> info.ownRole != GroupRole.Owner
        }
    }
}

private fun manages(r: GroupRole?) = r == GroupRole.Owner || r == GroupRole.Admin

/** What every part of the page draws with. */
private class Place(
    val group: Contact, val info: Group, val state: GroupSheet, val contacts: List<Contact>, val actions: GroupActions,
    val picture: Picture?, val sheet: Sheet, val compact: Boolean, val pictures: Map<ContactId, Picture>,
    /** Says why something was refused: the page turns red. Null: it goes well again. */
    val refuse: (String?) -> Unit,
)

/**
 * The page of a group. On a computer its subjects are lines and the open one runs into its page, as
 * high as what it says; on a phone ([compact]) each subject is a page of its own.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GroupPage(
    group: Contact, state: GroupSheet, contacts: List<Contact>, actions: GroupActions, modifier: Modifier = Modifier, compact: Boolean = true,
    picture: Picture? = null, colour: Int? = null, pictures: Map<ContactId, Picture> = emptyMap(),
) {
    val info = group.group ?: return
    val s = LocalStrings.current
    val dark = MaterialTheme.isDark
    val whole = pageSheet(group, picture, colour)
    val subjects = subjectsOf(info, state.requests.size, state.policy != null)
    var opened by rememberSaveable { mutableStateOf(if (compact) null else GroupSubject.Group) }
    val open = opened?.takeIf { it in subjects } ?: if (compact) null else GroupSubject.Group
    var member by rememberSaveable { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf<String?>(null) }
    val problem = refused ?: state.problem?.let { s.problem(it) }
    fun go(to: GroupSubject?) {
        when (to) {
            GroupSubject.Leave -> leaving = true
            GroupSubject.Media -> actions.media()
            else -> { opened = to; member = null; refused = null }
        }
    }
    BackHandler { if (member != null && compact) member = null else if (open != null && compact) go(null) else actions.close() }
    val page = if (problem != null) alarmSheet(dark) else whole
    val place = Place(group, info, state, contacts, actions, picture, page, compact, pictures) { refused = it }
    CompositionLocalProvider(LocalSheet provides page) {
        BoxWithConstraints(modifier.fillMaxSize().testTag(Tags.GroupInfo)) {
            if (compact) {
                AnimatedContent(open to member, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) }) { (subject, who) ->
                    if (subject == null) Lines(place, whole, subjects, ::go)
                    else PhonePage(place, subject, who, problem, back = { if (who != null) member = null else go(null) }, choose = { member = it })
                }
            } else {
                Computer(place, whole, subjects, open ?: GroupSubject.Group, member, problem, maxWidth, maxHeight, ::go) { member = it }
            }
        }
    }
    if (leaving) AskSheet(s.chatList.leaveTitle(group.displayName), s.chatList.leaveBody, s.groups.leave, whole, { leaving = false }, actions.leave)
}

private fun nameOf(s: Strings, k: GroupSubject) = s.groupPage.run {
    when (k) {
        GroupSubject.Group -> group
        GroupSubject.Members -> members
        GroupSubject.Requests -> requests
        GroupSubject.Invite -> invite
        GroupSubject.Rights -> rights
        GroupSubject.Messages -> messages
        GroupSubject.Media -> media
        GroupSubject.Leave -> leave
    }
}

/** The state a line ends with, said after its name. */
private fun stateOf(s: Strings, k: GroupSubject, p: GroupSheet): String? = when (k) {
    GroupSubject.Requests -> s.groupPage.waiting(p.requests.size)
    GroupSubject.Messages -> p.policy?.let { s.settings.disappearingValue(it.timer) }
    else -> null
}

@Composable
private fun Portrait(p: Place, size: Dp, ground: Color) {
    val bytes = p.state.about?.image
    val bitmap = remember(bytes) { bytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
    if (bitmap != null && p.picture == null) Image(bitmap, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)), contentScale = ContentScale.Crop)
    else Face(p.group.displayName, p.picture, size, group = true, ground = ground)
}

@Composable
private fun RowScope.LineEnd(p: Place, k: GroupSubject, on: Sheet) {
    val s = LocalStrings.current
    val state = p.state
    val large = LocalDensity.current.fontScale > 1.3f
    val faces: @Composable (List<String>, Int) -> Unit = { names, step ->
        if (!large) Box { names.forEachIndexed { i, n -> Face(n, null, 38.dp, Modifier.padding(start = (step * i).dp).background(on.colour, CircleShape).padding(1.dp), ground = faceGround(n, on)) } }
    }
    val words: @Composable (String) -> Unit = { Text(it, style = familyType(15, 550).tabular(), color = on.ink, maxLines = 1) }
    when (k) {
        GroupSubject.Members -> {
            faces(state.members.take(4).map { it.name ?: s.groups.someone }, 27)
            if (state.members.size > 4) words("+${state.members.size - 4}")
        }
        GroupSubject.Requests -> {
            faces(state.requests.take(2).map { it.name }, 31)
            Box(Modifier.heightIn(min = 28.dp).widthIn(min = 28.dp).background(on.ink, CircleShape).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text("${state.requests.size}", style = familyType(15, 700).tabular(), color = on.colour)
            }
        }
        GroupSubject.Invite -> { Icon(QxIcons.Link, null, Modifier.size(24.dp), tint = on.ink); if (state.links.isNotEmpty()) words("${state.links.size}") }
        GroupSubject.Rights -> Icon(QxIcons.Permissions, null, Modifier.size(24.dp), tint = on.ink)
        GroupSubject.Messages -> { Icon(QxIcons.Timer, null, Modifier.size(24.dp), tint = on.ink); if (!large) stateOf(s, k, state)?.let { words(it) } }
        GroupSubject.Media -> Icon(QxIcons.Image, null, Modifier.size(24.dp), tint = on.ink)
        GroupSubject.Leave -> Icon(QxIcons.Logout, null, Modifier.size(24.dp), tint = on.ink)
        GroupSubject.Group -> Unit
    }
}

@Composable
private fun LineWords(p: Place, k: GroupSubject, on: Sheet, face: Dp, title: Int) {
    val s = LocalStrings.current
    if (k == GroupSubject.Group) {
        Portrait(p, face, on.colour)
        Column(Modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WholeWords(p.group.displayName, style = familyType(title, 700, 1.15f), color = on.ink, maxLines = 3)
            Text(s.groups.members(p.info.members), style = familyType(15, 550), color = on.ink)
        }
    } else {
        Text(nameOf(s, k), style = familyType(19, 700), color = on.ink)
    }
}

/** A waiting line: the group's colour, half of it. */
@Composable
private fun resting(k: GroupSubject, whole: Sheet, ground: Color): Sheet {
    val dark = MaterialTheme.isDark
    return when (k) {
        GroupSubject.Group -> whole
        GroupSubject.Requests -> remember(dark) { sheetOf(WAITING, dark) }
        else -> remember(whole, ground) { whole.copy(colour = lerp(ground, whole.colour, 0.5f)) }
    }
}

// ---- the phone ----

/** Of the width, in the order of [GroupSubject] after the group's own line. */
private val Widths = mapOf(
    GroupSubject.Members to .94f, GroupSubject.Requests to .86f, GroupSubject.Invite to .97f, GroupSubject.Rights to .90f,
    GroupSubject.Messages to .82f, GroupSubject.Media to .80f, GroupSubject.Leave to .60f,
)

/** The colour of a whole page, behind the system's bars too. */
@Composable
internal fun Modifier.wholePage(colour: Color): Modifier {
    val top = WindowInsets.statusBars
    val foot = WindowInsets.navigationBars
    return drawBehind {
        val t = top.getTop(this)
        drawRect(colour, Offset(0f, -t.toFloat()), Size(size.width, size.height + t + foot.getBottom(this)))
    }
}

@Composable
private fun Lines(p: Place, whole: Sheet, subjects: List<GroupSubject>, go: (GroupSubject) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val s = LocalStrings.current
    val ground = MaterialTheme.colorScheme.surface
    val full = maxWidth < 350.dp || LocalDensity.current.fontScale > 1.3f
    val top = WindowInsets.statusBars
    val path = remember { Path() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(end = 20.dp).drawBehind {
                // Held by the left edge, up behind the clock.
                path.rewind()
                path.runsIntoPage(0f, -top.getTop(this) - 2 * Round.toPx(), size.width, size.height, Round.toPx(), Hollow.toPx())
                scale(-1f, 1f) { drawPath(path, whole.colour) }
            }.clip(RoundedCornerShape(bottomEnd = Round)).clickable(role = Role.Button) { go(GroupSubject.Group) }.testTag(Tags.GroupAboutLine).padding(bottom = 16.dp),
        ) {
            BarIcon(QxIcons.Back, s.actionBack, "", whole, Modifier.padding(start = 8.dp, top = 8.dp), onClick = p.actions.close)
            Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineWords(p, GroupSubject.Group, whole, 72.dp, if (p.group.displayName.length < 20) 28 else 22)
            }
        }
        subjects.drop(1).forEachIndexed { i, k ->
            val right = i % 2 == 0
            val on = resting(k, whole, ground)
            Row(
                Modifier.align(if (right) Alignment.End else Alignment.Start).fillMaxWidth(Widths.getValue(k).let { if (full) maxOf(it, .94f) else it }).heldByEdge(on.colour, Round, right)
                    .clip(RoundedCornerShape(if (right) Round else 0.dp, if (right) 0.dp else Round, if (right) 0.dp else Round, if (right) Round else 0.dp))
                    .clickable(role = Role.Button) { go(k) }.semantics(mergeDescendants = true) { contentDescription = listOfNotNull(nameOf(s, k), stateOf(s, k, p.state)).joinToString() }
                    .testTag(Tags.groupSubject(k)).heightIn(min = 66.dp).padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.weight(1f).clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) { LineWords(p, k, on, 0.dp, 19) }
                Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineEnd(p, k, on) }
            }
        }
        OwnerStays(p.info)
    }
}

/** Said where the line "Leave" stands for everyone else. */
@Composable
private fun OwnerStays(info: Group) {
    if (info.ownRole != GroupRole.Owner || info.removed) return
    Text(LocalStrings.current.groupPage.ownerStays, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).testTag(Tags.GroupInfo + "-owner-stays"), style = familyType(15, 550, 1.35f), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PhonePage(p: Place, k: GroupSubject, member: String?, problem: String?, back: () -> Unit, choose: (String?) -> Unit) {
    val s = LocalStrings.current
    val who = p.state.members.firstOrNull { it.id.raw == member }.takeIf { k == GroupSubject.Members }
    Column(Modifier.fillMaxSize().wholePage(p.sheet.colour)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BarIcon(QxIcons.Back, s.actionBack, "", p.sheet, onClick = back)
            Text(if (who == null) nameOf(s, k) else "", Modifier.weight(1f).semantics { heading() }, style = familyType(24, 700, 1.2f), color = p.sheet.ink)
            if (p.state.work != Work.Idle) CubeSpot(CubeLook.Loading, 30.dp, Modifier.testTag(Tags.Working))
        }
        problem?.let { Refusal(it, p.sheet, Modifier.padding(horizontal = 16.dp)) }
        if (k == GroupSubject.Members && who == null) {
            MemberList(p, null, Modifier.weight(1f), hollow = true) { choose(it.raw) }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (who != null) MemberPage(p, who) else Subject(p, k)
            }
        }
    }
}

/** What went wrong is the title of the red page. */
@Composable
private fun Refusal(text: String, sheet: Sheet, modifier: Modifier) =
    Row(modifier.fillMaxWidth().padding(bottom = 12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(QxIcons.Error, null, Modifier.size(28.dp), tint = sheet.ink)
        Text(text, style = familyType(20, 700, 1.25f), color = sheet.ink)
    }

// ---- the computer ----

private val LineSpace = 392.dp

@Composable
private fun Computer(
    p: Place, whole: Sheet, subjects: List<GroupSubject>, open: GroupSubject, member: String?, problem: String?, width: Dp, height: Dp, go: (GroupSubject) -> Unit, choose: (String?) -> Unit,
) {
    val s = LocalStrings.current
    val ground = MaterialTheme.colorScheme.surfaceContainer
    val scroll = rememberScrollState()
    // Where the open line stands: its top and height in the lines, before they scroll.
    var line by remember { mutableStateOf(0 to 0) }
    val runOn = remember { Path() }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.width(LineSpace).fillMaxHeight().verticalScroll(scroll).padding(vertical = 20.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (k in subjects) {
                val here = k == open
                val on = if (here) p.sheet else resting(k, whole, ground)
                val state = stateOf(s, k, p.state)
                val touches = remember { MutableInteractionSource() }
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (here) Modifier.onGloballyPositioned { line = it.positionInParent().y.toInt() to it.size.height } else Modifier)
                        .drawBehind {
                            if (!here) return@drawBehind
                            runOn.rewind()
                            runOn.runsIntoPage(8.dp.toPx(), 0f, size.width, size.height, Round.toPx(), Hollow.toPx())
                            // The group's own line and its page share their top edge.
                            if (k == GroupSubject.Group) clipRect(top = 0f, bottom = size.height + Round.toPx()) { drawPath(runOn, on.colour) } else drawPath(runOn, on.colour)
                        }
                        .padding(start = 8.dp, end = if (here) 0.dp else 12.dp)
                        .clip(RoundedCornerShape(topStart = Round, bottomStart = Round, topEnd = if (here) 0.dp else Round, bottomEnd = if (here) 0.dp else Round))
                        .background(on.colour).selectable(here, touches, if (here) null else LocalIndication.current, role = Role.Tab) { go(k) }
                        .then(if (here) Modifier.ring(touches, on.ink, Round) else Modifier)
                        .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(if (k == GroupSubject.Group) p.group.displayName else nameOf(s, k), if (k == GroupSubject.Group) s.groups.members(p.info.members) else state).joinToString() }
                        .testTag(Tags.groupSubject(k)).heightIn(min = if (k == GroupSubject.Group) 104.dp else 80.dp).padding(start = if (k == GroupSubject.Group) 16.dp else 20.dp, end = if (here) 32.dp else 20.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.weight(1f).clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { LineWords(p, k, on, 72.dp, 22) }
                    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineEnd(p, k, on) }
                }
            }
            OwnerStays(p.info)
        }
        val room = width - LineSpace - 72.dp
        val wanted = when (open) {
            GroupSubject.Members, GroupSubject.Invite -> 880.dp
            GroupSubject.Messages -> 480.dp
            else -> 640.dp
        }
        val wide = minOf(wanted, room)
        val halves = wide >= 640.dp
        val tall = open == GroupSubject.Members
        val shape = RoundedCornerShape(if (open == GroupSubject.Group) 0.dp else 24.dp, 24.dp, 24.dp, 24.dp)
        Box(
            Modifier.offset(x = LineSpace).width(wide).layout { m, c ->
                // As high as what it says, at least 40 past its line on both sides, and never nearer than 8 to the window.
                val edge = 8.dp.roundToPx()
                val most = height.roundToPx() - 2 * edge
                val top = line.first - scroll.value
                val panel = m.measure(Constraints(c.maxWidth, c.maxWidth, if (tall) most else minOf(most, line.second + 80.dp.roundToPx()), most))
                val y = if (open == GroupSubject.Group) top else top + (line.second - panel.height) / 2
                layout(panel.width, height.roundToPx()) { panel.place(0, y.coerceIn(minOf(edge, height.roundToPx() - edge - panel.height), maxOf(edge, height.roundToPx() - edge - panel.height))) }
            }.clip(shape).background(p.sheet.colour).testTag(Tags.GroupInfo + "-page"),
        ) {
            AnimatedContent(open, transitionSpec = { fadeIn(tween(120, 100)) togetherWith fadeOut(tween(100)) }) { k ->
                val who = p.state.members.firstOrNull { it.id.raw == member }
                val inner = PaddingValues(16.dp)
                if (k == GroupSubject.Members && halves) {
                    Row(Modifier.fillMaxSize()) {
                        MemberList(p, who?.id, Modifier.weight(1f).fillMaxHeight().background(p.sheet.hollow), hollow = false) { choose(it.raw) }
                        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(inner), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            problem?.let { Refusal(it, p.sheet, Modifier) }
                            if (who != null) MemberPage(p, who)
                        }
                    }
                } else if (k == GroupSubject.Members && who == null) {
                    MemberList(p, null, Modifier.fillMaxSize(), hollow = true) { choose(it.raw) }
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(if (k == GroupSubject.Invite && halves) PaddingValues(0.dp) else inner), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        problem?.let { Refusal(it, p.sheet, if (k == GroupSubject.Invite && halves) Modifier.padding(16.dp) else Modifier) }
                        if (k == GroupSubject.Members && who != null) MemberPage(p, who) else Subject(p, k, halves)
                    }
                }
            }
            if (p.state.work != Work.Idle) CubeSpot(CubeLook.Loading, 30.dp, Modifier.align(Alignment.TopEnd).padding(16.dp).testTag(Tags.Working))
        }
        BarIcon(QxIcons.Close, s.groups.closePanel, Tags.GroupInfo + "-close", Sheet(ground, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant, ground), Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 16.dp), onClick = p.actions.close)
    }
}

// ---- the subjects ----

@Composable
private fun ColumnScope.Subject(p: Place, k: GroupSubject, halves: Boolean = false) = when (k) {
    GroupSubject.Group -> About(p)
    GroupSubject.Requests -> Requests(p)
    GroupSubject.Invite -> Invite(p, halves)
    GroupSubject.Rights -> Rights(p)
    GroupSubject.Messages -> {
        val s = LocalStrings.current
        Head(s.settings.disappearing, p.sheet)
        Choices(ExpiryTimer.entries.map { it to s.settings.disappearingValue(it) }, p.state.policy?.timer, p.sheet, p.actions.timer)
    }
    GroupSubject.Members, GroupSubject.Media, GroupSubject.Leave -> Unit
}

@Composable
private fun Head(text: String, sheet: Sheet) = Text(text, Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp).semantics { heading() }, style = familyType(15, 550), color = sheet.ink)

@Composable
private fun Words(text: String, sheet: Sheet, modifier: Modifier = Modifier) = Text(text, modifier.padding(horizontal = 4.dp), style = familyType(15, 467, 1.4f), color = sheet.quiet)

/** One choice of several, joined; the chosen one is lighter and ticked. */
@Composable
internal fun <T> Choices(all: List<Pair<T, String>>, chosen: T?, sheet: Sheet, choose: (T) -> Unit) = Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    all.forEachIndexed { i, (value, name) ->
        val on = value == chosen
        val a = if (i == 0) Round else Hollow
        val b = if (i == all.lastIndex) Round else Hollow
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(a, a, b, b)).background(if (on) lerp(sheet.colour, sheet.ink, 0.2f) else sheet.hollow).selectable(on, role = Role.RadioButton) { choose(value) }
                .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, Modifier.weight(1f), style = familyType(16, 631), color = sheet.ink)
            if (on) Icon(QxIcons.Check, null, Modifier.size(22.dp), tint = sheet.ink)
        }
    }
}

/** A line that is on or off. */
@Composable
internal fun SheetSwitch(text: String, on: Boolean, sheet: Sheet, tag: String, note: String? = null, enabled: Boolean = true, toggle: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = toggle).testTag(tag).heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text, style = familyType(17, 631, 1.2f), color = if (enabled) sheet.ink else sheet.quiet)
        note?.let { Text(it, style = familyType(14, 467, 1.35f), color = sheet.quiet) }
    }
    val ink = if (enabled) sheet.ink else sheet.quiet
    Box(
        Modifier.size(48.dp, 28.dp).drawBehind {
            val r = size.height / 2
            if (on) drawRoundRect(ink, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            else drawRoundRect(ink, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(r), Stroke(2.dp.toPx()))
            drawCircle(if (on) sheet.colour else ink, if (on) 10.dp.toPx() else 7.dp.toPx(), Offset(if (on) size.width - r else r, r))
        },
    )
}

@Composable
private fun ColumnScope.About(p: Place) {
    val s = LocalStrings.current
    val g = s.groups
    val sheet = p.sheet
    val about = p.state.about
    val edits = about?.mayEdit == true && !p.info.removed
    val scope = rememberCoroutineScope()
    val pick = LocalPlatform.current.pickImage
    var saving by remember { mutableStateOf(false) }
    fun change(block: suspend () -> Unit) {
        scope.launch {
            saving = true
            p.refuse(null)
            try { block() } catch (e: CoreFailure) { p.refuse(if (e is CoreFailure.Invalid) g.aboutImageRefused else g.aboutRefused) }
            saving = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.padding(4.dp)) {
            Portrait(p, 132.dp, sheet.colour)
            if (edits && pick != null) Box(
                Modifier.align(Alignment.BottomEnd).offset(12.dp, 12.dp).size(54.dp).background(sheet.colour, CircleShape).padding(3.dp).clip(CircleShape).background(sheet.ink)
                    .clickable(enabled = !saving, role = Role.Button) { scope.launch { pick()?.let { change { p.actions.setImage(it) } } } }.testTag(Tags.GroupAboutImage),
                contentAlignment = Alignment.Center,
            ) { Icon(QxIcons.Edit, if (about.hasImage) g.aboutChange else g.aboutChoose, Modifier.size(24.dp), tint = sheet.colour) }
        }
        if (edits && about.hasImage) BarIcon(QxIcons.Delete, g.aboutRemove, Tags.GroupAboutRemove, sheet, Modifier.padding(start = 8.dp), enabled = !saving) { change { p.actions.setImage(null) } }
    }
    WholeWords(p.group.displayName, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp).semantics { heading() }, sheet.ink, familyType(if (p.group.displayName.length < 20) 28 else 22, 700, 1.2f))
    if (p.info.removed) Words(g.removedNote, sheet)
    if (p.info.locked) Words(g.lockedNote, sheet)
    if (edits) {
        var text by remember(about.description) { mutableStateOf(about.description.orEmpty()) }
        val bytes = text.encodeToByteArray().size
        val style = familyType(17, 550, 1.35f)
        Head(g.aboutDescription, sheet)
        BasicTextField(
            text, { text = it; p.refuse(null) }, Modifier.fillMaxWidth().testTag(Tags.GroupAboutField).semantics { contentDescription = g.aboutDescription }, enabled = !saving,
            textStyle = style.copy(color = sheet.ink), cursorBrush = SolidColor(sheet.ink), maxLines = 8,
            decorationBox = { inner ->
                Box(Modifier.clip(RoundedCornerShape(30.dp)).background(sheet.hollow).heightIn(min = 60.dp).padding(horizontal = 24.dp, vertical = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(g.aboutAdd, Modifier.clearAndSetSemantics {}, style = style, color = sheet.quiet)
                    inner()
                }
            },
        )
        // Said near the limit only.
        if (bytes > MaxDescriptionBytes * 3 / 4) Text(g.aboutBytes(bytes, MaxDescriptionBytes), Modifier.padding(horizontal = 24.dp), style = familyType(14, if (bytes > MaxDescriptionBytes) 700 else 467).tabular(), color = sheet.ink)
        SheetButton(if (saving) g.aboutSaving else g.aboutSave, sheet, enabled = !saving && bytes <= MaxDescriptionBytes && text.trim() != about.description.orEmpty(), modifier = Modifier.testTag(Tags.GroupAboutSave)) { change { p.actions.setDescription(text) } }
    } else {
        about?.description?.let { Text(it, Modifier.padding(horizontal = 4.dp).testTag(Tags.GroupAboutField + "-shown"), style = familyType(17, 550, 1.4f), color = sheet.ink) }
        if (about != null && !p.info.removed) Words(g.aboutAdminsOnly, sheet)
    }
    SheetLine(QxIcons.Search, s.talk.searchHere, sheet, Tags.SearchHere, onClick = p.actions.searchChat)
    SheetLine(QxIcons.Palette, s.theme.chatTheme, sheet, Tags.ChatThemeButton, onClick = p.actions.theme)
    if (!p.info.removed && !manages(p.info.ownRole)) {
        // What the admins set, for everybody to read.
        p.state.policy?.let { Calls(p, it, editable = false) }
        Log(p)
    }
    Badges(p)
}

@Composable
private fun Badges(p: Place) {
    val s = LocalStrings.current
    // v1 only withdraws: the badges this group already sees, or nothing.
    val all = if (LocalV1Scope.current.accountBadges) p.state.ownBadges else p.state.shownBadges
    if (p.info.removed || all.isEmpty()) return
    Head(s.groupRest.badges, p.sheet)
    Words(s.groupRest.badgesNote, p.sheet)
    Column(Modifier.testTag(GroupRestTags.Badges)) {
        for (b in all) {
            val on = b in p.state.shownBadges
            SheetSwitch(badgeKind(b)?.let(s.ui::badgeName) ?: b, on, p.sheet, "", enabled = p.state.work == Work.Idle && (on || p.state.shownBadges.size < MAX_SHOWN_BADGES)) { p.actions.badge(b, !on) }
        }
    }
}

@Composable
private fun ColumnScope.Requests(p: Place) {
    val s = LocalStrings.current
    val g = s.groups
    val sheet = p.sheet
    val one = p.state.requests.singleOrNull()
    val narrow = p.compact || LocalDensity.current.fontScale > 1.3f
    for (r in p.state.requests) {
        val answers: @Composable (Modifier) -> Unit = { m ->
            val lit = lerp(sheet.colour, sheet.ink, 0.2f)
            val over = narrow && LocalDensity.current.fontScale > 1.3f
            val both: @Composable (Modifier) -> Unit = { each ->
                for ((i, text) in listOf(g.deny, g.accept).withIndex()) {
                    val a = if (i == 0) Round else Hollow
                    val b = if (i == 1) Round else Hollow
                    Box(
                        each.clip(if (over) RoundedCornerShape(a, a, b, b) else RoundedCornerShape(a, b, b, a)).background(if (i == 1) lit else sheet.hollow).clickable(role = Role.Button) { p.actions.decide(r.request, i == 1) }
                            .semantics { contentDescription = "$text, ${r.name}" }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(text, style = familyType(16, 631), color = sheet.ink, textAlign = TextAlign.Center) }
                }
            }
            if (over) Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) { both(Modifier.fillMaxWidth()) }
            else Row(m, horizontalArrangement = Arrangement.spacedBy(2.dp)) { both(Modifier.weight(1f)) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Face(r.name, null, 60.dp, ground = faceGround(r.name, sheet))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.name, style = familyType(20, 700, 1.2f), color = sheet.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(s.groupPage.wantsToJoin, style = familyType(15, 550), color = sheet.ink)
            }
            if (one == null && !narrow) answers(Modifier.width(230.dp))
        }
        if (one == null && narrow) answers(Modifier.fillMaxWidth())
    }
    // One main button: the yes, to the one who waits or to all of them.
    val yes = if (one != null) g.accept else s.groupRest.acceptAll
    val no = if (one != null) g.deny else s.groupRest.denyAll
    fun all(accept: Boolean) = p.state.requests.forEach { p.actions.decide(it.request, accept) }
    Pair(Modifier.padding(top = 8.dp).testTag(if (one != null) "" else GroupRestTags.AcceptAll), { SheetButton(no, sheet, full = false, modifier = it) { all(false) } }) { SheetButton(yes, sheet, modifier = it) { all(true) } }
}

/** The initials keep the colour of their name, unless the surface has that same colour: they would melt into it. */
internal fun faceGround(name: String, on: Sheet): Color = if (Color(0xff000000.toInt() or nameColour(name)) == on.colour) on.colour else Color.Unspecified

/** Two buttons beside each other, or one over the other, the main one first, when the words are large. */
@Composable
private fun Pair(modifier: Modifier, quiet: @Composable (Modifier) -> Unit, main: @Composable (Modifier) -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) { main(Modifier); quiet(Modifier) }
    else Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) { quiet(Modifier.weight(1f)); main(Modifier.weight(1f)) }
}

@Composable
private fun ColumnScope.Invite(p: Place, halves: Boolean) {
    val s = LocalStrings.current
    val g = s.groups
    val sheet = p.sheet
    val inside = remember(p.state.members) { p.state.members.mapNotNull { it.name }.toSet() }
    val people = remember(p.contacts, inside) { peopleOf(p.contacts).filter { !it.blocked && it.displayName !in inside } }
    val picked = remember { mutableStateListOf<ContactId>() }
    val choose: @Composable ColumnScope.() -> Unit = {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 392.dp)) {
            items(people, key = { it.id.raw }) { c ->
                val on = c.id in picked
                // Once invited, a row says so and cannot be sent a second one.
                val waiting = c.id in p.state.invited
                Row(
                    Modifier.fillMaxWidth().toggleable(on, enabled = !waiting, role = Role.Checkbox) { if (it) picked += c.id else picked -= c.id }.testTag(Tags.member(c.id.raw)).heightIn(min = 56.dp).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Face(c.displayName, p.pictures[c.id], 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(c.displayName, style = familyType(17, 631, 1.2f), color = sheet.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (waiting) Text(s.groupPage.invited, style = familyType(15, 550), color = sheet.ink)
                    }
                    if (!waiting) Icon(if (on) QxIcons.CheckCircleFill else QxIcons.Circle, null, Modifier.size(26.dp), tint = sheet.ink)
                }
            }
        }
    }
    val gone = people.filter { it.id in p.state.invited }.joinToString { it.displayName }
    val send: @Composable (Modifier) -> Unit = { m ->
        if (gone.isNotEmpty()) Words(
            s.groupPage.sentTo(gone), sheet,
            // Side by side, the half has no margin of its own: the sentence starts where the rows do.
            Modifier.padding(horizontal = if (halves && people.isNotEmpty()) 16.dp else 0.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        SheetButton(s.groupPage.invitePeople, sheet, QxIcons.PersonAdd, enabled = picked.isNotEmpty(), modifier = m.testTag(Tags.GroupInvite)) { p.actions.invite(picked.toList()); picked.clear() }
    }
    val links: @Composable ColumnScope.() -> Unit = { Links(p) }
    if (halves && people.isNotEmpty()) {
        // The people on the hollow half, the links beside them; one is as high as the other.
        Row(Modifier.fillMaxWidth().drawBehind { drawRect(sheet.hollow, size = Size(size.width / 2, size.height)) }) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) { choose(); send(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) }
            Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { links() }
        }
    } else {
        if (people.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.hollow)) { choose() }
            send(Modifier)
        }
        Column(if (halves) Modifier.padding(16.dp) else Modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) { links() }
    }
}

@Composable
private fun ColumnScope.Links(p: Place) {
    val s = LocalStrings.current
    val g = s.groups
    val sheet = p.sheet
    val clipboard = LocalClipboardManager.current
    p.state.link?.let { link ->
        val qr = remember(link) { p.actions.qr?.invoke(link) }
        if (qr != null && qr.size > 0) QrCode(qr, sheet.colour, Modifier.align(Alignment.CenterHorizontally))
        Text(link, Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.hollow).padding(18.dp).testTag(Tags.GroupLink), style = familyType(15, 550, 1.4f), color = sheet.ink)
        Words(g.linkNote, sheet)
        SheetButton(s.ui.copy, sheet, QxIcons.Copy, full = false) { clipboard.setText(AnnotatedString(link)) }
    }
    SheetLine(QxIcons.Link, if (p.state.link == null) g.inviteLink else s.groupPage.newLink, sheet, Tags.GroupLink + "-new") { p.actions.link(true) }
    if (p.state.links.isEmpty()) return
    Head(g.openLinks, sheet)
    for (l in p.state.links) {
        val words: @Composable (Modifier) -> Unit = { at ->
            Column(at.padding(start = 4.dp)) {
                Text(if (l.uses == 0) g.linkUnlimited(l.used) else g.linkUses(l.used, l.uses), style = familyType(17, 631, 1.2f), color = sheet.ink)
                Text(g.linkUntil(dateLabel(l.expiresDay * DAY_MS)), style = familyType(14, 550), color = sheet.ink)
                if (l.approval) Text(g.linkWithApproval, style = familyType(14, 467), color = sheet.quiet)
            }
        }
        val revoke: @Composable () -> Unit = {
            Text(
                g.revokeLink, Modifier.clip(RoundedCornerShape(24.dp)).background(sheet.hollow).clickable(role = Role.Button) { p.actions.revokeLink(l.invite) }.heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 14.dp),
                style = familyType(16, 631, 1.2f), color = sheet.ink,
            )
        }
        val row = Modifier.fillMaxWidth().testTag(Tags.inviteLink(l.invite))
        // At large text the button goes under the words: beside it they would break in two.
        if (LocalDensity.current.fontScale > 1.3f) Column(row, verticalArrangement = Arrangement.spacedBy(8.dp)) { words(Modifier); revoke() }
        else Row(row, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { words(Modifier.weight(1f)); revoke() }
    }
}

@Composable
private fun ColumnScope.Rights(p: Place) {
    val s = LocalStrings.current
    val g = s.groups
    p.state.policy?.let { policy ->
        SheetSwitch(g.lockChat, policy.locked, p.sheet, Tags.GroupLock, toggle = p.actions.lock)
        Calls(p, policy, editable = true)
        Head(s.groupPage.slowMode, p.sheet)
        Choices(SlowModes.map { it to g.slowModeValue(it) }, policy.slowModeSeconds, p.sheet, p.actions.slowMode)
    }
    Log(p)
}

/** The calls: owners and admins change them, the others read them. */
@Composable
private fun Calls(p: Place, policy: com.getqxchat.ui.state.GroupPolicy, editable: Boolean) {
    val r = LocalStrings.current.groupRest
    SheetSwitch(r.calls, policy.callsEnabled, p.sheet, GroupRestTags.Calls, r.callsNote.takeIf { editable && !policy.callsEnabled }, enabled = editable, toggle = p.actions.calls)
    SheetSwitch(r.callsAdminsOnly, policy.callsAdminsOnly, p.sheet, GroupRestTags.CallsAdminsOnly, enabled = editable && policy.callsEnabled, toggle = p.actions.callsAdminsOnly)
}

/** Who did what, the last first. */
@Composable
private fun Log(p: Place) {
    val log = p.state.log
    if (log.isEmpty()) return
    val s = LocalStrings.current
    val g = s.groups
    val names = remember(p.state.logNames, p.state.members, g) { p.state.logNames + p.state.members.associate { it.id to (if (it.me) g.you else it.name ?: g.someone) } }
    fun n(id: MemberId) = names[id] ?: g.someone
    Head(g.adminLog, p.sheet)
    // the core keeps a bounded log; a lazy list inside this scroll if it ever grows past it.
    Column(Modifier.fillMaxWidth().testTag(Tags.AdminLog), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (e in log.asReversed()) {
            val line = when (val a = e.action) {
                is AdminAction.Added -> g.logAdded(n(a.member))
                is AdminAction.Removed -> g.logRemoved(n(a.member))
                is AdminAction.Banned -> g.logBanned(n(a.member))
                is AdminAction.Unbanned -> g.logUnbanned(n(a.member))
                is AdminAction.RoleChanged -> g.logRole(n(a.member))
                AdminAction.SettingsChanged -> g.logSettings
                is AdminAction.Muted -> g.logMuted(n(a.member))
                is AdminAction.Unmuted -> g.logUnmuted(n(a.member))
                is AdminAction.MessagesDeleted -> g.logDeleted(a.count)
            }
            Column(Modifier.padding(horizontal = 4.dp).semantics(mergeDescendants = true) {}) {
                Text(line, style = familyType(16, 550, 1.3f), color = p.sheet.ink)
                Text("${n(e.actor)}, ${dateLabel(e.atMs)}, ${timeOfDay(e.atMs)}", style = familyType(14, 467).tabular(), color = p.sheet.quiet)
            }
        }
    }
}

// ---- the members ----

@Composable
private fun MemberList(p: Place, chosen: MemberId?, modifier: Modifier, hollow: Boolean, open: (MemberId) -> Unit) {
    val s = LocalStrings.current
    val sheet = p.sheet
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(p.state.members, query) {
        val q = foldAccents(query.trim()).lowercase()
        if (q.isEmpty()) p.state.members else p.state.members.filter { q in foldAccents(it.name.orEmpty()).lowercase() }
    }
    var checking by rememberSaveable { mutableStateOf(false) }
    val style = familyType(16, 467)
    Column(modifier) {
        BasicTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).testTag(GroupRestTags.Search).semantics { contentDescription = s.groupRest.search },
            textStyle = style.copy(color = sheet.ink), singleLine = true, cursorBrush = SolidColor(sheet.ink),
            decorationBox = { inner ->
                Row(
                    // On the hollow half the field is darker still.
                    Modifier.clip(CircleShape).background(if (hollow) sheet.hollow else lerp(sheet.hollow, if (MaterialTheme.isDark) Color.Black else Color.White, 0.25f)).heightIn(min = 60.dp).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(QxIcons.Search, null, Modifier.size(24.dp), tint = sheet.ink)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(s.groupRest.search, Modifier.clearAndSetSemantics {}, style = style, color = sheet.quiet, maxLines = 1)
                        inner()
                    }
                }
            },
        )
        LazyColumn(Modifier.weight(1f).then(if (hollow) Modifier.wholePage(sheet.hollow) else Modifier), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
            if (shown.isEmpty()) item { Text(s.groupRest.noMatch, Modifier.padding(20.dp).testTag(GroupRestTags.NoMatch).semantics { liveRegion = LiveRegionMode.Polite }, style = familyType(17, 631), color = sheet.ink) }
            items(shown, key = { it.id.raw }, contentType = { "member" }) { m -> MemberRow(m, sheet, m.id == chosen, !m.me && !p.info.removed) { open(m.id) } }
            // Invited and not there yet: among the members, said so, nothing to open (U6).
            items(p.contacts.filter { it.id in p.state.invited && foldAccents(query.trim()).lowercase() in foldAccents(it.displayName).lowercase() }, key = { "invited-" + it.id.raw }, contentType = { "invited" }) { c -> InvitedRow(c, p.pictures[c.id], sheet) }
            if (query.isBlank()) item(contentType = "check") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val others = p.state.members.filter { !it.me }
                    if (others.isNotEmpty()) {
                        val done = others.count { it.verified }
                        Words(s.groupTrust.summary(done, others.size) + if (done < others.size) " " + s.groupTrust.nudge else "", sheet, Modifier.testTag(GroupTrustTags.Summary))
                    }
                    p.state.fingerprint?.let { f ->
                        SheetLine(QxIcons.Group, s.groupRest.listCheck, sheet, GroupRestTags.ListCheck) { checking = !checking }
                        if (checking) {
                            Words(s.groupRest.listCheckExplain, sheet)
                            Column(Modifier.testTag(GroupRestTags.ListWords)) { SafeWords(f.words, sheet.copy(hollow = sheet.colour)) }
                            Words(s.groupRest.listCheckEpoch(f.epoch), sheet)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRow(m: GroupMember, sheet: Sheet, here: Boolean, touch: Boolean, open: () -> Unit) {
    val s = LocalStrings.current
    val g = s.groups
    val name = m.name ?: g.someone
    val runOn = remember { Path() }
    val facts = (listOfNotNull(g.muted.takeIf { m.mutedUntilMs != null }) + if (LocalV1Scope.current.accountBadges) m.badges.map { b -> badgeKind(b)?.let(s.ui::badgeName) ?: b } else emptyList()).joinToString()
    Row(
        Modifier.fillMaxWidth().drawBehind {
            if (!here) return@drawBehind
            runOn.rewind()
            runOn.runsIntoPage(8.dp.toPx(), 0f, size.width, size.height, Round.toPx(), Hollow.toPx())
            drawPath(runOn, sheet.colour)
        }.padding(start = 8.dp).clip(RoundedCornerShape(topStart = Round, bottomStart = Round))
            .then(if (touch) Modifier.rowClick(here, sheet.ink, onClick = open) else Modifier).semantics(mergeDescendants = true) { if (here) selected = true }
            .testTag(Tags.member(m.id.raw)).heightIn(min = 56.dp).padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Face(name, null, 40.dp, ground = faceGround(name, if (here) sheet else sheet.copy(colour = sheet.hollow)))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (m.me) "$name (${g.you.lowercase()})" else name, Modifier.weight(1f, fill = false), style = familyType(17, 631, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (m.verified) Icon(QxIcons.Verified, s.groupTrust.verified, Modifier.size(20.dp), tint = sheet.ink)
            }
            if (facts.isNotEmpty()) Text(facts, style = familyType(14, 467), color = sheet.quiet)
        }
        Text(m.role?.let(g::role) ?: s.groupPage.member, style = familyType(14, if (m.role != null) 700 else 467), color = if (m.role != null) sheet.ink else sheet.quiet)
    }
}

/** The row of a friend invited: a member's, without the way into it. */
@Composable
private fun InvitedRow(c: Contact, picture: Picture?, sheet: Sheet) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(start = 8.dp).heightIn(min = 56.dp).padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Face(c.displayName, picture, 40.dp, ground = faceGround(c.displayName, sheet.copy(colour = sheet.hollow)))
    Text(c.displayName, Modifier.weight(1f), style = familyType(17, 631, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(LocalStrings.current.groupPage.invited, style = familyType(14, 467), color = sheet.quiet)
}

/** One member: the role, the words to compare, and what an admin may do. */
@Composable
private fun ColumnScope.MemberPage(p: Place, m: GroupMember) {
    val s = LocalStrings.current
    val g = s.groups
    val sheet = p.sheet
    val name = m.name ?: g.someone
    val own = p.info.ownRole
    val manage = manages(own) && m.role != GroupRole.Owner
    var asks by remember(m.id) { mutableStateOf<Boolean?>(null) }
    Face(name, null, 88.dp, Modifier.padding(horizontal = 4.dp), ground = faceGround(name, sheet))
    Text(name, Modifier.padding(horizontal = 4.dp).semantics { heading() }, style = familyType(if (name.length < 20) 28 else 22, 700, 1.2f), color = sheet.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
    Column(Modifier.fillMaxWidth().testTag(Tags.MemberMenu), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (manage) {
            Head(s.groupPage.role, sheet)
            // Only the owner makes admins.
            val roles = listOf(null, GroupRole.Moderator, GroupRole.Admin).filter { it != GroupRole.Admin || own == GroupRole.Owner || m.role == GroupRole.Admin }
            Choices(roles.map { it to (it?.let(g::role) ?: s.groupPage.member) }, m.role, sheet) { if (it != m.role) p.actions.setRole(m.id, it) }
        } else if (m.role != null) {
            Words(g.role(m.role), sheet)
        }
        if (manage || own == GroupRole.Moderator) {
            if (m.mutedUntilMs == null) SheetLine(QxIcons.NotificationsOff, g.mute, sheet, Tags.MuteMember) { p.actions.mute(m.id, MUTE_UNTIL_UNMUTED) }
            else SheetLine(QxIcons.Notifications, g.unmute, sheet, Tags.MuteMember) { p.actions.mute(m.id, null) }
        }
    }
    MemberTrust(p, m, name)
    if (manage) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Out(QxIcons.Person, g.remove, sheet, first = true) { asks = false }
            Out(QxIcons.Block, g.ban, sheet, first = false) { asks = true }
        }
    }
    asks?.let { ban ->
        val t = s.talk
        AskSheet(if (ban) t.banTitle(name) else t.removeTitle(name), if (ban) t.banBody else t.removeBody, if (ban) g.ban else g.remove, sheet, { asks = null }) {
            if (ban) p.actions.ban(m.id) else p.actions.remove(m.id)
        }
    }
}

@Composable
private fun Out(icon: ImageVector, text: String, sheet: Sheet, first: Boolean, run: () -> Unit) {
    val a = if (first) Round else Hollow
    val b = if (first) Hollow else Round
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(a, a, b, b)).background(sheet.hollow).clickable(role = Role.Button, onClick = run).heightIn(min = 54.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
        Text(text, style = familyType(17, 631, 1.2f), color = sheet.ink)
    }
}

/** Test tags of the group verification. */
object GroupTrustTags {
    const val Summary = "group-verified-summary"
    const val Verify = "member-verify"
    const val Words = "member-words"
    const val Match = "member-match"
    const val Unverify = "member-unverify"
    const val NoMatch = "member-no-match"
    const val Denied = "member-denied"
}

/**
 * Verification with one member: a member is a key of this group only, so there is no code to scan;
 * the 8 words are read aloud, and "They match" marks the member on this device.
 */
@Composable
private fun ColumnScope.MemberTrust(p: Place, m: GroupMember, name: String) {
    val s = LocalStrings.current
    val t = s.groupTrust
    val sheet = p.sheet
    val shown = p.state.safety?.takeIf { it.member == m.id }
    var denied by rememberSaveable(m.id.raw) { mutableStateOf(false) }
    if (m.verified) Words(t.isVerified(name), sheet)
    if (denied && !m.verified) {
        val red = alarmSheet(MaterialTheme.isDark)
        Text(
            t.denied, Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(red.colour).padding(18.dp).testTag(GroupTrustTags.Denied).semantics { liveRegion = LiveRegionMode.Assertive },
            style = familyType(16, 631, 1.35f), color = red.ink,
        )
    }
    if (shown == null) {
        SheetLine(QxIcons.Verified, t.verify, sheet, GroupTrustTags.Verify) { p.actions.verify(m.id) }
        return
    }
    Words(t.explain(name), sheet)
    Column(Modifier.testTag(GroupTrustTags.Words)) { SafeWords(shown.words, sheet) }
    Text(safetyLines(shown.digits), Modifier.padding(horizontal = 4.dp), style = familyType(14, 550, 1.5f).tabular(), color = sheet.quiet)
    Pair(Modifier, { b -> SheetButton(s.ui.theyDontMatch, sheet, full = false, modifier = b.testTag(GroupTrustTags.NoMatch)) { denied = true; if (m.verified) p.actions.markVerified(m.id, false) } }) { b ->
        if (m.verified) SheetButton(t.unverify, sheet, full = false, modifier = b.testTag(GroupTrustTags.Unverify)) { denied = false; p.actions.markVerified(m.id, false) }
        else SheetButton(s.theyMatch, sheet, modifier = b.testTag(GroupTrustTags.Match)) { denied = false; p.actions.markVerified(m.id, true) }
    }
}

/** Words to read aloud, two on a line, joined, each with its place. */
@Composable
internal fun SafeWords(words: List<String>, sheet: Sheet) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    // Large letters: one word a line, never cut in two.
    val across = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
    val rows = words.withIndex().chunked(across)
    rows.forEachIndexed { r, row ->
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((i, w) in row) {
                val left = i % across == 0
                val right = i % across == across - 1
                val shape = RoundedCornerShape(
                    topStart = if (r == 0 && left) Round else Hollow, topEnd = if (r == 0 && right) Round else Hollow,
                    bottomStart = if (r == rows.lastIndex && left) Round else Hollow, bottomEnd = if (r == rows.lastIndex && right) Round else Hollow,
                )
                Row(Modifier.weight(1f).clip(shape).background(sheet.hollow).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}", style = familyType(13, 550).tabular(), color = sheet.quiet)
                    Text(w, style = familyType(17, 700), color = sheet.ink)
                }
            }
        }
    }
}
