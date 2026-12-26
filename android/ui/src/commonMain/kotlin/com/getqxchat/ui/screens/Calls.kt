package com.getqxchat.ui.screens

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import com.getqxchat.ui.theme.surfaceSheet
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.SelfCorner
import com.getqxchat.ui.core.Verification
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.callPage
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallMember
import com.getqxchat.ui.state.CallPanel
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.CallTransport
import com.getqxchat.ui.state.callDuration
import com.getqxchat.ui.state.facePlaces
import com.getqxchat.ui.state.inDock
import com.getqxchat.ui.state.inPip
import com.getqxchat.ui.state.nearestCorner
import com.getqxchat.ui.state.peerPlays
import com.getqxchat.ui.state.presenter
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.extraColors
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.tabular
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

class CallActions(
    val toggleMic: () -> Unit,
    val toggleCamera: () -> Unit,
    val setTransport: (CallTransport) -> Unit,
    /** Places the call checked on the pre-join screen. */
    val place: () -> Unit,
    val accept: () -> Unit,
    val hangUp: () -> Unit,
    /** Leaves the pre-join screen or the "ended" card. */
    val close: () -> Unit,
    /** Shows the conversation with the call docked on top. */
    val openChat: () -> Unit = {},
    val undock: () -> Unit = {},
    /** The share button: opens the share sheet, or stops our share. */
    val toggleSharing: () -> Unit = {},
    /** Start in the share sheet: the platform's capture at this quality. */
    val startSharing: (com.getqxchat.ui.state.ScreenPreset) -> Unit = {},
    /** Layout, panel, self view and picture in picture: what this screen shows. */
    val update: ((CallState) -> CallState) -> Unit = {},
    /** Host controls of a group call. */
    val setWaitingRoom: (Boolean) -> Unit = {},
    val admit: (com.getqxchat.ui.core.MemberId) -> Unit = {},
    val deny: (com.getqxchat.ui.core.MemberId) -> Unit = {},
    val remove: (com.getqxchat.ui.core.MemberId) -> Unit = {},
    val muteAll: () -> Unit = {},
    /** Opens the comparison of the contact's safety number, over the call. */
    val verify: () -> Unit = {},
)

/** What the call is drawn with: the person's or the group's own surface and picture, and ours. */
class CallLook(val sheet: Sheet, val picture: Picture? = null, val mine: Picture? = null)

object CallTags {
    const val More = "call-more"
    const val Security = "call-security"
    const val WithoutVideo = "call-without-video"
    const val Layer = "call-layer"
    fun face(name: String) = "call-face-$name"
}

object SelfViewTags {
    const val Tile = "self-view"
    const val Hide = "self-view-hide"
    const val Show = "self-view-show"
}

private val WindowWide = 840.dp

/** The end of a call closes by itself. */
private const val ENDED_SHOWN_MS = 8_000L

/** What stays on the screen above everything: the layer, or on a computer the call that arrives. Null: the call has the whole window. */
fun CallState.onTop(wide: Boolean): Boolean = inDock || inPip || wide && stage == CallStage.Incoming

/** The app, slid under the [call]'s layer when there is one ([onTop]). */
@Composable
fun UnderCall(call: (@Composable () -> Unit)?, colour: Color, modifier: Modifier = Modifier, app: @Composable () -> Unit) = Column(modifier.fillMaxSize().then(if (call != null) Modifier.background(colour) else Modifier)) {
    if (call != null) call()
    // The page keeps its round upper corners; the layer goes on around them.
    Box(Modifier.weight(1f).then(if (call != null) Modifier.clip(RoundedCornerShape(topStart = Round, topEnd = Round)).consumeWindowInsets(WindowInsets.statusBars) else Modifier)) { app() }
}

/** The whole call UI for [state]. */
@Composable
fun CallScreen(state: CallState, me: String, actions: CallActions, look: CallLook? = null) {
    val dark = MaterialTheme.isDark
    val own = look ?: remember(state.name, dark) { CallLook(chatSheet(state.name, null, null, dark)) }
    val sheet = own.sheet
    CompositionLocalProvider(LocalSheet provides sheet) {
        BoxWithConstraints {
            val wide = maxWidth >= WindowWide
            when {
                state.inDock || state.inPip -> Layer(state, me, actions, own, wide, maxWidth)
                wide && state.stage == CallStage.Incoming -> IncomingAbove(state, actions, own)
                else -> Box(Modifier.fillMaxSize().background(sheet.colour).safeDrawingPadding().testTag(Tags.CallScreen)) {
                    when (state.stage) {
                        CallStage.PreJoin -> PreJoinContent(state, me, actions, own, wide)
                        CallStage.Incoming -> Incoming(state, actions, own)
                        CallStage.Ended -> Ended(state, actions, own)
                        CallStage.Outgoing, CallStage.Waiting, CallStage.Active -> Running(state, me, actions, own)
                    }
                }
            }
        }
    }
}

// ---- the pieces ----

/** A round face: a call has people, and a group its rounded square. */
@Composable
private fun CallFace(name: String, look: CallLook, size: Dp, modifier: Modifier = Modifier, group: Boolean = false, picture: Picture? = look.picture) =
    Face(name, picture, size, modifier, group = group, ground = look.sheet.colour)

@Composable
private fun Title(text: String, sheet: Sheet, modifier: Modifier = Modifier, size: Int = 26) =
    Text(text, modifier.semantics { heading() }, style = familyType(size, 700, 1.2f), color = sheet.ink, textAlign = TextAlign.Center)

