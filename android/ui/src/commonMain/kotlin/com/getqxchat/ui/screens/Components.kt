@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.getqxchat.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ripple
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.remember
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.BottomSheetDefaults
import com.getqxchat.ui.core.Verification
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.MinTarget
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.textOn
import com.getqxchat.ui.theme.SizeTokens
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.extraColors

// Choices are never a list of radio buttons: each control keeps the
// one-of-N semantics (Role.RadioButton in a selectable group) with an M3
// Expressive look, and marks the choice by a check, not colour alone.

/**
 * The text is at least 1.5 times its size (system font scale and the app's text size): rows of
 * controls stack rather than cut their labels.
 */
// one threshold for every row; measure each row's labels (as ConnectedChoice does) if one still cuts.
@Composable
fun largeText(): Boolean = LocalDensity.current.fontScale >= 1.5f

/**
 * One line that shrinks to fit (down to 11 dp, whatever the font scale) rather than break a word or lose its end: pane
 * titles and navigation labels at large text. It keeps the full size whenever it fits.
 */
@Composable
fun FitText(text: String, style: TextStyle = LocalTextStyle.current, modifier: Modifier = Modifier) {
    BasicText(
        text, modifier, style.merge(color = style.color.takeOrElse { LocalContentColor.current }), maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = with(LocalDensity.current) { 11.dp.toSp() }, maxFontSize = style.fontSize.takeOrElse { 14.sp }),
    )
}

/** Text on as many lines as it needs, smaller (6 tenths at the least) rather than break a word in two: titles and rows at large text. */
@Composable
internal fun WholeWords(text: String, modifier: Modifier = Modifier, color: Color = LocalContentColor.current, style: TextStyle = LocalTextStyle.current, maxLines: Int = Int.MAX_VALUE) {
    val fit = remember(style.fontSize) { WordFit(style.fontSize) }
    val line = style.lineHeight.value / style.fontSize.value
    BasicText(text, modifier, style.merge(color = color, lineHeight = line.em), maxLines = maxLines, overflow = TextOverflow.Ellipsis, autoSize = fit)
}

private data class WordFit(val full: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        for (tenths in 20 downTo 13) {
            val size = full * (tenths / 20f)
            val laid = performLayout(constraints, text, size)
            if ((0 until laid.lineCount - 1).none { val at = laid.getLineEnd(it); at in 1 until text.length && text[at - 1].isLetterOrDigit() && text[at].isLetterOrDigit() }) return size
        }
        return full * 0.6f
    }
}

/** 2 to 5 short options: a connected button group; the chosen one turns round and shows a check. */
@Composable
fun <T> ConnectedChoice(
    values: List<T>,
    selected: T,
    name: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    icon: ((T) -> ImageVector?)? = null,
    enabled: Boolean = true,
) {
    // Large text (font scale 2.0, a long word in one language): when a label would not fit its
    // share of the row, the same buttons stack, full width, so no label is cut.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.labelLarge
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween
        val density = LocalDensity.current
        val room = with(density) { ((maxWidth - gap * (values.size - 1)) / values.size - SpaceTokens.Medium * 2 - 18.dp - SpaceTokens.XSmall).toPx() }
        val fits = values.all { measurer.measure(name(it), style, maxLines = 1).size.width <= room }
        val button: @Composable (Int, T, Modifier) -> Unit = { i, v, place ->
            val checked = v == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(v) },
                enabled = enabled,
                modifier = place.heightIn(min = MinTarget).semantics { role = Role.RadioButton },
                contentPadding = PaddingValues(horizontal = SpaceTokens.Medium),
                shapes = when {
                    !fits -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    i == values.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                val glyph = if (checked) QxIcons.Check else icon?.invoke(v)
                if (glyph != null) {
                    Icon(glyph, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(SpaceTokens.XSmall))
                }
                Text(name(v), maxLines = if (fits) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            }
        }
        if (fits) {
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                values.forEachIndexed { i, v -> button(i, v, Modifier.weight(1f)) }
            }
        } else {
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
                values.forEachIndexed { i, v -> button(i, v, Modifier.fillMaxWidth()) }
            }
        }
    }
}

