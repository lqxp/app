package com.getqxchat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.intl.Locale
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.core.ChatTheme
import com.getqxchat.ui.core.MotionLevel
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Strings

/** Contrast levels of the colour system (0, 0.5 and 1 in the colour library). */
enum class Contrast { Standard, Medium, High }

/**
 * Colours outside the M3 roles: success ("verified", "OK") and warning
 * ("key changed", "slow connection"), harmonised toward the seed; [card]
 * for grouped lists on the app background, [cardIn] inside a pane.
 */
@Immutable
data class ExtraColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val card: Color,
    val cardIn: Color,
)

private fun tokens(accent: Accent, dark: Boolean, contrast: Contrast): LongArray {
    val byAccent = when (accent) {
        Accent.Blue -> SchemeTokens.Blue
        Accent.Graphite -> SchemeTokens.Graphite
        Accent.Emerald -> SchemeTokens.Emerald
        Accent.Rose -> SchemeTokens.Rose
        Accent.Amber -> SchemeTokens.Amber
    }
    return byAccent[if (dark) 1 else 0][contrast.ordinal]
}

private operator fun LongArray.get(role: Role) = Color(this[role.ordinal])

fun colorScheme(dark: Boolean, contrast: Contrast, accent: Accent = Accent.Blue): ColorScheme = colorScheme(tokens(accent, dark, contrast))

/** The M3 scheme of one row of colours in [Role] order. */
internal fun colorScheme(c: LongArray): ColorScheme {
    return lightColorScheme(
        primary = c[Role.Primary], onPrimary = c[Role.OnPrimary],
        primaryContainer = c[Role.PrimaryContainer], onPrimaryContainer = c[Role.OnPrimaryContainer],
        inversePrimary = c[Role.InversePrimary],
        secondary = c[Role.Secondary], onSecondary = c[Role.OnSecondary],
        secondaryContainer = c[Role.SecondaryContainer], onSecondaryContainer = c[Role.OnSecondaryContainer],
        tertiary = c[Role.Tertiary], onTertiary = c[Role.OnTertiary],
        tertiaryContainer = c[Role.TertiaryContainer], onTertiaryContainer = c[Role.OnTertiaryContainer],
        background = c[Role.Surface], onBackground = c[Role.OnSurface],
        surface = c[Role.Surface], onSurface = c[Role.OnSurface],
        surfaceVariant = c[Role.SurfaceContainerHighest], onSurfaceVariant = c[Role.OnSurfaceVariant],
        surfaceTint = c[Role.Primary],
        inverseSurface = c[Role.InverseSurface], inverseOnSurface = c[Role.InverseOnSurface],
        error = c[Role.Error], onError = c[Role.OnError],
        errorContainer = c[Role.ErrorContainer], onErrorContainer = c[Role.OnErrorContainer],
        outline = c[Role.Outline], outlineVariant = c[Role.OutlineVariant], scrim = c[Role.Scrim],
        surfaceBright = c[Role.SurfaceBright], surfaceDim = c[Role.SurfaceDim],
        surfaceContainer = c[Role.SurfaceContainer], surfaceContainerHigh = c[Role.SurfaceContainerHigh],
        surfaceContainerHighest = c[Role.SurfaceContainerHighest], surfaceContainerLow = c[Role.SurfaceContainerLow],
        surfaceContainerLowest = c[Role.SurfaceContainerLowest],
    )
}

fun extraColors(dark: Boolean, contrast: Contrast, accent: Accent = Accent.Blue): ExtraColors = extraColors(tokens(accent, dark, contrast), dark)

internal fun extraColors(c: LongArray, dark: Boolean): ExtraColors {
    return ExtraColors(
        success = c[Role.Success], onSuccess = c[Role.OnSuccess],
        successContainer = c[Role.SuccessContainer], onSuccessContainer = c[Role.OnSuccessContainer],
        warning = c[Role.Warning], onWarning = c[Role.OnWarning],
        warningContainer = c[Role.WarningContainer], onWarningContainer = c[Role.OnWarningContainer],
        card = if (dark) c[Role.SurfaceContainerHigh] else c[Role.SurfaceContainerLowest],
        cardIn = if (dark) c[Role.SurfaceContainer] else c[Role.SurfaceContainerLow],
    )
}

val LocalExtraColors = staticCompositionLocalOf { extraColors(dark = false, contrast = Contrast.Standard) }

