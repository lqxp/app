package com.getqxchat.ui

import com.getqxchat.ui.core.KeyGuard
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.PinKey
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.VaultFailure
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Changes of the vault in place. */
internal suspend fun FileVault.add(current: Unlock, new: Unlock) = add(inPlace(), current, new)
internal suspend fun FileVault.remove(method: UnlockMethod) = remove(inPlace(), method)
internal suspend fun FileVault.setEraseAfter(tries: Int?) = setEraseAfter(inPlace(), tries)

/** Stand-in for the HMAC keys in secure hardware that every PIN goes through, one per vault. */
class MemoryPinKey : PinKey {
    val keys = mutableMapOf<String, ByteArray>()
    var secure = true
    /** The key store does not answer; its keys are not gone. */
    var silent = false
    /** Refuses to delete keys. */
    var stuck = false
    /** Runs when a PIN is being checked: the process may end there. */
    var onMac: () -> Unit = {}
    /** What was handed over and handed back, to check that it is wiped. */
    val seen = mutableListOf<ByteArray>()

    override suspend fun make() = error("a PIN key belongs to a vault")
    override suspend fun mac(input: ByteArray) = error("a PIN key belongs to a vault")
    override suspend fun forget() = error("a PIN key belongs to a vault")

    override fun named(name: String): PinKey = object : PinKey {
        override fun named(name: String) = this@MemoryPinKey.named(name)

        override suspend fun make() {
            if (!secure) throw VaultFailure.NoSecureHardware
            keys[name] = SecureRandom().generateSeed(32)
        }

        override suspend fun mac(input: ByteArray): ByteArray {
            val k = keys[name].takeUnless { silent } ?: throw VaultFailure.KeyLost
            onMac()
            return Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(k, "HmacSHA256")) }.doFinal(input).also { seen += input; seen += it }
        }

        override suspend fun forget() {
            if (stuck) throw VaultFailure.WriteFailed
            keys -= name
        }
    }
}

/**
 * Stand-in for Android Keystore keys in JVM tests: AES-256-GCM with keys
 * held in memory by name, `iv(12) ‖ ciphertext` as the Keystore guard writes.
 * The fixed name "" is that of older vaults. The real Keystore binding runs
 * on the emulator, not here.
 */
class MemoryGuard : KeyGuard {
    val keys = mutableMapOf<String, SecretKey>()
    /** Makes the next prompts fail as a dismissed one does. */
    var dismissed = false
    /** Gives no key back, though none is gone: passing trouble, which the Keystore does not tell from a lost key. */
    var silent = false
    /** Refuses to delete keys. */
    var stuck = false
    /** Run before each wrap and each unwrap. */
    var onWrap: () -> Unit = {}
    var onUnwrap: () -> Unit = {}
    /** Run before a key is deleted. */
    var onForget: () -> Unit = {}
    var prompts = 0

    private val shared = Named("")

    override suspend fun wrap(secret: ByteArray) = shared.wrap(secret)
    override suspend fun unwrap(wrapped: ByteArray) = shared.unwrap(wrapped)
    override fun forVault(vault: String): KeyGuard = Named(vault)

    private inner class Named(val name: String) : KeyGuard {
        override fun forVault(vault: String) = Named(vault)

        override suspend fun forget(wrapped: ByteArray) {
            if (stuck) throw VaultFailure.WriteFailed
            onForget()
            keys -= name
        }

        override suspend fun wrap(secret: ByteArray): ByteArray {
            prompts++
            if (dismissed) throw VaultFailure.Cancelled
            onWrap()
            // A new key takes the place of the old one, as in KeystoreGuard; [stuck], the old one stays and is used again.
            val key = keys[name].takeIf { stuck || name.isEmpty() } ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { keys[name] = it }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
            return cipher.iv + cipher.doFinal(secret)
        }

        override suspend fun unwrap(wrapped: ByteArray): ByteArray {
            prompts++
            if (dismissed) throw VaultFailure.Cancelled
            onUnwrap()
            if (wrapped.size <= 12) throw VaultFailure.Unreadable
            val k = keys[name].takeUnless { silent } ?: throw VaultFailure.KeyLost
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, wrapped, 0, 12)) }
            return try {
                cipher.doFinal(wrapped, 12, wrapped.size - 12)
            } catch (_: AEADBadTagException) {
                throw VaultFailure.Unreadable
            }
        }
    }
}
