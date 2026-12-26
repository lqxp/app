@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.LocalIndication
import com.getqxchat.ui.i18n.verifying
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.ChatFlags
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Verification
import com.getqxchat.ui.core.group
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.ChatFilter
import com.getqxchat.ui.state.ChatPreview
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.FamilyIcons
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SizeTokens
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.tabular
import kotlin.math.pow
import kotlinx.coroutines.flow.first

private val AvatarSize = SizeTokens.AvatarM

class ChatsActions(
    val open: (ContactId) -> Unit,
    val newContact: () -> Unit,
    val resumeAfterSplitView: () -> Unit,
    val dismissAlarm: (AlarmKind, ContactId?) -> Unit,
    val openSettings: () -> Unit = {},
    val dismissRepairs: () -> Unit = {},
    /** Opens the public channel, listed when the configuration names one. */
    val openAnnouncements: () -> Unit = {},
    /** Opens the message search (null: no search button). */
    val search: (() -> Unit)? = null,
    /** Opens "Saved messages" over every chat (null: no star button). */
    val saved: (() -> Unit)? = null,
    /** Pin, archive or the unread mark of a chat. */
    val setFlags: (ContactId, (ChatFlags) -> ChatFlags) -> Unit = { _, _ -> },
    /** Read from the list: no read receipt is sent. */
    val markRead: (ContactId) -> Unit = {},
    val clearHistory: (ContactId) -> Unit = {},
    val delete: (ContactId) -> Unit = {},
    val leave: (ContactId) -> Unit = {},
    /** What the page without anybody asks for. */
    val pile: PileActions = PileActions(),
)

private val RowHeight = 74.dp

/** What is new in the chats that may call for us: a muted one counts only when it names us. */
fun unreadTotal(state: Phase.Chats): Int = state.previews.values.sumOf { if (it.muted && !it.mention) 0 else it.unread }

/**
 * The chat list. On a phone ([compact]) it has our own picture in the title and the round button for a
 * new chat; pulled down, it shows the search field. Without anybody yet, the ways to meet ([Pile]).
 * [again] grows each time the place already open is chosen: back to the top, then to the first new one.
 */
@Composable
fun ChatList(
    state: Phase.Chats, actions: ChatsActions, modifier: Modifier = Modifier, compact: Boolean = true,
    again: Int = 0,
    /** The colours chosen by hand (ARGB). */
    colours: Map<ContactId, Int> = emptyMap(),
    /** The open chat's page stands at the right of the list. */
    beside: Boolean = false,
) {
    val offline = compact && state.connection == Connection.Offline
    Column(modifier) {
        if (offline) OfflineLayer()
        val inset = if (offline) Modifier.offlinePage() else if (compact) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier
        if (state.contacts.isEmpty()) {
            Pile(state, actions, inset.weight(1f), compact)
        } else {
            Rows(state, actions, inset.weight(1f), compact, again, colours, beside)
        }
    }
}

/** Under the line that says we are offline, the page goes on with round corners. */
@Composable
private fun Modifier.offlinePage() = background(MaterialTheme.colorScheme.surfaceContainerHighest)
    .clip(RoundedCornerShape(topStart = Round, topEnd = Round)).background(MaterialTheme.colorScheme.surface)

@Composable
private fun OfflineLayer() {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(scheme.surfaceContainerHighest).windowInsetsPadding(WindowInsets.statusBars)
            .heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = SpaceTokens.Small).testTag(Tags.Offline)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Large),
    ) {
        Icon(QxIcons.WifiOff, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(28.dp))
        Text(LocalStrings.current.pile.offline, style = familyType(17, 700), color = scheme.onSurface)
    }
}

/** The page's name, then what it offers; the offers go under it when the name leaves them no room. */
@Composable
internal fun ChatsTitle(compact: Boolean, start: Dp = 20.dp, offers: @Composable () -> Unit) = PlaceTitle(LocalStrings.current.ui.navChats, compact, start, offers = offers)