/** Builds the rows of a [SegmentedGroup]; each row gets the shape of its place in the group. */
class SegmentedRows {
    internal val rows = mutableListOf<@Composable (ListItemShapes) -> Unit>()

    fun row(content: @Composable (ListItemShapes) -> Unit) {
        rows += content
    }
}

/** A segmented list: tiles 2 dp apart, the group's ends rounder, as in Android 16 Settings. */
@Composable
fun SegmentedGroup(modifier: Modifier = Modifier, header: String? = null, build: SegmentedRows.() -> Unit) {
    val rows = SegmentedRows().apply(build).rows
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SizeTokens.SegmentedGap)) {
        header?.let { GroupHeader(it) }
        rows.forEachIndexed { i, row -> row(ListItemDefaults.segmentedShapes(index = i, count = rows.size)) }
    }
}

@Composable
fun GroupHeader(text: String, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.titleSmallEmphasized,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = modifier.padding(start = SpaceTokens.XSmall, top = SpaceTokens.Large, bottom = SpaceTokens.Small),
)

@Composable
fun segmentedColors(inPane: Boolean = true) = ListItemDefaults.segmentedColors(
    containerColor = if (inPane) MaterialTheme.extraColors.cardIn else MaterialTheme.extraColors.card,
)

/** A row that opens something, or shows a fact when [onClick] is null. */
@Composable
fun LinkRow(
    shapes: ListItemShapes,
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null,
    iconTone: Tone? = null,
    trailing: String? = null,
    selected: Boolean = false,
    inPane: Boolean = true,
    chevron: Boolean = false,
    /** Drawn in place of [icon], as a person's avatar. */
    lead: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = segmentedColors(inPane)
    val leading: (@Composable () -> Unit)? = if (lead != null) {
        lead
    } else if (icon != null) {
        { if (iconTone != null) ToneIcon(icon, iconTone) else Icon(icon, contentDescription = null) }
    } else {
        null
    }
    val support: (@Composable () -> Unit)? = if (supporting != null) {
        { RowTitle(supporting) }
    } else {
        null
    }
    val end: (@Composable () -> Unit)? = if (trailing != null || chevron) {
        {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
                trailing?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
                if (chevron) Icon(QxIcons.ChevronRight, contentDescription = null)
            }
        }
    } else {
        null
    }
    // A fact is not a disabled row: it keeps full contrast and takes no click.
    if (onClick == null) {
        SegmentedListItem(
            shapes = shapes, modifier = modifier, colors = colors,
            leadingContent = leading, supportingContent = support, trailingContent = end,
        ) { RowTitle(title) }
    } else {
        SegmentedListItem(
            selected = selected, onClick = onClick, shapes = shapes, modifier = modifier, colors = colors,
            leadingContent = leading, supportingContent = support, trailingContent = end,
        ) { RowTitle(title) }
    }
}

/** A row's title or supporting line: two lines at most, then an ellipsis (the list item gives no more room at large text). */
@Composable
private fun RowTitle(title: String) = Text(title, maxLines = 3, overflow = TextOverflow.Ellipsis)

/**
 * The one selectable list row: a themed check box (many of N) or radio button (one of N) before the text,
 * 56 dp or more, 16 dp gutters, the whole row is the target. Every picker of the app uses it.
 */
@Composable
fun SelectRow(
    title: String,
    selected: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    multi: Boolean = false,
    index: Int = 0,
    count: Int = 1,
    inPane: Boolean = false,
) {
    // A clickable row, not a selected one: the control shows the state, the row does not fill.
    SegmentedListItem(
        onClick = { onChange(multi || !selected) },
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        modifier = modifier.heightIn(min = 56.dp).semantics { role = if (multi) Role.Checkbox else Role.RadioButton; toggleableState = ToggleableState(selected) },
        colors = segmentedColors(inPane),
        leadingContent = { if (multi) Checkbox(selected, null) else RadioButton(selected, null) },
        supportingContent = supporting?.let { { Text(it) } },
    ) { Text(title) }
}

