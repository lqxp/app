package com.getqxchat.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.MinTarget
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.WeightTokens

// The pile: a page is a coloured sheet that fills the window. The big field and the big button of
// ArrivalParts.kt take its colours wherever [LocalToneSheet] is given.

/** The colours of what stands on one coloured surface; all of them follow its [ground]. */
@Immutable
internal class ToneSheet(val ground: Color, val ink: Color, val strong: Color, val soft: Color, val quiet: Color, val alarm: Color)

/** The surfaces that exist, dark then light. Red is for errors only. */
internal enum class SheetTone(val dark: Color, val light: Color) {
    Blue(Color(0xFF1D4F90), Color(0xFFB7D7FF)),
    Green(Color(0xFF005E52), Color(0xFFA1E4D6)),
    Slate(Color(0xFF37474F), Color(0xFFC5D8E1)),
    Gold(Color(0xFF6C4800), Color(0xFFEDD0A0)),
    Olive(Color(0xFF405A10), Color(0xFFC7DDAC)),
    /** The sheet that is itself the main button of the welcome page. */
    Ink(Color.White, Color.Black),
    Red(Color(0xFF7A2B2B), Color(0xFFFFC3BE)),

    /** The lock's panel, and the wall behind it: the app's blue, never the account's. */
    Lock(Color(0xFF19304E), Color(0xFFD9E8FC)),
    Wall(Color(0xFF064A97), Color(0xFF99C0F6)),
}

internal val LocalToneSheet = compositionLocalOf<ToneSheet?> { null }

internal fun mix(over: Color, part: Float, under: Color) = Color(
    over.red * part + under.red * (1 - part), over.green * part + under.green * (1 - part), over.blue * part + under.blue * (1 - part),
)

internal fun sheet(ground: Color, dark: Boolean): ToneSheet {
    val ink = if (dark) Color.White else Color.Black
    val strong = if (dark) mix(Color.Black, 0.26f, ground) else mix(Color.White, 0.55f, ground)
    return ToneSheet(ground, ink, strong, mix(strong, 0.45f, ground), mix(ink, if (dark) 0.82f else 0.74f, ground), if (dark) ink else Color(0xFF8F0F12))
}

@Composable
internal fun darkTheme() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Gives [content] the colours of [tone]; from one to the other in 150 ms. */
@Composable
internal fun OnSheet(tone: SheetTone, content: @Composable (ToneSheet) -> Unit) {
    val dark = darkTheme()
    val ground by animateColorAsState(if (dark) tone.dark else tone.light, tween(150, easing = LinearEasing))
    val sheet = sheet(ground, dark)
    CompositionLocalProvider(LocalToneSheet provides sheet, LocalContentColor provides sheet.ink) { content(sheet) }
}

/** The colours around, or the theme's own where there is no sheet (the settings' keypad). */
@Composable
internal fun currentSheet(): ToneSheet = LocalToneSheet.current ?: MaterialTheme.colorScheme.run {
    ToneSheet(surfaceContainerLow, onSurface, surfaceContainerHighest, surfaceContainerHigh, onSurfaceVariant, error)
}

@Composable
internal fun sheetStyle(size: TextUnit, weight: Int = WeightTokens.Bold, line: Float = 1.3f): TextStyle = MaterialTheme.typography.bodyLarge.copy(
    fontSize = size, fontWeight = FontWeight(weight), lineHeight = line.em, letterSpacing = 0.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Text that keeps one line down to [least] of its size, then wraps there; its longest word always fits. */
@Composable
internal fun FitTitle(text: String, style: TextStyle, modifier: Modifier = Modifier, words: Modifier = Modifier, least: Float = 0.737f, color: Color = LocalContentColor.current) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val fit = remember(text, style, room, density) {
            fun wide(t: String, f: Float) = measurer.measure(t, style.copy(fontSize = style.fontSize * f), softWrap = false, maxLines = 1, density = density).size.width.coerceAtLeast(1)
            val line = room.toFloat() / wide(text, 1f)
            when {
                line >= 1f -> 1f
                line * 0.98f >= least -> line * 0.98f
                else -> {
                    val lines = measurer.measure(text, style.copy(fontSize = style.fontSize * least), constraints = Constraints(maxWidth = room), density = density).lineCount
                    val size = if (lines > 3) least * 0.89f else least
                    size * minOf(1f, room * 0.98f / text.split(' ').maxOf { wide(it, size) })
                }
            }
        }
        Text(text, words, color = color, style = style.copy(fontSize = style.fontSize * fit))
    }
}

