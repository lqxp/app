package com.getqxchat.desktop

import com.getqxchat.ui.core.KeyGuard
import com.getqxchat.ui.core.VaultFailure
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("FunctionName", "LongParameterList")
internal interface LibSecret : Library {
    fun secret_schema_new(name: String, flags: Int, vararg attributes: Any?): Pointer
    fun secret_value_new(secret: Pointer, length: Long, contentType: String): Pointer
    fun secret_value_get(value: Pointer, length: LongByReference): Pointer
    fun secret_value_unref(value: Pointer)
    fun secret_password_store_binary_sync(
        schema: Pointer, collection: String?, label: String, value: Pointer, cancellable: Pointer?, error: PointerByReference,
        vararg attributes: Any?,
    ): Boolean
    fun secret_password_clear_sync(schema: Pointer, cancellable: Pointer?, error: PointerByReference, vararg attributes: Any?): Boolean
    fun secret_password_lookup_binary_sync(schema: Pointer, cancellable: Pointer?, error: PointerByReference, vararg attributes: Any?): Pointer?
}

/**
 * The vault key in the freedesktop Secret Service (GNOME Keyring, KWallet, KeePassXC), through
 * libsecret on the session bus; nothing leaves the machine. The service keeps the key encrypted
 * under the user's login and hands it out while the session is open, so the vault opens without
 * a passphrase. The key itself is the item; the slot on disk keeps only the item's random id.
 *
 * Windows (Credential Manager / DPAPI) and macOS (Keychain) have no guard yet: the vault opens
 * with a passphrase there.
 */
class SecretServiceGuard private constructor(private val lib: LibSecret) : KeyGuard {
    private val schema = lib.secret_schema_new(SCHEMA, SCHEMA_NONE, ATTRIBUTE, ATTRIBUTE_STRING, null)
    private val random = SecureRandom()

    override suspend fun wrap(secret: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        val id = ByteArray(ID_LEN).also(random::nextBytes)
        val buffer = Memory(secret.size.toLong().coerceAtLeast(1))
        try {
            buffer.write(0, secret, 0, secret.size)
            val value = lib.secret_value_new(buffer, secret.size.toLong(), "application/octet-stream")
            val err = PointerByReference()
            val stored = try {
                lib.secret_password_store_binary_sync(schema, null, LABEL, value, null, err, ATTRIBUTE, hex(id), null)
            } finally {
                lib.secret_value_unref(value)
            }
            if (!stored) throw failure(err, VaultFailure.WriteFailed)
        } finally {
            buffer.clear()
        }
        id
    }

    override suspend fun unwrap(wrapped: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        if (wrapped.size != ID_LEN) throw VaultFailure.Unreadable
        val err = PointerByReference()
        // A locked keyring asks for the login password here, in the service's own prompt;
        // dismissing it, or a service that is not running, ends in Cancelled and can be retried.
        val value = lib.secret_password_lookup_binary_sync(schema, null, err, ATTRIBUTE, hex(wrapped), null)
            ?: throw if (err.value != null) failure(err, VaultFailure.Cancelled) else VaultFailure.KeyLost
        try {
            val length = LongByReference()
            val bytes = lib.secret_value_get(value, length)
            bytes.getByteArray(0, length.value.toInt())
        } finally {
            lib.secret_value_unref(value)
        }
    }

    override suspend fun forget(wrapped: ByteArray) = withContext(Dispatchers.IO) {
        if (wrapped.size != ID_LEN) return@withContext
        val err = PointerByReference()
        // False with no error: the item was already gone.
        if (!lib.secret_password_clear_sync(schema, null, err, ATTRIBUTE, hex(wrapped), null) && err.value != null) {
            throw failure(err, VaultFailure.WriteFailed)
        }
    }

    private fun failure(err: PointerByReference, kind: VaultFailure): VaultFailure {
        // GError: guint32 domain, gint code, gchar *message.
        System.err.println("secret service: ${err.value.getPointer(8).getString(0)}")
        GLIB.g_error_free(err.value)
        return kind
    }

    companion object {
        private const val SCHEMA = "com.getqxchat.Vault"
        private const val ATTRIBUTE = "slot"
        private const val LABEL = "QxChat vault key"
        private const val ID_LEN = 16
        private const val SCHEMA_NONE = 0
        private const val ATTRIBUTE_STRING = 0
        private const val DEFAULT_NAME = "org.freedesktop.secrets"

        private val GLIB: GLib by lazy { Native.load("glib-2.0", GLib::class.java) }

        /**
         * A guard when the session has a Secret Service and libsecret is installed, null
         * otherwise: the vault then offers the passphrase only. libsecret reads
         * SECRET_SERVICE_BUS_NAME from the C environment, so the probe does too.
         */
        fun connect(bus: SessionBus?): SecretServiceGuard? {
            if (bus == null) return null
            val name = bus.glib.g_getenv("SECRET_SERVICE_BUS_NAME") ?: DEFAULT_NAME
            return try {
                // Starts the service if it is activatable and answers only once it runs.
                bus.glib.g_variant_unref(bus.call(name, "/org/freedesktop/secrets", "org.freedesktop.DBus.Peer", "Ping", null, timeoutMs = 5_000))
                SecretServiceGuard(Native.load("libsecret-1.so.0", LibSecret::class.java))
            } catch (e: BusError) {
                System.err.println("no secret service: ${e.message}")
                null
            } catch (e: UnsatisfiedLinkError) {
                System.err.println("no libsecret: ${e.message}")
                null
            }
        }

        private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    }
}
