@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.FamilyIcons
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.fullInk
import kotlin.math.abs

/** Who we are, for our own round picture. */
data class Me(val name: String, val picture: Picture? = null, val status: StatusKind? = null)

private fun Destination.outline(): ImageVector = when (this) {
    Destination.Chats -> FamilyIcons.Chats
    Destination.Channels -> FamilyIcons.Ker
    Destination.Calls -> FamilyIcons.Calls
    Destination.People -> FamilyIcons.People
    Destination.Settings -> FamilyIcons.Settings
}

private fun Destination.filled(): ImageVector = when (this) {
    Destination.Chats -> FamilyIcons.ChatsFill
    Destination.Channels -> FamilyIcons.KerFill
    Destination.Calls -> FamilyIcons.CallsFill
    Destination.People -> FamilyIcons.PeopleFill
    Destination.Settings -> FamilyIcons.SettingsFill
}

internal fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

/** Below this contrast between the page and the bar, a line draws the edge. */
private const val EDGE_BELOW = 1.14f

private val BarPlaces = listOf(Destination.Chats, Destination.Channels, Destination.Calls, Destination.Settings)

/** The place's name, with what is new there. */
@Composable
private fun placeName(d: Destination, unread: Int): String {
    val s = LocalStrings.current
    val name = s.ui.destination(d)
    return if (d == Destination.Chats && unread > 0) "$name, ${s.unread.newMessages(unread)}" else name
}

@Composable
internal fun keyboardFocus(touches: MutableInteractionSource): State<Boolean>? {
    val focused = touches.collectIsFocusedAsState()
    return focused.takeIf { LocalInputModeManager.current.inputMode == InputMode.Keyboard }
}

/**
 * A row of a list beside its page. The [chosen] one runs into that page and keeps the page's colour under the pointer
 * and the focus: no wash over it, a ring alone says where the keyboard is.
 */
@Composable
internal fun Modifier.rowClick(chosen: Boolean, ink: Color, label: String? = null, onClick: () -> Unit): Modifier {
    val touches = remember { MutableInteractionSource() }
    return clickable(touches, if (chosen) null else LocalIndication.current, onClickLabel = label, role = Role.Button, onClick = onClick)
        .then(if (chosen) Modifier.ring(touches, ink, Round) else Modifier)
}

/** The sizes of the bar at the text size [z]: the icon grows to 32, the label as far as its place allows ([fs], in dp). */
internal class BarSizes(z: Float, val fs: Float) {
    val icon = minOf(32f, 24f * z)
    val base = 6 + icon + 2 + fs
    val end = base + 10 * fs / 12
    val height = end + 4
}

/**
 * The phone's bar: the open place is a tab of the page itself ([ground]), which slides under the one
 * chosen. Drawn in one pass; nothing is composed again while it moves.
 */
