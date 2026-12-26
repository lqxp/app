@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.AllTrees
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.pages
import com.getqxchat.ui.state.CallTransport
import com.getqxchat.ui.state.CheckupStep
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.TreeSection
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet

class SettingsActions(
    val change: (SettingsState) -> Unit,
    val profile: (PrivacyProfile) -> Unit,
    val close: () -> Unit,
    /** Shows this account's invite code (the identity card's QR button). */
    val invite: () -> Unit = {},
    /** Keeps a picture as the chat wallpaper on this device; false when it cannot. */
    val wallpaperImage: (ByteArray) -> Boolean = { false },
    val logOut: (eraseOlder: Boolean) -> Unit = {},
    val backupNow: () -> Unit = {},
    /** The words typed back; the receiver closes them. */
    val restoreBackup: (com.getqxchat.ui.core.Secret) -> Unit = {},
    val deleteAccount: () -> Unit = {},
    val unblock: (com.getqxchat.ui.core.ContactId) -> Unit = {},
    /** Links a new device (this one holds the account). */
    val linkDevice: () -> Unit = {},
    /** Joins this device to the account held by another one. */
    val joinDevice: () -> Unit = {},
    /** Revokes one of the account's other devices, by id (asked first). */
    val revokeDevice: (String) -> Unit = {},
    /** Goes to another section, for a row whose control lives there. */
    val open: (SettingsSection) -> Unit = {},
    val admin: AdminActions? = null,
    /** Reads the Tor page's relays and circuit from the core; null in tests that draw no Tor page. */
    val tor: TorReader? = null,
    /** The editor of our own profile (Profile section). */
    val ownProfile: OwnProfileActions? = null,
    /** Closes the core and shows the lock screen. */
    val lockNow: () -> Unit = {},
    /** The unlock methods of this device's vault; null in tests that draw none. */
    val protection: com.getqxchat.ui.state.Protection? = null,
    /** The older accounts set aside; null where none is offered. */
    val aside: AsideActions? = null,
)

/** What the settings show of the rest of the app: who we are, and the chat opened last, for the previews. */
class SettingsAround(
    val me: Me = Me(""),
    /** The last chat opened; its picture and its messages are only drawn, never read or sent. */
    val last: Conversation? = null,
    val contacts: List<Contact> = emptyList(),
    val pictures: Map<ContactId, Picture> = emptyMap(),
    /** Shows what to compare with this contact. */
    val verify: (ContactId) -> Unit = {},
    /** This build is not a published, signed one. */
    val unsigned: Boolean = true,
)

/** The pages of the settings, in the order of the list; the last two are never in it. */
enum class SettingsSection {
    Profile, Appearance, Calls, Privacy, Notifications, Devices, About, Badges, Admin,
    /** The Tor page, opened from "QxChat goes through Tor". */
    Tor,
}

/** The rows of the catalogue that are on a page: where, and in which of its subjects. Search leads there. */
internal val Places: Map<String, Pair<SettingsSection, String?>> = buildMap {
    fun put(section: SettingsSection, subject: String?, vararg ids: String) = ids.forEach { put(it, section to subject) }
    put(SettingsSection.Profile, null, "PR02", "PR03", "PR04", "PR05", "PR06", "PR07", "PR12", "PR15", "SE74", "SE75", "DV12")
    put(SettingsSection.Appearance, "dark", "AP01", "AP05", "AP06")
    put(SettingsSection.Appearance, "colour", "AP03", "AP04")
    put(SettingsSection.Appearance, "text", "AP20", "AP30")
    put(SettingsSection.Appearance, "bubbles", "AP10", "AP11", "AP13", "AP22")
    put(SettingsSection.Appearance, "background", "AP15")
    put(SettingsSection.Calls, "voices", "CL23")
    put(SettingsSection.Privacy, "level", "SE80")
    put(SettingsSection.Privacy, "phone", "SE40", "SE41", "SE42", "NW02")
    put(SettingsSection.Privacy, "stay", "CM01")
    put(SettingsSection.Privacy, "lock", "SE30", "SE32", "SE33", "SE34", "SE35", "SE36")
    put(SettingsSection.Privacy, "friends", "SE16", "SE61")
    put(SettingsSection.Notifications, null, "NO01")
    put(SettingsSection.Devices, "devices", "DV01", "DV03")
    put(SettingsSection.Devices, "words", "BK01", "BK02", "BK05")
    put(SettingsSection.Devices, "space", "CM26")
    put(SettingsSection.Devices, "download", "CM20")
    put(SettingsSection.About, "licences", "AB03")
    put(SettingsSection.About, "developer", "AB10")
    put(SettingsSection.Tor, null, "NW03")
}

