package com.getqxchat.ui.screens

import com.getqxchat.ui.i18n.groupRest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.state.NewGroupMode
import com.getqxchat.ui.state.NewGroupSheet
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.sheetOf

private const val GOLD = 0x8a6417

/** The core's bound on a group's name, in bytes. */
const val MAX_GROUP_NAME_BYTES = 64
private const val DAY = 86_400_000L

@Composable
internal fun newGroupSheet(red: Boolean): Sheet {
    val dark = MaterialTheme.isDark
    return remember(red, dark) { if (red) alarmSheet(dark) else sheetOf(GOLD, dark) }
}

/** Names a new group, or asks to join one from its link: one gold page, red once something is wrong. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NewGroupPage(state: NewGroupSheet, actions: NewGroupActions, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val g = s.groups
    val t = s.groupPage
    val create = state.mode == NewGroupMode.Create
    val busy = state.work != Work.Idle
    var text by rememberSaveable(state.mode) { mutableStateOf("") }
    val long = create && text.trim().encodeToByteArray().size > MAX_GROUP_NAME_BYTES
    val problem = when {
        long -> t.nameTooLong
        create && state.problem == Problem.MissingFields && text.isBlank() -> t.giveName
        state.problem == Problem.MissingFields && text.isNotBlank() -> null
        else -> state.problem?.let { s.problem(it) }
    }
    val sheet = newGroupSheet(problem != null)
    BackHandler(!busy) { actions.close() }
    fun send() { if (!busy && !long) if (create) actions.create(text) else actions.join(text) }
    BoxWithConstraints(modifier.fillMaxSize().wholePage(sheet.colour).imePadding().testTag(Tags.NewGroup)) {
        val wide = maxWidth >= 600.dp
        val side = if (wide) 36.dp else 20.dp
        val scale = LocalDensity.current.fontScale
        val cube = minOf(if (wide) 420.dp else 280.dp, maxWidth * .75f, maxHeight * .5f)
        if (busy) {
            Column(Modifier.fillMaxSize().padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                CubeSpot(CubeLook.Loading, cube, Modifier.testTag(Tags.Working))
                if (create) Text(text.trim(), style = familyType(if (wide) 40 else 28, 700, 1.2f), color = sheet.ink, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (create) Text(t.creating, style = familyType(16, 467), color = sheet.quiet, textAlign = TextAlign.Center)
            }
            return@BoxWithConstraints
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = if (wide) side else 8.dp, end = 12.dp, top = if (wide) 20.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!wide) BarIcon(QxIcons.Close, g.closePanel, "", sheet, onClick = actions.close)
                Text(if (create) g.newGroup else t.join, Modifier.weight(1f).semantics { heading() }, style = familyType(if (wide) 30 else 19, 700, 1.2f), color = sheet.ink)
                if (wide) BarIcon(QxIcons.Close, g.closePanel, "", sheet, onClick = actions.close)
            }
            val joined = state.joined
            if (joined != null) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(side), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text(g.joinSent(joined), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = familyType(22, 700, 1.3f), color = sheet.ink)
                    SheetButton(s.gotIt, sheet, modifier = Modifier.widthIn(max = 420.dp), onClick = actions.close)
                }
                return@Column
            }
            val field = remember { FocusRequester() }
            // A name is asked for: it is written at once.
            LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
            BoxWithConstraints(Modifier.weight(1f)) {
                val room = maxHeight
                val across = maxWidth
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    // With the keyboard up the field and its button keep the room.
                    val tile = minOf(290.dp, across - side * 2, room - 260.dp * scale - if (problem != null) 90.dp * scale else 0.dp)
                    problem?.let {
                        Row(Modifier.padding(start = side, end = side, top = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(QxIcons.Error, null, Modifier.padding(top = 4.dp).size(28.dp), tint = sheet.ink)
                            Column {
                                Text(it, style = familyType(26, 700, 1.2f), color = sheet.ink)
                                if (long) Text(t.nameTooLongHow, Modifier.padding(top = 4.dp), style = familyType(15, 467, 1.35f), color = sheet.quiet)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (create && tile >= 60.dp) Face(text.ifBlank { "?" }, null, tile, Modifier.padding(start = side, top = 12.dp, bottom = 16.dp), group = true, ground = sheet.colour)
                    val style = familyType(if (!create) 20 else if (wide) 56 else if (text.length < 36) 32 else 22, 700, 1.15f)
                    val label = if (create) g.groupName else g.groupLink
                    BasicTextField(
                        text, { text = it.replace("\n", ""); if (!create) actions.preview(text) },
                        Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(field).testTag(Tags.GroupField).semantics { contentDescription = label; problem?.let { error(it) } },
                        textStyle = style.copy(color = sheet.ink), cursorBrush = SolidColor(sheet.ink), maxLines = 4,
                        keyboardOptions = if (create) KeyboardOptions(imeAction = ImeAction.Done) else KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions { send() },
                        decorationBox = { inner ->
                            Column(Modifier.background(sheet.hollow).fillMaxWidth().padding(horizontal = side, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(label, style = familyType(15, 631), color = sheet.ink)
                                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { inner() }
                            }
                        },
                    )
                    state.preview?.takeIf { !create }?.let { p ->
                        val r = s.groupRest
                        Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 16.dp).testTag(GroupRestTags.Preview).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Face(p.title, null, 60.dp, group = true, ground = sheet.colour)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(p.title, style = familyType(20, 700, 1.2f), color = sheet.ink)
                                Text(if (p.community) r.community else r.classic, style = familyType(15, 550), color = sheet.ink)
                                Text(if (p.approval) r.approvalNeeded else r.direct, style = familyType(15, 467), color = sheet.quiet)
                                Text(r.until(dateLabel(p.expiresDay * DAY + DAY / 2)), style = familyType(15, 467), color = sheet.quiet)
                            }
                        }
                    }
                    SheetButton(if (create) t.create else g.join, sheet, enabled = !long, modifier = Modifier.padding(horizontal = if (wide) side else 12.dp, vertical = 16.dp).widthIn(max = 460.dp).testTag(Tags.Submit), onClick = ::send)
                    if (!create) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
