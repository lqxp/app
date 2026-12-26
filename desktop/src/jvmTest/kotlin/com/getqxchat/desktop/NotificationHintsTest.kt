package com.getqxchat.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `suppress-sound` is added only for a silent notification; normal notifications keep sound. */
class NotificationHintsTest {
    @Test fun silentAddsSuppressSound() {
        val h = notificationHints(silent = true)
        assertTrue(h, "suppress-sound': <true>" in h)
    }

    @Test fun normalKeepsSound() {
        val h = notificationHints(silent = false)
        assertFalse(h, "suppress-sound" in h)
        assertEquals("{'desktop-entry': <'qxchat'>, 'urgency': <byte 1>}", h)
    }
}