/** On or off: a switch in a list row, the whole row toggles it. */
@Composable
fun SwitchRow(
    shapes: ListItemShapes,
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    inPane: Boolean = true,
    enabled: Boolean = true,
) {
    // A clickable row, not a checked one: a checked row would fill as if selected.
    SegmentedListItem(
        onClick = { onChange(!checked) },
        shapes = shapes,
        enabled = enabled,
        modifier = modifier.semantics { role = Role.Switch; toggleableState = ToggleableState(checked) },
        colors = segmentedColors(inPane),
        supportingContent = if (supporting != null) {
            { Text(supporting) }
        } else {
            null
        },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    ) { Text(title) }
}

/** The colour families of the round row icons (Android 16 Settings), never the meaning alone. */
enum class Tone { Primary, Secondary, Tertiary, Error, Success, Warning }

@Composable
fun ToneIcon(icon: ImageVector, tone: Tone, size: Dp = SizeTokens.AvatarM) {
    val scheme = MaterialTheme.colorScheme
    val extra = MaterialTheme.extraColors
    val (bg, fg) = when (tone) {
        Tone.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        Tone.Secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
        Tone.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        Tone.Error -> scheme.errorContainer to scheme.onErrorContainer
        Tone.Success -> extra.successContainer to extra.onSuccessContainer
        Tone.Warning -> extra.warningContainer to extra.onWarningContainer
    }
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(SizeTokens.IconS))
    }
}

/** Options that need a picture or a description: cards with a check badge and a 2 dp primary outline. */
@Composable
fun <T> ChoiceCards(
    values: List<T>,
    selected: T,
    name: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable ColumnScope.(T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
        for (v in values) {
            val chosen = v == selected
            val shape = RoundedCornerShape(CornerTokens.ExtraLarge)
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(MaterialTheme.extraColors.cardIn)
                    .then(if (chosen) Modifier.border(BorderStroke(2.dp, scheme.primary), shape) else Modifier)
                    .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(v) })
                    .padding(SpaceTokens.Large),
                verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name(v), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    if (chosen) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                            Icon(QxIcons.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                preview(v)
            }
        }
    }
}

/**
 * Colour swatches with radio semantics: the chosen one morphs from a
 * circle to a rounded square and shows a check.
 */
@Composable
fun <T> SwatchRow(
    values: List<T>,
    selected: T,
    color: (T) -> Color,
    name: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium), verticalAlignment = Alignment.CenterVertically) {
        for (v in values) {
            val chosen = v == selected
            val corner by animateDpAsState(if (chosen) CornerTokens.Large else MinTarget / 2, MaterialTheme.motionScheme.fastSpatialSpec())
            Box(
                Modifier
                    .size(MinTarget)
                    .clip(RoundedCornerShape(corner))
                    .background(color(v))
                    // A light swatch on a light surface (or dark on dark) still shows its edge.
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(corner))
                    .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(v) })
                    .semantics { contentDescription = name(v) },
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) Icon(QxIcons.Check, contentDescription = null, tint = Color(textOn(color(v).toArgb())))
            }
        }
    }
}

/** An ordered scale as a slider with stops; [label] names the value beside it. */
@Composable
fun <T> StopsSlider(stops: List<T>, value: T, label: (T) -> String, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    val index = stops.indexOf(value).coerceAtLeast(0)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
        Slider(
            value = index.toFloat(),
            onValueChange = { onChange(stops[it.toInt().coerceIn(0, stops.lastIndex)]) },
            steps = (stops.size - 2).coerceAtLeast(0),
            valueRange = 0f..stops.lastIndex.toFloat(),
            modifier = Modifier.weight(1f).semantics { stateDescription = label(value) },
        )
        Text(label(value), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
    }
}

