package com.getqxchat.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.WeightTokens

// The parts of a sheet: the big field, the big button, the cube alone.

internal val LocalPageScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** At or above this size the cube alone is drawn as on a computer. */
private val WideFrom = 840.dp
private val TallFrom = 560.dp

/**
 * One large field on a [ToneSheet], as wide as it, without a box. [secret] hides the text and offers to show it. [label] is
 * written over it when [labelled], and always read out; [problem] is read out too, and marks the field. [enter] is the
 * keyboard's action. [hint] makes it the round one of the lock screen, with those words while it is empty. [area]: a
 * text of several lines. [count] stands beside the label, [verdict] under the text. What is typed shrinks until it fits.
 */
@Composable
internal fun BigField(
    state: TextFieldState,
    label: String,
    tag: String,
    labelled: Boolean = true,
    help: String? = null,
    secret: Boolean = false,
    problem: String? = null,
    enabled: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    last: Boolean = true,
    enter: () -> Unit = {},
    prefix: String? = null,
    area: Boolean = false,
    count: String? = null,
    hint: String? = null,
    typed: TextUnit = LocalPile.current.run { if (hint != null) 20.sp else if (area) this.area else if (secret) dots else this.typed },
    high: Dp = LocalPile.current.run { if (area) areaHigh else if (help != null) field + helpHigh else field },
    share: Float = 1f,
    verdict: (@Composable () -> Unit)? = null,
) {
    val s = LocalStrings.current.arrival
    val sheet = currentSheet()
    val pile = LocalPile.current
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    var shown by remember { mutableStateOf(false) }
    var room by remember { mutableIntStateOf(0) }
    val full = sheetStyle(typed, if (area) WeightTokens.Emphasized else WeightTokens.Bold).copy(color = if (enabled) sheet.ink else sheet.quiet)
    val value = if (area) full else full.copy(fontSize = typed * fitting(state.text, hidden = secret && !shown, full, room))
    val options = KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = if (secret) KeyboardType.Password else keyboard,
        imeAction = if (area) ImeAction.Default else if (last) ImeAction.Done else ImeAction.Next,
    )
    // Enter goes on only from the last field; from another it goes to the next one.
    val action = if (last && !area) KeyboardActionHandler { enter() } else null
    val described = Modifier.fillMaxWidth().testTag(tag).semantics {
        contentDescription = label
        problem?.let { error(it) }
        count?.let { stateDescription = it }
    }
    val decorator: @Composable (@Composable () -> Unit) -> Unit = { inner ->
        val end = if (secret) 0.dp else pile.side
        Shared(
            if (hint != null) Modifier.padding(start = 27.dp).heightIn(min = pile.field)
            else Modifier.padding(start = pile.side, end = end, top = if (labelled) pile.above else 0.dp, bottom = if (verdict == null) pile.below else 0.dp).heightIn(min = high - pile.above - pile.below),
        ) {
            if (labelled) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(SpaceTokens.Medium)) {
                Text(label, Modifier.weight(1f), color = sheet.quiet, style = sheetStyle(pile.label, WeightTokens.Emphasized))
                count?.let { Text(it, color = sheet.ink, style = sheetStyle(pile.label)) }
            }
            Row(Modifier.grow(), verticalAlignment = if (area) Alignment.Top else Alignment.CenterVertically) {
                prefix?.let { Text(it, style = full, color = sheet.quiet) }
                Box(Modifier.weight(1f).onSizeChanged { room = it.width }, contentAlignment = Alignment.CenterStart) {
                    if (hint != null && state.text.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, color = sheet.quiet, style = sheetStyle(17.sp, WeightTokens.Emphasized))
                    inner()
                }
            }
            help?.let { Text(it, Modifier.padding(bottom = SpaceTokens.XSmall), color = sheet.quiet, style = sheetStyle(pile.help, WeightTokens.Emphasized)) }
            verdict?.invoke()
        }
    }
    val sight = LocalSight.current
    val seen = remember(sight) { Seen(sight) }
    LaunchedEffect(focused, seen) { if (focused) sight?.field = seen }
    FieldLine(
        Modifier.grow(share).seenBy(seen).fillMaxWidth()
            .background(if (hint != null || focused || problem != null) sheet.strong else sheet.soft, if (hint != null) RoundedCornerShape(34.dp) else RectangleShape),
    ) {
        if (secret) {
            BasicSecureTextField(
                state, if (shown) described else described.onlyDots(state), enabled = enabled, textStyle = value, keyboardOptions = options, onKeyboardAction = action,
                interactionSource = touches, cursorBrush = SolidColor(sheet.ink), decorator = { decorator(it) },
                textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            )
            IconButton(onClick = { shown = !shown }, modifier = Modifier.padding(end = pile.eyeEnd).size(pile.eye)) {
                Icon(
                    if (shown) QxIcons.VisibilityOff else QxIcons.Visibility, contentDescription = if (shown) s.hidePassword else s.showPassword, tint = sheet.ink,
                    modifier = Modifier.size(pile.eye * if (pile.shares) 0.66f else 0.5f),
                )
            }
        } else {
            BasicTextField(
                state, described, enabled = enabled, textStyle = value, keyboardOptions = options, onKeyboardAction = action,
                interactionSource = touches, cursorBrush = SolidColor(sheet.ink), decorator = { decorator(it) },
                lineLimits = if (area) TextFieldLineLimits.MultiLine() else TextFieldLineLimits.SingleLine,
            )
        }
    }
}