internal const val TOR = "NW02"
internal const val DEVELOPER = "AB10"

fun sectionName(s: Strings, section: SettingsSection): String = when (section) {
    SettingsSection.Profile -> s.pile.you
    SettingsSection.Appearance -> s.tree.section(TreeSection.Appearance)
    SettingsSection.Calls -> s.pages.calls
    SettingsSection.Privacy -> s.pages.privacy
    SettingsSection.Notifications -> s.tree.section(TreeSection.Notifications)
    SettingsSection.Devices -> s.pages.devices
    SettingsSection.About -> s.tree.section(TreeSection.About)
    SettingsSection.Badges -> s.ui.badges
    SettingsSection.Admin -> s.tree.section(TreeSection.Admin)
    SettingsSection.Tor -> s.tor.title
}

/** The colour of a page and of its line in the list. */
@Composable
internal fun sectionSheet(section: SettingsSection, me: Me): Sheet = when (section) {
    SettingsSection.Profile -> { val dark = MaterialTheme.isDark; remember(me, dark) { chatSheet(me.name, me.picture, null, dark) } }
    SettingsSection.Appearance -> Seed.Blue.sheet()
    SettingsSection.Calls -> Seed.Red.sheet()
    SettingsSection.Privacy -> Seed.Security.sheet()
    SettingsSection.Notifications -> Seed.Notifications.sheet()
    SettingsSection.Devices -> Seed.Devices.sheet()
    SettingsSection.About -> Seed.About.sheet()
    SettingsSection.Badges, SettingsSection.Admin, SettingsSection.Tor -> Seed.Calm.sheet()
}

/** Settings on one pane: the list, then a page pushed over it (phones, and the tests). */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions, modifier: Modifier = Modifier, me: String = state.login) {
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    val open = section
    if (open == null) SettingsList(me, state.login, null, { section = it }, actions, modifier, checkup = state.checkup, admin = state.admin != null, state = state)
    else SettingsSectionScreen(open, state, actions, back = { section = null }, modifier = modifier, around = SettingsAround(Me(me)))
}

/** The list of the pages: each line shows a small piece of the real thing it changes. */
@Composable
fun SettingsList(
    me: String,
    login: String,
    selected: SettingsSection?,
    open: (SettingsSection) -> Unit,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    checkup: Set<CheckupStep>? = null,
    admin: Boolean = false,
    state: SettingsState? = null,
    around: SettingsAround = SettingsAround(Me(me)),
    /** Opens a page at one of its subjects (from the search). */
    openAt: (SettingsSection, String?) -> Unit = { section, _ -> open(section) },
    /** On a computer: the lines stand one under the other, and the open one runs into its page. */
    wide: Boolean = false,
    line: OpenLine? = null,
) {
    val s = LocalStrings.current
    val scope = LocalV1Scope.current
    // The admin page only grants badges until its other tabs are bound: it goes with them.
    val sections = listOf(
        SettingsSection.Profile, SettingsSection.Appearance, SettingsSection.Calls, SettingsSection.Privacy, SettingsSection.Notifications, SettingsSection.Devices, SettingsSection.About,
    ) + listOfNotNull(SettingsSection.Badges.takeIf { scope.accountBadges }, SettingsSection.Admin.takeIf { admin && scope.accountBadges })
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier.testTag(Tags.Settings)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WholeWords(s.settings.title, Modifier.weight(1f).semantics { heading() }, style = familyType(26, 700, 1.2f))
            TitleIcon(if (searching) QxIcons.Close else QxIcons.Search, if (searching) s.pile.clearSearch else s.home.searchSettings, Tags.SettingsSearchOpen) { searching = !searching; query = "" }
        }
        if (searching) SearchField(query, { query = it }, s.home.searchSettings, Modifier.testTag(Tags.SettingsSearch))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = if (wide) 4.dp else 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(if (wide) 10.dp else 14.dp)) {
            if (query.isNotBlank()) {
                val found = remember(query, scope) { searchSettings(query, AllTrees, scope).filter { it.id in Places } }
                CompositionLocalProvider(LocalSheet provides null) {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        for (def in found) {
                            val (section, subject) = Places.getValue(def.id)
                            Way(s.tree.label(def.id), null, Modifier.testTag(Tags.SettingsResult), value = sectionName(s, section)) { openAt(section, subject) }
                        }
                        if (found.isEmpty()) Note(s.home.noSettingFound)
                    }
                }
                return@Column
            }
            sections.forEachIndexed { i, section ->
                Entry(section, section == selected, atEnd = i % 2 == 0, wide, line, sectionSheet(section, around.me), { open(section) }) { Piece(section, state, around, login) }
            }
            if (checkup != null && checkup.size < CheckupStep.entries.size) Checkup(checkup, wide) { open(SettingsSection.Privacy) }
        }
    }
}

