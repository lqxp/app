package com.getqxchat.ui.core

import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.Contrast

/** Besides the switches' defaults, the profile sets the send delay and Poste connection reuse, which have no switch. */
enum class PrivacyProfile { Standard, Maximum }

/** Timer of new conversations' disappearing messages. */
enum class ExpiryTimer { Off, Min1, Min5, Hour1, Hour8, Day1, Week1, Week4 }

enum class AutoDownload { WifiOnly, Always, Never }

/** What a notification shows; never a name or a text. */
enum class NotifyContent { NewMessageOnly, Off }

/** What one chat's notifications show besides "New message"; the Maximum profile shows nothing more. */
enum class NotifyDetail { Hidden, Sender, SenderAndText }

/** Opus bit rate of voice memos. */
enum class VoiceBitrate(val kbits: Int) { Kbps16(16), Kbps24(24) }

/** The account's settings, the same on every device of the account. */
data class AccountSettings(
    val profile: PrivacyProfile,
    val typing: Boolean,
    /** Off by default: receipts tell the contact when the user reads. */
    val readReceipts: Boolean,
    val defaultTimer: ExpiryTimer,
    val autoDownload: AutoDownload,
    val notify: NotifyContent,
    val voiceBitrate: VoiceBitrate,
)

/** Light or dark colours, or the system's choice. */
enum class ThemeChoice { System, Light, Dark }

/** How much things move: expressive springs, calm springs, or none (reduced motion). */
enum class MotionLevel { Expressive, Standard, Reduced }

/** Messages as rounded bubbles, or as lines down the page (sender name above each run). */
enum class MessageLayout { Bubbles, Lines }

/** Space around list rows and messages. */
enum class UiDensity { Compact, Normal, Comfortable }

/** The colour roles the user may set by hand, on top of the scheme the seed gives. */
enum class ColorRole { Primary, Secondary, Tertiary, Surface, OnSurface, Error }

/** Built-in chat backgrounds, drawn from the scheme's colours. */
enum class WallpaperPattern { Dots, Grid, Waves }

/**
 * The chat background. [Image] is a picture the user chose, kept on this
 * device only (never exported with the theme). [dim] darkens it, in
 * percent; [blur] in dp.
 */
data class ChatWallpaper(
    val pattern: WallpaperPattern? = null,
    val image: Boolean = false,
    val dim: Int = 0,
    val blur: Int = 0,
) {
    val none: Boolean get() = pattern == null && !image

    companion object {
        val Dims = 0..80
        val Blurs = 0..24
    }
}

/** Bubble look: [radius] of the outer corners in dp; own/other colours null follow the scheme. */
data class BubbleStyle(
    val layout: MessageLayout = MessageLayout.Bubbles,
    val radius: Int = 20,
    val own: Int? = null,
    val other: Int? = null,
) {
    companion object {
        val Radii = 4..28
    }
}

/** A chat's own look; anything null follows the app's [Appearance]. */
data class ChatTheme(val seed: Int? = null, val wallpaper: ChatWallpaper? = null, val bubbles: BubbleStyle? = null)

/**
 * How this device draws the app, kept by the app beside the vault (the
 * lock screen needs it). [accent] null: the wallpaper's colours, unless
 * [seed] (any ARGB colour) is set, which wins over both; [contrast] null:
 * the system's level; [motion] null: the system's; [textScale] and [shapeScale] in percent. A role in
 * [overrides] replaces the generated colour, after the contrast guard.
 */
data class Appearance(
    val theme: ThemeChoice = ThemeChoice.System,
    val accent: Accent? = Accent.Blue,
    val contrast: Contrast? = null,
    val motion: MotionLevel? = null,
    val textScale: Int = 100,
    val seed: Int? = null,
    val overrides: Map<ColorRole, Int> = emptyMap(),
    val amoled: Boolean = false,
    val wallpaper: ChatWallpaper = ChatWallpaper(),
    val bubbles: BubbleStyle = BubbleStyle(),
    val density: UiDensity = UiDensity.Normal,
    val shapeScale: Int = 100,
) {
    companion object {
        val TextScales = listOf(85, 100, 115, 130, 150, 175, 200)
        val ShapeScales = listOf(50, 75, 100, 125, 150)
    }
}

/** Settings of this device only, never sent. */
data class DeviceSettings(val notificationsEnabled: Boolean, val mediaCacheMb: Int, val doNotDisturbUntilMs: Long? = null)
