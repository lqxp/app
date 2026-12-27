package com.getqxchat.ui.screens

import com.getqxchat.ui.i18n.verifying
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.theme.Sheet
import androidx.compose.ui.platform.LocalDensity
import com.getqxchat.ui.theme.Picture
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.VOICE_FRAME_MS
import com.getqxchat.ui.core.VoicePlayer
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.tabular
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The playback speeds of voice memos, cycled by the speed chip. */
val VoiceSpeeds = listOf(1f, 1.5f, 2f)

private val WaveformHeight = 24.dp
/** Share of a bar's height drawn for a silent stretch, so silence still shows. */
private const val MIN_BAR = 0.12f
private const val UNPLAYED_ALPHA = 0.4f

/**
 * The voice memo playing in a chat. It lives above the message list, so
 * the playback goes on while the memo scrolls out of view and a
 * mini-player can follow it, also into another chat; each memo keeps where it was paused.
 */
/** Whose memo it is, and in which chat. */
/** [name] is what is written; [face] and [picture] draw them, which differs for our own ("You"). */
class VoiceFrom(val chat: ContactId, val name: String, val face: String = name, val picture: Picture? = null)

@Stable
class VoicePlayback(private val scope: CoroutineScope) {
    var playing by mutableStateOf<MessageId?>(null)
        private set
    /** The memo playing, or paused from the mini-player, which then stays. */
    var held by mutableStateOf<MessageId?>(null)
        private set
    var from by mutableStateOf<VoiceFrom?>(null)
        private set
    /** The chat on the screen: its own memo needs no player above the page. */
    var here by mutableStateOf<ContactId?>(null)
    var about: (MessageId) -> VoiceFrom? = { null }
    var speed by mutableFloatStateOf(1f)
        private set
    private val positions = mutableStateMapOf<MessageId, Int>()
    /** The voice memo after [MessageId] in the conversation, played when that one ends. */
    var next: (MessageId) -> Pair<MessageId, AttachmentShown.Voice>? = { null }
    private var job: Job? = null
    var source by mutableStateOf<Pair<AttachmentShown.Voice, VoicePlayer>?>(null)
        private set

    /** The frame [id] reached. */
    fun position(id: MessageId): Int = positions[id] ?: 0

    fun toggle(id: MessageId, voice: AttachmentShown.Voice, player: VoicePlayer) {
        if (playing == id) pause() else play(id, voice, player)
    }

    private fun play(id: MessageId, voice: AttachmentShown.Voice, player: VoicePlayer) {
        job?.cancel()
        // Resumed from another chat, it is still the same person's.
        about(id)?.let { from = it } ?: run { if (held != id) from = null }
        playing = id
        held = id
        source = voice to player
        val from = position(id).takeIf { it < voice.frames.size } ?: 0
        job = scope.launch {
            try {
                player.play(voice.frames, from, speed) { positions[id] = it }
                positions[id] = 0
                next(id)?.let { (after, memo) -> play(after, memo, player) } ?: run { held = null }
            } finally {
                if (playing == id) playing = null
            }
        }
    }

    /** Moves [id] to [fraction] of its length; a memo playing goes on from there. */
    fun seek(id: MessageId, voice: AttachmentShown.Voice, player: VoicePlayer, fraction: Float) {
        if (voice.frames.isEmpty()) return
        positions[id] = (fraction.coerceIn(0f, 1f) * voice.frames.size).toInt().coerceAtMost(voice.frames.size - 1)
        if (playing == id) play(id, voice, player)
    }

    /** [keep]: the mini-player stays, to go on. */
    fun pause(keep: Boolean = false) {
        job?.cancel()
        playing = null
        if (!keep) held = null
    }

    /** 1x, 1.5x, 2x, then 1x again; a memo playing goes on at the new speed. */
    fun nextSpeed() {
        speed = VoiceSpeeds[(VoiceSpeeds.indexOf(speed) + 1) % VoiceSpeeds.size]
        val id = playing ?: return
        val (voice, player) = source ?: return
        play(id, voice, player)
    }
}

private val PlayButtonSize = 44.dp

val LocalVoicePlayback = compositionLocalOf<VoicePlayback?> { null }

fun speedLabel(speed: Float, strings: Strings): String = if (speed % 1f == 0f) "${speed.toInt()}x" else (if (strings === English) "${speed}x" else "${speed}x".replace('.', ','))

private fun clock(ms: Int): String {
    val sec = ms / 1000
    return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
}

