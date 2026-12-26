package com.getqxchat.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.decodeToImageBitmap
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.ChatTheme
import com.getqxchat.ui.core.ChatWallpaper
import com.getqxchat.ui.core.ColorRole
import com.getqxchat.ui.core.MessageLayout
import com.getqxchat.ui.core.UiDensity
import com.getqxchat.ui.theme.mcu.Hct
import com.getqxchat.ui.theme.mcu.contrastRatio
import com.getqxchat.ui.theme.mcu.schemeRoles

/** What the contrast guard changed: [role]'s colour moved from [from] to [to] to keep text readable. */
data class Correction(val role: ColorRole?, val from: Int, val to: Int, val ownBubble: Boolean = false)

/** How a conversation draws its messages and background. */
@Immutable
data class ChatStyle(
    val layout: MessageLayout = MessageLayout.Bubbles,
    val radius: Dp = CornerTokens.Bubble,
    val own: Color = Color.Unspecified,
    val onOwn: Color = Color.Unspecified,
    /** [own] was chosen by hand: it replaces the chat's colour in our messages. */
    val ownChosen: Boolean = false,
    val other: Color = Color.Unspecified,
    val onOther: Color = Color.Unspecified,
    val wallpaper: ChatWallpaper = ChatWallpaper(),
    val wallpaperImage: ImageBitmap? = null,
)

val LocalChatStyle = staticCompositionLocalOf { ChatStyle() }

/** Extra vertical space around rows and messages for the chosen density. */
val LocalDensityStep = staticCompositionLocalOf { 0.dp }

fun densityStep(d: UiDensity): Dp = when (d) {
    UiDensity.Compact -> (-4).dp
    UiDensity.Normal -> 0.dp
    UiDensity.Comfortable -> 6.dp
}

/** Reduced motion: things change at once. */
object QxReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/** The shape scale with every corner multiplied by [percent] / 100. */
fun shapes(percent: Int): Shapes {
    if (percent == 100) return QxShapes
    val f = percent / 100f
    fun r(d: Dp) = RoundedCornerShape(d * f)
    return Shapes(
        extraSmall = r(CornerTokens.ExtraSmall), small = r(CornerTokens.Small), medium = r(CornerTokens.Medium),
        large = r(CornerTokens.Large), extraLarge = r(CornerTokens.ExtraLarge), largeIncreased = r(CornerTokens.LargeIncreased),
        extraLargeIncreased = r(CornerTokens.ExtraLargeIncreased), extraExtraLarge = r(CornerTokens.ExtraExtraLarge),
    )
}

/** WCAG floor for text: 4.5:1, 7:1 at high contrast. */
fun textContrastFloor(contrast: Contrast): Double = if (contrast == Contrast.High) 7.0 else 4.5

/**
 * [colour] with its tone moved as little as needed (hue and chroma kept) so
 * that [against] reads on it, or on which it reads, at [min]:1.
 */