/** The name of a place at the top of its list, set as that of the chats. */
@Composable
internal fun PlaceTitle(title: String, compact: Boolean, start: Dp = 20.dp, size: Int = if (compact) 28 else 26, offers: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = start, end = if (compact) 12.dp else 4.dp, top = if (compact) 3.dp else 0.dp),
        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, style = familyType(size, 700, 1.2f), color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.heightIn(min = if (compact) 50.dp else 56.dp).wrapContentHeight().semantics { heading() },
        )
        // Alone on its line it stands at the end, as beside the name.
        Row(Modifier.heightIn(min = 48.dp).weight(1f, fill = true), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { offers() }
    }
}

@Composable
internal fun TitleIcon(icon: ImageVector, label: String, tag: String? = null, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp).then(if (tag != null) Modifier.testTag(tag) else Modifier)) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
    }

/** Our own picture with our status, at the end of the title. */
@Composable
internal fun MyButton(state: Phase.Chats, onClick: () -> Unit) {
    val s = LocalStrings.current.pile
    val status = state.myStatus?.let { s.status(it) }
    Box(
        Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, androidx.compose.material3.ripple(bounded = false, radius = 24.dp), role = Role.Button, onClick = onClick).testTag(Tags.SettingsButton)
            .clearAndSetSemantics { contentDescription = listOfNotNull(s.you, status).joinToString() },
        contentAlignment = Alignment.Center,
    ) { MyFace(state.me, state.myPicture, state.myStatus, 40.dp, 17.dp, MaterialTheme.colorScheme.surface) }
}

/** What must be known before anything else: alarms and what the account's repair could not save. */
@Composable
internal fun Notices(state: Phase.Chats, actions: ChatsActions) {
    val s = LocalStrings.current
    val place = Modifier.padding(horizontal = SpaceTokens.Small, vertical = SpaceTokens.XSmall)
    if (state.splitView) {
        SecurityBanner(Severity.Alarm, QxIcons.Alarm, s.splitViewBanner, s.resume, actions.resumeAfterSplitView, place.testTag(Tags.SplitViewBanner), title = s.chat.alarmTitle)
    }
    state.repairs?.let { r ->
        val t = s.unreadable
        val lines = listOfNotNull(
            r.repaired.takeIf { it > 0 }?.let(t.repaired), r.lostMessages.takeIf { it > 0 }?.let(t.lost), r.unreadablePages.takeIf { it > 0 }?.let(t.pages),
            t.settingsReset.takeIf { r.settingsReset },
        )
        SecurityBanner(Severity.Info, QxIcons.Recovery, lines.joinToString("\n"), s.gotIt, actions.dismissRepairs, place.testTag(Tags.RepairsBanner), title = t.repairsTitle)
    }
    for (alarm in state.alarms) if (alarm.kind != AlarmKind.FeedSplitView && alarm.kind != AlarmKind.MessageWithheld) {
        SecurityBanner(
            Severity.Alarm, QxIcons.Alarm, s.chat.alarm(alarm.kind.group), s.dismiss, { actions.dismissAlarm(alarm.kind, alarm.contact) },
            place.testTag(Tags.AlarmBanner), title = s.chat.alarmTitle,
        )
    }
}

internal fun hasNotices(state: Phase.Chats) =
    state.splitView || state.repairs != null || state.alarms.any { it.kind != AlarmKind.FeedSplitView && it.kind != AlarmKind.MessageWithheld }