/** A wide button of the call: [ground] and [ink] say what it does. */
@Composable
private fun Wide(icon: ImageVector, text: String, ground: Color, ink: Color, tag: String, modifier: Modifier, height: Dp = 72.dp, onClick: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(36.dp)).background(ground).clickable(role = Role.Button, onClick = onClick).testTag(tag).heightIn(min = height).padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(24.dp), tint = ink)
    Text(text, Modifier.weight(1f, fill = false), style = familyType(17, 700, 1.2f), color = ink, textAlign = TextAlign.Center)
}

/** The microphone: hollow; cut, it is round and in full ink. */
@Composable
private fun MicToggle(state: CallState, actions: CallActions, sheet: Sheet, width: Dp, height: Dp) {
    val s = LocalStrings.current.calls
    Box(
        Modifier.size(width, height).clip(if (state.micOn) RoundedCornerShape(Round) else CircleShape).background(if (state.micOn) sheet.hollow else sheet.ink)
            .clickable(role = Role.Button, onClick = actions.toggleMic).testTag(Tags.MicToggle),
        contentAlignment = Alignment.Center,
    ) { Icon(if (state.micOn) QxIcons.Mic else QxIcons.MicOff, if (state.micOn) s.mute else s.unmute, Modifier.size(26.dp), tint = if (state.micOn) sheet.ink else sheet.colour) }
}

@Composable
private fun LeaveButton(label: String, width: Dp, height: Dp, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(width, height).clip(CircleShape).background(scheme.error).clickable(role = Role.Button, onClick = onClick).testTag(Tags.HangUp),
        contentAlignment = Alignment.Center,
    ) { Icon(QxIcons.CallEnd, label, Modifier.size(26.dp), tint = scheme.onError) }
}

/** An icon that lies on a hollow while it is on. */
@Composable
private fun Toggle(on: Boolean, icon: ImageVector, label: String, tag: String, sheet: Sheet, onClick: () -> Unit) =
    BarIcon(icon, label, tag, sheet, if (on) Modifier.background(sheet.hollow, RoundedCornerShape(16.dp)) else Modifier, onClick = onClick)

/** Camera, screen (on a computer), microphone, leave, more: in a row, or in a column on a phone lying down. */
@Composable
private fun Controls(state: CallState, actions: CallActions, sheet: Sheet, wide: Boolean, upright: Boolean, more: () -> Unit, modifier: Modifier) {
    val s = LocalStrings.current
    val c = s.calls
    val all: @Composable () -> Unit = {
        if (wide && state.stage == CallStage.Active && LocalPlatform.current.screenShare) Toggle(state.sharing, QxIcons.ScreenShare, if (state.sharing) c.stopSharing else c.shareScreen, ShareTags.Button, sheet, actions.toggleSharing)
        // The app sends no picture yet: only a video call, which says so to the other side, has the button.
        if (state.kind == CallKind.Video) Toggle(state.cameraOn, if (state.cameraOn) QxIcons.Videocam else QxIcons.VideocamOff, if (state.cameraOn) c.cameraOff else c.cameraOn, Tags.CameraToggle, sheet, actions.toggleCamera)
        if (upright) MicToggle(state, actions, sheet, 64.dp, 72.dp) else MicToggle(state, actions, sheet, 72.dp, 64.dp)
        // The 16 between them belong to the microphone.
        val leave = if (state.stage == CallStage.Active) s.ui.leave else c.cancel
        if (upright) LeaveButton(leave, 64.dp, 96.dp, actions.hangUp) else LeaveButton(leave, 96.dp, 64.dp, actions.hangUp)
        if (state.stage == CallStage.Active) BarIcon(QxIcons.MoreVert, c.more, CallTags.More, sheet, onClick = more)
    }
    if (upright) Column(modifier.testTag(Tags.CallToolbar), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) { all() }
    else Row(modifier.testTag(Tags.CallToolbar), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) { all() }
}

// ---- before the call ----

/** Before the first call only: who, how it travels, the microphone, one button. */
@Composable
fun PreJoinContent(state: CallState, me: String, actions: CallActions, look: CallLook? = null, wide: Boolean = false) {
    val s = LocalStrings.current
    val dark = MaterialTheme.isDark
    val own = look ?: remember(state.name, dark) { CallLook(chatSheet(state.name, null, null, dark)) }
    val sheet = own.sheet
    Column(Modifier.fillMaxSize().background(sheet.colour), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(8.dp)) { BarIcon(QxIcons.Back, s.calls.cancel, "", sheet, onClick = actions.close) }
        Column(
            Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, if (wide) Alignment.CenterVertically else Alignment.Top),
        ) {
            CallFace(state.name, own, 150.dp, group = state.groupCall)
            Title(state.name, sheet)
            Text(s.calls.kind(state.kind), style = familyType(16, 550), color = sheet.ink, textAlign = TextAlign.Center)
            Column(Modifier.fillMaxWidth().testTag(Tags.TransportGroup).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Without Tor switched on there is one route only; its line still says what the server sees.
                for (route in if (state.torAvailable) CallTransport.entries else listOf(CallTransport.Direct)) {
                    Route(
                        s.settings.transportName(route),
                        when {
                            route == CallTransport.Tor -> s.callPage.torLine
                            state.groupCall -> s.callPage.directLineGroup
                            else -> s.callPage.directLine(state.name)
                        },
                        state.transport == route, sheet,
                    ) { actions.setTransport(route) }
                }
            }
            SheetSwitch(s.callPage.microphone, state.micOn, sheet, Tags.MicToggle) { actions.toggleMic() }
            if (state.groupCall && state.ownRole != null) SheetSwitch(s.calls.waitingRoom, state.waitingRoom, sheet, "call-waiting-room", toggle = actions.setWaitingRoom)
            SheetButton(s.calls.callNow, sheet, QxIcons.Call, modifier = Modifier.testTag(Tags.CallNow), onClick = actions.place)
            Spacer(Modifier.size(12.dp))
        }
    }
    MicBlocked(state, actions)
}

