package com.getqxchat.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.PointerByReference

// The session bus through the system's GLib, the library every freedesktop desktop already has;
// no D-Bus code of our own and no extra dependency besides JNA.

@Suppress("FunctionName")
internal interface GLib : Library {
    fun g_main_context_new(): Pointer
    fun g_main_context_push_thread_default(context: Pointer)
    fun g_main_loop_new(context: Pointer, isRunning: Boolean): Pointer
    fun g_main_loop_run(loop: Pointer)
    fun g_main_loop_quit(loop: Pointer)
    fun g_variant_new(format: String, vararg args: Any?): Pointer
    fun g_variant_parse(type: Pointer?, text: ByteArray, limit: Pointer?, endptr: Pointer?, error: PointerByReference): Pointer?
    fun g_variant_new_string(value: ByteArray): Pointer
    fun g_variant_print(value: Pointer, typeAnnotate: Boolean): Pointer
    fun g_variant_get_child_value(value: Pointer, index: Long): Pointer
    fun g_variant_get_variant(value: Pointer): Pointer
    fun g_variant_get_uint32(value: Pointer): Int
    fun g_variant_get_int32(value: Pointer): Int
    fun g_variant_get_string(value: Pointer, length: Pointer?): String
    fun g_variant_new_fixed_array(elementType: String, elements: Pointer, count: Long, elementSize: Long): Pointer
    fun g_variant_new_array(childType: Pointer?, children: Pointer, count: Long): Pointer
    fun g_variant_ref(value: Pointer): Pointer
    fun g_variant_ref_sink(value: Pointer): Pointer
    fun g_variant_unref(value: Pointer)
    fun g_free(memory: Pointer)
    fun g_error_free(error: Pointer)
    fun g_getenv(name: String): String?
}

@Suppress("FunctionName", "LongParameterList")
internal interface Gio : Library {
    fun g_bus_get_sync(busType: Int, cancellable: Pointer?, error: PointerByReference): Pointer?
    fun g_dbus_connection_get_unique_name(connection: Pointer): String
    fun g_dbus_connection_call_sync(
        connection: Pointer, busName: String, objectPath: String, interfaceName: String, methodName: String,
        parameters: Pointer?, replyType: Pointer?, flags: Int, timeoutMs: Int, cancellable: Pointer?, error: PointerByReference,
    ): Pointer?
    fun g_dbus_node_info_new_for_xml(xml: String, error: PointerByReference): Pointer?
    fun g_dbus_node_info_lookup_interface(info: Pointer, name: String): Pointer?
    fun g_dbus_connection_register_object(
        connection: Pointer, objectPath: String, interfaceInfo: Pointer, vtable: InterfaceVTable,
        userData: Pointer?, userDataFree: Pointer?, error: PointerByReference,
    ): Int
    fun g_dbus_connection_emit_signal(
        connection: Pointer, destination: String?, objectPath: String, interfaceName: String, signalName: String,
        parameters: Pointer?, error: PointerByReference,
    ): Boolean
    fun g_dbus_connection_signal_subscribe(
        connection: Pointer, sender: String?, interfaceName: String?, member: String?, objectPath: String?,
        arg0: String?, flags: Int, callback: SignalCallback, userData: Pointer?, userDataFree: Pointer?,
    ): Int
    fun g_dbus_method_invocation_return_value(invocation: Pointer, parameters: Pointer?)
    fun g_dbus_method_invocation_return_dbus_error(invocation: Pointer, name: String, message: String)
}

internal fun interface MethodCallback : Callback {
    @Suppress("LongParameterList")
    fun invoke(
        connection: Pointer, sender: String?, objectPath: String, interfaceName: String, methodName: String,
        parameters: Pointer, invocation: Pointer, userData: Pointer?,
    )
}

internal fun interface PropertyCallback : Callback {
    @Suppress("LongParameterList")
    fun invoke(
        connection: Pointer, sender: String?, objectPath: String, interfaceName: String, propertyName: String,
        error: Pointer?, userData: Pointer?,
    ): Pointer?
}

internal fun interface SignalCallback : Callback {
    @Suppress("LongParameterList")
    fun invoke(
        connection: Pointer, sender: String?, objectPath: String, interfaceName: String, signalName: String,
        parameters: Pointer, userData: Pointer?,
    )
}