/** The field takes the width the button beside it leaves, and the whole height. */
@Composable
private fun FieldLine(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { parts, room ->
    val button = parts.getOrNull(1)?.measure(Constraints())
    val across = room.maxWidth - (button?.width ?: 0)
    val field = parts[0].measure(Constraints(minWidth = across, maxWidth = across, minHeight = room.minHeight))
    val high = maxOf(field.height, button?.height ?: 0)
    layout(room.maxWidth, high) {
        field.place(0, 0)
        button?.place(across, (high - button.height) / 2)
    }
}

/**
 * How much smaller [text] is written to fit [room], so that its first letter or dot is never cut.
 * under 0.3 (letters) or 0.15 (dots) it scrolls again, past some 100 dots on a phone; nobody reads smaller ones.
 */
@Composable
private fun fitting(text: CharSequence, hidden: Boolean, style: TextStyle, room: Int): Float {
    // No cache: what is typed may be a secret.
    val measurer = rememberTextMeasurer(cacheSize = 0)
    if (room == 0 || text.isEmpty()) return 1f
    val line = measurer.measure(if (hidden) "•".repeat(text.length) else text.toString(), style, softWrap = false, maxLines = 1).size.width
    // The letter just typed shows for a moment, wider than its dot; then the caret.
    val more = with(LocalDensity.current) { (if (hidden) style.fontSize.toPx() * 0.5f else 0f) + 3.dp.toPx() }
    val fit = room / (line + more)
    return if (fit >= 1f) 1f else (fit * 0.98f).coerceAtLeast(if (hidden) 0.15f else 0.3f)
}

/** The big button: the ink itself, hollow while off; it gives way under the finger. */
@Composable
internal fun BigButton(text: String, onClick: () -> Unit, tag: String, enabled: Boolean = true, busy: Boolean = false) {
    val sheet = currentSheet()
    val pile = LocalPile.current
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val ink = if (enabled) sheet.ground else sheet.quiet
    Row(
        Modifier.seenBy(LocalSight.current?.button).fillMaxWidth().scale(if (pressed && !reducedMotion()) (if (pile.shares) 0.97f else 0.955f) else 1f).focusLine(touches, sheet.ink, inside = (-7).dp, corner = 52.dp)
            .heightIn(min = pile.button).clip(RoundedCornerShape(52.dp))
            .background(if (enabled) sheet.ink else sheet.strong).clickable(touches, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
            .testTag(tag).padding(horizontal = 18.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CubeSpot(CubeLook.Loading, 30.dp, Modifier.testTag(Tags.Working))
        Text(text, color = ink, style = sheetStyle(pile.buttonText, line = 1.2f), textAlign = TextAlign.Center)
    }
}

/** The cube alone, while something loads. */
@Composable
internal fun LoadingCube(modifier: Modifier = Modifier) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val wide = maxWidth >= WideFrom && maxHeight >= TallFrom
    CubeSpot(CubeLook.Loading, if (wide) 520.dp else minOf(292.dp, maxWidth * 0.75f, maxHeight * 0.75f), modifier, alone = true)
}