@Composable
private fun Rows(state: Phase.Chats, actions: ChatsActions, modifier: Modifier, compact: Boolean, again: Int, colours: Map<ContactId, Int>, beside: Boolean) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ChatFilter.All) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<ContactId?>(null) }
    var asking by remember { mutableStateOf<Pair<ContactId, ChatRowAction>?>(null) }
    fun flagsOf(id: ContactId) = state.flags[id] ?: ChatFlags()
    fun isUnread(id: ContactId) = (state.previews[id]?.unread ?: 0) > 0 || flagsOf(id).markedUnread
    val archivedCount = remember(state.contacts, state.flags) { state.contacts.count { flagsOf(it.id).archived } }
    val unreadChats = remember(state.contacts, state.previews, state.flags) { state.contacts.count { isUnread(it.id) } }
    val shown = remember(state.contacts, state.previews, state.flags, query, filter, showArchived) {
        chatOrder(state.contacts
            .filter { flagsOf(it.id).archived == (showArchived && archivedCount > 0) }
            .filter { query.isBlank() || it.displayName.contains(query.trim(), ignoreCase = true) }
            .filter {
                when (filter) {
                    ChatFilter.All -> true
                    ChatFilter.Unread -> isUnread(it.id)
                    ChatFilter.Groups -> state.previews[it.id]?.group == true
                }
            },
            // Pinned chats, then the newest; chats without messages keep the core's order after them.
            pinned = { flagsOf(it.id).pinned }, atMs = { state.previews[it.id]?.atMs },
        )
    }
    val today = remember(state.previews) { localDay(kotlin.time.Clock.System.now().toEpochMilliseconds()) }
    val list = rememberLazyListState()
    // On a phone the field waits above the title until the list is pulled down.
    var searching by rememberSaveable { mutableStateOf(false) }
    val field = !compact || searching
    val pull = with(LocalDensity.current) { 40.dp.toPx() }
    val pulls = remember(pull) {
        object : NestedScrollConnection {
            private var sum = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                sum = if (available.y > 0) sum + available.y else 0f
                if (sum > pull) searching = true
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { sum = 0f; return Velocity.Zero }
        }
    }
    LaunchedEffect(searching) {
        if (!searching || !compact) return@LaunchedEffect
        list.animateScrollToItem(0)
        // Scrolled past without a word in it: it leaves again.
        snapshotFlow { list.firstVisibleItemIndex > 1 && query.isBlank() }.first { it }
        searching = false
    }
    val still = reducedMotion()
    val firstNew = rememberUpdatedState(shown.indexOfFirst { isUnread(it.id) })
    LaunchedEffect(again) {
        if (again == 0) return@LaunchedEffect
        val rowsFrom = list.layoutInfo.totalItemsCount - shown.size - TAIL
        val top = !list.canScrollBackward
        val to = if (top && firstNew.value >= 0) firstNew.value + rowsFrom else 0
        if (still) list.scrollToItem(to) else list.animateScrollToItem(to)
    }
    Box(modifier) {
        LazyColumn(
            Modifier.fillMaxSize().then(if (compact) Modifier.nestedScroll(pulls) else Modifier).testTag(Tags.ChatRows), list,
            contentPadding = PaddingValues(top = if (compact) 0.dp else 16.dp, bottom = if (compact) 92.dp else SpaceTokens.Large),
        ) {
            if (compact && field) item("search", "search") { SearchField(query, { query = it }, s.ui.searchChats, place = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) }
            item("title", "title") {
                ChatsTitle(compact) {
                    TitleIcon(QxIcons.QrCode, s.ui.addContact, onClick = actions.newContact)
                    if (compact) {
                        if (!field) actions.search?.let { TitleIcon(QxIcons.Search, s.md.searchTitle, Tags.SearchMessages, it) }
                        MyButton(state, actions.openSettings)
                    }
                }
            }
            if (!compact) item("search", "search") {
                SearchField(query, { query = it }, s.ui.searchChats, place = Modifier.padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 5.dp), height = 48.dp, size = 15) {
                    actions.search?.let { search -> SearchMore(search) }
                }
            }
            item("filters", "filters") {
                // They wrap to a second line at large text rather than squeeze a label.
                FlowRow(
                    Modifier.padding(start = if (compact) 16.dp else 8.dp, end = 8.dp, bottom = 7.dp).selectableGroup().testTag(Tags.ChatFilters),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (f in ChatFilter.entries) FilterPill(s.home.chatFilter(f), unreadChats.takeIf { f == ChatFilter.Unread && it > 0 }, filter == f, if (compact) scheme.surface else scheme.surfaceContainer) { filter = f }
                }
            }
            if (hasNotices(state)) item("notices", "notices") { Column { Notices(state, actions) } }
            items(shown, key = { it.id.raw }, contentType = { "chat" }) { contact ->
                ContactRow(
                    contact, state.previews[contact.id], flagsOf(contact.id), state.pictures[contact.id], colours[contact.id], today,
                    open = beside && state.open?.contact?.id == contact.id, compact,
                    onLongClick = { menuFor = contact.id },
                ) { actions.open(contact.id) }
            }
            item("saved", "more") { actions.saved?.let { if (query.isBlank()) MoreRow(QxIcons.Star, s.verifying.kept, Tags.SavedMessages, compact, it) } }
            item("archived", "more") {
                if (archivedCount > 0) MoreRow(QxIcons.Archive, if (showArchived) s.chatList.backToChats else s.chatList.archived(archivedCount), Tags.ArchivedChats, compact) { showArchived = !showArchived }
            }
        }
        if (compact) {
            MainButton(
                FamilyIcons.NewChat, s.ui.newChat, actions.newContact,
                Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag(Tags.NewContact), 60.dp, CircleShape, 26.dp,
            )
        }
    }
    fun sheetFor(contact: Contact, dark: Boolean) = chatSheet(contact.displayName, state.pictures[contact.id], colours[contact.id], dark)
    val dark = MaterialTheme.isDark
    state.contacts.firstOrNull { it.id == menuFor }?.let { contact ->
        ChatRowMenuSheet(contact, flagsOf(contact.id), (state.previews[contact.id]?.unread ?: 0) > 0, sheet = sheetFor(contact, dark), onDismiss = { menuFor = null }, run = { action ->
            menuFor = null
            when (action) {
                ChatRowAction.Pin, ChatRowAction.Unpin -> actions.setFlags(contact.id) { it.copy(pinned = action == ChatRowAction.Pin) }
                ChatRowAction.Archive, ChatRowAction.Unarchive -> actions.setFlags(contact.id) { it.copy(archived = action == ChatRowAction.Archive) }
                ChatRowAction.MarkUnread -> actions.setFlags(contact.id) { it.copy(markedUnread = true) }
                ChatRowAction.MarkRead -> actions.markRead(contact.id)
                ChatRowAction.Clear, ChatRowAction.Delete, ChatRowAction.Leave -> asking = contact.id to action
            }
        })
    }
    asking?.let { (id, action) ->
        val contact = state.contacts.firstOrNull { it.id == id } ?: return@let
        ChatRowConfirmSheet(action, contact.displayName, sheet = sheetFor(contact, dark), onDismiss = { asking = null }, confirm = {
            asking = null
            when (action) {
                ChatRowAction.Delete -> actions.delete(id)
                ChatRowAction.Leave -> actions.leave(id)
                else -> actions.clearHistory(id)
            }
        })
    }
}

