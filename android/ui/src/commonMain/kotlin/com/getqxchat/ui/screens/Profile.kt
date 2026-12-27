@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.zIndex
import com.getqxchat.ui.core.Verification
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.i18n.sharedMedia
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.keySuffix
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.decodeWallpaper
import com.getqxchat.ui.theme.extraColors
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet
import com.getqxchat.ui.theme.tabular

class ProfileActions(
    val message: () -> Unit,
    val call: (CallKind) -> Unit,
    val verify: () -> Unit,
    val rename: (String) -> Unit,
    val note: (String) -> Unit,
    val close: () -> Unit,
    /** Blocks the contact, or unblocks one already blocked. */
    val block: () -> Unit = {},
    val remove: () -> Unit = {},
    /** Opens the chat's shared media. */
    val media: () -> Unit = {},
    val notifyDetail: (com.getqxchat.ui.core.NotifyDetail) -> Unit = {},
    /** The search in this chat, and its own look. */
    val search: () -> Unit = {},
    val theme: () -> Unit = {},
)

/** Wide windows: the card alone in the middle of the pane. */
@Composable
fun ProfilePane(p: ContactProfile, actions: ProfileActions, modifier: Modifier = Modifier, picture: Picture? = null, chosen: Int? = null) {
    // The card scrolls inside itself, above its actions: the same margin above and below, nothing cut.
    Box(modifier.fillMaxSize().padding(SpaceTokens.XXLarge), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).testTag(Tags.Profile)) { ProfileCard(p, actions, picture, chosen, scrolls = true) }
    }
}

/** Phones: a sheet that opens half way with a drag handle and pulls up to full height. */
@Composable
fun ProfileSheet(p: ContactProfile, actions: ProfileActions, picture: Picture? = null, chosen: Int? = null) {
    val own = LocalIndication.current
    CompositionLocalProvider(LocalIndication provides handleFocus()) { ModalBottomSheet(
        onDismissRequest = actions.close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag(Tags.ProfileSheet),
    ) {
        // The banner reaches the sheet's upper edge: it covers the handle, which a screen reader still finds, and shows its own.
        CompositionLocalProvider(LocalIndication provides own) {
            Box(Modifier.layout { m, room -> val by = 48.dp.roundToPx(); val it = m.measure(room.offset(vertical = by)); layout(it.width, (it.height - by).coerceAtLeast(0)) { it.place(0, -by) } }) {
                ProfileSheetContent(p, actions, Modifier.imePadding(), picture, chosen)
                Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(32.dp, 4.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
            }
        }
    } }
}

/** What the phone sheet holds; split out so tests can draw it without the sheet window. */
@Composable
fun ProfileSheetContent(p: ContactProfile, actions: ProfileActions, modifier: Modifier = Modifier, picture: Picture? = null, chosen: Int? = null) {
    Box(modifier.verticalScroll(rememberScrollState()).testTag(Tags.Profile)) { ProfileCard(p, actions, picture, chosen) }
}

/** The card's colour: the one its owner chose, else the chat's. */
@Composable
internal fun cardSheet(name: String, picture: Picture?, accent: Int?, chosen: Int? = null): Sheet {
    val dark = MaterialTheme.isDark
    return remember(name, picture, accent, chosen, dark) { chatSheet(name, picture, chosen ?: accent, dark) }
}

/**
 * The top of a profile, somebody's or our own: the banner fading into the page, the picture over its edge,
 * the status running out from behind the picture, the name.
 */
@Composable
internal fun CardTop(name: String, picture: Picture?, banner: ByteArray?, colour: Sheet, status: String?, kind: com.getqxchat.ui.core.StatusKind?, ground: Color, modifier: Modifier = Modifier, beside: (@Composable () -> Unit)? = null) {
    val shown = banner?.let { remember(it) { com.getqxchat.ui.theme.decodeWallpaper(it) } }
    val large = largeText()
    val face = if (large) 96.dp else 84.dp
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(132.dp).then(if (shown != null) Modifier.testTag(Tags.ProfileBanner) else Modifier)) {
            if (shown != null) androidx.compose.foundation.Image(shown, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(colour.colour))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to ground.copy(alpha = 0f), 1f to ground)))
        }
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WholeWords(name, Modifier.weight(1f, fill = false).semantics { heading() }, color = MaterialTheme.colorScheme.onSurface, style = familyType(if (large) 26 else 30, 700, 1.12f))
                    beside?.invoke()
                }
            }
        }
        if (large) Column(Modifier.padding(top = 60.dp).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardFace(name, picture, face, ground)
            if (status != null || kind != null) Ribbon(status, kind, colour, 0.dp, Modifier)
            words(Modifier)
        } else Row(Modifier.padding(top = 60.dp).padding(horizontal = 20.dp)) {
            CardFace(name, picture, face, ground)
            Column(Modifier.weight(1f).padding(top = 16.dp)) {
                // It starts behind the picture, whose gap cuts it.
                if (status != null || kind != null) Ribbon(status, kind, colour, 26.dp, Modifier.offset(x = (-16).dp)) else Spacer(Modifier.height(32.dp))
                words(Modifier.padding(start = 12.dp, top = 6.dp))
            }
        }
    }
}