/** A round "!" cut out of the ink, as large as the title beside it. */
@Composable
internal fun AlarmMark(ink: Color, ground: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val s = this.size.width
    drawCircle(ink, s * 0.46f)
    drawRoundRect(ground, Offset(s * 0.445f, s * 0.25f), Size(s * 0.11f, s * 0.3f), CornerRadius(s * 0.055f))
    drawCircle(ground, s * 0.065f, Offset(s / 2, s * 0.68f))
}

/** Sizes of a page of the pile: a phone's, or a computer's. */
@Immutable
internal data class PileSizes(
    val side: Dp, val title: TextUnit, val leastTitle: Float, val titleRoom: Dp, val mark: Dp,
    val field: Dp, val label: TextUnit, val typed: TextUnit, val dots: TextUnit,
    val button: Dp, val buttonText: TextUnit, val buttonMost: Dp, val buttonSide: Dp, val corner: Dp, val row: Dp, val rowText: TextUnit, val note: TextUnit, val rule: TextUnit,
    /** A field of several lines, and the line that helps under any field. */
    val area: TextUnit = 21.sp, val areaHigh: Dp = 164.dp, val help: TextUnit = 14.5.sp, val helpHigh: Dp = 32.dp,
    val above: Dp = 14.dp, val below: Dp = SpaceTokens.Small, val gap: Dp = 3.dp,
    val eye: Dp = MinTarget, val eyeEnd: Dp = SpaceTokens.Small,
    /** Computer: fields share the height that is left. */
    val shares: Boolean = false,
)

private val PhonePile = PileSizes(22.dp, 38.sp, 0.737f, 86.dp, 28.dp, 100.dp, 15.sp, 32.sp, 28.sp, 60.dp, 17.sp, 640.dp, 20.dp, 24.dp, 84.dp, 22.sp, 18.sp, 15.5.sp)
private val WidePile = PileSizes(60.dp, 72.sp, 0.611f, 160.dp, 52.dp, 126.dp, 20.sp, 46.sp, 40.sp, 96.dp, 28.sp, 1040.dp, 60.dp, 28.dp, 72.dp, 28.sp, 22.sp, 20.sp)
private val WideArrival = WidePile.copy(
    mark = 62.dp, field = 110.dp, label = 24.sp, typed = 62.sp, dots = 54.sp, button = 104.dp, buttonText = 31.sp, note = 24.sp, rule = 23.sp,
    area = 41.sp, areaHigh = 164.dp, help = 20.sp, helpHigh = 22.dp, above = 22.dp, below = 14.dp, gap = 4.dp, eye = 72.dp, eyeEnd = 28.dp, shares = true,
)

/** The sizes of the arrival's pages; those of a new vault are a little smaller on a computer. */
internal enum class PileKind(val phone: PileSizes, val wide: PileSizes) {
    Vault(PhonePile, WidePile),
    Plain(PhonePile, WideArrival),
    /** Three words, or a login over 24 of them. */
    Short(PhonePile.copy(field = 84.dp, typed = 26.sp, area = 20.sp, areaHigh = 206.dp), WideArrival.copy(typed = 42.sp, area = 32.sp, areaHigh = 206.dp)),
    /** The panel beside or under a picture. */
    Photo(PhonePile, WideArrival.copy(side = 40.dp, title = 56.sp, titleRoom = 184.dp, button = 96.dp, buttonText = 26.sp, buttonSide = 36.dp)),
}

internal val LocalPile = compositionLocalOf { PhonePile }

/** What a part takes of the room its column has left. */
private class Grow(val share: Float) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = this@Grow
}

internal fun Modifier.grow(share: Float = 1f) = then(Grow(share))

