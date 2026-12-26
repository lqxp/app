@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.BubbleStyle
import com.getqxchat.ui.core.ChatWallpaper
import com.getqxchat.ui.core.ColorRole
import com.getqxchat.ui.core.MessageLayout
import com.getqxchat.ui.core.MotionLevel
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.core.ThemeJson
import com.getqxchat.ui.core.UiDensity
import com.getqxchat.ui.core.WallpaperPattern
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.pages
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.LocalChatStyle
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.mcu.Hct
import com.getqxchat.ui.theme.resolveTheme
import com.getqxchat.ui.theme.systemContrast
import com.getqxchat.ui.theme.tabular
import com.getqxchat.ui.theme.textOn
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Swatches offered for bubble colours and role overrides, besides "from the theme" and a hex code. */
private val PresetColours = listOf(0xFF2090EA, 0xFF5C6670, 0xFF10B981, 0xFFF43F5E, 0xFFF59E0B, 0xFF0F766E, 0xFF8A5A2B).map { it.toInt() }

/** What a colour is chosen for, in the sheet that asks for it. */
private sealed interface Paint {
    data object Seed : Paint
    data class Bubble(val own: Boolean) : Paint
    data class Role(val role: ColorRole) : Paint
}

/** The look of the app: each subject shows the chat opened last, which changes at once. */
@Composable
internal fun appearanceSubjects(state: SettingsState, actions: SettingsActions, around: SettingsAround): List<Subject> {
    val s = LocalStrings.current
    val p = s.pages
    val a = state.appearance
    fun set(next: Appearance) = actions.change(state.copy(appearance = next))
    val dark = MaterialTheme.isDark
    val shown: @Composable (Modifier) -> Unit = { ConversationSample(around, it.testTag(Tags.ThemePreview)) }
    var painting by remember { mutableStateOf<Paint?>(null) }
    painting?.let { PaintSheet(it, a, ::set) { painting = null } }
    return listOf(
        Subject("dark", if (a.theme == ThemeChoice.System) p.auto else if (dark) p.dark else p.light, Seed.Calm, sign = { Sign(if (dark) QxIcons.DarkMode else QxIcons.LightMode) }, shown = shown, more = {
            val contrast = a.contrast ?: systemContrast()
            SmallTitle(p.contrast)
            Choices(Contrast.entries, contrast, { when (it) { Contrast.Standard -> p.contrastNormal; Contrast.Medium -> p.contrastMedium; Contrast.High -> p.contrastHigh } }, { set(a.copy(contrast = it)) }, Modifier.testTag(Tags.ContrastGroup), columns = 3)
            Tick(p.black, a.amoled, { set(a.copy(amoled = it)) })
        }) { DarkOrLight(a.theme) { set(a.copy(theme = it)) } },
        Subject("colour", p.colour, Seed.Blue, sign = { ThreeColours() }, shown = shown, more = {
            SmallTitle(p.appColours)
            RoleColours(a) { painting = Paint.Role(it) }
            ThemeFile(a) { set(it) }
        }) {
            Accents(a, ::set) { painting = Paint.Seed }
            Corrected(a, ::set)
            Way(p.yourBubbles, QxIcons.Chat) { painting = Paint.Bubble(own = true) }
            Way(p.theirBubbles, QxIcons.Forum) { painting = Paint.Bubble(own = false) }
        },
        Subject("text", p.text, Seed.Notifications, sign = { PillMessage(around, mine = true) }, signLast = true, shown = shown) {
            Bar(Appearance.TextScales, a.textScale, { "$it %" }, { set(a.copy(textScale = it)) }, s.ui.textSize)
            // The app follows the system: said, not a button.
            Way(s.ui.languageName, QxIcons.Public)
            Says(s.ui.languageNote)
        },
        Subject("bubbles", p.bubbles, Seed.Red, sign = { PillMessage(around, mine = false) }, shown = shown, more = {
            SmallTitle(p.lists)
            Choices(UiDensity.entries, a.density, s.theme.densityName, { set(a.copy(density = it)) }, columns = 3)
            SmallTitle(p.motion)
            // The system's own setting first, then a choice that overrides it.
            Choices(listOf<MotionLevel?>(null) + MotionLevel.entries, a.motion, s.theme.motionName, { set(a.copy(motion = it)) }, Modifier.testTag(Tags.MotionGroup))
        }) {
            Choices(MessageLayout.entries, a.bubbles.layout, s.theme.layoutName, { set(a.copy(bubbles = a.bubbles.copy(layout = it))) }, Modifier.testTag(Tags.LayoutGroup))
            SmallTitle(p.corners)
            // One bar for the app's corners and the bubbles'.
            Bar(Appearance.ShapeScales, a.shapeScale, { "$it %" }, { set(a.copy(shapeScale = it, bubbles = a.bubbles.copy(radius = (20 * it / 100).coerceIn(BubbleStyle.Radii)))) }, p.corners)
        },
        Subject("background", p.background, Seed.Calm, sign = {
            ChatBackground(Modifier.size(120.dp, 60.dp).clip(RoundedCornerShape(Round)).background(MaterialTheme.colorScheme.surface)) {}
        }, signLast = true, height = 78.dp, shown = shown, more = if (a.wallpaper.none) null else ({ Veil(a.wallpaper) { set(a.copy(wallpaper = it)) } })) {
            Backgrounds(a.wallpaper, actions) { set(a.copy(wallpaper = it)) }
        },
    )
}