/** True when the calm motion scheme is in force ("Expressive motion" off). */
val LocalCalmMotion = staticCompositionLocalOf { false }

/** The contrast level the theme was drawn at. */
val LocalContrast = staticCompositionLocalOf { Contrast.Standard }

val MaterialTheme.extraColors: ExtraColors
    @Composable @ReadOnlyComposable get() = LocalExtraColors.current

/** The wallpaper's colours (Android 12 and later), or null where the platform has none. */
@Composable
expect fun wallpaperScheme(dark: Boolean): ColorScheme?

/** The system's contrast level (Android 14 and later), [Contrast.Standard] elsewhere. */
@Composable
expect fun systemContrast(): Contrast

/** The system asks for no animation: Android's "remove animations", the desktop's setting where it can be read. */
@Composable
expect fun systemMotionOff(): Boolean

/** What the system asks for motion; null reads the platform (a test or a preview sets it). */
val LocalSystemMotionOff = staticCompositionLocalOf<Boolean?> { null }

/** The motion drawn: the user's choice, else the system's (no animation there: Reduced). */
fun resolvedMotion(chosen: MotionLevel?, systemOff: Boolean): MotionLevel =
    chosen ?: if (systemOff) MotionLevel.Reduced else MotionLevel.Expressive

@Composable
fun ThemeChoice.isDark(): Boolean = when (this) {
    ThemeChoice.System -> isSystemInDarkTheme()
    ThemeChoice.Light -> false
    ThemeChoice.Dark -> true
}

/**
 * [accent] null means the wallpaper's colours, falling back to the QxChat
 * blue where the platform has none.
 */
@Composable
fun QxTheme(
    dark: Boolean = isSystemInDarkTheme(),
    contrast: Contrast = Contrast.Standard,
    accent: Accent? = Accent.Blue,
    expressiveMotion: Boolean = true,
    strings: Strings = Strings.forLanguage(Locale.current.language),
    content: @Composable () -> Unit,
) = QxTheme(
    Appearance(accent = accent, motion = if (expressiveMotion) MotionLevel.Expressive else MotionLevel.Standard),
    dark, contrast, strings, content = content,
)

/** The app's theme for this device's [appearance]; the text size scales the system's. */
@Composable
fun QxTheme(
    appearance: Appearance,
    strings: Strings = Strings.forLanguage(Locale.current.language),
    wallpaperImage: ImageBitmap? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * appearance.textScale / 100f)) {
        QxTheme(appearance, appearance.theme.isDark(), appearance.contrast ?: systemContrast(), strings, wallpaperImage, content = content)
    }
}

/** [appearance] drawn [dark] or light at [contrast]; a [chat] theme, when given, wins for its parts. */
@Composable
fun QxTheme(
    appearance: Appearance,
    dark: Boolean,
    contrast: Contrast,
    strings: Strings = LocalStrings.current,
    wallpaperImage: ImageBitmap? = null,
    chat: ChatTheme? = null,
    content: @Composable () -> Unit,
) {
    val family = snPro()
    val type = remember(family) { typography(family) }
    val platform = if (appearance.accent == null && appearance.seed == null) wallpaperScheme(dark) else null
    val resolved = remember(appearance, dark, contrast, platform, chat) { resolveTheme(appearance, dark, contrast, platform, chat) }
    val motion = appearance.motion ?: resolvedMotion(null, LocalSystemMotionOff.current ?: systemMotionOff())
    MaterialExpressiveTheme(
        colorScheme = resolved.scheme,
        motionScheme = when (motion) {
            MotionLevel.Expressive -> QxMotionScheme
            MotionLevel.Standard -> QxCalmMotionScheme
            MotionLevel.Reduced -> QxReducedMotionScheme
        },
        shapes = remember(appearance.shapeScale) { shapes(appearance.shapeScale) },
        typography = type,
    ) {
        CompositionLocalProvider(
            // Text outside any Surface still reads onSurface, never the black default.
            LocalContentColor provides resolved.scheme.onSurface,
            LocalStrings provides strings,
            LocalExtraColors provides resolved.extra,
            LocalContrast provides contrast,
            LocalCalmMotion provides (motion != MotionLevel.Expressive),
            LocalMessageStyle provides remember(family) { messageStyle(family) },
            LocalChatStyle provides resolved.chat.copy(wallpaperImage = wallpaperImage ?: LocalChatStyle.current.wallpaperImage),
            LocalDensityStep provides densityStep(appearance.density),
            content = content,
        )
    }
}
