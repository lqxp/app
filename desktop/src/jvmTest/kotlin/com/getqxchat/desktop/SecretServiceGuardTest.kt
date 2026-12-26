package com.getqxchat.desktop

import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.VaultFailure
import com.sun.jna.Library
import com.sun.jna.Native
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.BeforeClass
import org.junit.Test

@Suppress("FunctionName")
private interface LibC : Library {
    fun setenv(name: String, value: String, overwrite: Int): Int
    fun getenv(name: String): String?
}

/**
 * The keyring guard through the real libsecret and GLib, against tools/secret-service-fixture.py
 * on a private bus with no service files: the user's session bus and keyring are never reached.
 */
class SecretServiceGuardTest {
    companion object {
        private const val NAME = "com.getqxchat.test.Secrets"
        private val dir: File = Files.createTempDirectory("qxp-secret-service").toFile()
        private lateinit var daemon: Process
        private lateinit var service: Process
        private lateinit var busAddress: String
        private var bus: SessionBus? = null

        @BeforeClass
        @JvmStatic
        fun startBus() {
            val config = File(dir, "bus.conf").apply {
                writeText(
                    """
                    <!DOCTYPE busconfig PUBLIC "-//freedesktop//DTD D-Bus Bus Configuration 1.0//EN"
                     "http://www.freedesktop.org/standards/dbus/1.0/busconfig.dtd">
                    <busconfig>
                      <type>session</type>
                      <listen>unix:dir=${dir.path}</listen>
                      <auth>EXTERNAL</auth>
                      <policy context="default"><allow send_destination="*" eavesdrop="true"/><allow eavesdrop="true"/><allow own="*"/></policy>
                    </busconfig>
                    """.trimIndent(),
                )
            }
            daemon = ProcessBuilder("dbus-daemon", "--config-file=${config.path}", "--nofork", "--print-address=1").start()
            val address = checkNotNull(daemon.inputStream.bufferedReader().readLine()) { "dbus-daemon printed no address" }
            busAddress = address
            // GLib and libsecret read these from the C environment when they first connect; nothing in
            // this test JVM has connected before. The bus name keeps libsecret off the real service even
            // if the address were ignored.
            val libc = Native.load("c", LibC::class.java)
            check(libc.setenv("DBUS_SESSION_BUS_ADDRESS", address, 1) == 0 && libc.setenv("SECRET_SERVICE_BUS_NAME", NAME, 1) == 0)
            check(libc.getenv("DBUS_SESSION_BUS_ADDRESS") == address && libc.getenv("SECRET_SERVICE_BUS_NAME") == NAME)
            service = ProcessBuilder("python3", "tools/secret-service-fixture.py", NAME)
                .apply { environment()["DBUS_SESSION_BUS_ADDRESS"] = address }
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start()
            check(service.inputStream.bufferedReader().readLine() == "ready") { "secret service fixture did not start" }
            bus = checkNotNull(SessionBus.connect()) { "private bus unreachable" }
        }

        @AfterClass
        @JvmStatic
        fun stopBus() {
            service.destroy()
            daemon.destroy()
            service.waitFor(5, TimeUnit.SECONDS)
            daemon.waitFor(5, TimeUnit.SECONDS)
            dir.deleteRecursively()
        }
    }

    private suspend fun expect(failure: VaultFailure, block: suspend () -> Unit) {
        try {
            block()
            fail("expected $failure")
        } catch (e: VaultFailure) {
            assertEquals(failure, e)
        }
    }

    @Test
    fun noBusMeansNoKeyring() {
        assertNull(SecretServiceGuard.connect(null))
    }

