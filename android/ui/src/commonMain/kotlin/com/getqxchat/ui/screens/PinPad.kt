@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.core.MAX_PIN
import com.getqxchat.ui.core.MIN_PIN
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.theme.LocalCalmMotion
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.WeightTokens

/** The digits typed so far, in memory only: never `rememberSaveable`, which would write them to disk. */
private class TypedPin {
    private val digits = ByteArray(MAX_PIN)
    var size by mutableIntStateOf(0)
        private set

    fun add(digit: Int) {
        if (size < MAX_PIN) digits[size++] = ('0'.code + digit).toByte()
    }

    fun removeLast() {
        if (size > 0) digits[--size] = 0
    }

    fun clear() {
        digits.fill(0)
        size = 0
    }

    fun take(): Secret = Secret.adopt(digits.copyOf(size)).also { clear() }
}

private val KeyRow = 84.dp
private val LeastKeyRow = 48.dp
private val DotsGap = 8.dp

/** The least height of the keypad under its dots. */
@Composable
internal fun leastPinPad(): Dp = dotsHeight() + DotsGap + LeastKeyRow * 4

@Composable
private fun dotsHeight(): Dp = with(LocalDensity.current) { (17.sp * 1.25f).toDp() }.coerceAtLeast(14.dp)

/** A secret sent from this screen was refused: what holds it gives way, 8 to the left and right, twice. */
internal class Refusal {
    /** Not the screen coming back with its old error. */
    var sent = false
    val shift = Animatable(0f)
}

private val Shake = keyframes<Float> {
    durationMillis = 320
    -8f at 50
    8f at 120
    -8f at 190
    8f at 255
    0f at 320
}

@Composable
internal fun rememberRefusal(enabled: Boolean, wrong: Boolean): Refusal {
    val refusal = remember { Refusal() }
    val haptics = LocalHapticFeedback.current
    val calm = LocalCalmMotion.current
    LaunchedEffect(enabled, wrong) {
        if (!refusal.sent || !enabled || !wrong) return@LaunchedEffect
        refusal.sent = false
        haptics.performHapticFeedback(HapticFeedbackType.Reject)
        if (!calm) refusal.shift.animateTo(0f, Shake)
    }
    return refusal
}

internal fun Modifier.shaken(refusal: Refusal) = graphicsLayer { translationX = refusal.shift.value.dp.toPx() }

/**
 * Large bare keys, and one dot per digit typed: six rings before any, whatever the PIN is. A screen reader
 * says how many are typed, never which. The key that confirms stays: a keypad that opened by itself would
 * tell how long the PIN is. Not [enabled] while the PIN is checked, with [mark] in that key; [wrong] when
 * the last one was refused. [refusal]: the panel around shakes in place of the dots. The rows shrink where
 * the height is counted.
 */
@Composable
fun PinPad(done: String, enabled: Boolean, wrong: Boolean = false, modifier: Modifier = Modifier, onDone: (Secret) -> Unit) =
    PinKeys(done, enabled, null, wrong, {}, { LoadingIndicator(Modifier.size(40.dp)) }, modifier, onDone)