@Composable
private fun CardFace(name: String, picture: Picture?, size: Dp, ground: Color) = Box(Modifier.zIndex(1f).background(ground, CircleShape).padding(5.dp)) { Face(name, picture, size) }

/** The status, in its own words, with its mark at the end. */
@Composable
private fun Ribbon(text: String?, kind: com.getqxchat.ui.core.StatusKind?, colour: Sheet, behind: Dp, modifier: Modifier) {
    val label = kind?.let { statusLabel(it) }
    if (text == null && label == null) return
    Row(
        modifier.background(colour.colour, RoundedCornerShape(16.dp)).semantics(mergeDescendants = true) { label?.let { stateDescription = it } }.heightIn(min = 32.dp).padding(start = 12.dp + behind, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text ?: label.orEmpty(), Modifier.weight(1f, fill = false), color = colour.ink, style = familyType(14, 631, 1.25f))
        if (kind != null) StatusMark(kind, 24.dp) else Spacer(Modifier.width(6.dp))
    }
}

/** The status's own mark, on a disc of the page. */
@Composable
internal fun StatusMark(kind: com.getqxchat.ui.core.StatusKind, size: Dp) {
    val dark = MaterialTheme.isDark
    val ink = MaterialTheme.colorScheme.onSurface
    val ground = MaterialTheme.colorScheme.surface
    val eye = rememberVectorPainter(QxIcons.VisibilityOff)
    Canvas(Modifier.size(size)) {
        val d = this.size.width / 2
        drawCircle(ground)
        translate(d / 2, d / 2) { statusMark(kind, d, dark, ink, eye) }
    }
}