/** One way a call can travel: its name, one line, a disc that fills. */
@Composable
private fun Route(name: String, line: String, on: Boolean, sheet: Sheet, choose: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.hollow)
            .selectable(on, touches, LocalIndication.current, role = Role.RadioButton, onClick = choose).ring(touches, sheet.ink, Round)
            .heightIn(min = 68.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = familyType(17, 700, 1.25f), color = sheet.ink)
            Text(line, style = familyType(15, 467, 1.35f), color = sheet.ink)
        }
        Box(Modifier.size(28.dp).then(if (on) Modifier.background(sheet.ink, CircleShape) else Modifier.border(2.5.dp, sheet.ink, CircleShape)), contentAlignment = Alignment.Center) {
            if (on) Icon(QxIcons.Check, null, Modifier.size(18.dp), tint = sheet.colour)
        }
    }
}

/** The system refuses the microphone: nothing was placed nor answered. */
@Composable
private fun MicBlocked(state: CallState, actions: CallActions) {
    if (!state.micRefused) return
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val sheet = surfaceSheet(scheme.surfaceContainerLow, scheme.onSurface, MaterialTheme.isDark)
    QxSheet(onDismiss = { actions.update { it.copy(micRefused = false) } }) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(s.callPage.micBlocked, Modifier.semantics { heading() }, style = familyType(22, 700, 1.2f), color = sheet.ink)
            Text(s.account.micDenied, style = familyType(16, 467, 1.4f), color = sheet.quiet)
            LocalPlatform.current.openAppSettings?.let { open -> SheetButton(s.account.openSettings, sheet, QxIcons.Mic, modifier = Modifier.testTag(Tags.OpenSettings), onClick = open) }
        }
    }
}

// ---- a call that arrives ----

/** How far the beat of a ringing call is: two pulses in 1.6 s, then rest; still when movement is reduced. */
@Composable
private fun beat(): () -> Float {
    if (reducedMotion()) return { 1f }
    val turn = rememberInfiniteTransition().animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes { durationMillis = 1_600; 0f at 0 using LinearEasing; 1f at 200; 0f at 320; 1f at 520; 0f at 720 }, RepeatMode.Restart),
    )
    return { turn.value }
}

/** The face of who calls, in its two rings. */
@Composable
private fun Ringing(state: CallState, look: CallLook, size: Dp) {
    val at = beat()
    val ink = look.sheet.ink
    Box(
        Modifier.size(size * 1.5f).drawBehind {
            val r = size.toPx() / 2
            drawCircle(ink, r * 1.15f, style = Stroke(r * .1f))
            // The second one opens with each pulse.
            drawCircle(ink.copy(alpha = at()), r * (1.2f + .28f * at()), style = Stroke(r * .05f))
        },
        contentAlignment = Alignment.Center,
    ) { CallFace(state.name, look, size, Modifier.scale(1f + .04f * at()), group = false) }
}

@Composable
private fun callsYou(state: CallState) = LocalStrings.current.callPage.let { if (state.kind == CallKind.Video) it.callsVideo(state.name) else it.calls(state.name) }

/** Refuse, answer; a video call can be answered without the camera. */
@Composable
private fun Answers(state: CallState, actions: CallActions, sheet: Sheet, line: Boolean, narrow: Boolean = false) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val video = state.kind == CallKind.Video
    val height = if (line) 56.dp else 72.dp
    val no: @Composable (Modifier) -> Unit = { Wide(QxIcons.CallEnd, s.calls.decline, scheme.error, scheme.onError, Tags.Decline, it, height, actions.hangUp) }
    val yes: @Composable (Modifier) -> Unit = { Wide(if (video) QxIcons.Videocam else QxIcons.Call, if (video) s.callPage.answerVideo else s.callPage.answer, sheet.ink, sheet.colour, Tags.Accept, it, height, actions.accept) }
    val quiet: @Composable (Modifier) -> Unit = { Wide(QxIcons.Call, s.callPage.withoutVideo, sheet.hollow, sheet.ink, CallTags.WithoutVideo, it, height) { actions.toggleCamera(); actions.accept() } }
    val large = LocalDensity.current.fontScale > 1.3f || narrow && video
    when {
        line -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { yes(Modifier); if (video) quiet(Modifier); no(Modifier) }
        large -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { yes(Modifier.fillMaxWidth()); if (video) quiet(Modifier.fillMaxWidth()); no(Modifier.fillMaxWidth()) }
        else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (video) yes(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { no(Modifier.weight(1f)); if (video) quiet(Modifier.weight(1f)) else yes(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Incoming(state: CallState, actions: CallActions, look: CallLook) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val words: @Composable () -> Unit = {
        Title(callsYou(state), sheet, Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
    }
    val narrow = maxWidth < 360.dp
    val face = minOf(maxHeight * .58f, maxWidth * .26f)
    if (maxHeight < 420.dp) {
        Row(Modifier.fillMaxSize().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Ringing(state, look, face)
            // The words scroll; the answers stay in sight.
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { words() }
                Answers(state, actions, sheet, line = false)
            }
        }
    } else {
        val face = minOf(maxWidth * .6f, maxHeight * (if (narrow) .2f else .32f), 300.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val room = maxHeight
                // The face in the middle of what is left, the words just above the answers.
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = room), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    Spacer(Modifier.size(0.dp))
                    Ringing(state, look, face)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { words() }
                }
            }
            Answers(state, actions, sheet, line = false, narrow = narrow)
        }
    }
    MicBlocked(state, actions)
}