/** `GDBusInterfaceVTable`: three handlers and eight reserved pointers. */
@Structure.FieldOrder("methodCall", "getProperty", "setProperty", "padding")
internal class InterfaceVTable(
    @JvmField var methodCall: MethodCallback? = null,
    @JvmField var getProperty: PropertyCallback? = null,
) : Structure() {
    @JvmField var setProperty: Callback? = null
    @JvmField var padding: Array<Pointer?> = arrayOfNulls(8)
}

class BusError(message: String) : Exception(message)

/**
 * The session bus connection with a GLib main loop on its own thread: exported objects and
 * signal subscriptions are dispatched there. Calls may come from any thread.
 */
class SessionBus private constructor(internal val connection: Pointer) {
    internal val glib: GLib = GLIB
    internal val gio: Gio = GIO
    private val context = glib.g_main_context_new()
    private val loop = glib.g_main_loop_new(context, false)
    // Callbacks handed to GLib must stay reachable for as long as GLib may call them.
    private val pinned = mutableListOf<Any>()

    val uniqueName: String get() = gio.g_dbus_connection_get_unique_name(connection)

    /** Runs [setup] on the bus thread, then dispatches until [close]. */
    fun start(setup: (SessionBus) -> Unit) {
        val started = java.util.concurrent.CompletableFuture<Unit>()
        Thread({
            glib.g_main_context_push_thread_default(context)
            try {
                setup(this)
            } catch (e: Exception) {
                started.completeExceptionally(e)
                return@Thread
            }
            started.complete(Unit)
            glib.g_main_loop_run(loop)
        }, "session-bus").apply { isDaemon = true }.start()
        started.get(5, java.util.concurrent.TimeUnit.SECONDS)
    }

    fun close() = glib.g_main_loop_quit(loop)

    internal fun pin(callback: Any) { synchronized(pinned) { pinned += callback } }

    /** Synchronous call; the reply is returned owned by the caller (unref it). */
    internal fun call(dest: String, path: String, iface: String, method: String, params: Pointer?, timeoutMs: Int = 2_000): Pointer =
        checked { err -> gio.g_dbus_connection_call_sync(connection, dest, path, iface, method, params, null, 0, timeoutMs, null, err) }

    internal fun <T : Any> checked(op: (PointerByReference) -> T?): T {
        val err = PointerByReference()
        return op(err) ?: throw takeError(err)
    }

    internal fun takeError(err: PointerByReference): BusError = takeError(glib, err)

    companion object {
        private val GLIB: GLib by lazy { Native.load("glib-2.0", GLib::class.java) }
        private val GIO: Gio by lazy { Native.load("gio-2.0", Gio::class.java) }

        private fun takeError(glib: GLib, err: PointerByReference): BusError {
            val e = err.value ?: return BusError("unknown GLib error")
            // GError: guint32 domain, gint code, gchar *message.
            val message = e.getPointer(8).getString(0)
            glib.g_error_free(e)
            return BusError(message)
        }

        /** Null when there is no session bus or no GLib on this system. */
        fun connect(): SessionBus? = runCatching {
            val err = PointerByReference()
            val conn = GIO.g_bus_get_sync(G_BUS_TYPE_SESSION, null, err) ?: throw takeError(GLIB, err)
            SessionBus(conn)
        }.onFailure { System.err.println("session bus unavailable: $it") }.getOrNull()

        private const val G_BUS_TYPE_SESSION = 2
    }
}

/**
 * A value from GVariant text. `g_variant_parse`, not `g_variant_new_parsed`: the latter treats
 * `%` as a format directive, and labels are free text.
 */
internal fun GLib.parse(text: String): Pointer {
    val err = PointerByReference()
    val parsed = g_variant_parse(null, utf8z(text), null, null, err)
    // Parse output is not floating; a reply or property getter takes ownership of this reference.
    return parsed ?: throw BusError("bad GVariant text ${text.take(80)}: ${err.value?.getPointer(8)?.getString(0)}")
}

/** A GVariant string literal in text form, quoted and escaped for [parse]. */
internal fun GLib.literal(text: String): String {
    val v = g_variant_new_string((text + "\u0000").toByteArray(Charsets.UTF_8))
    val printed = g_variant_print(v, false)
    val out = printed.getString(0, "UTF-8")
    g_free(printed)
    g_variant_unref(g_variant_ref_sink(v))
    return out
}
