package com.getqxchat.ui

import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.PerVaultGuard
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.VaultFailure
import java.io.File
import java.nio.file.Files
import java.util.Properties
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The frozen bytes of the files `slot` and `tries`, read and
 * written. The vectors were made without this code: a red here is a change
 * of format, never a vector to correct.
 */
class SlotVectorsTest {
    private val root = Files.createTempDirectory("qxp-slot-vectors").toFile()
    private val dir = File(root, "vault")
    private val slot = File(dir, "slot")
    private val tries = File(dir, "tries")
    private val vectors = Properties().also { all -> javaClass.getResourceAsStream("/slot-v2/vectors.properties")!!.reader().use { all.load(it) } }
    private val counter = MemoryGuard()

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun text(name: String): String = requireNotNull(vectors.getProperty(name)) { name }
    private fun bytes(name: String) = text(name).hexToByteArray()
    private fun guard(key: String, name: String = "") = MemoryGuard().apply { keys[name] = SecretKeySpec(bytes("key.$key"), "AES") }
    private fun shared(guard: MemoryGuard) = PerVaultGuard("", guard::forVault)

    /** The vault whose slot file is [bytes], with the keys of the vectors. */
    private fun vault(bytes: ByteArray, desktop: Boolean = false): FileVault {
        dir.deleteRecursively()
        dir.mkdirs()
        slot.writeBytes(bytes)
        val guards = if (desktop) KeyGuards(null, guard("user"), UnlockMethod.Keyring) else KeyGuards(
            guard("device", text("name.device")), shared(guard("user")), oldDevice = shared(guard("old-device")),
            biometric = guard("biometric", text("name.biometric")),
            pin = MemoryPinKey().apply { keys[text("name.pin")] = bytes("key.pin") }, counter = counter,
        )
        return FileVault(dir, guards) { 1_000_000 }
    }

    private fun unlock(method: UnlockMethod) = when (method) {
        UnlockMethod.Passphrase -> Unlock.WithPassphrase(Secret.of(text("passphrase")))
        UnlockMethod.Pin -> Unlock.WithPin(Secret.of(text("pin.digits")))
        UnlockMethod.Biometric -> Unlock.WithBiometric
        UnlockMethod.DeviceCredential, UnlockMethod.Keyring -> Unlock.WithDeviceCredential
    }

    private fun methods(list: String) = list.split(',').filter { it.isNotEmpty() }.map(UnlockMethod::valueOf)

    private suspend fun failure(block: suspend () -> Any?): VaultFailure? = try {
        block()
        null
    } catch (e: VaultFailure) {
        e
    }

    /** Runs [check] on every vector called `[group].name.slot` and gives all that is wrong, not the first only. */
    private suspend fun every(group: String, suffix: String, check: suspend (String) -> Unit) {
        val names = vectors.stringPropertyNames().filter { it.startsWith(group) && it.endsWith(suffix) }.map { it.removeSuffix(suffix) }.sorted()
        assertTrue(names.size > 10)
        val wrong = names.mapNotNull { name -> runCatching { check(name) }.exceptionOrNull()?.let { "$name: $it" } }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun everyKindIsReadAndWrittenByteForByte() = runBlocking<Unit> {
        every("open.", ".slot") { v ->
            val opens = methods(text("$v.opens"))
            val broken = methods(text("$v.broken"))
            val vault = vault(bytes("$v.slot"), text("$v.on") == "desktop")
            suspend fun openAll() = UnlockMethod.entries.filter { it in opens || it in broken }.forEach { method ->
                if (method in broken) assertEquals(VaultFailure.Unreadable, failure { vault.unlock(unlock(method)) })
                else assertArrayEquals("$method", bytes("vault.key"), vault.unlock(unlock(method)).key.exportKey())
            }
            assertEquals(opens, vault.opens())
            assertEquals(text("$v.erase").toInt().takeIf { it > 0 }, vault.limits().eraseAfter)
            vault.setEraseAfter(5)
            assertEquals("written", text("$v.written"), slot.readBytes().toHexString())
            vault.setEraseAfter(null)
            assertEquals("reset", text("$v.reset"), slot.readBytes().toHexString())
            openAll()
            // A passphrase under the old key moves to a new one, whose name is random.
            if (text("$v.after") == "converted") assertEquals("6", slot.readBytes()[50].toString())
            else assertEquals("after", text("$v.after"), slot.readBytes().toHexString())
        }
    }

    @Test
    fun versionOneOpensAsItIs() = runBlocking<Unit> {
        for (kind in 1..3) {
            val v = "open.version-1-kind-$kind"
            val vault = vault(bytes("$v.slot"), text("$v.on") == "desktop")
            assertArrayEquals(v, bytes("vault.key"), vault.unlock(unlock(methods(text("$v.opens")).single())).key.exportKey())
        }
    }

    @Test
    fun everyRefusalIsTheRightOneAndChangesNothing() = runBlocking<Unit> {
        every("refuse.", "") { v ->
            val (why, hex) = text(v).split(':')
            val vault = vault(hex.hexToByteArray())
            for (method in UnlockMethod.entries) assertEquals("$method", why, failure { vault.unlock(unlock(method)) }.toString())
            for (change in listOf<suspend () -> Unit>({ vault.setEraseAfter(5) }, { vault.remove(UnlockMethod.Pin) })) assertEquals(why, failure(change).toString())
            assertEquals(hex, slot.readBytes().toHexString())
            assertEquals(listOf("slot"), dir.list()!!.toList())
        }
    }

    @Test
    fun theCountIsWrittenByteForByte() = runBlocking<Unit> {
        val wrong = { Unlock.WithPassphrase(Secret.of("another passphrase of 2026")) }
        for (desktop in listOf(true, false)) {
            val vault = vault(bytes(if (desktop) "open.1.slot" else "open.6+4+5.slot"), desktop)
            suspend fun plain() = tries.readBytes().let { if (desktop) it else counter.forVault(text("vault.name")).unwrap(it) }.toHexString()
            vault.setEraseAfter(5)
            assertEquals(text("tries.none"), plain())
            assertEquals(VaultFailure.WrongPassphrase, failure { vault.unlock(wrong()) })
            assertEquals(text("tries.one-wrong-at-1000000"), plain())
            assertEquals(4, vault.limits().triesLeft)
        }
    }

    /** The desktop's count is in clear: nothing but its check tells a damaged one. */
    @Test
    fun noDamagedBitOfTheCountErases() = runBlocking<Unit> {
        val wrong = { Unlock.WithPassphrase(Secret.of("another passphrase of 2026")) }
        val vault = vault(bytes("open.1.slot"), desktop = true)
        vault.setEraseAfter(5)
        assertEquals(VaultFailure.WrongPassphrase, failure { vault.unlock(wrong()) })
        val good = tries.readBytes()
        // One wrong try became five, in one bit.
        tries.writeBytes(good.copyOf().also { it[5] = 5 })
        assertEquals(VaultFailure.WrongPassphrase, failure { vault.unlock(wrong()) })
        assertTrue(slot.exists())
        for (bit in 0 until good.size * 8) {
            tries.writeBytes(good.copyOf().also { it[bit / 8] = (it[bit / 8].toInt() xor (1 shl bit % 8)).toByte() })
            assertEquals("bit $bit", null, vault.limits().triesLeft)
        }
        vault.unlock(unlock(UnlockMethod.Passphrase))
    }
}