/** On a computer: a sheet from the top edge that pushes the page. The focus stays where it was. */
@Composable
private fun IncomingAbove(state: CallState, actions: CallActions, look: CallLook) {
    val s = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().background(look.sheet.colour).statusBarsPadding().testTag(Tags.CallScreen).heightIn(min = 196.dp).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Ringing(state, look, 112.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(callsYou(state), Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive }, style = familyType(26, 700, 1.2f), color = look.sheet.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Answers(state, actions, look.sheet, line = true)
        }
    }
    MicBlocked(state, actions)
}

// ---- the call ----

/** One line, the most serious thing first: it never needs two. */
@Composable
private fun Trouble(state: CallState, actions: CallActions, sheet: Sheet) {
    val s = LocalStrings.current
    val extra = MaterialTheme.extraColors
    val keys = !state.group && state.contactKeyChanged
    val refused = !keys && (state.peerRefused || state.others.any { it.keyChanged })
    val text = when {
        keys -> if (state.contactCheckFailed) s.ui.checkFailedTitle(state.name) else s.ui.keyQuestionTitle(state.name)
        refused -> s.groupCall.mediaBlocked
        !state.group && state.weakConnection -> s.ui.slowConnection
        else -> return
    }
    val ground = if (keys || refused) extra.warning else sheet.hollow
    val ink = if (keys || refused) extra.onWarning else sheet.ink
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).widthIn(max = 720.dp).clip(RoundedCornerShape(24.dp)).background(ground)
            .then(if (keys) Modifier.clickable(role = Role.Button, onClick = actions.verify).testTag(Tags.CallKeyChanged) else Modifier)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(if (keys || refused) QxIcons.Warning else QxIcons.WeakSignal, null, Modifier.size(24.dp), tint = ink)
        Text(text, Modifier.weight(1f), style = familyType(15, 631, 1.3f), color = ink)
        if (keys) Text(s.ui.keyVerifyAgain, style = familyType(15, 700, 1.3f), color = ink)
    }
}

@Composable
private fun CallHeader(state: CallState, actions: CallActions, sheet: Sheet, wide: Boolean, security: () -> Unit) {
    val s = LocalStrings.current
    val extra = MaterialTheme.extraColors
    val waiting = state.stage == CallStage.Waiting
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // One who waits to be let in has no layer: the page stays.
        if (waiting) Spacer(Modifier.width(12.dp)) else BarIcon(QxIcons.Back, s.ui.backToChat, "call-back", sheet, onClick = actions.openChat)
        Column(Modifier.weight(1f)) {
            Text(state.name, Modifier.semantics { heading() }, style = familyType(19, 700, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (state.stage == CallStage.Active) callDuration(state.elapsedSec) else s.calls.kind(state.kind), style = familyType(15, 467).tabular(), color = sheet.ink)
        }
        if (wide && state.stage == CallStage.Active) {
            BarIcon(QxIcons.Chat, s.calls.chat, "chat", sheet, onClick = actions.openChat)
            Toggle(state.panel == CallPanel.People, QxIcons.Group, s.ui.people, Tags.PeoplePanel, sheet) { actions.update { it.copy(panel = if (it.panel == CallPanel.People) null else CallPanel.People) } }
        }
        val alarm = if (state.group) state.others.any { it.keyChanged } else state.peerTrust == Verification.KeyChanged || state.peerTrust == Verification.CheckFailed
        BarIcon(
            // No empty shield: a tick once verified, else the lock of the encryption.
            if (alarm) QxIcons.Warning else if (!state.group && state.peerTrust == Verification.Verified) QxIcons.Verified else QxIcons.Lock, s.callPage.security, CallTags.Security, if (alarm) sheet.copy(ink = extra.onWarning) else sheet,
            if (alarm) Modifier.background(extra.warning, CircleShape) else Modifier, onClick = security,
        )
    }
}

/** Ringing, waiting to be let in, or speaking: the same page, so nothing jumps when somebody answers. */
@Composable
private fun Running(state: CallState, me: String, actions: CallActions, look: CallLook) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val sheet = look.sheet
    val wide = maxWidth >= WindowWide
    val lying = maxHeight < 420.dp && maxWidth > maxHeight
    var security by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val active = state.stage == CallStage.Active
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            CallHeader(state, actions, sheet, wide) { security = true }
            if (active) Trouble(state, actions, sheet)
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        !active -> Alone(state, look, me)
                        state.sharing || state.presenter != null -> Shared(state, me, actions, look, wide)
                        else -> Faces(state, me, actions, look, wide)
                    }
                }
                if (wide && active && state.panel != null) {
                    Box(Modifier.width(380.dp).fillMaxHeight().padding(end = 16.dp).clip(RoundedCornerShape(24.dp)).background(sheet.hollow)) { PeoplePanel(state, me, actions, look) }
                }
            }
            if (!lying) Controls(state, actions, sheet, wide, upright = false, { more = true }, Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp))
        }
        if (lying) Controls(state, actions, sheet, wide, upright = true, { more = true }, Modifier.width(88.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
    }
    if (active && !wide && state.panel != null) QxSheet({ actions.update { it.copy(panel = null) } }, colour = sheet.colour) { PeoplePanel(state, me, actions, look) }
    if (more) More(state, actions, sheet, wide) { more = false }
    if (security) Security(state, actions, sheet) { security = false }
    if (state.shareSheet) ShareSheet(state, actions)
}

