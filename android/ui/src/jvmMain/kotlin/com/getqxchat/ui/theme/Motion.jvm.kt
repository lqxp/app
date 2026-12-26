package com.getqxchat.ui.theme

import androidx.compose.runtime.Composable
import java.util.concurrent.TimeUnit

/** Read once: GNOME's "enable animations" or macOS's "reduce motion"; elsewhere, or unreadable, motion is on. */
private val desktopMotionOff: Boolean by lazy {
    val os = System.getProperty("os.name").orEmpty()
    val (command, off) = when {
        os.startsWith("Mac") -> listOf("defaults", "read", "com.apple.universalaccess", "reduceMotion") to "1"
        os.startsWith("Linux") -> listOf("gsettings", "get", "org.gnome.desktop.interface", "enable-animations") to "false"
        else -> return@lazy false
    }
    try {
        val p = ProcessBuilder(command).redirectErrorStream(true).start()
        if (!p.waitFor(1, TimeUnit.SECONDS)) {
            p.destroy()
            false
        } else {
            p.inputStream.bufferedReader().readText().trim() == off
        }
    } catch (_: Exception) {
        false
    }
}

@Composable
actual fun systemMotionOff(): Boolean = desktopMotionOff