/** One sheet of the pile: its upper corners are round, and it lies over the end of the one before. */
@Composable
internal fun PileOf(sheets: List<Pair<Sheet, @Composable ColumnScope.() -> Unit>>) = Layout({
    for ((c, content) in sheets) CompositionLocalProvider(LocalSheet provides c) {
        Column(Modifier.fillMaxWidth().background(c.colour, RoundedCornerShape(topStart = Round, topEnd = Round)).padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 16.dp + Round), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}) { parts, room ->
    val placed = parts.map { it.measure(room.copy(minHeight = 0)) }
    val over = Round.roundToPx()
    val tall = placed.sumOf { it.height - over }
    // The last one's extra end stays: what follows lies over it, or the card's own end cuts it.
    layout(room.maxWidth, tall.coerceAtLeast(0)) { var y = 0; for (p in placed) { p.place(0, y); y += p.height - over } }
}

/** The colours of a pile of [n], from the card's own to the page's. */
@Composable
internal fun pileColours(own: Sheet, n: Int): List<Sheet> {
    val ground = MaterialTheme.colorScheme.surfaceContainerLow
    return remember(own, n, ground) { List(n) { i -> val k = if (n == 1) 0f else 0.72f * i / n; own.copy(colour = lerp(own.colour, ground, k), hollow = lerp(own.hollow, ground, k)) } }
}

@Composable
private fun ProfileCard(p: ContactProfile, actions: ProfileActions, picture: Picture?, chosen: Int?, scrolls: Boolean = false) {
    val s = LocalStrings.current
    val t = s.profile
    val scheme = MaterialTheme.colorScheme
    val ground = scheme.surfaceContainerLow
    val own = cardSheet(p.contact.displayName, picture, p.accent, chosen)
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    // The pile goes on under the round corners of the actions, while it scrolls too.
    val above = Modifier.layout { m, room -> val over = Round.roundToPx(); val it = m.measure(room.offset(vertical = over)); layout(it.width, it.height - over) { it.place(0, 0) } }
    Column { Column(if (scrolls) Modifier.weight(1f, fill = false).then(above).verticalScroll(rememberScrollState()).padding(bottom = Round) else Modifier) {
        CardTop(p.shownName, picture, p.banner, own, p.status, p.statusKind, ground) {
            if (p.sameName) Text("·${keySuffix(p.contact.id)}", style = familyType(15, 631).tabular(), color = scheme.onSurfaceVariant)
            if (LocalV1Scope.current.accountBadges) {
                for (b in p.badges.take(2)) BadgeIcon(b, compact = LocalPlatform.current.screenPrivacy)
                if (p.badges.size > 2) Text("+${p.badges.size - 2}", style = familyType(13, 631), color = scheme.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val under = listOfNotNull(p.username?.let { "@$it" }, p.pronouns, p.contact.displayName.takeIf { p.localName != null })
            if (under.isNotEmpty()) Text(under.joinToString(" · "), color = scheme.onSurfaceVariant, style = familyType(15, 550, 1.3f))
            if (p.sameName) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(scheme.errorContainer).padding(16.dp).testTag(Tags.SameNameWarning), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(QxIcons.Unverified, null, Modifier.size(24.dp), tint = scheme.onErrorContainer)
                Text("${t.sameNameTitle} ${t.sameNameBody}", color = scheme.onErrorContainer, style = familyType(15, 550, 1.35f))
            }
            p.about?.let { Text(it, color = scheme.onSurface, style = familyType(16, 467, 1.4f)) }
        }
        val blocks = buildList<@Composable ColumnScope.() -> Unit> {
            if (p.links.isNotEmpty()) add { BlockTitle(t.links); for (l in p.links) LinkLine(l) }
            add { NoteBlock(p.note, actions.note) }
            p.notifyDetail?.let { d -> add { NotifyBlock(d, p.notifyLocked, actions.notifyDetail) } }
        }
        val colours = pileColours(own, blocks.size)
        PileOf(blocks.mapIndexed { i, b -> colours[i] to b })
        }
        Column(
            Modifier.fillMaxWidth().background(ground, RoundedCornerShape(topStart = Round, topEnd = Round)).padding(horizontal = 12.dp).padding(top = 14.dp, bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { KeyAndActions(p, actions) { menu = true } }
    }
    if (menu) ProfileMenu(p, actions, own, { menu = false; renaming = true }) { menu = false }
    if (renaming) RenameSheet(p, own, actions.rename) { renaming = false }
}

/** Whether we checked this person, and what we can do with them. */
@Composable
private fun KeyAndActions(p: ContactProfile, actions: ProfileActions, more: () -> Unit) {
    val s = LocalStrings.current
    val t = s.profile
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    val c = remember(scheme, dark) { surfaceSheet(scheme.surfaceContainerLow, scheme.onSurface, dark) }
    val v = p.contact.verification
    val wrong = v == Verification.KeyChanged || v == Verification.CheckFailed
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).widthIn(min = 140.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (wrong) QxIcons.Warning else QxIcons.Verified, null, Modifier.size(22.dp), tint = if (v == Verification.Verified) MaterialTheme.extraColors.success else if (wrong) scheme.error else scheme.onSurfaceVariant)
            Text(verificationLabel(v), color = scheme.onSurface, style = familyType(15, 550, 1.3f))
        }
        SheetButton(t.compare, c, full = false, modifier = Modifier.width(IntrinsicSize.Max).testTag(Tags.SafetyButton), onClick = actions.verify)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetButton(t.message, c, QxIcons.Chat, modifier = Modifier.weight(1f).testTag(Tags.ProfileMessage), onClick = actions.message)
        RoundAct(QxIcons.Call, t.call, c) { actions.call(CallKind.Voice) }
        RoundAct(QxIcons.MoreHoriz, t.more, c, Modifier.testTag(Tags.ProfileMenu), more)
    }
}

@Composable
private fun RoundAct(icon: ImageVector, name: String, c: Sheet, modifier: Modifier = Modifier, go: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    Box(modifier.size(56.dp).clip(CircleShape).background(c.hollow).clickable(touches, LocalIndication.current, role = Role.Button, onClick = go).ring(touches, c.ink, 28.dp), contentAlignment = Alignment.Center) {
        Icon(icon, name, Modifier.size(24.dp), tint = c.ink)
    }
}

/** Everything else, in the family's sheet. */
@Composable
private fun ProfileMenu(p: ContactProfile, actions: ProfileActions, c: Sheet, rename: () -> Unit, close: () -> Unit) {
    val s = LocalStrings.current
    val t = s.profile
    val clipboard = LocalClipboardManager.current
    QxSheet(close, Modifier.testTag(Tags.ProfileMenu + "-sheet"), colour = c.colour) {
        CompositionLocalProvider(LocalSheet provides c) {
            Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
                @Composable
                fun way(text: String, icon: ImageVector, tag: String? = null, go: () -> Unit) = Way(text, icon, if (tag != null) Modifier.testTag(tag) else Modifier, chevron = false) { close(); go() }
                way(s.chat.videoCall, QxIcons.Videocam) { actions.call(CallKind.Video) }
                way(t.rename, QxIcons.Edit, Tags.RenameContact, rename)
                p.username?.let { u -> way(t.copyUsername, QxIcons.Copy) { clipboard.setText(AnnotatedString("@$u")) } }
                way(s.sharedMedia.title, QxIcons.Image, SharedMediaTags.Sheet + "-open", actions.media)
                way(s.talk.searchHere, QxIcons.Search, Tags.SearchHere, actions.search)
                way(s.theme.chatTheme, QxIcons.Palette, Tags.ChatThemeButton, actions.theme)
                way(if (p.contact.blocked) s.groups.unblock else s.groups.block, QxIcons.Block, Tags.BlockContact, actions.block)
                way(s.groups.removeContact, QxIcons.Delete, null, actions.remove)
                // Muting a chat and reporting have no control here yet (the core has per-chat mute; reports are not bound).
            }
        }
    }
}