/** How wide each line is on a phone, of the page: as drawn. */
private val Widths = mapOf(
    SettingsSection.Profile to 0.62f, SettingsSection.Appearance to 0.87f, SettingsSection.Calls to 0.78f, SettingsSection.Privacy to 0.83f,
    SettingsSection.Notifications to 0.85f, SettingsSection.Devices to 0.8f, SettingsSection.About to 0.7f,
)

@Composable
private fun Entry(section: SettingsSection, open: Boolean, atEnd: Boolean, wide: Boolean, line: OpenLine?, sheet: Sheet, go: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val large = LocalDensity.current.fontScale > 1.3f
    val surface = when {
        !wide -> Modifier.heldByEdge(sheet.colour, Round, atEnd)
        open -> Modifier.heldByEdge(sheet.colour, Round, atEnd = true)
        else -> Modifier.background(sheet.colour, RoundedCornerShape(Round))
    }
    Box(Modifier.fillMaxWidth().padding(start = if (wide) 8.dp else 0.dp, end = if (wide && !open) 12.dp else 0.dp), contentAlignment = if (atEnd) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            (if (wide) Modifier.fillMaxWidth() else if (large) Modifier.fillMaxWidth(0.95f) else Modifier.fillMaxWidth(Widths[section] ?: 0.75f)).then(surface)
                .then(if (open && line != null) Modifier.onGloballyPositioned { line.top = it.positionInRoot().y; line.bottom = line.top + it.size.height } else Modifier)
                .clip(RoundedCornerShape(Round)).clickable(touches, if (open && wide) null else LocalIndication.current, role = Role.Tab, onClick = go).ring(touches, sheet.ink, Round)
                .semantics(mergeDescendants = true) { selected = open }.testTag(Tags.section(section)).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { CompositionLocalProvider(LocalSheet provides sheet) { content() } }
    }
}

/** What a line of the list shows: a piece of the real thing, then the page's name. */
@Composable
private fun Piece(section: SettingsSection, state: SettingsState?, around: SettingsAround, login: String) {
    val s = LocalStrings.current
    val sheet = sheetHere()
    if (section == SettingsSection.Profile) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Face(around.me.name, around.me.picture, 62.dp, ground = sheet.colour)
            Column {
                WholeWords(around.me.name, color = sheet.ink, style = familyType(22, 700, 1.2f), maxLines = 2)
                if (login.isNotEmpty() && login != around.me.name) Text("@$login", color = sheet.quiet, style = familyType(14, 550), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    val texts = remember(around.last) { sampleOf(around.last?.messages.orEmpty()) }
    when (section) {
        SettingsSection.Appearance -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { texts.lastOrNull { !it.fromMe }?.let { OneMessage(it) } }
            ThreeColours()
        }
        SettingsSection.Privacy -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { texts.lastOrNull { it.fromMe }?.let { OneMessage(it) } ?: state?.let { PieceText(s.settings.profile(it.account.profile)) } }
            Icon(QxIcons.Lock, null, Modifier.size(30.dp), tint = sheet.ink)
        }
        SettingsSection.Calls -> state?.let { PieceLine(QxIcons.Call, if (it.callTransport == CallTransport.Tor) s.pages.throughTor else s.pages.directly) }
        SettingsSection.Notifications -> state?.let { PieceLine(QxIcons.Notifications, if (it.notifies) s.pages.notifyOn else s.pages.notifyOff) }
        SettingsSection.Devices -> PieceLine(QxIcons.Devices, (listOf(thisDeviceName()) + state?.devices.orEmpty().filter { !it.thisDevice }.map { it.name }).take(2).joinToString("\n"))
        SettingsSection.About -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Logo(44.dp)
            PieceText(s.appName)
        }
        else -> {}
    }
    Text(sectionName(s, section), color = sheet.ink, style = familyType(18, 700, 1.25f))
}

@Composable
private fun PieceText(text: String) = Text(text, color = sheetHere().ink, style = familyType(18, 550, 1.45f))

@Composable
private fun PieceLine(icon: ImageVector, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
    Icon(icon, null, Modifier.size(32.dp), tint = sheetHere().ink)
    PieceText(text)
}