/** Nobody has answered yet, or the host has not. */
@Composable
private fun Alone(state: CallState, look: CallLook, me: String) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val face = minOf(maxWidth * .62f, maxHeight * .6f, 340.dp)
    if (maxHeight > 300.dp) Mine(state, me, look, 56.dp, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 20.dp))
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
        CallFace(state.name, look, face, group = state.groupCall)
        Text(
            if (state.stage == CallStage.Waiting) s.calls.waitingForHost else s.callPage.rings, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = familyType(18, 631), color = sheet.ink, textAlign = TextAlign.Center,
        )
    }
}

/** Our own face, with the crossed microphone beside "You". */
@Composable
private fun Mine(state: CallState, me: String, look: CallLook, size: Dp, modifier: Modifier) =
    Named(CallMember("", verified = true, micOn = state.micOn), look, size, modifier.clearAndSetSemantics { contentDescription = me }, LocalStrings.current.callPage.you, look.mine, me)

/** A face and its name: a ring and a heavier name for the one who speaks, never a colour alone. */
@Composable
private fun Named(m: CallMember, look: CallLook, size: Dp, modifier: Modifier = Modifier, label: String = m.name.ifEmpty { LocalStrings.current.groupCall.unnamed }, picture: Picture? = null, initials: String = label, width: Dp = size + 24.dp) {
    val s = LocalStrings.current
    val extra = MaterialTheme.extraColors
    val sheet = look.sheet
    Column(modifier.width(width).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (m.speaking) 14.dp else 8.dp)) {
        Box {
            Face(
                initials, picture, size,
                Modifier.testTag(CallTags.face(label)).then(if (m.speaking) Modifier.drawBehind { drawCircle(extra.success, this.size.width / 2 + 6.dp.toPx(), style = Stroke(6.dp.toPx())) } else Modifier),
                ground = faceGround(initials, sheet),
            )
            if (m.keyChanged) Box(Modifier.align(Alignment.BottomEnd).size(maxOf(24.dp, size * .28f)).background(sheet.colour, CircleShape).padding(2.dp).background(extra.warning, CircleShape), contentAlignment = Alignment.Center) {
                Icon(QxIcons.Warning, s.ui.keyChanged, Modifier.size(maxOf(14.dp, size * .16f)), tint = extra.onWarning)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (!m.micOn) Icon(QxIcons.MicOff, s.calls.peerMuted, Modifier.size(17.dp), tint = sheet.ink)
            if (m.weakConnection) Icon(QxIcons.WeakSignal, s.ui.slowConnection, Modifier.size(17.dp), tint = sheet.ink)
            Text(label, Modifier.weight(1f, fill = false), style = familyType(if (m.speaking || size > 150.dp) 16 else 14, if (m.speaking || size > 150.dp) 700 else 631, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The people of the call, each in the place the box gives ([facePlaces]). */
@Composable
private fun Faces(state: CallState, me: String, actions: CallActions, look: CallLook, wide: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val density = LocalDensity.current
    val others = if (state.group) state.others else listOf(CallMember(state.name, verified = state.peerTrust == Verification.Verified, keyChanged = state.peerRefused, micOn = state.peerPlays && !state.peerMuted))
    val mine = if (wide) 88.dp else if (maxWidth < 340.dp) 52.dp else 56.dp
    if (others.isEmpty()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
            Face(me, look.mine, 150.dp, ground = sheet.colour)
            Text(s.callPage.nobodyElse, style = familyType(18, 700), color = sheet.ink)
        }
        return@BoxWithConstraints
    }
    // The one who speaks comes first; nobody else moves. Silence keeps the last one there.
    var last by remember { mutableStateOf<Int?>(null) }
    val speaker = others.firstOrNull { it.speaking } ?: others.firstOrNull { it.peer != null && it.peer == last }
    LaunchedEffect(speaker?.peer) { last = speaker?.peer }
    val ordered = if (speaker == null) others else listOf(speaker) + (others - speaker)
    // In a group nothing may cover a face: with no large one, our own has a line above.
    val above = if (state.group && !wide && !state.selfViewHidden && (speaker == null || density.fontScale > 1.3f)) mine.value + 14 + 16 * density.fontScale else 0f
    val places = remember(maxWidth, maxHeight, ordered.size, speaker == null, density.fontScale, above, state.selfViewHidden) {
        facePlaces(10f, above, maxWidth.value - 10, maxHeight.value, ordered.size, speaker != null, density.fontScale, if (state.group && wide && !state.selfViewHidden) mine.value + 14 else 0f)
    }
    val hidden = ordered.size - places.size
    places.forEachIndexed { i, p ->
        val at = Modifier.offset(x = (p.x - p.name / 2).dp, y = (p.y - p.d / 2).dp)
        if (hidden > 0 && i == places.lastIndex) Box(
            at.width(p.name.dp), contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier.size(p.d.dp).clip(CircleShape).background(sheet.hollow).clickable(role = Role.Button, onClickLabel = s.ui.people) { actions.update { it.copy(panel = CallPanel.People) } },
                contentAlignment = Alignment.Center,
            ) { Text("+${hidden + 1}", style = familyType(20, 700).tabular(), color = sheet.ink) }
        } else Named(ordered[i], look, p.d.dp, at, picture = if (state.group) null else look.picture, width = p.name.dp)
    }
    if (!state.selfViewHidden) SelfTile(state, me, actions, look, mine, IntSize(constraints.maxWidth, constraints.maxHeight), wide)
}

private fun alignmentOf(c: SelfCorner): Alignment = when (c) {
    SelfCorner.TopStart -> Alignment.TopStart
    SelfCorner.TopEnd -> Alignment.TopEnd
    SelfCorner.BottomStart -> Alignment.BottomStart
    SelfCorner.BottomEnd -> Alignment.BottomEnd
}

/**
 * Our own face. Between two it is dragged to a corner, or moved by the accessibility actions; the corner is
 * kept for this device. In a group it keeps the corner where it covers nobody.
 */
@Composable
private fun SelfTile(state: CallState, me: String, actions: CallActions, look: CallLook, face: Dp, stage: IntSize, wide: Boolean) = Box(Modifier.fillMaxSize()) {
    val strings = LocalStrings.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val movable = !state.group
    val corner = if (movable) state.selfCorner else if (wide) SelfCorner.BottomEnd else SelfCorner.TopEnd
    var drag by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val move = if (!movable) Modifier.semantics { contentDescription = me } else Modifier
        .absoluteOffset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
        .onSizeChanged { size = it }
        .pointerInput(corner, stage) {
            detectDragGestures(
                onDragEnd = {
                    // Where the centre was dropped, from the stage's top left.
                    val top = corner == SelfCorner.TopStart || corner == SelfCorner.TopEnd
                    val left = (corner == SelfCorner.TopStart || corner == SelfCorner.BottomStart) != rtl
                    val x = (if (left) size.width / 2f else stage.width - size.width / 2f) + drag.x
                    val y = (if (top) size.height / 2f else stage.height - size.height / 2f) + drag.y
                    drag = Offset.Zero
                    val to = nearestCorner(x, y, stage.width.toFloat(), stage.height.toFloat(), rtl)
                    actions.update { it.copy(selfCorner = to) }
                },
                onDragCancel = { drag = Offset.Zero },
            ) { change, amount -> change.consume(); drag += amount }
        }
        .semantics {
            contentDescription = strings.callView.tile
            customActions = SelfCorner.entries.filter { it != corner }.map { c ->
                val top = c == SelfCorner.TopStart || c == SelfCorner.TopEnd
                val left = (c == SelfCorner.TopStart || c == SelfCorner.BottomStart) != rtl
                CustomAccessibilityAction(strings.callView.moveTo(top, left)) { actions.update { it.copy(selfCorner = c) }; true }
            }
        }
    Box(Modifier.align(alignmentOf(corner)).padding(horizontal = 8.dp, vertical = 8.dp).then(move).testTag(SelfViewTags.Tile)) {
        Named(CallMember("", verified = true, micOn = state.micOn), look, face, label = strings.callPage.you, picture = look.mine, initials = me)
    }
}

/** Somebody shares a screen: the stage, and the tab of who shares goes on into it. */
@Composable
private fun Shared(state: CallState, me: String, actions: CallActions, look: CallLook, wide: Boolean) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val presenter = state.presenter.takeIf { !state.sharing }
    val mine = CallMember("", verified = true, micOn = state.micOn)
    val others = if (state.group) state.others else listOf(CallMember(state.name, verified = true, micOn = !state.peerMuted))
    // Who shares is never the first, so that the tab clears the corner of the stage.
    val row = if (presenter == null) listOf(mine) + others else (others - presenter).toMutableList().apply { add(minOf(1, size), presenter) }
    val sharer = if (presenter == null) 0 else row.indexOf(presenter)
    val stage: @Composable (Modifier) -> Unit = { m ->
        Column(
            m.clip(RoundedCornerShape(28.dp)).background(sheet.hollow).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(QxIcons.ScreenShare, null, Modifier.size(44.dp), tint = sheet.ink)
            Title(if (presenter == null) s.callPage.youShare else s.groupCall.screenOf(presenter.name.ifEmpty { s.groupCall.unnamed }), sheet, size = 21)
            if (presenter == null) {
                // Honest: the capture runs, but no picture leaves the app yet.
                Text(s.groupCall.notSentYet, style = familyType(15, 467, 1.4f), color = sheet.quiet, textAlign = TextAlign.Center)
                Wide(QxIcons.ScreenShare, s.calls.stopSharing, sheet.ink, sheet.colour, ShareTags.Stop, Modifier, 56.dp, actions.toggleSharing)
            }
        }
    }
    val path = remember { Path() }
    val one: @Composable (Int, Modifier) -> Unit = { i, m ->
        if (row[i] === mine) Named(mine, look, 56.dp, m, s.callPage.you, look.mine, me, 80.dp) else Named(row[i], look, 56.dp, m, width = 80.dp, picture = if (state.group) null else look.picture)
    }
    if (wide) Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 16.dp, top = 10.dp)) {
        Column(Modifier.width(112.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 41.dp)) {
            for (i in row.indices) Box(Modifier.fillMaxWidth().then(if (i == sharer) Modifier.drawBehind { path.rewind(); path.runsIntoPage(0f, 0f, size.width, size.height, Round.toPx(), Hollow.toPx()); drawPath(path, sheet.hollow) } else Modifier).padding(vertical = 10.dp), contentAlignment = Alignment.Center) { one(i, Modifier) }
        }
        stage(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 10.dp)) {
        stage(Modifier.weight(1f).fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = if (sharer == 0) 41.dp else 0.dp)) {
            for (i in row.indices) Box(
                (if (i == sharer) Modifier.drawBehind { path.rewind(); path.moveTo(-Hollow.toPx(), 0f); path.tab(0f, size.width, size.height, Round.toPx(), Hollow.toPx()); path.close(); drawPath(path, sheet.hollow) } else Modifier).padding(top = 10.dp, bottom = 8.dp),
            ) { one(i, Modifier) }
        }
    }
}