@Composable
internal fun BlockTitle(text: String) = WholeWords(text, Modifier.semantics { heading() }, color = sheetHere().ink, style = familyType(16, 700, 1.3f))

/** The address as text; it opens only when it is pressed, and nothing is fetched before. */
@Composable
private fun LinkLine(link: String) {
    val uri = LocalUriHandler.current
    val c = sheetHere()
    val touches = remember { MutableInteractionSource() }
    val name = LocalStrings.current.ownProfile.openLink
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Hollow)).clickable(touches, LocalIndication.current, onClickLabel = name, role = Role.Button) { uri.openUri(link) }.ring(touches, c.ink, Hollow).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(QxIcons.Link, null, Modifier.size(22.dp), tint = c.ink)
        WholeWords(link, color = c.ink, style = familyType(16, 631, 1.3f))
    }
}

/** Hidden / Sender / Full for this chat; locked to Hidden while the Maximum profile is on. */
@Composable
private fun NotifyBlock(detail: com.getqxchat.ui.core.NotifyDetail, locked: Boolean, choose: (com.getqxchat.ui.core.NotifyDetail) -> Unit) {
    val t = LocalStrings.current.opsec
    val name: (com.getqxchat.ui.core.NotifyDetail) -> String = {
        when (it) {
            com.getqxchat.ui.core.NotifyDetail.Hidden -> t.notifyHidden
            com.getqxchat.ui.core.NotifyDetail.Sender -> t.notifySender
            com.getqxchat.ui.core.NotifyDetail.SenderAndText -> t.notifyFull
        }
    }
    BlockTitle(t.notifyLabel)
    Column(Modifier.testTag(Tags.NotifyDetail), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Choices(com.getqxchat.ui.core.NotifyDetail.entries, if (locked) com.getqxchat.ui.core.NotifyDetail.Hidden else detail, name, choose, columns = 3, enabled = !locked)
        Says(if (locked) t.notifyMaximum else t.notifyHint)
    }
}

@Composable
private fun NoteBlock(note: String, save: (String) -> Unit) {
    val t = LocalStrings.current.profile
    val c = sheetHere()
    var text by remember(note) { mutableStateOf(note) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockTitle(t.noteToSelf)
        Icon(QxIcons.Lock, null, Modifier.size(16.dp), tint = c.ink)
    }
    Written(text, { text = it.take(2_000) }, t.noteHint, Tags.ProfileNote, lines = 6)
    Text(t.noteNote, color = c.quiet, style = familyType(14, 550, 1.35f))
    if (text != note) SheetButton(t.save, c, QxIcons.Check) { save(text) }
}