/** Whether this device tells of a new message. */
internal val SettingsState.notifies: Boolean get() = device.notificationsEnabled && account.notify != NotifyContent.Off

@Composable
internal fun thisDeviceName(): String = if (LocalPlatform.current.screenPrivacy) LocalStrings.current.pages.thisPhone else LocalStrings.current.pages.thisComputer

/** Progress of the first steps, "3 of 5 done", the next one; it goes away once every step is done. Not drawn: in the family's plainest form. */
@Composable
private fun Checkup(done: Set<CheckupStep>, wide: Boolean, open: () -> Unit) {
    val h = LocalStrings.current.home
    val next = CheckupStep.entries.first { it !in done }
    val sheet = Seed.Calm.sheet()
    CompositionLocalProvider(LocalSheet provides sheet) {
        Column(Modifier.padding(start = if (wide) 8.dp else 14.dp, end = if (wide) 12.dp else 14.dp).fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.colour).testTag(Tags.Checkup).padding(horizontal = 18.dp, vertical = 8.dp)) {
            Way(h.checkupTitle, QxIcons.Check, value = "${done.size}/${CheckupStep.entries.size}", go = open)
            Text(h.checkupNext(h.checkupStep(next)), Modifier.padding(bottom = 10.dp), color = sheet.quiet, style = familyType(15, 550, 1.35f))
        }
    }
}

/** One page. [wide]: beside the list on a computer, where [line] says how high its line stands; else under its own head. */
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    state: SettingsState?,
    actions: SettingsActions,
    back: (() -> Unit)?,
    modifier: Modifier = Modifier,
    around: SettingsAround = SettingsAround(),
    /** The subject open first. */
    subject: String? = null,
    wide: Boolean = false,
    line: OpenLine = remember { OpenLine() },
) {
    val s = LocalStrings.current
    val sheet = sectionSheet(section, around.me)
    Column(modifier.fillMaxSize().testTag(Tags.SettingsSection)) {
        if (!wide) PageHead(sectionName(s, section), sheet, back)
        val page = Modifier.weight(1f).fillMaxWidth()
        if (state == null) {
            Box(page, contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Column
        }
        val subjects = when (section) {
            SettingsSection.Appearance -> appearanceSubjects(state, actions, around)
            SettingsSection.Calls -> callSubjects(state, actions)
            SettingsSection.Privacy -> privacySubjects(state, actions, around)
            SettingsSection.Notifications -> notificationSubjects(state, actions)
            SettingsSection.Devices -> deviceSubjects(state, actions)
            SettingsSection.About -> aboutSubjects(state, actions, around)
            else -> null
        }
        if (subjects != null) {
            var open by rememberSaveable(section, subject) { mutableStateOf(subject) }
            HugeBubbles(subjects, open, { open = it }, wide, sheet, line, page)
            return@Column
        }
        val plain: @Composable () -> Unit = {
            when (section) {
                SettingsSection.Profile -> YouPage(state, actions, around)
                SettingsSection.Badges -> BadgesSection()
                SettingsSection.Admin -> AdminSection(state.admin, state.adminBadges, actions.admin)
                else -> TorSection(state, actions)
            }
        }
        val inside = Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = SpaceTokens.XLarge, vertical = SpaceTokens.Large)
        if (wide) {
            val scheme = MaterialTheme.colorScheme
            val dark = MaterialTheme.isDark
            BesideLine(remember(scheme, dark) { surfaceSheet(scheme.surface, scheme.onSurface, dark) }, line, page.padding(top = 8.dp, bottom = 8.dp, end = 8.dp), whole = true) {
                Column(inside) {
                    WholeWords(sectionName(s, section), Modifier.semantics { heading() }, style = familyType(22, 700))
                    plain()
                }
            }
        } else Column(page, horizontalAlignment = Alignment.CenterHorizontally) { Column(inside) { plain() } }
    }
}

@Composable
internal fun Label(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleSmallEmphasized,
    modifier = Modifier.padding(top = SpaceTokens.XLarge, bottom = SpaceTokens.Medium),
)

@Composable
internal fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = SpaceTokens.Small),
)

@Composable
internal fun Sign(icon: ImageVector) = Icon(icon, null, Modifier.size(26.dp), tint = sheetHere().ink)