    @Test
    fun theKeyGoesToTheServiceAndOnlyItsIdToTheSlot() = runBlocking<Unit> {
        val guard = checkNotNull(SecretServiceGuard.connect(bus)) { "the fixture's service was not found" }
        val key = ByteArray(32) { (it * 7 + 1).toByte() }
        val id = guard.wrap(key)
        assertEquals(16, id.size)
        assertArrayEquals(key, guard.unwrap(id))
        // A second key gets its own item; the first is still there.
        val other = guard.wrap(ByteArray(32) { 9 })
        assertArrayEquals(key, guard.unwrap(id))
        assertArrayEquals(ByteArray(32) { 9 }, guard.unwrap(other))

        expect(VaultFailure.KeyLost) { guard.unwrap(ByteArray(16)) }
        expect(VaultFailure.Unreadable) { guard.unwrap(ByteArray(3)) }
    }

    @Test
    fun aKeyringVaultOpensWithoutAPassphrase() = runBlocking<Unit> {
        val guard = checkNotNull(SecretServiceGuard.connect(bus)) { "the fixture's service was not found" }
        val vaultDir = File(dir, "vault")
        val vault = FileVault(vaultDir, KeyGuards(device = null, user = guard, userMethod = UnlockMethod.Keyring))
        assertEquals(listOf(UnlockMethod.Keyring, UnlockMethod.Passphrase), vault.methods)
        vault.create(Unlock.WithDeviceCredential)
        assertEquals(UnlockMethod.Keyring, vault.existing())
        vault.unlock(Unlock.WithDeviceCredential)
        // The slot holds the version, the kind, the vault id and the item id: no key material.
        assertEquals(2 + 16 + 16, File(vaultDir, "slot").length().toInt())
    }

    /** Every item the service holds. */
    private fun items(): Set<String> {
        val call = ProcessBuilder(
            "gdbus", "call", "--address", busAddress, "--dest", NAME, "--object-path", "/org/freedesktop/secrets",
            "--method", "org.freedesktop.Secret.Service.SearchItems", "{}",
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val answer = call.inputStream.bufferedReader().readText()
        assertEquals(0, call.waitFor())
        return Regex("/org/freedesktop/secrets/collection/login/[0-9]+").findAll(answer).map { it.value }.toSet()
    }

    /** A new vault sets the old one aside with its key; only a log-out or an erasure the person asked for deletes it. */
    @Test
    fun aKeyringItemGoesOnlyWithTheVaultThePersonErases() = runBlocking<Unit> {
        val guard = checkNotNull(SecretServiceGuard.connect(bus)) { "the fixture's service was not found" }
        val guards = KeyGuards(device = null, user = guard, userMethod = UnlockMethod.Keyring)
        val vaultDir = File(dir, "vault-forget")
        val vault = FileVault(vaultDir, guards)
        fun item(folder: File) = File(folder, "slot").readBytes().let { it.copyOfRange(2 + 16, it.size) }
        // The other tests of this class leave items of their own on the same service.
        val before = items()

        vault.create(Unlock.WithDeviceCredential)
        val first = item(vaultDir)
        val firstKey = guard.unwrap(first)
        assertEquals(1, (items() - before).size)

        vault.create(Unlock.WithDeviceCredential)
        val second = item(vaultDir)
        assertEquals(2, (items() - before).size)
        val aside = vault.setAside().single()
        val asideDir = File(dir, aside.id)
        assertArrayEquals("the first key is the set-aside vault's", first, item(asideDir))
        assertArrayEquals(firstKey, guard.unwrap(first))
        FileVault(asideDir, guards).unlock(Unlock.WithDeviceCredential)

        // Log-out: the current account's key goes, the older account keeps its own.
        vault.destroy(vault.inPlace())
        expect(VaultFailure.KeyLost) { guard.unwrap(second) }
        assertArrayEquals(firstKey, guard.unwrap(first))
        assertEquals(1, (items() - before).size)
        assertEquals(listOf(aside), vault.setAside())
        // Nothing left to forget: a second delete is quiet.
        vault.destroy()

        // The person asks for the older one to be erased too: nothing of either stays.
        vault.eraseAside(aside.id)
        expect(VaultFailure.KeyLost) { guard.unwrap(first) }
        assertEquals(before, items())
        assertTrue(vault.setAside().isEmpty())
    }
}
