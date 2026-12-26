package com.getqxchat.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.util.concurrent.atomic.AtomicLong

/**
 * Tray icon as a freedesktop StatusNotifierItem with a com.canonical.dbusmenu menu: what Plasma
 * shows natively and GNOME shows with the AppIndicator extension. AWT's tray speaks XEmbed,
 * which Wayland desktops do not show.
 */
class StatusNotifier(
    private val bus: SessionBus,
    private val title: String,
    private val openLabel: String,
    private val quitLabel: String,
    private val onOpen: () -> Unit,
    private val onQuit: () -> Unit,
) {
    /** Registrations the watcher refused or could not get because no watcher runs. */
    val registerFailures = AtomicLong()
    @Volatile var registered = false
        private set
    private val glib = bus.glib
    private val busName = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"
    private val pixmaps: Pointer by lazy { glib.g_variant_ref_sink(iconPixmaps()) }

    /** Call on the bus thread (from [SessionBus.start]). */
    fun export() {
        val node = bus.checked { err -> bus.gio.g_dbus_node_info_new_for_xml(INTROSPECTION, err) }
        register(node, ITEM_PATH, ITEM_IFACE, ::itemMethod, ::itemProperty)
        register(node, MENU_PATH, MENU_IFACE, ::menuMethod, ::menuProperty)
        val reply = bus.call(DBUS, "/org/freedesktop/DBus", DBUS, "RequestName", glib.g_variant_new("(su)", utf8z(busName), 4))
        glib.g_variant_unref(reply)
        // A watcher that starts later (shell restart, extension enabled) gets the item too.
        val onWatcher = SignalCallback { _, _, _, _, _, params, _ ->
            val owner = glib.g_variant_get_child_value(params, 2)
            val present = glib.g_variant_get_string(owner, null).isNotEmpty()
            glib.g_variant_unref(owner)
            if (present) registerWithWatcher()
        }
        bus.pin(onWatcher)
        bus.gio.g_dbus_connection_signal_subscribe(
            bus.connection, DBUS, DBUS, "NameOwnerChanged", "/org/freedesktop/DBus", WATCHER, 0, onWatcher, null, null,
        )
        registerWithWatcher()
    }

    private fun registerWithWatcher() {
        registered = try {
            glib.g_variant_unref(
                bus.call(WATCHER, "/StatusNotifierWatcher", WATCHER, "RegisterStatusNotifierItem", glib.g_variant_new("(s)", utf8z(busName))),
            )
            true
        } catch (e: BusError) {
            registerFailures.incrementAndGet()
            System.err.println("tray icon not registered: ${e.message}")
            false
        }
    }

    private fun register(
        node: Pointer,
        path: String,
        iface: String,
        method: (String, Pointer, Pointer) -> Unit,
        property: (String) -> Pointer?,
    ) {
        val info = checkNotNull(bus.gio.g_dbus_node_info_lookup_interface(node, iface)) { iface }
        val vtable = InterfaceVTable(
            methodCall = MethodCallback { _, _, _, _, name, params, invocation, _ -> method(name, params, invocation) },
            getProperty = PropertyCallback { _, _, _, _, name, _, _ -> property(name) },
        )
        bus.pin(vtable)
        bus.checked { err -> bus.gio.g_dbus_connection_register_object(bus.connection, path, info, vtable, null, null, err).takeIf { it != 0 } }
    }

    private fun itemMethod(name: String, @Suppress("UNUSED_PARAMETER") params: Pointer, invocation: Pointer) {
        if (name == "Activate" || name == "SecondaryActivate") onOpen()
        bus.gio.g_dbus_method_invocation_return_value(invocation, null)
    }

    private fun itemProperty(name: String): Pointer? = when (name) {
        "Category" -> parsed("'Communications'")
        "Id" -> parsed("'qxchat'")
        "Title" -> parsed(glib.literal(title))
        "Status" -> parsed("'Active'")
        "WindowId" -> parsed("0")
        "IconName", "OverlayIconName", "AttentionIconName" -> parsed("''")
        "IconPixmap" -> glib.g_variant_ref(pixmaps)
        "ToolTip" -> parsed("('', @a(iiay) [], ${glib.literal(title)}, '')")
        "ItemIsMenu" -> parsed("false")
        "Menu" -> parsed("objectpath '$MENU_PATH'")
        else -> null
    }

    private fun menuMethod(name: String, params: Pointer, invocation: Pointer) {
        val reply = when (name) {
            "GetLayout" -> "(uint32 1, (0, {'children-display': <'submenu'>}, [<${item(OPEN_ID, openLabel)}>, <${item(QUIT_ID, quitLabel)}>]))"
            "GetGroupProperties" -> "([(${OPEN_ID}, ${props(openLabel)}), (${QUIT_ID}, ${props(quitLabel)})],)"
            "AboutToShow" -> "(false,)"
            "AboutToShowGroup" -> "(@ai [], @ai [])"
            "EventGroup" -> "(@ai [],)"
            "Event" -> {
                val id = glib.g_variant_get_child_value(params, 0)
                val event = glib.g_variant_get_child_value(params, 1)
                if (glib.g_variant_get_string(event, null) == "clicked") {
                    when (glib.g_variant_get_int32(id)) {
                        OPEN_ID -> onOpen()
                        QUIT_ID -> onQuit()
                    }
                }
                glib.g_variant_unref(id)
                glib.g_variant_unref(event)
                null
            }
            else -> {
                bus.gio.g_dbus_method_invocation_return_dbus_error(invocation, "org.freedesktop.DBus.Error.UnknownMethod", name)
                return
            }
        }
        val value = reply?.let(::parsed)
        bus.gio.g_dbus_method_invocation_return_value(invocation, value)
        value?.let(glib::g_variant_unref)
    }

    private fun menuProperty(name: String): Pointer? = when (name) {
        "Version" -> parsed("uint32 3")
        "TextDirection" -> parsed("'ltr'")
        "Status" -> parsed("'normal'")
        "IconThemePath" -> parsed("@as []")
        else -> null
    }

    private fun props(label: String) = "{'label': <${glib.literal(label)}>}"
    private fun item(id: Int, label: String) = "($id, ${props(label)}, @av [])"
    private fun parsed(text: String): Pointer = glib.parse(text)

    /** ARGB32 in network byte order, as the specification asks: a ring on the brand colour. */
    private fun iconPixmaps(): Pointer {
        val sizes = intArrayOf(22, 32, 48, 64)
        val children = Memory(Native.POINTER_SIZE.toLong() * sizes.size)
        sizes.forEachIndexed { i, size ->
            val pixels = Memory(size.toLong() * size * 4)
            val c = (size - 1) / 2.0
            for (y in 0 until size) for (x in 0 until size) {
                val d = kotlin.math.hypot(x - c, y - c) / (size / 2.0)
                val a = when {
                    d > 0.98 -> 0
                    d > 0.55 -> 255
                    d > 0.45 -> 0
                    d > 0.25 -> 255
                    else -> 0
                }
                val o = ((y * size + x) * 4).toLong()
                pixels.setByte(o, a.toByte())
                pixels.setByte(o + 1, 0x67)
                pixels.setByte(o + 2, 0x50)
                pixels.setByte(o + 3, 0xA4.toByte())
            }
            val bytes = glib.g_variant_new_fixed_array("y", pixels, size.toLong() * size * 4, 1)
            children.setPointer(Native.POINTER_SIZE.toLong() * i, glib.g_variant_new("(ii@ay)", size, size, bytes))
        }
        return glib.g_variant_new_array(null, children, sizes.size.toLong())
    }

    companion object {
        private const val DBUS = "org.freedesktop.DBus"
        private const val WATCHER = "org.kde.StatusNotifierWatcher"
        private const val ITEM_IFACE = "org.kde.StatusNotifierItem"
        private const val ITEM_PATH = "/StatusNotifierItem"
        private const val MENU_IFACE = "com.canonical.dbusmenu"
        private const val MENU_PATH = "/MenuBar"
        private const val OPEN_ID = 1
        private const val QUIT_ID = 2

        private val INTROSPECTION = """
            <node>
              <interface name="$ITEM_IFACE">
                <method name="ContextMenu"><arg type="i" direction="in"/><arg type="i" direction="in"/></method>
                <method name="Activate"><arg type="i" direction="in"/><arg type="i" direction="in"/></method>
                <method name="SecondaryActivate"><arg type="i" direction="in"/><arg type="i" direction="in"/></method>
                <method name="Scroll"><arg type="i" direction="in"/><arg type="s" direction="in"/></method>
                <signal name="NewTitle"/><signal name="NewIcon"/><signal name="NewToolTip"/>
                <signal name="NewStatus"><arg type="s"/></signal>
                <property name="Category" type="s" access="read"/>
                <property name="Id" type="s" access="read"/>
                <property name="Title" type="s" access="read"/>
                <property name="Status" type="s" access="read"/>
                <property name="WindowId" type="i" access="read"/>
                <property name="IconName" type="s" access="read"/>
                <property name="IconPixmap" type="a(iiay)" access="read"/>
                <property name="OverlayIconName" type="s" access="read"/>
                <property name="AttentionIconName" type="s" access="read"/>
                <property name="ToolTip" type="(sa(iiay)ss)" access="read"/>
                <property name="ItemIsMenu" type="b" access="read"/>
                <property name="Menu" type="o" access="read"/>
              </interface>
              <interface name="$MENU_IFACE">
                <method name="GetLayout">
                  <arg type="i" direction="in"/><arg type="i" direction="in"/><arg type="as" direction="in"/>
                  <arg type="u" direction="out"/><arg type="(ia{sv}av)" direction="out"/>
                </method>
                <method name="GetGroupProperties">
                  <arg type="ai" direction="in"/><arg type="as" direction="in"/><arg type="a(ia{sv})" direction="out"/>
                </method>
                <method name="Event">
                  <arg type="i" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="in"/><arg type="u" direction="in"/>
                </method>
                <method name="EventGroup"><arg type="a(isvu)" direction="in"/><arg type="ai" direction="out"/></method>
                <method name="AboutToShow"><arg type="i" direction="in"/><arg type="b" direction="out"/></method>
                <method name="AboutToShowGroup">
                  <arg type="ai" direction="in"/><arg type="ai" direction="out"/><arg type="ai" direction="out"/>
                </method>
                <signal name="LayoutUpdated"><arg type="u"/><arg type="i"/></signal>
                <property name="Version" type="u" access="read"/>
                <property name="TextDirection" type="s" access="read"/>
                <property name="Status" type="s" access="read"/>
                <property name="IconThemePath" type="as" access="read"/>
              </interface>
            </node>
        """.trimIndent()
    }
}