/** The logo's bubbles on their blue. */
@Composable
internal fun Logo(size: Dp) {
    val bubbles = remember { PathParser().parsePathString(BUBBLE_PATH).toPath() }
    Canvas(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Color(0xFF1C71D8))) {
        // The drawing is 16 x 13.3 and faces the other way, as on the app's icon.
        val k = this.size.width * 0.62f / 16
        translate(this.size.width * 0.81f, this.size.height / 2 - 6.65f * k) { scale(-k, k, androidx.compose.ui.geometry.Offset.Zero) { drawPath(bubbles, Color.White) } }
    }
}

@Composable
private fun notificationSubjects(state: SettingsState, actions: SettingsActions): List<Subject> {
    val t = LocalStrings.current.pages
    val phone = LocalPlatform.current.screenPrivacy
    return listOf(
        Subject("shows", if (state.notifies) t.newMessage else t.nothing, Seed.Notifications, title = if (phone) t.phoneShows else t.computerShows, sign = { Sign(QxIcons.Notifications) }) {
            Choices(listOf(true, false), state.notifies, { if (it) t.newMessage else t.nothing }, { on ->
                // "Nothing" is this device's own choice; asking for them again also takes back the account's "off".
                val account = if (on && state.account.notify == NotifyContent.Off) state.account.copy(notify = NotifyContent.NewMessageOnly) else state.account
                actions.change(state.copy(account = account, device = state.device.copy(notificationsEnabled = on)))
            }, Modifier.testTag(Tags.NotifyGroup))
        },
    )
}

@Composable
private fun callSubjects(state: SettingsState, actions: SettingsActions): List<Subject> {
    val s = LocalStrings.current
    val t = s.pages
    val route: (CallTransport) -> String = { if (it == CallTransport.Tor) t.throughTor else t.directly }
    return listOf(
        Subject("route", route(state.callTransport), Seed.Devices, title = t.callsGo, sign = { Sign(QxIcons.Shield) }) {
            Choices(CallTransport.entries, state.callTransport, route, { actions.change(state.copy(callTransport = it)) }, Modifier.testTag(Tags.TransportGroup))
            Says(s.settings.transportNote(state.callTransport))
        },
        Subject("voices", t.voices, Seed.Blue, title = t.voices, sign = { Sign(QxIcons.Mic) }) {
            Choices(VoiceBitrate.entries, state.account.voiceBitrate, { if (it == VoiceBitrate.Kbps24) t.goodSound else t.lightSound }, { actions.change(state.copy(account = state.account.copy(voiceBitrate = it))) }, Modifier.testTag(Tags.VoiceGroup))
        },
    )
}

@Composable
private fun privacySubjects(state: SettingsState, actions: SettingsActions, around: SettingsAround): List<Subject> {
    val s = LocalStrings.current
    val t = s.pages
    val account = state.account
    val phone = LocalPlatform.current.screenPrivacy
    fun row(id: String) = state.tree[id] ?: com.getqxchat.ui.state.settingDefault(id) ?: 0
    fun set(id: String, to: Int) = actions.change(state.copy(tree = state.tree + (id to to)))
    return listOfNotNull(
        Subject("level", s.settings.profile(account.profile), Seed.Calm) { Level(account.profile, state.notifies, actions.profile) },
        Subject("phone", if (phone) t.yourPhone else t.yourComputer, Seed.Notifications, sign = { Logo(34.dp) }) {
            if (phone) for ((id, text) in listOf("SE40" to t.noCaptures, "SE42" to t.hiddenRecents, "SE41" to t.keyboard)) Tick(text, row(id) == 1, { set(id, if (it) 1 else 0) }, Modifier.testTag(Tags.setting(id)))
            val tor = row(TOR) == 1
            Tick(t.tor, tor, { set(TOR, if (it) 1 else 0) }, Modifier.testTag(Tags.setting(TOR)))
            Says(if (tor) s.tree.hint(TOR) ?: s.ipNotice else s.ipNotice)
            Way(s.tor.title, QxIcons.Public, Modifier.testTag(Tags.section(SettingsSection.Tor))) { actions.open(SettingsSection.Tor) }
        },
        Subject("stay", t.stay, Seed.Devices, title = t.stay, sign = { Sign(QxIcons.Timer) }) {
            Choices(ExpiryTimer.entries.drop(1) + ExpiryTimer.Off, account.defaultTimer, { if (it == ExpiryTimer.Off) t.always else s.settings.disappearingValue(it) }, { actions.change(state.copy(account = account.copy(defaultTimer = it))) }, Modifier.testTag(Tags.TimerGroup))
        },
        Subject("lock", t.locks, Seed.Blue, title = t.locks, sign = { Sign(QxIcons.Lock) }, more = actions.protection?.let { p -> { UnlockingSection(p) } }) {
            val after = s.tree.options("SE32")
            Choices(after.indices.toList(), row("SE32"), { after[it] }, { set("SE32", it) }, Modifier.testTag(Tags.setting("SE32")))
            SheetButton(t.lockNow, sheetHere(), QxIcons.Lock, modifier = Modifier.testTag(Tags.setting("SE33")), onClick = actions.lockNow)
        },
        friendsSubject(state, actions, around),
        // Kept for later (V1Scope): never in the app of today.
        if (!LocalV1Scope.current.destructiveDuress) null else Subject("duress", s.tree.label("SE50"), Seed.Calm, title = s.tree.label("SE50")) {
            for (id in listOf("SE50", "SE52")) Way(s.tree.label(id), null, Modifier.testTag(Tags.setting(id)))
            val acts = s.tree.options("SE51")
            Choices(acts.indices.toList(), row("SE51"), { acts[it] }, { set("SE51", it) }, Modifier.testTag(Tags.setting("SE51")))
        },
    )
}