/** [v] null: not verified by the user, and no key-log result is known. */
@Composable
fun verificationLabel(v: Verification?): String {
    val s = LocalStrings.current.ui
    return when (v) {
        Verification.Verified -> s.verified
        Verification.Automatic -> s.checkedAutomatically
        Verification.KeyChanged -> s.keyChanged
        Verification.CheckFailed -> s.checkFailed
        null -> s.notVerified
    }
}

/** The verification marks, the icons' shields as in the chat header; an outlined shield when nothing was checked. */
@Composable
fun VerificationMark(v: Verification?, modifier: Modifier = Modifier, withLabel: Boolean = true, size: Dp = 16.dp) {
    val extra = MaterialTheme.extraColors
    val label = verificationLabel(v)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall),
    ) {
        val tint = when (v) {
            Verification.Verified -> extra.success
            Verification.KeyChanged, Verification.CheckFailed -> extra.warning
            Verification.Automatic, null -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val icon = when (v) {
            Verification.Verified, Verification.Automatic -> QxIcons.Verified
            Verification.KeyChanged, Verification.CheckFailed -> QxIcons.Warning
            null -> QxIcons.Shield
        }
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
        if (withLabel) Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * How far right of the window's centre a sheet's centre goes: in a wide
 * window, to the centre of the content pane, so a sheet sits over the
 * conversation or the settings it belongs to, not over the chat list.
 */
val LocalSheetShift = compositionLocalOf { 0.dp }

/** As wide as the old client's verify sheet; the phone's full width below that. */
private val SheetMaxWidth = 640.dp

/** A menu in a wide window. */
internal val MenuWidth = 440.dp

/**
 * Every transient surface is this bottom sheet, on every width (no modal
 * dialogs): 28 dp top corners, a drag handle and a scrim; in a wide window
 * at most [SheetMaxWidth] wide, centred over the content pane. [secret]:
 * the content shows a password or a safety number, so its own window is
 * kept out of screenshots too.
 */
@Composable
fun QxSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, secret: Boolean = false, colour: Color = MaterialTheme.colorScheme.surfaceContainerLow, width: Dp = SheetMaxWidth, content: @Composable ColumnScope.() -> Unit) {
    val own = LocalIndication.current
    CompositionLocalProvider(LocalIndication provides handleFocus()) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            modifier = modifier.offset(x = LocalSheetShift.current),
            sheetMaxWidth = width,
            containerColor = colour,
            shape = RoundedCornerShape(topStart = Round, topEnd = Round),
            // On a person's colour the scheme's grey is too faint.
            dragHandle = { BottomSheetDefaults.DragHandle(color = if (colour == MaterialTheme.colorScheme.surfaceContainerLow) MaterialTheme.colorScheme.onSurfaceVariant else if (colour.luminance() > 0.18f) Color.Black else Color.White) },
            properties = if (secret) secretSheetProperties() else ModalBottomSheetProperties(),
            content = {
                val column = this
                CompositionLocalProvider(LocalIndication provides own) { column.content() }
            },
        )
    }
}

/**
 * What a sheet's handle shows when it has the focus or is pressed: the library draws the layer of its box, a
 * square behind the handle; this one is a circle. A sheet's content gets the usual layer back.
 */
internal fun handleFocus(): IndicationNodeFactory = ripple(bounded = false, radius = 24.dp)

/** A small tonal label, as "Encrypted · 5 of 7 verified" or "Slow connection". */
@Composable
fun StatusPill(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, container: Color = MaterialTheme.colorScheme.surfaceContainerHigh, content: Color = MaterialTheme.colorScheme.onSurface) {
    Surface(modifier, shape = CircleShape, color = container, contentColor = content) {
        Row(
            Modifier.padding(horizontal = SpaceTokens.Medium, vertical = SpaceTokens.XSmall),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall),
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Draws one emoji: reaction chips and quick reactions, animated Noto emoji ([AnimatedEmoji]). */
fun interface EmojiRenderer {
    @Composable
    fun Draw(emoji: String, size: Dp, modifier: Modifier)
}

val LocalEmojiRenderer = compositionLocalOf { EmojiRenderer { emoji, size, modifier -> AnimatedEmoji(emoji, size, modifier) } }
