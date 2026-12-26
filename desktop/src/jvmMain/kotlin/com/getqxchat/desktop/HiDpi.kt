package com.getqxchat.desktop

import java.io.IOException
import java.net.UnixDomainSocketAddress
import java.nio.channels.SocketChannel

/**
 * Picks the AWT scale under XWayland before AWT starts.
 *
 * With fractional scaling, GNOME runs Xwayland at the next whole scale (2 for 125 to 200 %) and
 * scales X windows down to the monitor scale. GTK learns that whole scale from XSETTINGS; the
 * JDK only reads GDK_SCALE and J2D_UISCALE, so it draws at 1x and the window comes out at half
 * size. Mutter publishes the scale it gives X clients as `UiScalingFactor` on
 * `org.gnome.Mutter.X11`; setting it as `sun.java2d.uiScale` makes the JDK draw at the whole
 * scale, and mutter's downscale then lands on the exact fractional size.
 *
 * Returns the scale applied, or null when the user or the desktop already set one, or none is
 * published (other desktops, X11 sessions, no scaling).
 */
fun applyXwaylandScale(bus: SessionBus?): Int? {
    if (System.getProperty("sun.java2d.uiScale") != null) return null
    if (System.getenv("GDK_SCALE") != null || System.getenv("J2D_UISCALE") != null) return null
    if (System.getenv("WAYLAND_DISPLAY").isNullOrEmpty() || System.getenv("DISPLAY").isNullOrEmpty()) return null
    if (bus == null) return null
    val scale = bus.mutterX11Scale(quiet = true) ?: startXwayland()?.use { bus.awaitMutterX11Scale() } ?: return null
    if (scale <= 1) return null
    System.setProperty("sun.java2d.uiScale", scale.toString())
    // Skiko otherwise replaces the property with its own guess from Xft.dpi, which is 1 when no
    // XSETTINGS daemon runs and is fractional when one does.
    System.setProperty("skiko.linux.autodpi", "false")
    return scale
}

/**
 * Mutter starts Xwayland on the first connection to the X socket and only then publishes
 * `org.gnome.Mutter.X11`. Connecting without speaking X is enough to start it.
 */
private fun startXwayland(): SocketChannel? {
    val display = System.getenv("DISPLAY")?.removePrefix(":")?.substringBefore('.')?.toIntOrNull() ?: return null
    return try {
        SocketChannel.open(UnixDomainSocketAddress.of("/tmp/.X11-unix/X$display"))
    } catch (e: IOException) {
        System.err.println("X socket of DISPLAY not reachable: $e")
        null
    }
}

private fun SessionBus.awaitMutterX11Scale(): Int? {
    repeat(40) {
        Thread.sleep(50)
        mutterX11Scale(quiet = true)?.let { return it }
    }
    return mutterX11Scale()
}

private fun SessionBus.mutterX11Scale(quiet: Boolean = false): Int? {
    val reply = try {
        call(
            "org.gnome.Mutter.X11", "/org/gnome/Mutter/X11", "org.freedesktop.DBus.Properties", "Get",
            glib.g_variant_new("(ss)", utf8z("org.gnome.Mutter.X11"), utf8z("UiScalingFactor")),
            timeoutMs = 500,
        )
    } catch (e: BusError) {
        if (!quiet) System.err.println("no X11 scale from mutter: ${e.message}")
        return null
    }
    val boxed = glib.g_variant_get_child_value(reply, 0)
    val value = glib.g_variant_get_variant(boxed)
    val scale = glib.g_variant_get_int32(value)
    glib.g_variant_unref(value)
    glib.g_variant_unref(boxed)
    glib.g_variant_unref(reply)
    return scale
}