/** Standard or Maximum, with what each does; Maximum is asked first. */
@Composable
private fun Level(profile: PrivacyProfile, notifies: Boolean, choose: (PrivacyProfile) -> Unit) {
    val s = LocalStrings.current
    val t = s.pages
    var asking by rememberSaveable { mutableStateOf(false) }
    Choices(PrivacyProfile.entries, profile, s.settings.profile, { if (it == PrivacyProfile.Maximum && profile != it) asking = true else if (it != profile) choose(it) }, Modifier.testTag(Tags.ProfileGroup))
    val maximum = listOf(t.maximum1, t.maximum2, t.maximum3)
    if (profile == PrivacyProfile.Maximum) {
        Says(t.maximum0, strong = true)
        maximum.forEach { Says(it) }
    // Only said while it is true: they can be off under Standard too.
    } else listOfNotNull(t.standard1, t.standard2.takeIf { notifies }, t.standard3).forEach { Says(it) }
    if (asking) AskSheet(t.maximumAsk, listOf(t.maximum0) + maximum, t.maximumYes, { asking = false; choose(PrivacyProfile.Maximum) }, { asking = false }, Tags.MaximumSheet, Seed.Calm, Tags.MaximumYes)
}

/** Whom we verified, whom not yet, and who is blocked; null while there is nobody. */
@Composable
private fun friendsSubject(state: SettingsState, actions: SettingsActions, around: SettingsAround): Subject? {
    val t = LocalStrings.current.pages
    val friends = around.contacts.filter { it.group == null && !it.blocked }
    if (friends.isEmpty() && state.blocked.isEmpty()) return null
    val sheet = Seed.Security.sheet()
    return Subject("friends", t.verifyFriend, Seed.Security, title = t.verifyFriend.takeIf { friends.isNotEmpty() }, sign = {
        val some = friends.filter { !it.verified }.ifEmpty { friends }.take(3)
        Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) { for (c in some) Face(c.displayName, around.pictures[c.id], 34.dp, ground = sheet.colour) }
    }) {
        for (c in friends) Person(c, around.pictures[c.id]) {
            if (c.verified && !c.keyChanged) Icon(QxIcons.Check, LocalStrings.current.ui.verified, Modifier.size(26.dp), tint = sheetHere().ink)
            else PersonButton(t.verify, c.displayName, full = true) { around.verify(c.id) }
        }
        if (state.blocked.isNotEmpty()) SmallTitle(t.blocked)
        for (c in state.blocked) Person(c, around.pictures[c.id]) { PersonButton(t.unblock, c.displayName, full = false) { actions.unblock(c.id) } }
    }
}