fun nearestPassing(colour: Int, against: Int, min: Double): Int {
    if (contrastRatio(colour, against) >= min) return colour
    val hct = Hct.fromInt(colour)
    for (step in 1..100) {
        for (tone in listOf(hct.tone - step, hct.tone + step)) {
            if (tone < 0.0 || tone > 100.0) continue
            val candidate = Hct.from(hct.hue, hct.chroma, tone).toInt()
            if (contrastRatio(candidate, against) >= min) return candidate
        }
    }
    return if (contrastRatio(0xFF000000.toInt(), against) >= contrastRatio(0xFFFFFFFF.toInt(), against)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
}

/** Black or white, whichever reads better on [bg]. */
internal fun textOn(bg: Int): Int =
    if (contrastRatio(0xFF000000.toInt(), bg) >= contrastRatio(0xFFFFFFFF.toInt(), bg)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()

/** The colours a theme resolves to, with what the contrast guard had to change. */
class ResolvedTheme(val scheme: ColorScheme, val extra: ExtraColors, val chat: ChatStyle, val corrections: List<Correction>)

/** Scheme and semantic colours of any [seed], computed at run time with the same library and settings as the tokens. */
fun seedScheme(seed: Int, dark: Boolean, contrast: Contrast): Pair<ColorScheme, ExtraColors> {
    val roles = schemeRoles(seed, dark, contrastLevel(contrast)).let { a -> LongArray(a.size) { a[it].toLong() and 0xFFFFFFFFL } }
    return colorScheme(roles) to extraColors(roles, dark)
}

private fun contrastLevel(c: Contrast) = when (c) {
    Contrast.Standard -> 0.0
    Contrast.Medium -> 0.5
    Contrast.High -> 1.0
}

/**
 * Everything the user chose in Appearance, applied in order: seed (or
 * accent, or the wallpaper's [platform] colours), a [chat]'s own seed,
 * AMOLED black, role overrides, bubble colours. Each colour the user set is
 * checked against the text drawn on it and moved to the nearest passing
 * tone when it fails; [ResolvedTheme.corrections] lists those moves.
 */
fun resolveTheme(a: Appearance, dark: Boolean, contrast: Contrast, platform: ColorScheme?, chat: ChatTheme? = null): ResolvedTheme {
    val seed = chat?.seed ?: a.seed
    var (scheme, extra) = when {
        seed != null -> seedScheme(seed, dark, contrast)
        a.accent == null && platform != null -> platform to extraColors(dark, contrast)
        else -> colorScheme(dark, contrast, a.accent ?: Accent.Blue) to extraColors(dark, contrast, a.accent ?: Accent.Blue)
    }
    if (dark && a.amoled) {
        val n = Hct.fromInt(scheme.surface.toArgb())
        fun t(tone: Double) = Color(Hct.from(n.hue, n.chroma, tone).toInt())
        scheme = scheme.copy(
            surface = Color.Black, background = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black,
            surfaceContainerLow = t(4.0), surfaceContainer = t(6.0), surfaceContainerHigh = t(10.0), surfaceContainerHighest = t(14.0),
        )
        extra = extra.copy(card = scheme.surfaceContainerHigh, cardIn = scheme.surfaceContainer)
    }
    val min = textContrastFloor(contrast)
    val corrections = mutableListOf<Correction>()
    fun guard(role: ColorRole, set: Int, text: Color): Int {
        val fixed = nearestPassing(set, text.toArgb(), min)
        if (fixed != set) corrections += Correction(role, set, fixed)
        return fixed
    }
    for ((role, c) in a.overrides) {
        scheme = when (role) {
            ColorRole.Primary -> scheme.copy(primary = Color(guard(role, c, scheme.onPrimary)))
            ColorRole.Secondary -> scheme.copy(secondary = Color(guard(role, c, scheme.onSecondary)))
            ColorRole.Tertiary -> scheme.copy(tertiary = Color(guard(role, c, scheme.onTertiary)))
            ColorRole.Error -> scheme.copy(error = Color(guard(role, c, scheme.onError)))
            ColorRole.Surface -> Color(guard(role, c, scheme.onSurface)).let { scheme.copy(surface = it, background = it) }
            ColorRole.OnSurface -> Color(guard(role, c, scheme.surface)).let { scheme.copy(onSurface = it, onBackground = it) }
        }
    }
    val bubbles = chat?.bubbles ?: a.bubbles
    fun bubble(set: Int?, own: Boolean, default: Color, onDefault: Color): Pair<Color, Color> {
        if (set == null) return default to onDefault
        val text = textOn(set)
        val fixed = nearestPassing(set, text, min)
        if (fixed != set) corrections += Correction(null, set, fixed, ownBubble = own)
        return Color(fixed) to Color(textOn(fixed))
    }
    val (own, onOwn) = bubble(bubbles.own, true, scheme.primary, scheme.onPrimary)
    val (other, onOther) = bubble(bubbles.other, false, scheme.surfaceContainerHigh, scheme.onSurface)
    val chatStyle = ChatStyle(
        layout = bubbles.layout, radius = bubbles.radius.dp,
        own = own, onOwn = onOwn, ownChosen = bubbles.own != null, other = other, onOther = onOther,
        wallpaper = chat?.wallpaper ?: a.wallpaper,
    )
    return ResolvedTheme(scheme, extra, chatStyle, corrections)
}

/**
 * The picture as an image, or null when it does not decode (a file that is
 * not a picture, or a format the platform lacks); the chat then shows no
 * wallpaper and Appearance still lets the user pick another.
 */
fun decodeWallpaper(bytes: ByteArray): ImageBitmap? = try {
    bytes.decodeToImageBitmap()
} catch (_: IllegalArgumentException) {
    null
}
