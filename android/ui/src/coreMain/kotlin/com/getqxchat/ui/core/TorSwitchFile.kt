package com.getqxchat.ui.core

import java.io.File
import java.io.IOException

/**
 * This device's Tor switch, in a plain file beside the vault: the core and
 * the updater need it before the vault opens. It stays on the device, never
 * in the vault records or a backup. On when the file is missing or unreadable;
 * an existing explicit "off" survives the migration to Tor by default.
 */
class TorSwitchFile(private val file: File) {
    fun read(): Boolean = try {
        file.readText().trim() != OFF
    } catch (_: IOException) {
        true
    }

    /** False when it could not be saved: the switch must not move then, or the next start would differ. */
    fun write(on: Boolean): Boolean = try {
        file.parentFile?.mkdirs()
        file.writeText(if (on) ON else OFF)
        true
    } catch (_: IOException) {
        false
    }

    private companion object {
        const val ON = "on"
        const val OFF = "off"
    }
}
