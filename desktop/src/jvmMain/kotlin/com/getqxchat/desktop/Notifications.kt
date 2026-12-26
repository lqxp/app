package com.getqxchat.desktop

import com.sun.jna.StringArray
import java.util.concurrent.atomic.AtomicLong

/**
 * Desktop notifications through `org.freedesktop.Notifications` (Desktop Notifications
 * Specification 1.2), served by GNOME Shell, Plasma and the other desktops.
 */
/** `suppress-sound` only when silent; normal notifications keep sound. */
fun notificationHints(silent: Boolean): String =
    if (silent) "{'desktop-entry': <'qxchat'>, 'urgency': <byte 1>, 'suppress-sound': <true>}" else "{'desktop-entry': <'qxchat'>, 'urgency': <byte 1>}"

class Notifier(private val bus: SessionBus, private val onActivated: () -> Unit) {
    /** Notifications the server refused or that found no server; never dropped silently. */
    val failures = AtomicLong()
    val sent = AtomicLong()
    private val ours = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    /** Call on the bus thread (from [SessionBus.start]): the click signal is dispatched there. */
    fun subscribe() {
        val onAction = SignalCallback { _, _, _, _, _, params, _ ->
            val glib = bus.glib
            val idValue = glib.g_variant_get_child_value(params, 0)
            val id = glib.g_variant_get_uint32(idValue)
            glib.g_variant_unref(idValue)
            if (ours.remove(id)) onActivated()
        }
        val onClosed = SignalCallback { _, _, _, _, _, params, _ ->
            val glib = bus.glib
            val idValue = glib.g_variant_get_child_value(params, 0)
            ours.remove(glib.g_variant_get_uint32(idValue))
            glib.g_variant_unref(idValue)
        }
        bus.pin(onAction)
        bus.pin(onClosed)
        bus.gio.g_dbus_connection_signal_subscribe(bus.connection, SERVICE, SERVICE, "ActionInvoked", PATH, null, 0, onAction, null, null)
        bus.gio.g_dbus_connection_signal_subscribe(bus.connection, SERVICE, SERVICE, "NotificationClosed", PATH, null, 0, onClosed, null, null)
    }

    /**
     * Shows a notification; clicking it brings the window up. Servers may read the body as
     * markup, so it is escaped: text from a peer must never become a link or an image fetch.
     */
    fun show(summary: String, body: String, openLabel: String, silent: Boolean = false): Int? {
        val glib = bus.glib
        val actions = glib.g_variant_new("^as", StringArray(arrayOf("default", openLabel), "UTF-8"))
        val hints = glib.parse(notificationHints(silent))
        val params = glib.g_variant_new(
            "(susss@as@a{sv}i)",
            utf8z("QxChat"), 0, utf8z(""), utf8z(summary), utf8z(escapeMarkup(body)), actions, hints, -1,
        )
        glib.g_variant_unref(hints)
        return try {
            val reply = bus.call(SERVICE, PATH, SERVICE, "Notify", params)
            val idValue = glib.g_variant_get_child_value(reply, 0)
            val id = glib.g_variant_get_uint32(idValue)
            glib.g_variant_unref(idValue)
            glib.g_variant_unref(reply)
            ours += id
            sent.incrementAndGet()
            id
        } catch (e: BusError) {
            failures.incrementAndGet()
            System.err.println("notification not shown: ${e.message}")
            null
        }
    }

    companion object {
        private const val SERVICE = "org.freedesktop.Notifications"
        private const val PATH = "/org/freedesktop/Notifications"
    }
}

internal fun utf8z(s: String): ByteArray = (s + "\u0000").toByteArray(Charsets.UTF_8)

/** The specification's body markup is a small XML subset: these three are enough to neutralise it. */
internal fun escapeMarkup(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