/** A voice memo: play or pause, its waveform with the played part filled, elapsed and total time, the speed. */
@Composable
fun VoiceBody(id: MessageId, voice: AttachmentShown.Voice, waveform: ByteArray?) {
    val a = LocalStrings.current.account
    val player = LocalPlatform.current.voicePlayer
    val playback = LocalVoicePlayback.current
    val playing = playback?.playing == id
    // Whole seconds: the line is written again once a second, not at every frame.
    val reached by remember(id, playback) { derivedStateOf { (playback?.position(id) ?: 0) * VOICE_FRAME_MS / 1000 * 1000 } }
    val sheet = sheetHere()
    val can = player != null && playback != null
    Column(Modifier.widthIn(max = 236.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(PlayButtonSize).clip(CircleShape).background(if (can) sheet.ink else sheet.quiet)
                    .clickable(enabled = can, role = Role.Button) { if (player != null) playback?.toggle(id, voice, player) }.testTag(Tags.PlayVoice),
                contentAlignment = Alignment.Center,
            ) { Icon(if (playing) QxIcons.Pause else QxIcons.Play, if (playing) a.pause else a.play, Modifier.size(24.dp), tint = sheet.colour) }
            // A tap on the waveform seeks.
            Waveform(
                waveform, { if (voice.frames.isEmpty()) 0f else (playback?.position(id) ?: 0).toFloat() / voice.frames.size }, sheet.ink,
                Modifier.weight(1f).height(WaveformHeight).testTag(Tags.Waveform)
                    .pointerInput(id, player) { detectTapGestures { o -> if (player != null) playback?.seek(id, voice, player, o.x / size.width) } },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${clock(reached)} / ${clock(voice.durationMs)}", style = familyType(14, 631).tabular(), maxLines = 1)
            SpeedChip(playback?.speed ?: 1f) { playback?.nextSpeed() }
        }
    }
}

@Composable
private fun SpeedChip(speed: Float, next: () -> Unit) {
    val a = LocalStrings.current.account
    Text(
        speedLabel(speed, LocalStrings.current), style = familyType(13, 631).tabular(),
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(sheetHere().hollow).clickable(role = Role.Button, onClick = next).testTag(Tags.VoiceSpeed)
            .padding(horizontal = 12.dp, vertical = 6.dp).semantics { contentDescription = a.speed },
    )
}

/** Bars of the memo's amplitudes, the played share in full colour and the rest faded. */
@Composable
private fun Waveform(levels: ByteArray?, played: () -> Float, ink: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val points = levels?.takeIf { it.isNotEmpty() } ?: ByteArray(32) { 64 }
    Canvas(modifier) {
        val step = size.width / points.size
        val bar = minOf(step * 0.6f, 2.5.dp.toPx())
        val at = played()
        points.forEachIndexed { i, v ->
            val level = ((v.toInt() and 0xFF) / 255f).coerceAtLeast(MIN_BAR)
            val h = size.height * level
            val x = i * step
            drawRoundRect(
                color = if ((i + 0.5f) / points.size <= at) ink else ink.copy(alpha = UNPLAYED_ALPHA),
                topLeft = Offset(x, (size.height - h) / 2),
                size = Size(bar, h),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

/**
 * The memo playing while it is out of view: its author, the time, the speed, pause and the end. In its own chat
 * it lies above the messages; elsewhere above the page on a phone, at the foot of the list on a computer.
 */
@Composable
internal fun MiniPlayer(playback: VoicePlayback, modifier: Modifier = Modifier, picture: Picture? = null, sheet: Sheet = sheetHere(), open: (() -> Unit)? = null) {
    val s = LocalStrings.current
    val a = s.account
    val (voice, player) = playback.source ?: return
    val id = playback.held ?: return
    val name = playback.from?.name.orEmpty()
    val playing = playback.playing == id
    val reached by remember(id, playback) { derivedStateOf { playback.position(id) * VOICE_FRAME_MS / 1000 * 1000 } }
    val who: @Composable (Modifier) -> Unit = { m ->
        Row(m.heightIn(min = 48.dp).then(if (open != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = open) else Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Face(playback.from?.face.orEmpty(), playback.from?.picture ?: picture, 42.dp, ground = sheet.colour)
            Column(Modifier.weight(1f)) {
                Text(name, style = familyType(16, 700, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.verifying.timeOf(clock(reached), clock(voice.durationMs)), style = familyType(13, 550).tabular(), color = sheet.ink, maxLines = 1)
            }
        }
    }
    val buttons: @Composable () -> Unit = {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = playback::nextSpeed).semantics { contentDescription = a.speed }, contentAlignment = Alignment.Center) {
            Text(speedLabel(playback.speed, LocalStrings.current), style = familyType(15, 631).tabular(), color = sheet.ink, maxLines = 1)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(sheet.ink).clickable(role = Role.Button) { if (playing) playback.pause(keep = true) else playback.toggle(id, voice, player) }.testTag(Tags.PauseVoice), contentAlignment = Alignment.Center) {
            Icon(if (playing) QxIcons.Pause else QxIcons.Play, if (playing) a.pause else a.play, Modifier.size(24.dp), tint = sheet.colour)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { playback.pause() }.testTag(Tags.StopVoice), contentAlignment = Alignment.Center) {
            Icon(QxIcons.Close, s.close, Modifier.size(24.dp), tint = sheet.ink)
        }
    }
    val ground = modifier.fillMaxWidth().background(sheet.colour).testTag(Tags.MiniPlayer).padding(horizontal = 12.dp, vertical = 8.dp)
    // In large letters the buttons take a line of their own.
    if (LocalDensity.current.fontScale > 1.3f) Column(ground) {
        who(Modifier.fillMaxWidth())
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
    } else Row(ground, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { who(Modifier.weight(1f)); buttons() }
}