/** What the bar has no room for. */
@Composable
private fun More(state: CallState, actions: CallActions, sheet: Sheet, wide: Boolean, close: () -> Unit) {
    val s = LocalStrings.current
    val c = s.calls
    QxSheet(onDismiss = close, colour = sheet.colour) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            if (!wide) {
                SheetLine(QxIcons.Chat, c.chat, sheet, "chat") { close(); actions.openChat() }
                SheetLine(QxIcons.Group, s.ui.people, sheet, Tags.PeoplePanel) { close(); actions.update { it.copy(panel = CallPanel.People) } }
                if (LocalPlatform.current.screenShare) SheetLine(QxIcons.ScreenShare, if (state.sharing) c.stopSharing else c.shareScreen, sheet, ShareTags.Button) { close(); actions.toggleSharing() }
            }
            if (state.selfViewHidden) SheetLine(QxIcons.Visibility, s.callView.show, sheet, SelfViewTags.Show) { close(); actions.update { it.copy(selfViewHidden = false) } }
            else SheetLine(QxIcons.VisibilityOff, s.ui.hideSelfView, sheet, SelfViewTags.Hide) { close(); actions.update { it.copy(selfViewHidden = true) } }
        }
    }
}

/** How the call is protected, and what the server sees of it. */
@Composable
private fun Security(state: CallState, actions: CallActions, sheet: Sheet, close: () -> Unit) {
    val s = LocalStrings.current
    val fact: @Composable (ImageVector, String) -> Unit = { icon, text ->
        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
            Text(text, style = familyType(17, 550, 1.35f), color = sheet.ink)
        }
    }
    QxSheet(onDismiss = close, colour = sheet.colour) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(s.callPage.security, Modifier.semantics { heading() }, style = familyType(22, 700, 1.2f), color = sheet.ink)
            val verified = if (state.group) s.ui.verifiedOf(state.others.count { it.verified }, state.others.size) else when (state.peerTrust) {
                Verification.Verified -> s.ui.verified
                Verification.Automatic -> s.ui.checkedAutomatically
                Verification.KeyChanged -> s.ui.keyChanged
                Verification.CheckFailed -> s.ui.checkFailed
            }
            val alarm = !state.group && (state.peerTrust == Verification.KeyChanged || state.peerTrust == Verification.CheckFailed)
            if (state.postQuantum) fact(if (alarm) QxIcons.Warning else QxIcons.Lock, s.calls.postQuantum + " · " + verified)
            Box(Modifier.testTag(Tags.IpNotice)) { if (state.serverSeesAddress) fact(QxIcons.Info, s.calls.serverSeesIp) else fact(QxIcons.Lock, s.calls.viaTor) }
            fact(QxIcons.Info, s.calls.dtxNotice)
            // The words said when the key changed: what goes on, and what waits.
            if (!state.group && state.contactKeyChanged) Text(s.ui.callKeyChanged(state.name), style = familyType(15, 467, 1.4f), color = sheet.quiet)
            if (!state.group) SheetButton(if (alarm) s.ui.keyVerifyAgain else s.ui.verifyName(state.name), sheet, QxIcons.Verified) { close(); actions.verify() }
        }
    }
}