/** The items after the chats. */
private const val TAIL = 2

/** A filter over the list: the chosen one stands on a lighter ground. */
@Composable
private fun FilterPill(text: String, count: Int?, chosen: Boolean, ground: Color, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.heightIn(min = 48.dp).selectable(chosen, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count == null) text else "$text  $count",
            style = familyType(14, 631), color = if (chosen) ink else lerp(ground, ink, 0.78f), maxLines = 1,
            modifier = Modifier.clip(CircleShape).background(if (chosen) lerp(ground, ink, 0.16f) else Color.Transparent)
                .heightIn(min = 34.dp).padding(horizontal = 14.dp).wrapContentHeight(),
        )
    }
}

/** The search over every message, from the field that searches the names. */
@Composable
private fun SearchMore(open: () -> Unit) {
    val s = LocalStrings.current.md
    Box(
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = open).testTag(Tags.SearchMessages)
            .clearAndSetSemantics { contentDescription = s.searchTitle },
        contentAlignment = Alignment.Center,
    ) {
        if (LocalPlatform.current.enterSends) {
            Text("Ctrl K", style = familyType(13, 550), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(horizontal = SpaceTokens.Small))
        } else {
            Icon(QxIcons.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

/** A search field: one round line, its icon, and at its end what goes further. [modifier] is the text field's own. */
@Composable
fun SearchField(
    query: String, onQuery: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    place: Modifier = Modifier.padding(horizontal = SpaceTokens.Medium, vertical = SpaceTokens.Small),
    height: Dp = 52.dp, size: Int = 16, more: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val style = familyType(size, 467)
    Row(
        place.fillMaxWidth().clip(CircleShape).background(scheme.surfaceContainerHigh).heightIn(min = height).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(QxIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        BasicTextField(
            query, onQuery, modifier.weight(1f).padding(start = 14.dp).testTag(Tags.Search).semantics { contentDescription = placeholder },
            textStyle = style.copy(color = scheme.onSurface), singleLine = true, cursorBrush = SolidColor(scheme.primary),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(placeholder, style = style, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) TitleIcon(QxIcons.Close, LocalStrings.current.pile.clearSearch) { onQuery("") } else more?.invoke()
    }
}

/** A way further at the end of the list, set as a chat's row. */
@Composable
private fun MoreRow(icon: ImageVector, text: String, tag: String, compact: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = if (compact) 8.dp else 16.dp, top = 2.dp, bottom = 2.dp).clip(RoundedCornerShape(Round))
            .clickable(role = Role.Button, onClick = onClick).testTag(tag).heightIn(min = 56.dp).padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp)) }
        Text(text, style = familyType(17, 550), color = scheme.onSurface)
    }
}