/** The two looks, each in its own colours, and the system's. */
@Composable
private fun DarkOrLight(theme: ThemeChoice, set: (ThemeChoice) -> Unit) {
    val p = LocalStrings.current.pages
    val sheet = sheetHere()
    Column(Modifier.selectableGroup().testTag(Tags.ThemeGroup), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (one in listOf(ThemeChoice.Dark, ThemeChoice.Light)) {
                val ground = if (one == ThemeChoice.Dark) Color.Black else Color.White
                val ink = if (one == ThemeChoice.Dark) Color.White else Color.Black
                val touches = remember { MutableInteractionSource() }
                Row(
                    Modifier.weight(1f).then(if (theme == one) Modifier.border(3.dp, sheet.ink, RoundedCornerShape(26.dp)) else Modifier).padding(6.dp).clip(RoundedCornerShape(Round)).background(ground)
                        .selectable(theme == one, touches, LocalIndication.current, role = Role.RadioButton) { set(one) }.ring(touches, ink, Round).heightIn(min = 60.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(if (one == ThemeChoice.Dark) QxIcons.DarkMode else QxIcons.LightMode, null, Modifier.size(26.dp), tint = ink)
                    Text(if (one == ThemeChoice.Dark) p.dark else p.light, color = ink, style = familyType(18, 700), softWrap = false)
                }
            }
        }
        val auto = theme == ThemeChoice.System
        val touches = remember { MutableInteractionSource() }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Hollow)).selectable(auto, touches, LocalIndication.current, role = Role.RadioButton) { set(ThemeChoice.System) }.ring(touches, sheet.ink, Hollow)
                .heightIn(min = 52.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(26.dp).border(2.5.dp, sheet.ink, CircleShape), contentAlignment = Alignment.Center) { if (auto) Box(Modifier.size(14.dp).background(sheet.ink, CircleShape)) }
            Text(p.auto, color = sheet.ink, style = familyType(17, 631))
        }
    }
}

/** Three of the colours on offer, one over the other. */
@Composable
internal fun ThreeColours() {
    val ground = sheetHere().colour
    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
        for (c in listOf(Accent.Blue, Accent.Emerald, Accent.Amber)) Box(Modifier.size(32.dp).background(ground, CircleShape).padding(2.dp).background(Color(c.seed), CircleShape))
    }
}

/** The app's colours, the phone's own where it has one, and any other. */
@Composable
private fun Accents(a: Appearance, set: (Appearance) -> Unit, any: () -> Unit) {
    val s = LocalStrings.current
    FlowRow(Modifier.fillMaxWidth().selectableGroup().testTag(Tags.AccentGroup), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (accent in Accent.entries) Disc(Color(accent.seed), s.ui.accentName(accent), a.seed == null && a.accent == accent) { set(a.copy(accent = accent, seed = null)) }
        Disc(a.seed?.let { Color(0xFF000000.toInt() or it) } ?: sheetHere().hollow, s.pages.ownColour, a.seed != null, QxIcons.Palette, Modifier.testTag(Tags.AnyColour)) {
            if (a.seed == null) set(a.copy(seed = (a.accent ?: Accent.Blue).seed.toInt()))
            any()
        }
    }
    if (LocalPlatform.current.wallpaperColors) Tick(s.pages.phoneColour, a.accent == null && a.seed == null, { on -> set(a.copy(accent = if (on) null else Accent.Blue, seed = null)) })
}