@Composable
internal fun PhoneBar(destination: Destination, navigate: (Destination) -> Unit, ground: Color, unread: Int) {
    val scheme = MaterialTheme.colorScheme
    val s = LocalStrings.current.ui
    val density = LocalDensity.current
    val bar = scheme.surfaceContainerHigh
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(bar).windowInsetsPadding(WindowInsets.navigationBars).testTag(Tags.NavBar).clipToBounds(),
    ) {
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val cell = maxWidth.value / BarPlaces.size
        val closed = familyType(12, 550)
        val open = familyType(12, 631)
        val names = BarPlaces.map { s.destination(it) }
        val flat = Density(density.density, 1f)
        val (sizes, labels) = remember(names, cell, density, closed, open) {
            val widest = names.maxOf { measurer.measure(it, open.copy(fontSize = 100.sp), density = flat, softWrap = false).size.width } / density.density / 100
            val fs = minOf(12 * density.fontScale, (cell - 12) / widest)
            BarSizes(density.fontScale, fs) to names.map { n ->
                measurer.measure(n, closed.copy(fontSize = fs.sp), density = flat, softWrap = false) to measurer.measure(n, open.copy(fontSize = fs.sp), density = flat, softWrap = false)
            }
        }
        val count = remember(unread, open, density) {
            if (unread == 0) null else measurer.measure(if (unread > 99) "99+" else "$unread", open.copy(fontSize = minOf(16f, 12 * density.fontScale).sp, fontWeight = androidx.compose.ui.text.font.FontWeight(700)), density = flat, softWrap = false)
        }
        val outlines = BarPlaces.map { rememberVectorPainter(it.outline()) }
        val fills = BarPlaces.map { rememberVectorPainter(it.filled()) }
        val touches = remember { List(BarPlaces.size) { MutableInteractionSource() } }
        val pressed = touches.map { it.collectIsPressedAsState() }
        val index = BarPlaces.indexOf(destination)
        // Settings opened from elsewhere, or a place the bar does not hold: the tab stays where it was.
        val place = remember { Animatable(index.coerceAtLeast(0).toFloat()) }
        val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        LaunchedEffect(index) { if (index >= 0) place.animateTo(index.toFloat(), spec) }
        val sol = animateColorAsState(ground, MaterialTheme.motionScheme.defaultEffectsSpec())
        val path = remember { Path() }
        val onPlain = ground == scheme.surface
        val onColour = if (contrast(Color.White, ground) >= contrast(Color.Black, ground)) Color.White else Color.Black
        val openIcon = if (onPlain) scheme.primary else onColour
        val openLabel = if (onPlain) scheme.onSurface else onColour
        Row(
            Modifier.fillMaxWidth().height(sizes.height.dp).selectableGroup().drawBehind {
                val c = size.width / BarPlaces.size
                val at = place.value
                // The first tab runs off the left edge, the last off the right one.
                val a = edge(at, -20.dp.toPx(), c + 2.dp.toPx(), c)
                val b = edge(at, c - 2.dp.toPx(), 2 * c - 2.dp.toPx(), c).let { if (at > 2) it + (at - 2) * 22.dp.toPx() else it }
                path.rewind()
                path.moveTo(a - Hollow.toPx(), 0f)
                path.tab(a, b, sizes.end.dp.toPx(), Round.toPx(), Hollow.toPx())
                drawPath(path, sol.value)
                if (contrast(sol.value, bar) < EDGE_BELOW) {
                    path.rewind()
                    val y = 0.75.dp.toPx()
                    path.moveTo(-y, 0f)
                    path.tab(a, b, sizes.end.dp.toPx(), Round.toPx(), Hollow.toPx())
                    path.lineTo(size.width + y, 0f)
                    translate(0f, y) { drawPath(path, scheme.onSurface.copy(alpha = 0.26f), style = Stroke(2 * y)) }
                }
                for (i in BarPlaces.indices) {
                    val k = (1 - abs(at - i)).coerceIn(0f, 1f)
                    val x = c * (i + 0.5f)
                    val side = sizes.icon.dp.toPx()
                    scale(if (pressed[i].value) 0.92f else 1f, Offset(x, 6.dp.toPx() + side / 2)) {
                        translate(x - side / 2, 6.dp.toPx()) {
                            if (k < 1) icon(outlines[i], side, scheme.onSurfaceVariant, minOf(1f, 2 * (1 - k)))
                            if (k > 0) icon(fills[i], side, openIcon, k)
                        }
                    }
                    val (thin, bold) = labels[i]
                    label(thin, x, sizes.base.dp.toPx(), scheme.onSurfaceVariant, minOf(1f, 2 * (1 - k)))
                    label(bold, x, sizes.base.dp.toPx(), openLabel, (2 * k - 1).coerceAtLeast(0f))
                    if (i == 0 && count != null && k < 1) {
                        val u = side / 24
                        drawText(count, scheme.primary, Offset(x + 13 * u, 6.dp.toPx() + 14 * u - count.firstBaseline), 1 - k)
                    }
                }
            },
        ) {
            BarPlaces.forEachIndexed { i, d ->
                val name = placeName(d, if (i == index) 0 else unread)
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(i == index, touches[i], indication = null, role = Role.Tab) { navigate(d) }
                        .testTag(Tags.nav(d)).semantics { contentDescription = name },
                ) { Touched(touches[i], pressed[i], Modifier.matchParentSize()) }
            }
        }
    }
}

/** One edge of the tab at [at] places from the left: [first] at the first place, [second] at the next, then [step] apart. */
private fun edge(at: Float, first: Float, second: Float, step: Float): Float = if (at < 1) first + (second - first) * at else second + (at - 1) * step

/** What a place shows under a finger, a mouse or the keyboard's focus. */
@Composable
private fun Touched(touches: MutableInteractionSource, pressed: State<Boolean>, modifier: Modifier) {
    val hovered = touches.collectIsHoveredAsState()
    val focus = keyboardFocus(touches)
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        modifier.drawBehind {
            val alpha = if (pressed.value) 0.10f else if (hovered.value) 0.08f else 0f
            val inset = 4.dp.toPx()
            if (alpha > 0) {
                drawRoundRect(ink.copy(alpha = alpha), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
            }
            if (focus?.value == true) focusRing(ink)
        },
    )
}

private fun DrawScope.icon(painter: VectorPainter, side: Float, tint: Color, alpha: Float) {
    with(painter) { draw(Size(side, side), alpha, ColorFilter.tint(tint)) }
}

private fun DrawScope.label(text: TextLayoutResult, x: Float, base: Float, colour: Color, alpha: Float) {
    if (alpha > 0) drawText(text, colour, Offset(x - text.size.width / 2f, base - text.firstBaseline), alpha)
}