@Composable
private fun Person(c: Contact, picture: Picture?, end: @Composable () -> Unit) {
    val sheet = sheetHere()
    FlowRow(Modifier.fillMaxWidth().heightIn(min = 56.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).widthIn(min = 150.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Face(c.displayName, picture, 48.dp, ground = sheet.colour)
            Text(c.displayName, Modifier.weight(1f), color = sheet.ink, style = familyType(18, 631, 1.25f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

@Composable
private fun PersonButton(text: String, name: String, full: Boolean, go: () -> Unit) {
    val sheet = sheetHere()
    val touches = remember { MutableInteractionSource() }
    Box(
        Modifier.clip(CircleShape).background(if (full) sheet.ink else sheet.hollow).clickable(touches, LocalIndication.current, role = Role.Button, onClick = go).ring(touches, if (full) sheet.colour else sheet.ink, 24.dp)
            .semantics { contentDescription = "$text, $name" }.heightIn(min = 48.dp).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, Modifier.clearAndSetSemantics {}, color = if (full) sheet.colour else sheet.ink, style = familyType(15, 700)) }
}

@Composable
private fun deviceSubjects(state: SettingsState, actions: SettingsActions): List<Subject> {
    val s = LocalStrings.current
    val t = s.pages
    val account = state.account
    val value: (AutoDownload) -> String = { when (it) { AutoDownload.Never -> t.onTap; AutoDownload.WifiOnly -> t.onWifi; AutoDownload.Always -> t.always } }
    return listOf(
        Subject("devices", t.yourDevices, Seed.Devices, sign = { Sign(QxIcons.Devices) }) { YourDevices(state, actions) },
        Subject("words", t.yourWords, Seed.Security, title = t.onlyWords, sign = { Sign(QxIcons.Lock) }) { YourWords(state.backup, actions) },
        Subject("space", s.ui.megabytes(state.device.mediaCacheMb), Seed.Notifications, title = t.keptHere, sign = { Sign(QxIcons.Image) }) {
            Text(s.ui.megabytes(state.device.mediaCacheMb), color = sheetHere().ink, style = familyType(26, 700))
        },
        Subject("download", value(account.autoDownload), Seed.Blue, title = t.download, sign = { Sign(QxIcons.Download) }) {
            Choices(listOf(AutoDownload.Never, AutoDownload.WifiOnly, AutoDownload.Always), account.autoDownload, value, { actions.change(state.copy(account = account.copy(autoDownload = it))) }, Modifier.testTag(Tags.DownloadGroup))
        },
    )
}

@Composable
private fun ColumnScope.YourDevices(state: SettingsState, actions: SettingsActions) {
    val s = LocalStrings.current
    val t = s.pages
    val sheet = sheetHere()
    var revoking by rememberSaveable { mutableStateOf<String?>(null) }
    state.devices.firstOrNull { it.id == revoking && !it.thisDevice }?.let { d ->
        com.getqxchat.ui.screens.devices.RevokeDeviceSheet(d.name, confirm = { revoking = null; actions.revokeDevice(d.id) }, onDismiss = { revoking = null })
    }
    @Composable
    fun row(name: String, under: String?, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) = FlowRow(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.hollow).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).widthIn(min = 120.dp)) {
            Text(name, color = sheet.ink, style = familyType(17, 631, 1.25f))
            under?.let { Text(it, color = sheet.quiet, style = familyType(14, 550, 1.3f)) }
        }
        end()
    }
    val here = state.devices.firstOrNull { it.thisDevice }
    row(thisDeviceName(), here?.name, here?.let { Modifier.testTag(com.getqxchat.ui.screens.devices.DeviceTags.row(it.id)) } ?: Modifier)
    for (d in state.devices) if (!d.thisDevice) row(d.name, dateLabel(d.addedDay * DAY_MS), Modifier.testTag(com.getqxchat.ui.screens.devices.DeviceTags.row(d.id))) { PersonButton(t.remove, d.name, full = true) { revoking = d.id } }
    SheetButton(t.link, sheet, QxIcons.Add, modifier = Modifier.testTag(Tags.LinkDevice), onClick = actions.linkDevice)
    SheetButton(if (LocalPlatform.current.screenPrivacy) t.joinPhone else t.joinComputer, sheet, full = false, modifier = Modifier.testTag(Tags.JoinDevice), onClick = actions.joinDevice)
}

private const val DAY_MS = 86_400_000L

/** The backup: made now, and brought back with the words. */
@Composable
private fun ColumnScope.YourWords(b: com.getqxchat.ui.state.BackupState, actions: SettingsActions) {
    val s = LocalStrings.current
    val t = s.pages
    val a = s.account
    val sheet = sheetHere()
    val busy = b.work != com.getqxchat.ui.state.Work.Idle
    WordPlaces()
    Says(if (b.enabled) a.backupOn else a.backupOff)
    SheetButton(t.backUp, sheet, enabled = b.enabled && !busy, modifier = Modifier.testTag(Tags.BackupNow), onClick = actions.backupNow)
    // "Saved" only once the server confirmed it.
    if (b.enabled) Text(b.lastVersion?.let(a.backupDone) ?: t.notSaved, Modifier.align(Alignment.CenterHorizontally).semantics { liveRegion = LiveRegionMode.Polite }, color = sheet.quiet, style = familyType(15, 550))
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = sheet.ink, trackColor = sheet.hollow)
    b.problem?.let { Says(s.problem(it), strong = true) }
    val words = remember { androidx.compose.foundation.text.input.TextFieldState() }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.hollow).heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (words.text.isEmpty()) Text(a.restoreHint, Modifier.clearAndSetSemantics {}, color = sheet.quiet, style = familyType(16, 550))
        BasicSecureTextField(
            words, Modifier.fillMaxWidth().onlyDots(words).testTag(Tags.Restore).semantics { contentDescription = a.restoreHint }, enabled = !busy,
            textStyle = familyType(16, 631).copy(color = sheet.ink), cursorBrush = SolidColor(sheet.ink),
        )
    }
    SheetButton(t.restore, sheet, full = false, enabled = !busy && words.text.isNotBlank()) { actions.restoreBackup(words.takeSecret(words = true)) }
    b.restored?.let { r ->
        Says(a.restored(r.contacts), strong = true)
        if (r.freshness == com.getqxchat.ui.core.BackupFreshness.Unverifiable) Says(a.restoredUnverifiable)
    }
    Says(s.ui.backupRollbackNote)
}