/** A colour to choose: a disc, with a ring when it is the one. */
@Composable
internal fun Disc(colour: Color, name: String, on: Boolean, icon: ImageVector? = null, modifier: Modifier = Modifier, choose: () -> Unit) {
    val sheet = sheetHere()
    val touches = remember { MutableInteractionSource() }
    val ink = Color(textOn(colour.toArgb()))
    Box(
        modifier.size(48.dp).clip(CircleShape).selectable(on, touches, LocalIndication.current, role = Role.RadioButton, onClick = choose).ring(touches, sheet.ink, 24.dp).semantics { contentDescription = name }
            .then(if (on) Modifier.border(3.dp, sheet.ink, CircleShape) else Modifier).padding(5.dp).background(colour, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (icon != null) Icon(icon, null, Modifier.size(22.dp), tint = ink) else if (on) Icon(QxIcons.Check, null, Modifier.size(20.dp), tint = ink) }
}

/** The six colours of the theme that may be set by hand. */
@Composable
private fun RoleColours(a: Appearance, pick: (ColorRole) -> Unit) {
    val t = LocalStrings.current.theme
    val scheme = MaterialTheme.colorScheme
    val sheet = sheetHere()
    for (role in ColorRole.entries) {
        val colour = when (role) {
            ColorRole.Primary -> scheme.primary; ColorRole.Secondary -> scheme.secondary; ColorRole.Tertiary -> scheme.tertiary
            ColorRole.Surface -> scheme.surface; ColorRole.OnSurface -> scheme.onSurface; ColorRole.Error -> scheme.error
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).background(colour, CircleShape).border(1.5.dp, sheet.quiet, CircleShape))
            Way(t.roleName(role), null, value = a.overrides[role]?.let(ThemeJson::hex)) { pick(role) }
        }
    }
}

/** A colour set by hand that text could not be read on was moved: said, with the way back. */
@Composable
private fun Corrected(a: Appearance, set: (Appearance) -> Unit) {
    val t = LocalStrings.current.theme
    // Only a colour set by hand is ever moved: without one there is nothing to work out.
    if (a.overrides.isEmpty() && a.bubbles.own == null && a.bubbles.other == null) return
    val contrast = a.contrast ?: systemContrast()
    val corrections = remember(a, contrast) { listOf(false, true).flatMap { dark -> resolveTheme(a, dark, contrast, null).corrections }.distinctBy { it.from } }
    if (corrections.isEmpty()) return
    SecurityBanner(
        Severity.Warning, QxIcons.Contrast,
        corrections.joinToString(" ") { c -> t.correctedRole(c.role?.let(t.roleName) ?: if (c.ownBubble) t.ownBubble else t.otherBubble, ThemeJson.hex(c.from), ThemeJson.hex(c.to)) },
        t.reset,
        {
            set(a.copy(
                overrides = a.overrides - corrections.mapNotNull { it.role }.toSet(),
                bubbles = a.bubbles.copy(
                    own = a.bubbles.own.takeIf { corrections.none { c -> c.role == null && c.ownBubble } },
                    other = a.bubbles.other.takeIf { corrections.none { c -> c.role == null && !c.ownBubble } },
                ),
            ))
        },
        Modifier.testTag(Tags.ContrastCorrected), title = t.corrected,
    )
}

/** Any colour: for the theme, for one side's bubbles, or for one role. */
@Composable
private fun PaintSheet(paint: Paint, a: Appearance, set: (Appearance) -> Unit, close: () -> Unit) {
    val s = LocalStrings.current
    val t = s.theme
    QxSheet(close, Modifier.testTag(Tags.PaintSheet)) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            val title = when (paint) { Paint.Seed -> s.pages.ownColour; is Paint.Bubble -> if (paint.own) s.pages.yourBubbles else s.pages.theirBubbles; is Paint.Role -> t.roleName(paint.role) }
            Text(title, Modifier.semantics { heading() }, style = familyType(22, 700))
            when (paint) {
                Paint.Seed -> SeedPicker(a.seed ?: (a.accent ?: Accent.Blue).seed.toInt()) { set(a.copy(seed = it)) }
                is Paint.Bubble -> ColourChoice(if (paint.own) a.bubbles.own else a.bubbles.other) { c -> set(a.copy(bubbles = if (paint.own) a.bubbles.copy(own = c) else a.bubbles.copy(other = c))) }
                is Paint.Role -> {
                    ColourChoice(a.overrides[paint.role]) { c -> set(a.copy(overrides = if (c == null) a.overrides - paint.role else a.overrides + (paint.role to c))) }
                    Note(t.roleColoursNote)
                }
            }
        }
    }
}