/** One under the other. What is left of the least height goes to the parts that [grow]; more text only makes it higher. */
@Composable
internal fun Shared(modifier: Modifier = Modifier, gap: Dp = 0.dp, content: @Composable () -> Unit) = Layout(content, modifier) { parts, room ->
    val line = Constraints(maxWidth = room.maxWidth)
    val shares = parts.map { (it.parentData as? Grow)?.share ?: 0f }
    val fixed = parts.mapIndexed { i, part -> if (shares[i] == 0f) part.measure(line) else null }
    val gaps = gap.roundToPx() * (parts.size - 1)
    val left = (room.minHeight - gaps - fixed.sumOf { it?.height ?: 0 }).coerceAtLeast(0)
    val all = parts.mapIndexed { i, part -> fixed[i] ?: part.measure(line.copy(minHeight = (left * shares[i] / shares.sum()).toInt())) }
    layout(room.maxWidth, maxOf(room.minHeight, all.sumOf { it.height } + gaps)) {
        var y = 0
        for (part in all) {
            part.place(0, y)
            y += part.height + gap.roundToPx()
        }
    }
}

/** The way the pages are turned: true towards the next one. */
private val LocalForward = compositionLocalOf { true }

private class Turn(var page: Any?, var forward: Boolean = true)

private val PageSpring = spring(1f, 170f, IntOffset.VisibilityThreshold)

/** Shows [page]; the next sheet rises over the last one, and goes back down the same way. [place] tells which is on top. */
@Composable
internal fun <T> PilePages(page: T, place: (T) -> Int, content: @Composable (T) -> Unit) {
    val parent = LocalPageShown.current
    val turn = remember { Turn(page) }
    if (turn.page != page) {
        @Suppress("UNCHECKED_CAST")
        turn.forward = place(page) > place(turn.page as T)
        turn.page = page
    }
    AnimatedContent(
        page, Modifier.fillMaxSize(),
        transitionSpec = {
            // The page below stays until the sheet has landed on it.
            (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished).apply { targetContentZIndex = place(targetState).toFloat() }
        },
    ) { p ->
        CompositionLocalProvider(
            LocalPageShown provides (parent && transition.targetState == EnterExitState.Visible),
            LocalPageScope provides this,
            LocalForward provides turn.forward,
        ) { content(p) }
    }
}

/** The sheet of a page: it comes from the foot of a phone, from the right of a computer. */
@Composable
internal fun Modifier.sliding(wide: Boolean): Modifier {
    val scope = LocalPageScope.current ?: return this
    if (reducedMotion()) return staying()
    // The sheet on top moves; the one under it waits where it is.
    return with(scope) {
        if (LocalForward.current) {
            this@sliding.animateEnterExit(if (wide) slideInHorizontally(PageSpring) { it } else slideInVertically(PageSpring) { it }, ExitTransition.None)
        } else {
            this@sliding.animateEnterExit(EnterTransition.None, if (wide) slideOutHorizontally(PageSpring) { it } else slideOutVertically(PageSpring) { it })
        }
    }
}

/** The strip above a sheet does not travel. */
@Composable
private fun Modifier.staying(): Modifier {
    val scope = LocalPageScope.current ?: return this
    val fade = tween<Float>(90, easing = LinearEasing)
    return with(scope) {
        if (LocalForward.current) this@staying.animateEnterExit(fadeIn(fade), ExitTransition.None) else this@staying.animateEnterExit(EnterTransition.None, fadeOut(fade))
    }
}

/** The window a page is drawn in, in its own measure. */
internal class PileRoom(val wide: Boolean, val across: Dp, val high: Dp, val safeTop: Dp, val foot: Dp, val typing: Boolean)

/** Gives a page its sizes; all of it scrolls when it does not fit. */
@Composable
internal fun PileFrame(kind: PileKind, content: @Composable BoxScope.(PileRoom) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
    val wide = maxWidth >= 900.dp && maxHeight >= 560.dp
    val density = LocalDensity.current
    val scale = if (wide) minOf(maxWidth / 1240.dp, maxHeight / 740.dp).coerceIn(if (kind == PileKind.Vault) 1f else 0.8f, 1.5f) else 1f
    val room = PileRoom(
        wide, maxWidth / scale, maxHeight / scale, WindowInsets.systemBars.asPaddingValues().calculateTopPadding(),
        maxOf(SpaceTokens.Medium, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()), WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp,
    )
    CompositionLocalProvider(
        LocalPile provides if (wide) kind.wide else kind.phone,
        LocalDensity provides Density(density.density * scale, density.fontScale),
    ) {
        val sight = remember { Sight() }
        val scroll = rememberScrollState()
        KeepInSight(sight, scroll, room.safeTop)
        CompositionLocalProvider(LocalSight provides sight) { Box(Modifier.fillMaxSize().verticalScroll(scroll)) { content(room) } }
    }
}