internal fun connectionText(s: Strings, c: Connection) = when (c) {
    Connection.Connecting -> s.connecting
    Connection.Online -> s.online
    Connection.Offline -> s.offline
}

@Composable
private fun AnnouncementsRow(s: Strings, shapes: ListItemShapes, open: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SegmentedListItem(
        onClick = open,
        shapes = shapes,
        colors = ListItemDefaults.segmentedColors(containerColor = Color.Transparent),
        leadingContent = {
            Box(
                Modifier.size(SizeTokens.AvatarL).clip(MaterialTheme.shapes.medium).background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(QxIcons.Campaign, contentDescription = null, tint = scheme.onTertiaryContainer) }
        },
        supportingContent = { Text(s.chat.channelReadOnly, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Pill(s.chat.publicBadge) },
        modifier = Modifier.testTag(Tags.Announcements),
    ) { Text(s.chat.announcements, style = MaterialTheme.typography.titleMedium) }
}

/** A small outlined label, as the web "Public" badge. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = CircleShape, color = Color.Transparent, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = SpaceTokens.Small, vertical = 2.dp))
    }
}

/** Takes its place without making the line taller. */
private fun Modifier.flat() = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(p.width, 0) { p.placeRelative(0, -p.height / 2) }
}

/**
 * A chat: picture, name with its marks, the last message, its time and what is new. With something new
 * the row is a surface of the chat's colour; the [open] one runs into its page at the right.
 */