/** One message of the last chat on a waiting pill; nothing when there is none. */
@Composable
private fun PillMessage(around: SettingsAround, mine: Boolean) {
    val message = remember(around.last, mine) { sampleOf(around.last?.messages.orEmpty()).lastOrNull { it.fromMe == mine } } ?: return
    Box(Modifier.widthIn(max = 170.dp)) { OneMessage(message) }
}

@Composable
private fun Backgrounds(w: ChatWallpaper, actions: SettingsActions, set: (ChatWallpaper) -> Unit) {
    val s = LocalStrings.current
    val pick = LocalPlatform.current.pickImage
    val scope = rememberCoroutineScope()
    // The picture goes after the four patterns; -1 stands for it.
    val patterns = listOf<WallpaperPattern?>(null) + WallpaperPattern.entries
    Choices(patterns.indices.toList() + listOfNotNull((-1).takeIf { pick != null }), if (w.image) -1 else patterns.indexOf(w.pattern), { if (it < 0) s.pages.yourPhoto else s.theme.wallpaperName(patterns[it]) }, { i ->
        if (i >= 0) set(w.copy(pattern = patterns[i], image = false))
        else scope.launch {
            val bytes = pick?.invoke() ?: return@launch
            if (actions.wallpaperImage(bytes)) set(w.copy(pattern = null, image = true))
        }
    }, Modifier.testTag(Tags.WallpaperGroup))
    if (pick != null && w.image) Says(s.theme.pictureNote)
}

/** How dark and how blurred the background is. */
@Composable
private fun Veil(w: ChatWallpaper, set: (ChatWallpaper) -> Unit) {
    val p = LocalStrings.current.pages
    SmallTitle(p.dim)
    Bar(ChatWallpaper.Dims.step(10).toList(), w.dim - w.dim % 10, { "$it %" }, { set(w.copy(dim = it)) }, p.dim)
    SmallTitle(p.blur)
    Bar(ChatWallpaper.Blurs.step(4).toList(), w.blur - w.blur % 4, { if (it == 0) p.sharp else "$it" }, { set(w.copy(blur = it)) }, p.blur)
}

@Composable
private fun ThemeFile(a: Appearance, onImport: (Appearance) -> Unit) {
    val s = LocalStrings.current
    val t = s.theme
    val sheet = sheetHere()
    val clipboard = LocalClipboardManager.current
    var note by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetButton(s.pages.copy, sheet, full = false, modifier = Modifier.weight(1f).widthIn(min = 120.dp).testTag(Tags.CopyTheme)) { clipboard.setText(AnnotatedString(ThemeJson.encode(a))); note = t.copied }
        SheetButton(s.pages.paste, sheet, full = false, modifier = Modifier.weight(1f).widthIn(min = 120.dp).testTag(Tags.PasteTheme)) { importing = true }
    }
    note?.let { Says(it) }
    if (importing) QxSheet({ importing = false }) {
        var pasted by remember { mutableStateOf("") }
        var wrong by remember { mutableStateOf(false) }
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            Text(t.importTheme, Modifier.semantics { heading() }, style = familyType(22, 700))
            OutlinedTextField(
                value = pasted, onValueChange = { pasted = it.take(ThemeJson.MAX_BYTES); wrong = false }, label = { Text(t.importHint) }, minLines = 3, isError = wrong,
                supportingText = if (wrong) ({ Text(t.invalidTheme) }) else null, modifier = Modifier.fillMaxWidth().testTag(Tags.ImportTheme),
            )
            Button(
                onClick = {
                    try {
                        onImport(ThemeJson.decode(pasted, a))
                        note = t.applied
                        importing = false
                    } catch (_: ThemeJson.Invalid) {
                        wrong = true
                    }
                },
                enabled = pasted.isNotBlank(),
            ) { Text(t.apply) }
        }
    }
}

/** A slider's name and current value on one line, what it changes under them. */
@Composable
private fun SliderHeading(name: String, value: String, note: String) {
    Row(Modifier.fillMaxWidth().padding(top = SpaceTokens.Medium), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge.tabular(), color = MaterialTheme.colorScheme.primary)
    }
    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Hue and colourfulness sliders over HCT, with the hex code; tone stays where the seed puts it. */