/** A sheet already answered: who, or as many dots as the password has characters. */
internal class Spine(val name: String = "", val login: String = "", val dots: Int = 0) {
    val tone get() = if (dots > 0) SheetTone.Slate else SheetTone.Green
}

/** The room the sheets under this one take: above it, or at the left of a computer. */
@Composable
private fun PileRoom.strip(spines: Int): Dp = rail + spine * spines

private val PileRoom.rail get() = if (wide) 132.dp else maxOf(92.dp, safeTop + 58.dp)

/** One answered sheet; it grows with the text. */
private val PileRoom.spine @Composable get() = if (wide) 72.dp else 24.dp + with(LocalDensity.current) { 28.sp.toDp() }

@Composable
private fun BoxScope.Strip(room: PileRoom, above: SheetTone, spines: List<Spine>) {
    val dark = darkTheme()
    val corner = LocalPile.current.corner
    val spine = room.spine
    Box(Modifier.matchParentSize().staying()) {
        fun Modifier.at(from: Dp, size: Dp) = if (room.wide) offset(x = from).width(size + corner).fillMaxHeight() else offset(y = from).fillMaxWidth().height(size + corner)
        Box(Modifier.at(0.dp, room.rail).background(if (dark) above.dark else above.light))
        spines.forEachIndexed { i, one ->
            OnSheet(one.tone) { sheet ->
                Box(Modifier.at(room.rail + spine * i, spine).over(sheet.ground, corner, room.wide)) {
                    if (room.wide) SpineUp(one, sheet, Modifier.align(Alignment.BottomStart).width(spine).padding(bottom = 44.dp)) else SpineAcross(one, sheet, Modifier.fillMaxWidth().height(spine))
                }
            }
        }
    }
}