/** Below this height the rail's places have no words and stand closer. */
private val LowBelow = 560.dp

/** The computer's side: the new chat button, the places, our picture and the settings. */
@Composable
internal fun Rail(destination: Destination, navigate: (Destination) -> Unit, newChat: () -> Unit, me: Me, openMe: () -> Unit, unread: Int, modifier: Modifier = Modifier) = BoxWithConstraints(
    modifier.fillMaxHeight().width(RailWidth).testTag(Tags.NavRail),
) {
    val s = LocalStrings.current
    val low = maxHeight < LowBelow
    val step = if (low) 46.dp else 68.dp
    val ground = MaterialTheme.colorScheme.surfaceContainer
    Column(Modifier.fillMaxHeight().width(RailWidth), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(if (low) 12.dp else 20.dp))
        MainButton(FamilyIcons.NewChat, s.ui.newChat, newChat, Modifier.testTag(Tags.NewContact), 56.dp, RoundedCornerShape(18.dp), 24.dp)
        Spacer(Modifier.height(if (low) 12.dp else 36.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).selectableGroup(), horizontalAlignment = Alignment.CenterHorizontally) {
            for (d in Destination.entries) if (d != Destination.Settings) RailPlace(d, d == destination, unread, !low, step) { navigate(d) }
        }
        val status = me.status?.let { s.pile.status(it) }
        Box(
            Modifier.size(72.dp).clip(CircleShape).clickable(role = Role.Button, onClick = openMe).testTag(Tags.SettingsButton)
                .clearAndSetSemantics { contentDescription = listOfNotNull(s.pile.you, status).joinToString() },
            contentAlignment = Alignment.Center,
        ) { MyFace(me.name, me.picture, me.status, 48.dp, 20.dp, ground) }
        Spacer(Modifier.height(if (low) 8.dp else 20.dp))
        Box(Modifier.selectableGroup()) { RailPlace(Destination.Settings, destination == Destination.Settings, 0, !low, step) { navigate(Destination.Settings) } }
        Spacer(Modifier.height(if (low) 6.dp else 2.dp))
    }
}

internal val RailWidth = 88.dp

@Composable
private fun RailPlace(d: Destination, selected: Boolean, unread: Int, words: Boolean, step: Dp, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val touches = remember { MutableInteractionSource() }
    val pressed = touches.collectIsPressedAsState()
    val hovered = touches.collectIsHoveredAsState()
    val focus = keyboardFocus(touches)
    val name = placeName(d, if (selected) 0 else unread)
    val pill = animateColorAsState(if (selected) scheme.surfaceContainerHighest else scheme.surfaceContainerHighest.copy(alpha = 0f), MaterialTheme.motionScheme.defaultEffectsSpec())
    Column(
        Modifier.width(RailWidth).heightIn(min = step)
            .selectable(selected, touches, indication = null, role = Role.Tab, onClick = onClick)
            .testTag(Tags.nav(d)).semantics { contentDescription = name },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (words) Arrangement.Top else Arrangement.Center,
    ) {
        Box(
            Modifier.size(56.dp, 32.dp).drawBehind {
                val corner = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx())
                drawRoundRect(pill.value, cornerRadius = corner)
                val alpha = if (pressed.value) 0.10f else if (hovered.value) 0.08f else 0f
                if (alpha > 0) drawRoundRect(scheme.onSurface.copy(alpha = alpha), cornerRadius = corner)
                if (focus?.value == true) focusRing(scheme.onSurface, 16.dp)
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (selected) d.filled() else d.outline(), null, Modifier.size(24.dp), tint = if (selected) scheme.onSurface else scheme.onSurfaceVariant)
            if (d == Destination.Chats && unread > 0 && !selected) {
                Text(if (unread > 99) "99+" else "$unread", Modifier.align(Alignment.TopStart).offset(41.dp, 0.dp), color = scheme.primary, style = familyType(12, 700), maxLines = 1, softWrap = false)
            }
        }
        if (words) {
            FitText(LocalStrings.current.ui.destination(d), familyType(12, if (selected) 631 else 550).copy(color = if (selected) scheme.onSurface else scheme.onSurfaceVariant), Modifier.padding(top = 4.dp, start = 3.dp, end = 3.dp, bottom = 8.dp))
        }
    }
}

/** The one full button of a screen, with only an icon: white in the dark, black in the light. */
@Composable
internal fun MainButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier, size: Dp, shape: androidx.compose.ui.graphics.Shape, iconSize: Dp) {
    val ink = MaterialTheme.fullInk
    Box(
        modifier.size(size).clip(shape).background(ink).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.surface) }
}