/** Everyone in the call, with what the host may do. */
@Composable
private fun PeoplePanel(state: CallState, me: String, actions: CallActions, look: CallLook) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val host = state.host
    fun memberOf(m: CallMember): GroupMember? = state.members.firstOrNull { m.leaf != null && it.leaves.contains(m.leaf) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.ui.peopleCount(if (state.group) state.others.size + 1 else 2), Modifier.weight(1f).semantics { heading() }, style = familyType(20, 700, 1.2f), color = sheet.ink)
            BarIcon(QxIcons.Close, s.close, "", sheet) { actions.update { it.copy(panel = null) } }
        }
        if (host?.host == true) {
            if (host.waiting.isNotEmpty()) Text(s.calls.waiting, style = familyType(15, 550), color = sheet.ink)
            for (id in host.waiting) {
                val name = state.members.firstOrNull { it.id == id }?.name ?: id.raw.take(8)
                PersonRow(name, look) {}
                Joined(sheet, listOf(Half(s.calls.deny, "") { actions.deny(id) }, Half(s.calls.admit, "") { actions.admit(id) }), Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 8.dp), height = 48.dp)
            }
            if (state.others.isNotEmpty()) SheetLine(QxIcons.MicOff, s.calls.muteAll, sheet, "", onClick = actions.muteAll)
        }
        if (state.groupCall && host?.host == true) SheetSwitch(s.calls.waitingRoom, state.waitingRoom, sheet, "call-waiting-room", note = s.callPage.fromNextCall, toggle = actions.setWaitingRoom)
        PersonRow("$me (${s.callPage.you.lowercase()})", look, look.mine, me) { if (!state.micOn) Icon(QxIcons.MicOff, s.calls.peerMuted, Modifier.size(22.dp), tint = sheet.ink) }
        for (m in if (state.group) state.others else listOf(CallMember(state.name, verified = state.peerTrust == Verification.Verified, keyChanged = state.peerTrust == Verification.KeyChanged, micOn = !state.peerMuted))) {
            PersonRow(
                m.name.ifEmpty { s.groupCall.unnamed }, look, if (state.group) null else look.picture,
                note = if (m.keyChanged) s.ui.keyChanged else if (m.verified) s.ui.verified else null,
            ) {
                if (!m.micOn) Icon(QxIcons.MicOff, s.calls.peerMuted, Modifier.size(22.dp), tint = sheet.ink)
                if (host?.host == true && m.peer != null) memberOf(m)?.let { member -> BarIcon(QxIcons.Close, s.calls.remove + ", " + m.name, "", sheet) { actions.remove(member.id) } }
            }
        }
    }
}

