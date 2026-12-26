package com.getqxchat.ui.core

import com.getqxchat.ui.theme.Accent
import com.getqxchat.ui.theme.Contrast
import java.io.File
import java.io.IOException

/**
 * This device's [Appearance], in a plain file beside the vault: the lock
 * screen is drawn before the vault opens. It says nothing about the account
 * (per-chat themes are not kept here). Written as the [ThemeJson] file; the
 * first format, one line of words ("Dark Blue High motion 115"), still
 * reads. The chosen wallpaper picture sits beside it, and so does a mark
 * that the motion was chosen: files from before always said "expressive",
 * the old default, so without the mark that word follows the system.
 */
class ThemeFile(private val file: File) {
    private val wallpaper = File(file.parentFile, "${file.name}-wallpaper")
    private val motionChosen = File(file.parentFile, "${file.name}-motion-chosen")

    /** The defaults when nothing valid was saved. */
    fun read(): Appearance {
        val text = try {
            file.readText().trim()
        } catch (_: IOException) {
            return Appearance()
        }
        val keep = Appearance(wallpaper = ChatWallpaper(image = wallpaper.isFile))
        if (text.startsWith("{")) {
            return try {
                ThemeJson.decode(text, keep).let { a -> if (a.motion == MotionLevel.Expressive && !motionChosen.isFile) a.copy(motion = null) else a }
            } catch (_: ThemeJson.Invalid) {
                Appearance()
            }
        }
        return readWords(text.split(' '))
    }

    private fun readWords(words: List<String>): Appearance {
        val default = Appearance()
        fun word(i: Int) = words.getOrNull(i)
        return Appearance(
            theme = ThemeChoice.entries.firstOrNull { it.name == word(0) } ?: return default,
            accent = if (word(1) == "Wallpaper") null else Accent.entries.firstOrNull { it.name == word(1) } ?: default.accent,
            contrast = Contrast.entries.firstOrNull { it.name == word(2) },
            motion = if (word(3) == "still") MotionLevel.Standard else null,
            textScale = word(4)?.toIntOrNull()?.takeIf { it in Appearance.TextScales } ?: default.textScale,
        )
    }

    fun write(appearance: Appearance) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(ThemeJson.encode(appearance))
            if (!appearance.wallpaper.image) wallpaper.delete()
            if (appearance.motion != null) motionChosen.writeText("") else motionChosen.delete()
        } catch (_: IOException) {
            // The choice still holds until the app closes; it is asked again after.
        }
    }

    /** The picture chosen as chat wallpaper, or null. */
    fun wallpaperImage(): ByteArray? = try {
        wallpaper.takeIf { it.isFile }?.readBytes()
    } catch (_: IOException) {
        null
    }

    /** Keeps [bytes] (at most [MAX_WALLPAPER] bytes) as the wallpaper picture; false when it cannot. */
    fun saveWallpaperImage(bytes: ByteArray): Boolean = bytes.size <= MAX_WALLPAPER && try {
        file.parentFile?.mkdirs()
        wallpaper.writeBytes(bytes)
        true
    } catch (_: IOException) {
        false
    }

    companion object {
        const val MAX_WALLPAPER = 16 * 1024 * 1024
    }
}
