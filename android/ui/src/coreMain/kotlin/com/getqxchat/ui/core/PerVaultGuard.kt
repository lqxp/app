package com.getqxchat.ui.core

import java.security.SecureRandom

/**
 * One key per vault in a key store whose keys have names (the Android
 * Keystore): [named] gives the guard of one name, whose `forget` deletes
 * that key.
 *
 * A wrap is `"QXPKEY1:" ‖ id(16) ‖ the wrap of the key named [first]-id`,
 * with a random id, so a new vault can neither use nor replace the key of
 * another one. A wrap without that beginning is of a vault made before: its
 * key is named [first] itself. Those versions kept one vault at a time, so
 * no two of them share it.
 */
class PerVaultGuard(private val first: String, private val named: (alias: String) -> KeyGuard) : KeyGuard {
    override suspend fun wrap(secret: ByteArray): ByteArray {
        val id = ByteArray(ID_LEN).also(SecureRandom()::nextBytes)
        val key = named(alias(id))
        val wrapped = try {
            key.wrap(secret)
        } catch (e: Throwable) {
            // The prompt was dismissed, for example: no vault will name this key.
            try {
                key.forget(ByteArray(0))
            } catch (_: VaultFailure) {
            }
            throw e
        }
        return MARK + id + wrapped
    }

    override suspend fun unwrap(wrapped: ByteArray): ByteArray = keyOf(wrapped).let { (key, inner) -> key.unwrap(inner) }

    override suspend fun forget(wrapped: ByteArray) = keyOf(wrapped).let { (key, inner) -> key.forget(inner) }

    private fun keyOf(wrapped: ByteArray): Pair<KeyGuard, ByteArray> {
        val start = MARK.size + ID_LEN
        if (!names(wrapped)) return named(first) to wrapped
        return named(alias(wrapped.copyOfRange(MARK.size, start))) to wrapped.copyOfRange(start, wrapped.size)
    }

    private fun alias(id: ByteArray) = first + "-" + id.joinToString("") { "%02x".format(it) }

    internal companion object {
        private const val ID_LEN = 16
        private val MARK = "QXPKEY1:".encodeToByteArray()

        /** Whether [wrapped] names a key of its own. */
        fun names(wrapped: ByteArray) = wrapped.size >= MARK.size + ID_LEN && wrapped.copyOf(MARK.size).contentEquals(MARK)
    }
}
