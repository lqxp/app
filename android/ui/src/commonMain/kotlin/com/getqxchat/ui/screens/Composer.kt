@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.layout.layout
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.HoldGesture
import com.getqxchat.ui.core.MIN_VOICE_MS
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.RecordedVoice
import com.getqxchat.ui.core.TAP_MS
import com.getqxchat.ui.core.VOICE_FRAME_MS
import com.getqxchat.ui.core.VoiceRecorder
import com.getqxchat.ui.core.holdGesture
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.state.ChatWork
import com.getqxchat.ui.state.PollDraft
import com.getqxchat.ui.state.Unsent
import com.getqxchat.ui.state.UnsentKind
import com.getqxchat.ui.theme.LocalMessageStyle
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.tabular
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the round button does now. */
private enum class RoundButton { Mic, Send, Save }

/** A sign of 24 in a target of 48. */
@Composable
internal fun BarIcon(icon: ImageVector, label: String, tag: String, sheet: Sheet, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).testTag(tag), contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), tint = if (enabled) sheet.ink else sheet.quiet) }
}

/** What the text being written answers, or changes. */
@Composable
private fun ContextLine(icon: ImageVector, title: String, text: String, close: String, sheet: Sheet, modifier: Modifier, onClose: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
        Column(Modifier.weight(1f)) {
            Text(title, style = familyType(13, 700), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text, style = familyType(14, 467), color = sheet.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BarIcon(QxIcons.Close, close, "", sheet, onClick = onClose)
    }
}

/** A voice note, picture or file that did not leave: send it again, or let it go. */
@Composable
private fun UnsentRow(item: Unsent, enabled: Boolean, again: () -> Unit, drop: () -> Unit) {
    val s = LocalStrings.current
    val red = alarmSheet(MaterialTheme.isDark)
    val (icon, kind) = when (item.kind) {
        UnsentKind.Voice -> QxIcons.Mic to s.unsentVoice
        UnsentKind.Image -> QxIcons.Image to s.unsentImage
        UnsentKind.File -> QxIcons.File to (item.name ?: s.unsentFile)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Hollow)).background(red.colour).testTag(Tags.Unsent).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = red.ink)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(s.notSent, style = familyType(14, 700), color = red.ink)
            Text(kind, style = familyType(14, 467), color = red.quiet, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        Text(
            s.sendAgain, Modifier.clip(RoundedCornerShape(24.dp)).background(red.hollow).clickable(enabled = enabled, role = Role.Button, onClick = again).testTag(Tags.SendAgain)
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            style = familyType(14, 631), color = red.ink,
        )
        BarIcon(QxIcons.Close, s.dropUnsent, "", red, onClick = drop)
    }
}