/** A field of one or more lines set into the sheet it lies on. */
@Composable
internal fun Written(text: String, change: (String) -> Unit, label: String, tag: String, lines: Int = 1, enabled: Boolean = true, wrong: Boolean = false, size: Int = 17, end: (@Composable () -> Unit)? = null) {
    val c = sheetHere()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(c.hollow).then(if (wrong) Modifier.border(2.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(Round)) else Modifier).padding(start = 18.dp, end = if (end == null) 18.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            text, change, Modifier.weight(1f).testTag(tag).semantics { contentDescription = label }, enabled = enabled, singleLine = lines == 1, maxLines = lines,
            textStyle = familyType(size, 550, 1.35f).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 54.dp).padding(vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(label, Modifier.clearAndSetSemantics {}, color = c.quiet, style = familyType(size, 550, 1.35f))
                    inner()
                }
            },
        )
        end?.invoke()
    }
}

@Composable
private fun RenameSheet(p: ContactProfile, c: Sheet, rename: (String) -> Unit, close: () -> Unit) {
    val s = LocalStrings.current
    val t = s.profile
    var name by remember { mutableStateOf(p.localName ?: p.contact.displayName) }
    QxSheet(close, Modifier.testTag(Tags.RenameSheet), colour = c.colour) {
        CompositionLocalProvider(LocalSheet provides c) {
            Column(Modifier.imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.groupPage.nicknameFor(p.contact.displayName), Modifier.padding(horizontal = 8.dp).semantics { heading() }, color = c.ink, style = familyType(24, 700, 1.2f))
                SheetField(name, { name = it.take(64) }, t.renameHint, Tags.RenameField, c)
                Text(t.renameNote, Modifier.padding(horizontal = 8.dp), color = c.ink, style = familyType(15, 550, 1.35f))
                SheetButton(s.groupPage.keepNickname, c, modifier = Modifier.testTag(Tags.Submit)) { rename(if (name.trim() == p.contact.displayName) "" else name); close() }
            }
        }
    }
}

@Composable
private fun statusLabel(k: com.getqxchat.ui.core.StatusKind): String? {
    val t = LocalStrings.current.ownProfile
    return when (k) {
        com.getqxchat.ui.core.StatusKind.Online -> t.online
        com.getqxchat.ui.core.StatusKind.Idle -> t.idle
        com.getqxchat.ui.core.StatusKind.DoNotDisturb -> t.dnd
        com.getqxchat.ui.core.StatusKind.Invisible, com.getqxchat.ui.core.StatusKind.Busy, com.getqxchat.ui.core.StatusKind.Away -> null
    }
}

/** A plain badge icon; desktop shows a rich tooltip on hover or focus, a phone a sheet on long press. */
@Composable
private fun BadgeIcon(b: BadgeKind, compact: Boolean) {
    val s = LocalStrings.current
    val name = s.ui.badgeName(b)
    val kind = if (b.trust) s.profile.trustBadge else s.profile.expressionBadge
    val icon: @Composable (Modifier) -> Unit = { m -> BadgeImage(b, 22.dp, m.testTag(Tags.ProfileBadge), contentDescription = "$name, $kind") }
    if (compact) {
        var open by remember { mutableStateOf(false) }
        icon(Modifier.combinedClickable(onLongClick = { open = true }, onClick = { open = true }))
        if (open) {
            QxSheet(onDismiss = { open = false }) {
                BadgeExplained(b, name, kind, Modifier.padding(SpaceTokens.XLarge))
            }
        }
    } else {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { RichTooltip(title = { Text(name) }) { Text("$kind · ${s.ui.badgeHow(b)}") } },
            state = rememberTooltipState(isPersistent = false),
        ) { icon(Modifier) }
    }
}

@Composable
private fun BadgeExplained(b: BadgeKind, name: String, kind: String, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Large), verticalAlignment = Alignment.CenterVertically) {
        BadgeImage(b, 40.dp)
        Column {
            Text(name, style = MaterialTheme.typography.titleLarge)
            Text(kind, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(LocalStrings.current.ui.badgeHow(b), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = SpaceTokens.Small))
        }
    }
}