/** The 24 places of the words, never the words: this device does not keep them to show. */
@Composable
private fun WordPlaces() {
    val sheet = sheetHere()
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (column in 0..2) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 1..8) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(sheet.hollow).height(24.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { Box(Modifier.weight(1f).height(8.dp).background(sheet.quiet.copy(alpha = 0.45f), CircleShape)) }
        }
    }
}

@Composable
private fun aboutSubjects(state: SettingsState, actions: SettingsActions, around: SettingsAround): List<Subject> {
    val s = LocalStrings.current
    val t = s.pages
    val developer = state.tree[DEVELOPER] == 1
    return listOf(
        Subject("app", s.appName, Seed.About, sign = { Logo(34.dp) }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Logo(150.dp)
                Text(s.appName, Modifier.padding(top = 12.dp).semantics { heading() }, color = sheetHere().ink, style = familyType(28, 700))
                if (!around.unsigned) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Sign(QxIcons.Verified)
                    Says(t.signed)
                }
                Says(t.brittany)
            }
        },
        Subject("licences", t.licences, Seed.Calm, title = t.licences, sign = { Sign(QxIcons.File) }) { Says(s.ui.licencesBody) },
        Subject("developer", t.developer, Seed.Devices, sign = { Sign(QxIcons.Settings) }) {
            Tick(t.developer, developer, { actions.change(state.copy(tree = state.tree + (DEVELOPER to if (it) 1 else 0))) }, Modifier.testTag(Tags.setting(DEVELOPER)))
            if (developer) {
                Way(s.settings.login, QxIcons.Person, value = state.login)
                Way(s.settings.identityKey, QxIcons.Key, value = state.identityKey.chunked(5).joinToString(" "))
                Says(s.settings.identityNote)
                Way(s.settings.configNumber, QxIcons.Public, value = state.configNumber?.toString() ?: "\u2013")
            }
        },
    )
}

/** Our own page. */
@Composable
private fun YouPage(state: SettingsState, actions: SettingsActions, around: SettingsAround) {
    actions.ownProfile?.let { OwnProfileEditor(it, picture = around.me.picture) }
    YouRest(actions)
}

/** What ends the page: our code, the older accounts, leaving. */
@Composable
internal fun YouRest(actions: SettingsActions) {
    val s = LocalStrings.current
    val t = s.pages
    var leaving by rememberSaveable { mutableStateOf(false) }
    var olderToo by rememberSaveable { mutableStateOf(false) }
    val older = actions.aside?.vaults?.vaults.orEmpty().isNotEmpty()
    Way(t.shareCode, QxIcons.QrCode, Modifier.testTag(Tags.ShareCode), go = actions.invite)
    actions.aside?.let { SetAsideCard(it, enabled = true, Modifier.padding(vertical = SpaceTokens.Medium), accountOpen = true) }
    Way(t.logOut, QxIcons.Logout, Modifier.testTag(Tags.LogOut)) { olderToo = false; leaving = true }
    Way(t.deleteAccount, QxIcons.Delete, Modifier.testTag(Tags.DeleteAccountRow), go = actions.deleteAccount)
    if (leaving) AskSheet(
        t.logOutAsk, listOfNotNull(t.logOutSays, s.unreadable.asideStays.takeIf { older }),
        t.logOutYes, { leaving = false; actions.logOut(older && olderToo) }, { leaving = false }, Tags.LogOutSheet, yesTag = Tags.LogOutYes,
    ) { if (older) SheetSwitch(s.unreadable.eraseOlderToo, olderToo, sheetHere(), "log-out-older") { olderToo = it } }
}