/** The bar a message is written in, on the page's own colour: one hollow field, one round button. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun Composer(
    sheet: Sheet, sending: Boolean, work: ChatWork, peer: String, send: (String) -> Unit, sendSilently: (String) -> Unit, edit: (Message, String) -> Unit,
    group: Boolean, members: List<GroupMember>,
    /** Removed from the group, or only admins may write. */
    locked: Boolean,
    /** The key is not confirmed: the button does not call for it. */
    calm: Boolean,
    sendImage: ((ByteArray) -> Unit)?, sendFile: ((PickedFile) -> Unit)?, sendVoice: ((RecordedVoice) -> Unit)?, voiceKbps: Int,
    sendAgain: (Unsent) -> Unit, finish: ((suspend () -> Unit) -> Unit)?,
    /** On a wide page the emoji rise beside the messages, at most this high; null: they open under the field. */
    beside: Dp? = null,
) {
    val s = LocalStrings.current
    val replyTo = work.replyTo.takeIf { work.editing == null }
    val editing = work.editing
    val text = if (editing != null) work.editText else work.text
    // The caret stands after a draft or a message to edit.
    var typed by remember(editing?.id) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val write: (String) -> Unit = { if (work.editing != null) work.editText = it else work.text = it }
    var recording by remember { mutableStateOf(false) }
    var micRefused by remember { mutableStateOf(false) }
    /** The microphone is held down (recording, sent on release). */
    var held by remember { mutableStateOf(false) }
    var willCancel by remember { mutableStateOf(false) }
    var tooShort by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    /** A note was sent and its recorder is closing: it goes on without the chat. */
    var closing by remember { mutableStateOf(false) }
    /** The note, once its recorder closed; a lock that cannot wait gives the microphone back. */
    suspend fun VoiceRecorder.note(): RecordedVoice? = try {
        stop()
    } catch (e: CancellationException) {
        cancel()
        throw e
    } finally {
        closing = false
    }
    val here: (suspend () -> Unit) -> Unit = { block -> scope.launch { block() } }
    val toItsEnd = finish ?: here
    // Leaving the chat drops a recording still running: the microphone never stays open behind another chat.
    DisposableEffect(platform.voiceRecorder) { onDispose { if (!closing) platform.voiceRecorder?.cancel() } }
    var picker by rememberSaveable { mutableStateOf(false) }
    var tray by rememberSaveable { mutableStateOf(false) }
    val enterSends = platform.enterSends
    val focus = remember { FocusRequester() }
    // An answer or a correction is written at once.
    var target by remember { mutableStateOf(editing?.id ?: replyTo?.id) }
    LaunchedEffect(replyTo?.id, editing?.id) {
        val now = editing?.id ?: replyTo?.id
        if (now != null && now != target) focus.requestFocus()
        target = now
    }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(held || recording) {
        seconds = 0
        while (held || recording) { delay(1_000); seconds++ }
    }
    fun submit() {
        if (text.isBlank() || sending || locked) return
        val typed = text.trim()
        val old = work.editing
        if (old != null) {
            // Closed first: a refused text opens it again.
            work.editing = null
            if (typed != old.text) edit(old, typed)
        } else {
            // Emptied first: a refused text comes back here.
            work.text = ""
            send(typed)
        }
        picker = false
    }
    // Same send, marked silent; no sound on the receiver.
    fun submitSilently() {
        if (work.text.isBlank() || sending || locked) return
        val typed = work.text.trim()
        work.text = ""
        sendSilently(typed)
        picker = false
    }
    val hasText = text.isNotBlank()
    // The keyboard and the emoji take turns; the search of the emoji has both.
    val keyboard = LocalSoftwareKeyboardController.current
    val ime = WindowInsets.ime
    val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    var finding by remember { mutableStateOf(false) }
    LaunchedEffect(typing) { if (typing && !finding && beside == null) picker = false }
    BackHandler(picker) { picker = false }
    val pick: (String) -> Unit = { write((if (work.editing != null) work.editText else work.text) + it) }
    val still = reducedMotion()
    Column(Modifier.fillMaxWidth().imePadding()) {
    if (beside != null) {
        // Takes no room of its own: it stands on the field and covers the messages.
        Box(
            Modifier.fillMaxWidth().layout { m, c ->
                val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = beside.roundToPx()))
                layout(c.maxWidth, 0) { p.placeRelative(c.maxWidth - p.width - 12.dp.roundToPx(), -p.height) }
            },
        ) {
            androidx.compose.animation.AnimatedVisibility(picker, enter = if (still) fadeIn(tween(150)) else fadeIn(tween(80)) + slideInVertically(spring(1f, 260f)) { it / 3 }, exit = fadeOut(tween(120))) {
                EmojiPicker(pick, Modifier.width(PanelWidth).risenFromFoot(sheet.colour), sheet, height = minOf(PanelMax, beside), onSearch = { finding = it })
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        replyTo?.let { r ->
            ContextLine(QxIcons.Reply, s.chat.replyingTo(if (r.fromMe) s.chat.you else members.firstOrNull { it.id == r.sender }?.name ?: peer), r.text ?: placeholder(s, r), s.chat.cancelReply, sheet, Modifier.testTag(Tags.ReplyBar)) { work.replyTo = null }
        }
        work.unsent.forEach { item -> UnsentRow(item, enabled = !sending, again = { sendAgain(item) }, drop = { work.unsent.remove(item) }) }
        val hint = when {
            held -> if (willCancel) s.account.releaseToCancel else s.account.slideHint
            tooShort -> s.account.tooShort
            micRefused && platform.micAllowed() -> s.account.micRefused
            else -> null
        }
        hint?.let { Text(it, Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.then(if (held) Modifier.testTag(Tags.HoldHint) else Modifier), style = familyType(13, 550), color = if (willCancel) sheet.ink else sheet.quiet) }
        if (micRefused && !platform.micAllowed()) MicDenied()
        val recorder = platform.voiceRecorder?.takeIf { sendVoice != null && !locked && editing == null }
        // Hold to record and lift to send; slide to the start edge to cancel or up to lock. A tap
        // (or the keyboard, through onClick) records until the next press. Every pointer event is
        // consumed before the button sees it, so a press never also counts as a click.
        val hold = if (recorder == null || hasText || recording || sending || locked) Modifier else Modifier.pointerInput(recorder, voiceKbps) {
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                down.consume()
                tooShort = false
                willCancel = false
                micRefused = false
                held = true
                val started = scope.async { recorder.start(voiceKbps) }
                var gesture = HoldGesture.None
                var upAt: Long? = null
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        upAt = change.uptimeMillis
                        break
                    }
                    val d = change.position - down.position
                    gesture = with(density) { holdGesture((if (rtl) -d.x else d.x).toDp().value, d.y.toDp().value) }
                    willCancel = gesture == HoldGesture.Cancel
                    if (gesture == HoldGesture.Lock) break
                }
                held = false
                willCancel = false
                val outcome = gesture
                val tap = upAt != null && upAt - down.uptimeMillis < TAP_MS
                val sent = outcome == HoldGesture.None && upAt != null && !tap
                if (sent) closing = true
                val launch = if (sent) toItsEnd else here
                launch release@{
                    val running = try {
                        started.await()
                    } catch (e: CancellationException) {
                        // The chat closed before the microphone answered, or the app locked.
                        recorder.cancel()
                        throw e
                    }
                    if (!running) {
                        closing = false
                        micRefused = true
                        return@release
                    }
                    when {
                        outcome == HoldGesture.Lock -> recording = true
                        outcome == HoldGesture.Cancel || upAt == null -> recorder.cancel()
                        tap -> recording = true
                        else -> {
                            val note = recorder.note()
                            if (note == null || note.frames.size * VOICE_FRAME_MS < MIN_VOICE_MS) tooShort = true else sendVoice?.invoke(note)
                        }
                    }
                }
                if (gesture == HoldGesture.Lock) {
                    do {
                        val rest = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        rest.consume()
                    } while (rest.pressed)
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(sheet.hollow).padding(2.dp)) {
                if (recording || held) RecordingRow(sheet, seconds, locked = recording) { recorder?.cancel(); recording = false }
                // Kept, unseen, while the button is held: without it the keyboard would close and move the button under the finger.
                if (!recording) Row(Modifier.heightIn(min = 48.dp).then(if (held) Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {} else Modifier), verticalAlignment = Alignment.Bottom) {
                    if (editing != null) BarIcon(QxIcons.Close, s.talk.cancelEdit, Tags.CancelEdit, sheet) { work.editing = null }
                    else BarIcon(QxIcons.Add, s.ui.attachments, Tags.ComposerTray, sheet) { tray = true }
                    // A field of its own for a message being edited: the caret of one text has no place in the lines of another.
                    key(editing?.id) {
                        // A field that loses the focus reports once more the word the keyboard was composing: after
                        // an edit starts or ends, that is the old field's text, and it goes nowhere.
                        val of = editing?.id
                        BasicTextField(
                            if (typed.text == text) typed else typed.copy(text = text), { if (work.editing?.id == of) { typed = it; write(it.text) } },
                            Modifier.weight(1f).align(Alignment.CenterVertically).focusRequester(focus).testTag(Tags.MessageField).semantics { contentDescription = s.ui.messageTo(peer) }.onPreviewKeyEvent { e ->
                                if (e.key == Key.Escape && e.type == KeyEventType.KeyDown && (work.editing != null || work.replyTo != null)) {
                                    if (work.editing != null) work.editing = null else work.replyTo = null
                                    return@onPreviewKeyEvent true
                                }
                                val enter = e.key == Key.Enter || e.key == Key.NumPadEnter
                                if (!enterSends || !enter || e.isShiftPressed) return@onPreviewKeyEvent false
                                if (e.type == KeyEventType.KeyDown) submit()
                                true
                            },
                            enabled = !locked, maxLines = 5, textStyle = LocalMessageStyle.current.copy(color = sheet.ink), cursorBrush = SolidColor(sheet.ink),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            decorationBox = { inner ->
                                Box(Modifier.heightIn(min = 48.dp).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                                    if (text.isEmpty()) Text(if (locked) s.groups.lockedNote else s.messagePlaceholder, Modifier.clearAndSetSemantics {}, style = LocalMessageStyle.current, color = sheet.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    inner()
                                }
                            },
                        )
                    }
                    BarIcon(QxIcons.Mood, s.chat.emoji, Tags.EmojiButton, sheet, Modifier.drawBehind { if (picker) drawCircle(sheet.colour, 20.dp.toPx()) }) { picker = !picker; if (picker && beside == null) keyboard?.hide() }
                }
            }
            val does = if (editing != null) RoundButton.Save else if (hasText || recording) RoundButton.Send else RoundButton.Mic
            val able = (hasText || recorder != null) && !sending && !locked
            val large by animateFloatAsState(if (held) 1.385f else 1f, MaterialTheme.motionScheme.fastSpatialSpec())
            Box(
                Modifier.graphicsLayer { scaleX = large; scaleY = large }.size(52.dp).clip(CircleShape).background(if (able && !calm) sheet.ink else sheet.hollow)
                    .clickable(enabled = able, role = Role.Button) {
                        when {
                            hasText -> submit()
                            recorder == null -> Unit
                            recording -> {
                                recording = false
                                closing = true
                                toItsEnd {
                                    recorder.note()?.let { sendVoice?.invoke(it) }
                                }
                            }
                            else -> scope.launch {
                                micRefused = !recorder.start(voiceKbps)
                                recording = !micRefused
                            }
                        }
                    }
                    .testTag(Tags.SendButton).then(hold),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (does) { RoundButton.Mic -> QxIcons.Mic; RoundButton.Send -> QxIcons.Send; RoundButton.Save -> QxIcons.Check },
                    contentDescription = if (recording) s.account.sendRecording else when (does) { RoundButton.Mic -> s.ui.voiceMessage; RoundButton.Send -> s.send; RoundButton.Save -> s.talk.saveEdit },
                    modifier = Modifier.size(24.dp), tint = if (!able) sheet.quiet else if (calm) sheet.ink else sheet.colour,
                )
            }
        }
        ShortcodeSuggestions(text) { write(it) }
        // The names show while the word being typed starts with @, in a group only.
        val word = text.substringAfterLast(' ').substringAfterLast('\n')
        if (group && word.startsWith("@")) {
            val query = word.drop(1).replace('_', ' ').lowercase()
            val picks = (listOf("everyone") + members.filter { !it.me }.mapNotNull { it.name }).filter { query in it.lowercase() }
            // Above the keyboard there is little room: three lines, then it scrolls.
            FlowRow(Modifier.heightIn(max = 152.dp).verticalScroll(rememberScrollState()).testTag(Tags.MentionPicker), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (name in picks) {
                    Text(
                        name, Modifier.clip(RoundedCornerShape(24.dp)).background(sheet.hollow).clickable(role = Role.Button) { write(text.dropLast(word.length) + "@" + name.replace(' ', '_') + " ") }
                            .testTag(Tags.mention(name)).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                        style = familyType(15, 631), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(s.groups.mentionHint, Modifier.padding(horizontal = 16.dp), style = familyType(13, 550), color = sheet.quiet)
        }
    }
    if (beside == null) {
        AnimatedVisibility(picker, enter = if (still) fadeIn(tween(150)) else expandVertically(spring(1f, 260f), Alignment.Top), exit = if (still) fadeOut(tween(150)) else shrinkVertically(spring(1f, 400f), Alignment.Top)) {
            EmojiPicker(pick, sheet = sheet, onSearch = { finding = it })
        }
    }
    }
    // Each line is there only where the platform has the picker or camera behind it.
    fun <T> action(get: (suspend () -> T?)?, use: ((T) -> Unit)?): (() -> Unit)? =
        if (get == null || use == null || locked) null else ({ tray = false; toItsEnd { get()?.let(use) } })
    val pickFile = platform.pickFile
    if (tray) {
        ComposerTray(
            sheet, onDismiss = { tray = false },
            photo = action(pickFile?.let { p -> { p(true)?.bytes } }, sendImage), camera = action(platform.takePhoto, sendImage), file = action(pickFile?.let { p -> { p(false) } }, sendFile),
            poll = if (group && !locked) ({ tray = false; work.poll = work.pollKept ?: PollDraft() }) else null,
            silent = if (hasText && editing == null && !locked && !sending) ({ tray = false; submitSilently() }) else null,
        )
    }
}

/** While a voice note is recorded: how long it is, and once the button is let go, what throws it away. */
@Composable
private fun RecordingRow(sheet: Sheet, seconds: Int, locked: Boolean, drop: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val s = LocalStrings.current
    if (locked) BarIcon(QxIcons.Delete, s.account.cancelRecording, Tags.CancelRecording, sheet, onClick = drop)
    Row(
        Modifier.weight(1f).heightIn(min = 48.dp).padding(start = if (locked) 4.dp else 16.dp).semantics(mergeDescendants = true) { contentDescription = s.account.recording }.testTag(Tags.Recording),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (MaterialTheme.isDark) androidx.compose.ui.graphics.Color(0xffff8f86) else androidx.compose.ui.graphics.Color(0xffb3261e)))
        Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = familyType(16, 631).tabular(), color = sheet.ink)
    }
}