@Composable
private fun SpineAcross(one: Spine, sheet: ToneSheet, modifier: Modifier) = Box(modifier.padding(horizontal = LocalPile.current.side), Alignment.CenterStart) {
    if (one.dots > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.6.dp)) { repeat(minOf(one.dots, MOST_DOTS)) { Box(Modifier.size(8.4.dp).background(sheet.ink, CircleShape)) } }
    } else {
        // The login leaves when both do not fit.
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically, maxLines = 1) {
            Text(one.name, color = sheet.ink, style = sheetStyle(19.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(one.login, Modifier.padding(start = SpaceTokens.Medium), color = sheet.quiet, style = sheetStyle(15.sp, WeightTokens.Emphasized), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Read upwards, as on the back of a book. */
@Composable
private fun SpineUp(one: Spine, sheet: ToneSheet, modifier: Modifier) = Box(modifier, Alignment.BottomCenter) {
    if (one.dots > 0) {
        Column(verticalArrangement = Arrangement.spacedBy(7.8.dp)) { repeat(minOf(one.dots, MOST_DOTS)) { Box(Modifier.size(11.2.dp).background(sheet.ink, CircleShape)) } }
    } else {
        Text(
            one.name, color = sheet.ink, style = sheetStyle(27.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.layout { text, _ ->
                val line = text.measure(Constraints(maxWidth = 400.dp.roundToPx()))
                layout(line.height, line.width) {
                    line.placeWithLayer((line.height - line.width) / 2, (line.width - line.height) / 2) { rotationZ = -90f }
                }
            },
        )
    }
}

private const val MOST_DOTS = 20

/** The arrow, and the logo that flies here from the page before: over the sheet. */
@Composable
private fun RailParts(room: PileRoom, back: (() -> Unit)?, enabled: Boolean) = CompositionLocalProvider(LocalContentColor provides if (darkTheme()) Color.White else Color.Black) {
    val name = LocalStrings.current.actionBack
    val wide = room.wide
    val arrow = @Composable { modifier: Modifier ->
        if (back != null) {
            IconButton(onClick = back, enabled = enabled, modifier = modifier.size(if (wide) 72.dp else MinTarget).testTag(Tags.PageBack).semantics { text = AnnotatedString(name) }) {
                Icon(QxIcons.Back, contentDescription = null, modifier = Modifier.size(if (wide) 40.dp else 24.dp), tint = LocalContentColor.current)
            }
        }
    }
    if (wide) {
        Column(Modifier.staying().width(room.rail).height(room.high).padding(top = 36.dp + room.safeTop, bottom = 26.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            CubeSpot(CubeLook.Logo, 76.dp)
            arrow(Modifier)
        }
    } else {
        Row(Modifier.staying().fillMaxWidth().height(room.rail), Arrangement.SpaceBetween, Alignment.Bottom) {
            arrow(Modifier.padding(start = 4.dp, bottom = 2.dp).align(Alignment.Bottom))
            CubeSpot(CubeLook.Logo, 42.dp, Modifier.padding(end = 17.dp, bottom = 11.dp))
        }
    }
}

/** The title, or what went wrong in its place. The mark stays by the first line, and both in the middle of their room. */
@Composable
private fun PageTitle(title: String, said: String?, sheet: ToneSheet, tag: String?, wide: Boolean, bare: Boolean) {
    val size = LocalPile.current
    val mark = with(LocalDensity.current) { size.mark.value.sp.toDp() }
    Box(Modifier.heightIn(min = size.titleRoom), Alignment.CenterStart) {
        Row(
            Modifier.seenBy(LocalSight.current?.title).fillMaxWidth().padding(start = size.side, end = if (!bare) size.side else if (wide) 170.dp else 72.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = if (said != null && !wide) Alignment.Top else Alignment.CenterVertically,
        ) {
            if (said != null) Icon(QxIcons.Error, null, Modifier.padding(top = if (wide) 0.dp else mark / 5).size(mark), sheet.alarm)
            FitTitle(
                said ?: title, sheetStyle(size.title * if (bare && !wide) 40f / 38f else 1f, line = 1.15f), Modifier.weight(1f),
                Modifier.semantics {
                    heading()
                    if (said != null) liveRegion = LiveRegionMode.Assertive
                }.then(if (tag != null) Modifier.testTag(tag) else Modifier),
                least = size.leastTitle, color = if (said != null) sheet.alarm else sheet.ink,
            )
        }
    }
}

/**
 * One page of the pile. [back] shows the sheets it lies on, [above] then [spines], with the arrow; without it the
 * title stands at the top. [said] turns the whole sheet red and takes the place of the title. [ways] and [others]: the
 * other ways out, sheets that wait below, or at the right of a computer. All of it scrolls when it does not fit.
 */
@Composable
internal fun PilePage(
    tone: SheetTone,
    title: String,
    said: String? = null,
    back: (() -> Unit)? = null,
    above: SheetTone = SheetTone.Blue,
    enabled: Boolean = true,
    titleTag: String? = null,
    ways: (@Composable ColumnScope.() -> Unit)? = null,
    kind: PileKind = PileKind.Vault,
    spines: List<Spine> = emptyList(),
    others: List<Way> = emptyList(),
    red: Boolean = said != null,
    content: @Composable () -> Unit,
) = PileFrame(kind) { room ->
    val size = LocalPile.current
    val wide = room.wide
    // A new vault keeps its rail on a computer; the arrival's pages without a way back have none.
    val bare = back == null && (!wide || kind != PileKind.Vault)
    val under = if (bare) 0.dp else room.strip(spines.size)
    if (!bare) Strip(room, if (back != null) above else tone, spines)
    LocalSight.current?.run {
        this.above = with(LocalDensity.current) { if (wide) 0 else under.roundToPx() }
        wrong = said != null
    }
    OnSheet(if (red) SheetTone.Red else tone) { sheet ->
        val corner = if (bare) 0.dp else size.corner
        val main: @Composable (Modifier) -> Unit = { modifier ->
            Shared(modifier.padding(top = if (bare && !wide) maxOf(38.dp, room.safeTop) else if (wide) room.safeTop else 0.dp)) {
                PageTitle(title, said, sheet, titleTag, wide, bare)
                content()
            }
        }
        val ground = Modifier.fillMaxWidth().then(if (spines.isEmpty()) Modifier.background(sheet.ground, corners(corner, wide)) else Modifier.over(sheet.ground, corner, wide))
        Box(Modifier.padding(start = if (wide) under else 0.dp, top = if (wide) 0.dp else under).sliding(wide).seenBy(LocalSight.current?.sheet)) {
            if (wide) {
                Row(ground.heightIn(min = room.high)) {
                    main(Modifier.weight(1f).heightIn(min = room.high).padding(bottom = SpaceTokens.XLarge))
                    ways?.let { WaitingSheet(Modifier.width(320.dp).height(room.high), wide = true, room.foot, sheet.ground, it) }
                    WaySheets(others, sheet.ground) { way, below, _ -> WaySheet(way, below, true, Modifier.width(WideWay).heightIn(min = room.high)) }
                }
            } else {
                Shared(ground.heightIn(min = room.high - under)) {
                    main(Modifier.grow().fillMaxWidth().padding(bottom = if (ways == null && others.isEmpty()) room.foot else SpaceTokens.Medium))
                    ways?.let { WaitingSheet(Modifier.fillMaxWidth(), wide = false, room.foot, sheet.ground, it) }
                    WaySheets(others, sheet.ground) { way, below, last ->
                        // The last one goes on under the bar of the system, not over a keyboard.
                        WaySheet(way, below, false, Modifier.fillMaxWidth().heightIn(min = if (!last) 60.dp else if (room.typing) 66.dp else 80.dp + room.foot))
                    }
                }
            }
        }
    }
    if (!bare) {
        RailParts(room, back, enabled)
    } else if (wide) {
        Box(Modifier.fillMaxWidth().padding(top = 44.dp, end = WideWay * others.size + 60.dp), Alignment.TopEnd) { CubeSpot(CubeLook.Logo, 76.dp) }
    } else {
        Box(Modifier.fillMaxWidth().padding(top = maxOf(38.dp, room.safeTop) + 22.dp, end = 17.dp), Alignment.TopEnd) { CubeSpot(CubeLook.Logo, 42.dp) }
    }
}

/** A page that is a picture: it fills what the pile leaves, and its panel never takes its colour. */
@Composable
internal fun PicturePage(
    title: String, said: String?, back: (() -> Unit)?, enabled: Boolean, spines: List<Spine>,
    picture: @Composable BoxScope.(PileRoom) -> Unit, buttons: @Composable () -> Unit,
) = PileFrame(PileKind.Photo) { room ->
    val size = LocalPile.current
    val wide = room.wide
    val under = room.strip(spines.size)
    Strip(room, SheetTone.Blue, spines)
    val panel: @Composable (Modifier) -> Unit = { modifier ->
        OnSheet(if (said != null) SheetTone.Red else SheetTone.Olive) { sheet ->
            Shared(modifier.over(sheet.ground, size.corner, wide)) {
                if (wide || said != null) Box(Modifier.grow()) { PageTitle(title, said, sheet, null, wide, bare = false) }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = size.buttonSide).padding(top = if (said == null) 22.dp else SpaceTokens.Medium, bottom = room.foot + if (wide) SpaceTokens.Small else 0.dp),
                    Arrangement.spacedBy(if (wide) 28.dp else 4.dp), Alignment.CenterHorizontally,
                ) { buttons() }
            }
        }
    }
    // On a phone the title is not written: the picture says it.
    val shown: @Composable (Modifier) -> Unit = { modifier ->
        OnSheet(SheetTone.Green) { sheet ->
            Box(modifier.over(sheet.ground, size.corner, wide).clip(corners(size.corner, wide)).semantics { if (!wide && said == null) { heading(); contentDescription = title } }) { picture(room) }
        }
    }
    if (wide) {
        Box(Modifier.padding(start = under).fillMaxWidth().sliding(true)) {
            shown(Modifier.matchParentSize().padding(end = PanelWide - size.corner))
            panel(Modifier.align(Alignment.TopEnd).width(PanelWide).heightIn(min = room.high))
        }
    } else {
        Shared(Modifier.padding(top = under).fillMaxWidth().sliding(false).heightIn(min = room.high - under), gap = -size.corner) {
            shown(Modifier.grow().fillMaxWidth().heightIn(min = 260.dp + size.corner))
            panel(Modifier.fillMaxWidth())
        }
    }
    RailParts(room, back, enabled)
}

private val PanelWide = 400.dp
private val WideWay = 236.dp

private fun corners(size: Dp, wide: Boolean) = if (wide) RoundedCornerShape(topStart = size, bottomStart = size) else RoundedCornerShape(topStart = size, topEnd = size)

/** Another way out of a page: the whole sheet is the button. */
internal class Way(val text: String, val tag: String, val tone: SheetTone = SheetTone.Slate, val icon: ImageVector? = null, val enabled: Boolean = true, val go: () -> Unit)

/** The waiting sheets, each with the ground its corners let through. */
@Composable
internal fun WaySheets(ways: List<Way>, ground: Color, one: @Composable (way: Way, below: Color, last: Boolean) -> Unit) {
    val dark = darkTheme()
    ways.forEachIndexed { i, way ->
        one(way, if (i == 0) ground else ways[i - 1].tone.run { if (dark) this.dark else light }, i == ways.lastIndex)
    }
}

/** [size] and [top] are the welcome page's own. */
@Composable
internal fun WaySheet(way: Way, below: Color, wide: Boolean, modifier: Modifier, size: TextUnit = if (wide) 32.sp else 18.sp, top: Dp = if (wide) 52.dp else 17.dp) = OnSheet(way.tone) { sheet ->
    val corner = LocalPile.current.corner
    val ink = if (way.tone != SheetTone.Ink) sheet.ink else if (darkTheme()) Color(0xFF0C0E11) else Color.White
    val touches = remember { MutableInteractionSource() }
    val words = @Composable { modifier: Modifier ->
        way.icon?.let { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(if (wide) 46.dp else 26.dp)) }
        FitTitle(way.text, sheetStyle(size, line = 1.15f), modifier.padding(top = if (way.icon != null && !wide) 2.dp else 0.dp), least = 1f, color = ink)
    }
    Box(
        modifier.background(below).over(sheet.ground, corner, wide, line = way.tone != SheetTone.Ink).clip(corners(corner, wide))
            .clickable(touches, LocalIndication.current, way.enabled, role = Role.Button, onClick = way.go).testTag(way.tag)
            .focusLine(touches, ink, inside = 10.dp, corner = corner),
    ) {
        if (wide) {
            Column(Modifier.padding(start = 34.dp, end = 22.dp, top = top, bottom = 22.dp), Arrangement.spacedBy(12.dp)) { words(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.padding(horizontal = 22.dp).padding(top = top, bottom = 17.dp), Arrangement.spacedBy(12.dp)) { words(Modifier.weight(1f)) }
        }
    }
}

/** A line around what the keyboard is on; [inside] its edge, or outside it below zero. */
@Composable
internal fun Modifier.focusLine(touches: InteractionSource, ink: Color, inside: Dp, corner: Dp): Modifier {
    val focused by touches.collectIsFocusedAsState()
    if (!focused || LocalInputModeManager.current.inputMode != InputMode.Keyboard) return this
    return drawWithContent {
        drawContent()
        val line = 4.dp.toPx()
        val from = inside.toPx() + line / 2
        drawRoundRect(ink, Offset(from, from), Size(size.width - 2 * from, size.height - 2 * from), CornerRadius((corner.toPx() - from).coerceAtLeast(0f)), Stroke(line))
    }
}

/** Another way out that is more than one button: a slate sheet over the edge of the one before, [below]. */
@Composable
internal fun WaitingSheet(modifier: Modifier, wide: Boolean, foot: Dp, below: Color, content: @Composable ColumnScope.() -> Unit) = OnSheet(SheetTone.Slate) { sheet ->
    Column(
        modifier.background(below).over(sheet.ground, LocalPile.current.corner, wide).padding(horizontal = 22.dp).padding(top = 17.dp, bottom = foot),
        content = content,
    )
}

/** A sheet over the one before, with one [line] along the edge that lies on it: the rest of the shape is out of the window. */
@Composable
private fun Modifier.over(ground: Color, corner: Dp, wide: Boolean, line: Boolean = true): Modifier {
    val ink = if (darkTheme()) mix(Color.White, 0.3f, Color.Black) else mix(Color.Black, 0.28f, ground)
    return drawWithContent {
        val far = corner.toPx() * 2
        val stroke = 1.5.dp.toPx()
        fun shape(color: Color, inset: Float, style: DrawStyle) = drawRoundRect(
            color, Offset(inset / 2, inset / 2), if (wide) Size(size.width + far, size.height - inset) else Size(size.width - inset, size.height + far), CornerRadius(corner.toPx()), style,
        )
        clipRect { shape(ground, 0f, Fill) }
        drawContent()
        if (line) clipRect(0f, 0f, if (wide) corner.toPx() else size.width, if (wide) size.height else corner.toPx()) { shape(ink, stroke, Stroke(stroke)) }
    }
}

/** A sentence of a page, as large as it matters. */
@Composable
internal fun SheetNote(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(horizontal = LocalPile.current.side).padding(top = SpaceTokens.XSmall, bottom = SpaceTokens.Large),
    color = currentSheet().ink, style = sheetStyle(LocalPile.current.note, 631),
)

/** The rule of the field above; a check once it is kept. */
@Composable
internal fun SheetRule(text: String, kept: Boolean = false) {
    val ink = currentSheet().run { if (kept) ink else quiet }
    Row(
        Modifier.padding(horizontal = LocalPile.current.side).padding(top = 14.dp).testTag(Tags.PageStatus),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (kept) Icon(QxIcons.Check, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        Text(text, color = ink, style = sheetStyle(LocalPile.current.rule, 631))
    }
}

/** The place of the one main button of a page. */
@Composable
internal fun SheetFoot(button: @Composable () -> Unit) {
    val size = LocalPile.current
    Box(Modifier.fillMaxWidth().padding(horizontal = size.buttonSide).padding(top = 28.dp, bottom = SpaceTokens.Medium), if (size.side > 22.dp) Alignment.TopStart else Alignment.TopCenter) {
        Box(Modifier.widthIn(max = size.buttonMost)) { button() }
    }
}

/** The fields of a page, one against the other; on a computer they share the height that is left. */
@Composable
internal fun SheetFields(content: @Composable () -> Unit) {
    val size = LocalPile.current
    Shared(if (size.shares) Modifier.grow() else Modifier, size.gap, content)
}

/** The one main button in the room a page has left, nearer the fields than the foot; [near] a line of text on a computer. */
@Composable
internal fun PageFoot(near: Boolean = false, button: @Composable () -> Unit) {
    val size = LocalPile.current
    if (size.shares) {
        Box(Modifier.fillMaxWidth().padding(horizontal = size.buttonSide).padding(top = if (near) 30.dp else 48.dp, bottom = SpaceTokens.XLarge)) { Box(Modifier.widthIn(max = size.buttonMost)) { button() } }
    } else {
        Layout(button, Modifier.grow().fillMaxWidth().padding(horizontal = size.buttonSide)) { parts, room ->
            val one = parts.single().measure(Constraints(maxWidth = minOf(room.maxWidth, size.buttonMost.roundToPx())))
            val air = SpaceTokens.Medium.roundToPx()
            val left = room.minHeight - one.height - air
            layout(room.maxWidth, maxOf(room.minHeight, one.height + air)) {
                one.place((room.maxWidth - one.width) / 2, air + (left * 0.62f).toInt().coerceIn(0, 35.dp.roundToPx()))
            }
        }
    }
}

/** The second choice of a panel, under its main button. */
@Composable
internal fun SheetLink(text: String, onClick: () -> Unit, tag: String, enabled: Boolean) {
    val sheet = currentSheet()
    val wide = LocalPile.current.shares
    val touches = remember { MutableInteractionSource() }
    Box(
        Modifier.heightIn(min = if (wide) 60.dp else MinTarget).clip(RoundedCornerShape(52.dp)).clickable(touches, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
            .testTag(tag).focusLine(touches, sheet.ink, inside = 0.dp, corner = 30.dp).padding(horizontal = SpaceTokens.XLarge),
        Alignment.Center,
    ) { Text(text, color = if (enabled) sheet.ink else sheet.quiet, style = sheetStyle(if (wide) 27.sp else 18.sp, line = 1.15f), textAlign = TextAlign.Center) }
}

/** One choice of a list as wide as the sheet: like a field, but it is the whole row that answers. */
@Composable
internal fun SheetChoice(text: String, icon: ImageVector, chosen: Boolean, help: String?, modifier: Modifier) {
    val sheet = currentSheet()
    val size = LocalPile.current
    Row(
        Modifier.fillMaxWidth().background(if (chosen) sheet.strong else sheet.soft).then(modifier).heightIn(min = size.row).padding(horizontal = size.side, vertical = SpaceTokens.Medium),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = sheet.ink, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Text(text, color = sheet.ink, style = sheetStyle(size.rowText, line = 1.2f), textAlign = TextAlign.Start)
            help?.let { Text(it, color = sheet.quiet, style = sheetStyle(size.label, 631)) }
        }
        if (chosen) Icon(QxIcons.Check, contentDescription = null, tint = sheet.ink, modifier = Modifier.size(28.dp)) else Box(Modifier.size(28.dp))
    }
}