@Composable
internal fun PinKeys(
    done: String, enabled: Boolean, refusal: Refusal?, wrong: Boolean = false, onType: () -> Unit = {}, mark: @Composable () -> Unit = {},
    modifier: Modifier = Modifier, onDone: (Secret) -> Unit,
) {
    val s = LocalStrings.current.unlock
    val pin = remember { TypedPin() }
    DisposableEffect(Unit) { onDispose { pin.clear() } }
    val own = rememberRefusal(enabled, wrong && refusal == null)
    val shaking = refusal ?: own
    val sheet = currentSheet()
    val dots = dotsHeight()

    @Composable
    fun RowScope.key(tag: String, on: Boolean, name: String?, press: () -> Unit, face: @Composable () -> Unit) = Box(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).clickable(enabled = on, role = Role.Button, onClick = press)
            .testTag(tag).then(if (name == null) Modifier else Modifier.semantics { contentDescription = name }),
        contentAlignment = Alignment.Center,
    ) { face() }

    @Composable
    fun RowScope.digit(n: Int) = key(Tags.pinKey(n), enabled, null, { pin.add(n); onType() }) {
        // As large as the row lets it be: the digits are the page.
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val size = with(LocalDensity.current) { minOf(38.sp.toDp(), maxHeight * 0.62f).toSp() }
            Text("$n", color = sheet.ink, style = sheetStyle(size, WeightTokens.Emphasized, 1.2f))
        }
    }

    Layout(
        modifier = modifier.fillMaxWidth().testTag(Tags.PinPad),
        content = {
            BoxWithConstraints(
                Modifier.height(dots).then(if (refusal == null) Modifier.shaken(own) else Modifier).testTag(Tags.PinDots).clearAndSetSemantics {
                    contentDescription = s.digitsTyped(pin.size)
                    liveRegion = LiveRegionMode.Polite
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                // Twelve fit in the narrowest window.
                val step = minOf(26.dp, (maxWidth - 24.dp) / MAX_PIN)
                repeat(maxOf(MIN_PIN, pin.size)) { i ->
                    val fill by animateFloatAsState(if (i < pin.size) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec())
                    Canvas(Modifier.padding(start = 9.dp + step * i).size(14.dp)) {
                        drawCircle(sheet.quiet, size.width / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()), alpha = 1 - fill)
                        drawCircle(sheet.ink, size.width / 2 * fill)
                    }
                }
            }
            for (row in listOf(1..3, 4..6, 7..9)) Row { for (n in row) digit(n) }
            Row {
                key(Tags.PinDelete, enabled && pin.size > 0, s.deleteDigit, pin::removeLast) {
                    Icon(QxIcons.Backspace, contentDescription = null, tint = if (enabled) sheet.ink else sheet.quiet, modifier = Modifier.size(32.dp))
                }
                digit(0)
                val ready = enabled && pin.size >= MIN_PIN
                key(Tags.PinDone, ready, done, { shaking.sent = true; onDone(pin.take()) }) {
                    Box(Modifier.fillMaxHeight(0.92f).heightIn(max = 70.dp).aspectRatio(1f, matchHeightConstraintsFirst = true).background(if (ready) sheet.ink else sheet.strong, CircleShape), contentAlignment = Alignment.Center) {
                        if (enabled) Icon(QxIcons.Check, contentDescription = null, tint = if (ready) sheet.ground else sheet.quiet, modifier = Modifier.size(32.dp)) else mark()
                    }
                }
            }
        },
    ) { parts, room ->
        val top = parts[0].measure(Constraints(maxWidth = room.maxWidth))
        val gap = DotsGap.roundToPx()
        val high = if (room.hasBoundedHeight) ((room.maxHeight - top.height - gap) / 4).coerceIn(LeastKeyRow.roundToPx(), KeyRow.roundToPx()) else KeyRow.roundToPx()
        val rows = parts.drop(1).map { it.measure(Constraints.fixed(room.maxWidth, high)) }
        layout(room.maxWidth, top.height + gap + high * 4) {
            top.place(0, 0)
            rows.forEachIndexed { i, row -> row.place(0, top.height + gap + high * i) }
        }
    }
}

/** A new PIN, typed twice. [onDone] owns both; [frame] draws the title over the keypad it is given, and is told of the second typing. */
@Composable
internal fun NewPin(
    onDone: (Secret, Secret) -> Unit,
    frame: @Composable (again: Boolean, pad: @Composable (enabled: Boolean, onType: () -> Unit) -> Unit) -> Unit,
) {
    var first by remember { mutableStateOf<Secret?>(null) }
    DisposableEffect(Unit) { onDispose { first?.close() } }
    val done = LocalStrings.current.actionContinue
    frame(first != null) { enabled, onType ->
        PinKeys(done, enabled, null, onType = onType) { typed ->
            when (val chosen = first) {
                null -> first = typed
                else -> {
                    first = null
                    onDone(chosen, typed)
                }
            }
        }
    }
}

/** The new PIN in a sheet of the settings. The rule and the last error are about the first typing; the second only repeats it. */
@Composable
fun NewPin(enabled: Boolean, problem: Problem?, onDone: (Secret, Secret) -> Unit) {
    val s = LocalStrings.current.unlock
    NewPin(onDone) { again, pad ->
        Heading(if (again) s.newPinAgain else s.newPin, if (again) null else s.pinRule, problem.takeIf { !again }, Modifier.testTag(Tags.NewPin))
        pad(enabled) {}
    }
}