/** Everything beyond text, one line each; what this device or this chat cannot do has no line. */
@Composable
private fun ComposerTray(sheet: Sheet, onDismiss: () -> Unit, photo: (() -> Unit)?, camera: (() -> Unit)?, file: (() -> Unit)?, poll: (() -> Unit)?, silent: (() -> Unit)?) {
    val s = LocalStrings.current
    QxSheet(onDismiss, Modifier.testTag(Tags.ComposerTray + "-sheet"), colour = sheet.colour, width = MenuWidth) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 12.dp)) {
            silent?.let { SheetLine(QxIcons.NotificationsOff, s.sendSilently, sheet, Tags.SendSilentlyButton, onClick = it) }
            photo?.let { SheetLine(QxIcons.Image, s.ui.photoOrVideo, sheet, Tags.TrayPhoto, onClick = it) }
            camera?.let { SheetLine(QxIcons.PhotoCamera, s.ui.camera, sheet, Tags.TrayCamera, onClick = it) }
            file?.let { SheetLine(QxIcons.File, s.ui.file, sheet, Tags.TrayFile, onClick = it) }
            poll?.let { SheetLine(QxIcons.Poll, s.ui.poll, sheet, Tags.PollComposer, onClick = it) }
        }
    }
}

/** One thing to do in a coloured sheet. */
@Composable
internal fun SheetLine(icon: ImageVector, text: String, sheet: Sheet, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).clickable(role = Role.Button, onClick = onClick).testTag(tag).heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
        Text(text, style = familyType(17, 631), color = sheet.ink)
    }
}