@Composable
private fun SeedPicker(seed: Int, onChange: (Int) -> Unit) {
    val t = LocalStrings.current.theme
    val hct = remember(seed) { Hct.fromInt(seed) }
    Column(Modifier.padding(top = SpaceTokens.Medium).testTag(Tags.SeedPicker)) {
        val hue = hct.hue.roundToInt() % 360
        val vivid = (hct.chroma.coerceIn(0.0, 120.0) / 120 * 100).roundToInt()
        SliderHeading(t.hue, "$hue°", t.hueNote)
        Slider(
            value = hct.hue.toFloat(), valueRange = 0f..359f,
            modifier = Modifier.semantics { contentDescription = t.hue; stateDescription = "$hue°" },
            onValueChange = { onChange(Hct.from(it.toDouble(), hct.chroma.coerceAtLeast(24.0), 50.0).toInt()) },
        )
        SliderHeading(t.colourfulness, "$vivid %", t.colourfulnessNote)
        Slider(
            value = hct.chroma.toFloat().coerceIn(0f, 120f), valueRange = 0f..120f,
            modifier = Modifier.semantics { contentDescription = t.colourfulness; stateDescription = "$vivid %" },
            onValueChange = { onChange(Hct.from(hct.hue, it.toDouble(), 50.0).toInt()) },
        )
        HexField(seed, onChange)
    }
}

@Composable
private fun HexField(value: Int?, onChange: (Int) -> Unit) {
    val t = LocalStrings.current.theme
    var text by remember(value) { mutableStateOf(value?.let(ThemeJson::hex) ?: "") }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = v.take(7)
            ThemeJson.parseHex(text)?.let(onChange)
        },
        label = { Text(t.hexCode) },
        singleLine = true,
        isError = text.isNotEmpty() && ThemeJson.parseHex(text) == null,
        modifier = Modifier.widthIn(max = 200.dp),
    )
}

/** "From the theme", preset swatches and a hex code. */
@Composable
private fun ColourChoice(value: Int?, onChange: (Int?) -> Unit) {
    val t = LocalStrings.current.theme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
        FilterChip(selected = value == null, onClick = { onChange(null) }, label = { Text(t.fromTheme) })
        SwatchRow(PresetColours, value ?: 0, color = { Color(it) }, name = { ThemeJson.hex(it) }, onSelect = { onChange(it) })
    }
    if (value != null && value !in PresetColours) HexField(value) { onChange(it) }
}

/** The chat wallpaper of [LocalChatStyle] behind [content]: a pattern or the user's picture, dimmed and blurred. */
@Composable
fun ChatBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val style = LocalChatStyle.current
    val w = style.wallpaper
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        if (!w.none) {
            val blur = Modifier.blur(w.blur.dp)
            val image = style.wallpaperImage
            if (w.image && image != null) {
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(blur))
            } else {
                WallpaperPatternCanvas(w.pattern, scheme.outlineVariant.copy(alpha = 0.5f), Modifier.fillMaxSize().then(blur))
            }
            if (w.dim > 0) Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = w.dim / 100f)))
        }
        content()
    }
}

@Composable
private fun WallpaperPatternCanvas(pattern: WallpaperPattern?, ink: Color, modifier: Modifier) {
    Canvas(modifier) {
        val step = 24.dp.toPx()
        when (pattern) {
            WallpaperPattern.Dots -> {
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2
                    while (x < size.width) { drawCircle(ink, 2.dp.toPx(), Offset(x, y)); x += step }
                    y += step
                }
            }
            WallpaperPattern.Grid -> {
                var x = 0f
                while (x < size.width) { drawLine(ink, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()); x += step }
                var y = 0f
                while (y < size.height) { drawLine(ink, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += step }
            }
            WallpaperPattern.Waves -> {
                var y = step
                while (y < size.height + step) {
                    val path = Path().apply {
                        moveTo(0f, y)
                        var x = 0f
                        while (x < size.width) {
                            quadraticTo(x + step / 2, y - step / 3, x + step, y)
                            quadraticTo(x + step * 1.5f, y + step / 3, x + step * 2, y)
                            x += step * 2
                        }
                    }
                    drawPath(path, ink, style = Stroke(1.5.dp.toPx()))
                    y += step
                }
            }
            null -> {}
        }
    }
}