@Composable
private fun ContactRow(
    contact: Contact, preview: ChatPreview?, flags: ChatFlags, picture: Picture?, chosen: Int?, today: Long, open: Boolean, compact: Boolean,
    onLongClick: () -> Unit, onClick: () -> Unit,
) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    val unread = (preview?.unread ?: 0) > 0 || flags.markedUnread || preview?.mention == true
    val coloured = unread || open
    // The open row runs into its page: whatever the page's colour is.
    val sheet = if (open) pageSheet(contact, picture, chosen) else remember(contact.displayName, picture, chosen, dark, coloured) { if (coloured) chatSheet(contact.displayName, picture, chosen, dark) else null }
    val ink = sheet?.ink ?: scheme.onSurface
    val quiet = if (unread) ink else sheet?.quiet ?: scheme.onSurfaceVariant
    val scale = LocalDensity.current.fontScale
    val large = scale > 1.3f
    val end = if (compact) 8.dp else 16.dp
    val shape = RoundedCornerShape(Round)
    val runOn = remember { Path() }
    val time: @Composable (Modifier) -> Unit = { m ->
        preview?.let { Text(rowTime(s, it.atMs, today), m, style = familyType(13, if (unread) 631 else 550).tabular(), color = quiet, maxLines = 1) }
    }
    val badge: @Composable () -> Unit = {
        when {
            preview?.mention == true -> CountMark("@", ink, sheet?.colour ?: scheme.surface)
            preview != null && preview.unread > 0 -> CountMark(if (preview.unread > 99) "99+" else preview.unread.toString(), ink, sheet?.colour ?: scheme.surface, s.unread.newMessages(preview.unread))
            // Every message was seen: a dot, no count.
            flags.markedUnread -> Box(Modifier.size(12.dp).clip(CircleShape).background(ink).semantics { contentDescription = s.chatList.markedUnread }.testTag(Tags.ChatRowUnreadMark))
        }
    }
    val marks: @Composable () -> Unit = {
        when (contact.verification) {
            Verification.Verified -> Icon(QxIcons.Verified, s.ui.verified, Modifier.flat().size(18.dp), tint = if (sheet != null) ink else if (dark) Color(0xff6ddba7) else Color(0xff006c49))
            Verification.KeyChanged, Verification.CheckFailed -> Box(Modifier.flat()) { VerificationMark(contact.verification, withLabel = false) }
            else -> Unit
        }
        if (flags.pinned) Icon(QxIcons.Keep, s.chatList.pinned, Modifier.flat().size(16.dp).testTag(Tags.ChatRowPinned), tint = quiet)
        if (preview?.muted == true) Icon(QxIcons.NotificationsOff, s.pile.silent, Modifier.flat().size(16.dp), tint = quiet)
    }
    val touches = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (!open) Modifier else Modifier.drawBehind {
                    runOn.rewind()
                    runOn.runsIntoPage(8.dp.toPx(), 2.dp.toPx(), size.width, size.height - 2.dp.toPx(), Round.toPx(), Hollow.toPx())
                    drawPath(runOn, sheet!!.colour)
                },
            )
            .padding(start = 8.dp, end = if (open) 0.dp else end, top = 2.dp, bottom = 2.dp)
            .clip(if (open) RoundedCornerShape(topStart = Round, bottomStart = Round) else shape)
            .then(if (sheet != null && !open) Modifier.background(sheet.colour) else Modifier)
            .combinedClickable(touches, if (open) null else LocalIndication.current, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .then(if (open) Modifier.ring(touches, sheet!!.ink, Round) else Modifier)
            .onRightClick(onLongClick)
            .semantics { if (open) selected = true }
            .testTag(Tags.ContactRow)
            .heightIn(min = RowHeight * maxOf(1f, scale.pow(0.7f)) - 4.dp)
            .padding(start = 16.dp, end = if (open) end + 8.dp else 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Face(contact.displayName, picture, 52.dp, group = contact.group != null, ground = sheet?.colour ?: Color.Unspecified)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        contact.displayName, Modifier.weight(1f, fill = false), style = familyType(17, if (unread) 700 else 631), color = ink,
                        maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!large) marks()
                }
                if (!large) time(Modifier)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    previewLine(contact, preview, coloured, dark), Modifier.weight(1f), style = familyType(15, if (unread) 550 else 467), color = quiet,
                    maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis,
                )
                if (!large) Box(Modifier.flat()) { badge() }
            }
            if (large && (preview != null || flags.pinned || flags.markedUnread || contact.verification != null)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    time(Modifier)
                    marks()
                    Spacer(Modifier.weight(1f))
                    badge()
                }
            }
        }
    }
}

/** The number of new messages, or "@", full on the row's colour. */
@Composable
private fun CountMark(text: String, ink: Color, colour: Color, label: String? = null) = Text(
    text, style = familyType(14, 700).tabular(), color = colour, textAlign = TextAlign.Center, maxLines = 1,
    modifier = Modifier.clip(CircleShape).background(ink).heightIn(min = 24.dp).widthIn(min = 24.dp).padding(horizontal = 5.dp).wrapContentHeight()
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
)

/** As the list says it, under a day that is not a row: "today", "yesterday", the day, the date. */
internal fun dayMark(s: Strings, ms: Long, today: Long): String = if (localDay(ms) == today) s.chat.today else rowTime(s, ms, today)

/** Today the time, then "yesterday", this week the day, then the date. */
internal fun rowTime(s: Strings, ms: Long, today: Long): String = when (today - localDay(ms)) {
    0L -> timeOfDay(ms)
    1L -> s.pile.yesterday
    in 2L..6L -> weekday(ms)
    else -> dateLabel(ms)
}