@Composable
private fun PersonRow(name: String, look: CallLook, picture: Picture? = null, initials: String = name, note: String? = null, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp, horizontal = 0.dp).padding(end = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Face(initials, picture, 40.dp, ground = look.sheet.colour)
    Column(Modifier.weight(1f)) {
        Text(name, style = familyType(17, 631, 1.2f), color = look.sheet.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        note?.let { Text(it, style = familyType(14, 467), color = look.sheet.quiet) }
    }
    end()
}

// ---- the layer ----

/** The call while something else is open: one coloured layer from the top edge. A touch goes back to the call. */
@Composable
private fun Layer(state: CallState, me: String, actions: CallActions, look: CallLook, wide: Boolean, width: Dp) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val large = LocalDensity.current.fontScale > 1.3f
    val back = { if (state.inPip) actions.update { it.copy(minimized = false) } else actions.undock() }
    val people = if (state.group) state.others else listOf(CallMember(state.name, verified = true))
    val most = if (width < 340.dp) 1 else 3
    val faces: @Composable () -> Unit = {
        Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            if (people.isEmpty()) Face(me, look.mine, 36.dp, ground = sheet.colour)
            people.take(most).forEachIndexed { i, m -> Face(m.name, if (state.group) null else look.picture, if (i == 0) 36.dp else 30.dp, Modifier.offset(x = (-6 * i).dp), ground = sheet.colour) }
            if (people.size > most) Text("+${people.size - most}", style = familyType(14, 700).tabular(), color = sheet.ink)
        }
    }
    val names: @Composable (Modifier) -> Unit = { m ->
        val time = if (state.stage == CallStage.Active) callDuration(state.elapsedSec) else s.callPage.rings
        val under = if (state.group && people.isEmpty()) s.callPage.nobodyElse else time
        if (wide) Row(m, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(state.name, Modifier.weight(1f, fill = false), style = familyType(16, 700, 1.2f), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(under, style = familyType(14, 550).tabular(), color = sheet.ink, maxLines = 1)
        } else Column(m) {
            Text(state.name, style = familyType(16, 700, 1.2f), color = sheet.ink, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
            Text(under, style = familyType(13, 550).tabular(), color = sheet.ink, maxLines = 1)
        }
    }
    val touch = Modifier.clip(RoundedCornerShape(Hollow)).clickable(role = Role.Button, onClick = back).semantics(mergeDescendants = true) { contentDescription = s.calls.inCallWith(state.name) }
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MicToggle(state, actions, sheet, 48.dp, if (wide) 40.dp else 48.dp)
            LeaveButton(s.calls.hangUp, 56.dp, if (wide) 40.dp else 48.dp, actions.hangUp)
        }
    }
    if (wide) {
        // The window's top line: the layer hangs from its edge, beside the rail.
        val path = remember { Path() }
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).statusBarsPadding().heightIn(min = 48.dp).padding(start = 88.dp)) {
            Row(
                Modifier.widthIn(max = 560.dp).drawBehind {
                    path.rewind(); path.moveTo(-Hollow.toPx(), 0f); path.tab(0f, size.width, size.height, Round.toPx(), Hollow.toPx()); path.close()
                    drawPath(path, sheet.colour)
                }.testTag(CallTags.Layer).padding(start = 14.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(12.dp)).then(touch), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { faces(); names(Modifier.weight(1f, fill = false)) }
                buttons()
            }
        }
        return
    }
    val ground = Modifier.fillMaxWidth().background(sheet.colour).statusBarsPadding().testTag(CallTags.Layer)
    if (large) Column(ground.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names(Modifier.fillMaxWidth().then(touch))
        Row(verticalAlignment = Alignment.CenterVertically) { faces(); Spacer(Modifier.weight(1f)); buttons() }
    } else Row(ground.heightIn(min = 56.dp).padding(start = 14.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).then(touch), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { faces(); names(Modifier.weight(1f)) }
        buttons()
    }
}

// ---- the end ----

/** The call is over: how long it lasted, and the way back. The core does not say why it ended. */
@Composable
private fun Ended(state: CallState, actions: CallActions, look: CallLook) {
    val s = LocalStrings.current
    val sheet = look.sheet
    val close by rememberUpdatedState(actions.close)
    LaunchedEffect(Unit) { delay(ENDED_SHOWN_MS); close() }
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            CallFace(state.name, look, 150.dp, Modifier.padding(bottom = 14.dp), group = state.groupCall)
            Title(s.callPage.ended, sheet, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 22)
            if (state.elapsedSec > 0) Text(callDuration(state.elapsedSec), style = familyType(16, 550).tabular(), color = sheet.ink)
        }
        SheetButton(s.ui.backToChat, sheet, QxIcons.Chat, modifier = Modifier.widthIn(max = 460.dp), onClick = actions.close)
    }
}