@Composable
private fun previewLine(contact: Contact, preview: ChatPreview?, coloured: Boolean, dark: Boolean): AnnotatedString {
    val s = LocalStrings.current
    val draft = if (coloured) Color.Unspecified else if (dark) Color(0xffffb4a9) else Color(0xffa12a1c)
    val rest = if (preview == null && contact.group == null) verificationLabel(contact.verification) else ""
    return remember(contact, preview, draft, s, rest) {
        buildAnnotatedString {
            when {
                preview?.draft != null -> {
                    withStyle(SpanStyle(color = draft, fontWeight = FontWeight(631))) { append(s.home.draft) }
                    append(" ")
                    append(preview.draft)
                }
                preview != null -> {
                    // French sets a space before the colon.
                    val colon = if (s.home.draft.endsWith(" :")) " : " else ": "
                    if (preview.fromMe) append(s.pile.you + colon) else preview.sender?.let { append(it + colon) }
                    append(preview.text ?: previewOf(s, preview.kind))
                }
                contact.group != null -> append(s.groups.members(contact.group.members))
                else -> append(rest)
            }
        }
    }
}

/** What a chat row says for a message without text of its own. */
internal fun previewOf(s: com.getqxchat.ui.i18n.Strings, kind: com.getqxchat.ui.core.MessageKind): String = when (kind) {
    is com.getqxchat.ui.core.MessageKind.Poll -> "${s.groups.poll}: ${kind.question}"
    is com.getqxchat.ui.core.MessageKind.Attachment -> when (kind.file) {
        com.getqxchat.ui.core.FileKind.Voice -> s.ui.voiceMessage + kind.durationMs?.let { " · ${it / 60_000}:${(it / 1000 % 60).toString().padStart(2, '0')}" }.orEmpty()
        com.getqxchat.ui.core.FileKind.Image, com.getqxchat.ui.core.FileKind.Video -> s.ui.photoOrVideo
        else -> kind.name ?: s.ui.file
    }
    com.getqxchat.ui.core.MessageKind.Deleted -> s.groups.deleted
    com.getqxchat.ui.core.MessageKind.Text, com.getqxchat.ui.core.MessageKind.ExpiryChange, com.getqxchat.ui.core.MessageKind.Unsupported -> s.unsupportedMessage
}

/** The initial on a container colour picked from the name, so people are told apart at a glance. */
@Composable
fun Avatar(name: String, modifier: Modifier = Modifier, size: Dp = AvatarSize) {
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (name.fold(0) { h, c -> h * 31 + c.code }.mod(3)) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Box(
        modifier.size(size).clip(CircleShape).background(bg).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials(name),
            style = when {
                size >= SizeTokens.AvatarXL -> MaterialTheme.typography.displaySmall
                size >= 48.dp -> MaterialTheme.typography.titleLargeEmphasized
                else -> MaterialTheme.typography.labelLargeEmphasized
            // The circle does not grow with the text.
            }.let { it.copy(fontSize = it.fontSize / LocalDensity.current.fontScale) },
            softWrap = false,
            color = fg,
        )
    }
}

/** The first letters of the first two words, or of the only one; the web shows the same. */
fun initials(name: String): String {
    val words = name.trim().split(' ', '-', '_').filter { it.isNotEmpty() }
    return when (words.size) {
        0 -> "?"
        1 -> words[0].take(2)
        else -> "${words[0][0]}${words[1][0]}"
    }.uppercase()
}


/** Channels: the public read-only channels this configuration names. */
@Composable
fun ChannelsPane(hasChannel: Boolean, open: () -> Unit, modifier: Modifier) {
    val s = LocalStrings.current
    Column(modifier) {
        PaneTitle(s.ui.navChannels)
        if (hasChannel) {
            SegmentedGroup(Modifier.padding(horizontal = SpaceTokens.Small)) { row { shapes -> AnnouncementsRow(s, shapes, open) } }
        } else {
            EmptyState(QxIcons.Campaign, s.chat.noPosts, s.chat.channelReadOnly)
        }
    }
}
