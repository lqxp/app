package com.getqxchat.ui

import com.getqxchat.core.Network
import com.getqxchat.core.QxpClient
import com.getqxchat.core.VaultKey
import com.getqxchat.core.SealedChanges
import com.getqxchat.core.SealedPage
import com.getqxchat.ui.core.AppValues
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuard
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.PerVaultGuard
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.VaultFailure
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val FIXTURE_PASSPHRASE = "vault fixture passphrase 2026"
private const val PASSPHRASE = "a passphrase of 2026 for tests"
/** A conversation id as page files name it. */
private const val PAGE_OF = "AAAAAAAAAAAAAAAAAAAAAA"
/** Identity key of the device in the fixture's state, rewritten under a witnessed configuration. */
private const val FIXTURE_IDENTITY = "b0bcbef515a66578276e00bb094baacc30598cde5e7493af86fec369a5e8d254"

/**
 * The vault on disk with the real Rust sealing: the committed version 1
 * fixture, the three kinds of key slot, and hostile changes to the files.
 * Keystore keys are [MemoryGuard] doubles.
 */
class VaultTest {
    private val root = Files.createTempDirectory("qxp-vault-test").toFile()
    private val testConfig = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun fixture(): Pair<File, ByteArray> {
        val source = File(requireNotNull(javaClass.getResource("/vault-v1")).toURI())
        val dir = File(root, "fixture")
        File(source, "vault").copyRecursively(dir)
        return dir to File(source, "config.qxcf").readBytes()
    }

    private fun passphrase(text: String = PASSPHRASE) = Unlock.WithPassphrase(Secret.of(text))

    private suspend fun <T> expect(failure: Any, block: suspend () -> T) {
        try {
            block()
            fail("expected $failure")
        } catch (e: Exception) {
            assertEquals(failure, e)
        }
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun versionOneFixtureOpensAndDropsAPageOfAnUnknownConversation() = runBlocking<Unit> {
        val (dir, config) = fixture()
        val vault = FileVault(dir, guards = null)
        assertEquals(UnlockMethod.Passphrase, vault.existing())
        expect(VaultFailure.WrongPassphrase) { vault.unlock(passphrase("vault fixture passphrase 2025")) }
        val opened = vault.unlock(passphrase(FIXTURE_PASSPHRASE))

        val pages = File(dir, "pages").listFiles()!!.map { com.getqxchat.core.SealedPage(it.name.substringBefore('.'), 0u, it.readBytes()) }
        QxpClient.fromVault(config, opened.key, File(dir, "state").readBytes(), pages, Network.Offline).use { client ->
            assertEquals(FIXTURE_IDENTITY, hex(client.identityPublic()))
            assertFalse(client.signedIn())
        }
        // The fixture's page belongs to no conversation of its state: the
        // core drops it, and the next save deletes its file.
        val core = opened.openCore(config, Network.Offline)
        core.persist()
        core.close()
        // Work still running when the core closes (log out, task swiped away)
        // ends as a cancellation, not an uncaught crash.
        try {
            core.signedIn()
            fail("a closed core answered")
        } catch (e: kotlinx.coroutines.CancellationException) {
        }
        assertEquals(emptyList<String>(), File(dir, "pages").list()!!.toList())
        assertTrue(File(dir, "state").exists())
    }

    @Test
    fun passphraseVaultKeepsTheStateAcrossARestart() = runBlocking<Unit> {
        val dir = File(root, "desktop")
        val vault = FileVault(dir, guards = null)
        assertNull(vault.existing())
        assertEquals(listOf(UnlockMethod.Passphrase), vault.methods)
        val secret = Secret.of(PASSPHRASE)
        val opened = vault.create(Unlock.WithPassphrase(secret))
        assertTrue("the passphrase is zeroed once used", secret.closed)
        File(dir, "slot").readBytes().let { assertEquals(listOf<Byte>(2, 0, 1), listOf(it[0], it[1], it[50])) }

        val identity = QxpClient.fromVault(testConfig, opened.key, null, emptyList(), Network.Offline).use { client ->
            client.ensureDevice()
            val changes = client.takeSealedChanges()
            assertTrue(changes.state != null)
            opened.write(changes)
            val quiet = client.takeSealedChanges()
            assertTrue("nothing changed, nothing to write", quiet.state == null && quiet.pages.isEmpty())
            client.identityPublic()
        }
        val state = File(dir, "state").readBytes()
        // Sealed: the plain state starts with "QXPS", the record does not.
        assertFalse(state.copyOfRange(0, 4).contentEquals("QXPS".toByteArray()))

        val again = FileVault(dir, guards = null).unlock(passphrase())
        QxpClient.fromVault(testConfig, again.key, state, emptyList(), Network.Offline).use { client ->
            assertArrayEquals(identity, client.identityPublic())
        }
    }

    @Test
    fun weakOrMismatchedPassphrasesAreRefused() = runBlocking<Unit> {
        val vault = FileVault(File(root, "weak"), guards = null)
        expect(VaultFailure.WeakPassphrase) { vault.create(passphrase("short")) }
        expect(VaultFailure.WeakPassphrase) { vault.create(passphrase("aaaaaaaaaaaaaaaaaaaaaaaa")) }
        assertNull(vault.existing())
    }

    @Test
    fun deviceBoundPassphraseSlotDoesNotOpenOnAnotherDevice() = runBlocking<Unit> {
        val dir = File(root, "android-passphrase")
        val device = MemoryGuard()
        FileVault(dir, KeyGuards(device, user = null)).create(passphrase())
        File(dir, "slot").readBytes().let { assertEquals(listOf<Byte>(2, 0, 6), listOf(it[0], it[1], it[50])) }
        FileVault(dir, KeyGuards(device, user = null)).unlock(passphrase())
        // The slot file copied to another device: its key store does not have this vault's key.
        expect(VaultFailure.KeyLost) { FileVault(dir, KeyGuards(MemoryGuard(), user = null)).unlock(passphrase()) }
        // Copied to a desktop, where no key store holds it at all.
        expect(VaultFailure.KeyLost) { FileVault(dir, guards = null).unlock(passphrase()) }
        device.keys.clear()
        expect(VaultFailure.KeyLost) { FileVault(dir, KeyGuards(device, user = null)).unlock(passphrase()) }
    }

    /** A vault as the app wrote it before this change: the screen lock alone, without a passphrase. */
    private suspend fun oldScreenLockVault(dir: File, user: MemoryGuard): VaultKey {
        val key = VaultKey.create()
        dir.mkdirs()
        File(dir, "slot").writeBytes(byteArrayOf(1, 3) + key.id() + user.wrap(key.exportKey()))
        return key
    }

    @Test
    fun deviceCredentialSlotNeedsThePrompt() = runBlocking<Unit> {
        val dir = File(root, "android-credential")
        val user = MemoryGuard()
        val vault = FileVault(dir, KeyGuards(MemoryGuard(), user))
        assertEquals("the screen lock is no longer offered", listOf(UnlockMethod.Passphrase), vault.methods)
        val created = oldScreenLockVault(dir, user)
        assertEquals(1, user.prompts)
        assertEquals(UnlockMethod.DeviceCredential, vault.existing())
        val opened = vault.unlock(Unlock.WithDeviceCredential)
        assertEquals(2, user.prompts)
        assertArrayEquals(created.id(), opened.key.id())
        assertArrayEquals(created.exportKey(), opened.key.exportKey())

        user.dismissed = true
        expect(VaultFailure.Cancelled) { vault.unlock(Unlock.WithDeviceCredential) }
        user.dismissed = false
        // New fingerprints enrolled or the screen lock removed: the key is gone.
        user.keys.clear()
        expect(VaultFailure.KeyLost) { vault.unlock(Unlock.WithDeviceCredential) }
    }

    @Test
    fun keyringSlotOpensWithoutAPassphraseAndAPassphraseSlotWithoutTheKeyring() = runBlocking<Unit> {
        val dir = File(root, "desktop-keyring")
        val keyring = MemoryGuard()
        val vault = FileVault(dir, KeyGuards(device = null, user = keyring, userMethod = UnlockMethod.Keyring))
        assertEquals(listOf(UnlockMethod.Keyring, UnlockMethod.Passphrase), vault.methods)
        val created = vault.create(passphrase(), also = Unlock.WithDeviceCredential)
        assertEquals(UnlockMethod.Keyring, vault.existing())
        assertArrayEquals(created.key.exportKey(), vault.unlock(Unlock.WithDeviceCredential).key.exportKey())
        keyring.keys.clear()
        expect(VaultFailure.KeyLost) { vault.unlock(Unlock.WithDeviceCredential) }
        assertArrayEquals("the passphrase still opens it", created.key.exportKey(), vault.unlock(passphrase()).key.exportKey())

        // Without a device guard the passphrase slot is the core's own: it opens with no keyring at all.
        val withPassphrase = File(root, "desktop-passphrase")
        FileVault(withPassphrase, KeyGuards(device = null, user = MemoryGuard(), userMethod = UnlockMethod.Keyring)).create(passphrase())
        assertEquals(UnlockMethod.Passphrase, FileVault(withPassphrase, guards = null).existing())
        FileVault(withPassphrase, guards = null).unlock(passphrase())
    }

    @Test
    fun damagedOrForeignRecordsAreReported() = runBlocking<Unit> {
        val (dir, config) = fixture()
        val vault = FileVault(dir, guards = null)

        val state = File(dir, "state")
        val good = state.readBytes()
        state.writeBytes(good.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() })
        expect(CoreFailure.StateCorrupted) { vault.unlock(passphrase(FIXTURE_PASSPHRASE)).openCore(config, Network.Offline) }
        state.writeBytes(good.copyOf().also { it[0] = 2 })
        expect(CoreFailure.Unsupported) { vault.unlock(passphrase(FIXTURE_PASSPHRASE)).openCore(config, Network.Offline) }
        state.writeBytes(good)

        val page = File(dir, "pages").listFiles()!!.single()
        page.renameTo(File(page.parentFile, page.name.replace(".0", ".1")))
        // A page out of its place, then a file that is no page: each costs itself, never the account.
        vault.unlock(passphrase(FIXTURE_PASSPHRASE)).openCore(config, Network.Offline).close()
        File(dir, "pages").listFiles()!!.single().renameTo(File(dir, "pages/not-a-page"))
        vault.unlock(passphrase(FIXTURE_PASSPHRASE)).openCore(config, Network.Offline).close()
        assertEquals(listOf("not-a-page"), File(dir, "pages").list()!!.toList())

        val slot = File(dir, "slot")
        val goodSlot = slot.readBytes()
        slot.writeBytes(goodSlot.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() })
        expect(VaultFailure.WrongPassphrase) { vault.unlock(passphrase(FIXTURE_PASSPHRASE)) }
        slot.writeBytes(goodSlot.copyOf().also { it[0] = 3 })
        expect(VaultFailure.Newer) { vault.unlock(passphrase(FIXTURE_PASSPHRASE)) }
        slot.writeBytes(goodSlot.copyOf().also { it[1] = 9 })
        expect(VaultFailure.Unreadable) { vault.unlock(passphrase(FIXTURE_PASSPHRASE)) }
    }

    @Test
    fun aWriteCutShortBeforeItsRenameIsDiscarded() = runBlocking<Unit> {
        val (dir, config) = fixture()
        val page = File(dir, "pages").listFiles()!!.single()
        File(page.parentFile, page.name + ".tmp").writeBytes(byteArrayOf(1, 2, 3))
        File(dir, "state.tmp").writeBytes(byteArrayOf(1, 2, 3))
        val core = FileVault(dir, guards = null).unlock(passphrase(FIXTURE_PASSPHRASE)).openCore(config, Network.Offline)
        core.close()
        assertEquals(listOf(page.name), File(dir, "pages").list()!!.toList())
    }

    @Test
    fun aNewVaultSetsTheUnreadableOneAsideWithItsKeyAndData() = runBlocking<Unit> {
        val (dir, _) = fixture()
        File(dir, "state").writeBytes(byteArrayOf(1, 2, 3))
        val before = files(dir)
        FileVault(dir, guards = null).create(passphrase()).key.id()
        assertFalse("the new vault inherits nothing", File(dir, "state").exists() || File(dir, "pages").exists())
        val aside = root.listFiles()!!.single { it != dir }
        assertEquals(before, files(aside))
        // The key, slot included, still opens it.
        FileVault(aside, guards = null).unlock(passphrase(FIXTURE_PASSPHRASE))
        // A log-out erases the account it is for, never another one in silence.
        val vault = FileVault(dir, guards = null)
        vault.destroy()
        assertEquals(listOf(aside.name), root.list()!!.toList())
        vault.eraseAside(vault.setAside().single().id)
        assertEquals(emptyList<String>(), root.list()!!.toList())
    }

    /** A vault takes its place in two renames: cut short around them, the old one and the new one both open. */
    @Test
    fun aReplacementCutShortLosesNeitherVault() = runBlocking<Unit> {
        val (dir, _) = fixture()
        val before = files(dir)
        val made = File(root, "made")
        FileVault(made, guards = null).create(passphrase())
        val fresh = File(root, "fixture.new")
        // The power went before the first rename: the old vault is still the one there.
        made.copyRecursively(fresh)
        assertEquals(UnlockMethod.Passphrase, FileVault(dir, guards = null).existing())
        assertEquals(before, files(dir))
        FileVault(dir, guards = null).finishErase()
        assertFalse(fresh.exists())
        // Between the two: the new one takes its place, the old one is listed.
        assertTrue(made.renameTo(fresh) && dir.renameTo(File(root, "fixture.aside-1")))
        val vault = FileVault(dir, guards = null)
        assertEquals(UnlockMethod.Passphrase, vault.existing())
        vault.unlock(passphrase())
        vault.bringBack(vault.setAside().single().id)
        assertEquals(before, files(dir))
        vault.unlock(passphrase(FIXTURE_PASSPHRASE))
        assertEquals(1, vault.setAside().size)
    }

    /** The Android Keystore as [PerVaultGuard] sees it: keys by name; [silent], it gives none back (it may be passing trouble). */
    private class NamedKeys {
        val keys = mutableMapOf<String, MemoryGuard>()
        var silent = false
        var dismissed = false

        /** As `KeystoreGuard`: each wrap makes the key anew, under the same name. */
        fun guard(alias: String): KeyGuard = object : KeyGuard {
            override fun forVault(vault: String) = guard("$alias-$vault")

            override suspend fun wrap(secret: ByteArray): ByteArray {
                val key = MemoryGuard().also { keys[alias] = it }
                if (dismissed) throw VaultFailure.Cancelled
                return key.wrap(secret)
            }

            override suspend fun unwrap(wrapped: ByteArray) = (keys[alias].takeUnless { silent } ?: throw VaultFailure.KeyLost).unwrap(wrapped)

            override suspend fun forget(wrapped: ByteArray) {
                keys.remove(alias)
            }
        }

        fun guards() = KeyGuards(guard("passphrase"), PerVaultGuard("user", ::guard), oldDevice = PerVaultGuard("device", ::guard), biometric = guard("biometric"))

        /** What the version before this change used. */
        fun namedGuards() = KeyGuards(PerVaultGuard("device", ::guard), PerVaultGuard("user", ::guard))

        /** What versions before one key per vault used. */
        fun oldGuards() = KeyGuards(guard("device"), guard("user"))
    }

    /** A vault as versions before this change wrote it: opened by the screen lock, or by a passphrase bound to the device. */
    private suspend fun vaultBefore(dir: File, guards: KeyGuards, screenLock: Boolean): ByteArray {
        val key = VaultKey.create()
        val payload = if (screenLock) key.id() + guards.user!!.wrap(key.exportKey()) else guards.device!!.wrap(key.sealPassphraseSlot(PASSPHRASE.toByteArray()))
        dir.mkdirs()
        File(dir, "slot").writeBytes(byteArrayOf(1, if (screenLock) 3 else 2) + payload)
        return key.id()
    }

    @Test
    fun recoveringWhileTheKeyStoreIsSilentKeepsTheOldKey() = runBlocking<Unit> {
        // One name for every vault, or one per vault.
        for (screenLock in listOf(true, false)) for (named in listOf(true, false)) {
            val unlock = { if (screenLock) Unlock.WithDeviceCredential else passphrase() }
            val store = NamedKeys()
            val dir = File(root, "keys")
            val old = vaultBefore(dir, if (named) store.namedGuards() else store.oldGuards(), screenLock)
            val vault = FileVault(dir, store.guards())
            assertArrayEquals("a vault made before opens", old, vault.unlock(unlock()).key.id())
            val kept = store.keys.keys.toSet()

            store.silent = true
            expect(VaultFailure.KeyLost) { vault.unlock(unlock()) }
            // The prompt of the new vault is dismissed: nothing changed, and no key is left over.
            store.dismissed = true
            expect(VaultFailure.Cancelled) { vault.create(passphrase(), Unlock.WithBiometric) }
            store.dismissed = false
            assertEquals(kept, store.keys.keys)
            store.silent = false
            assertArrayEquals(old, vault.unlock(unlock()).key.id())

            store.silent = true
            val new = vault.create(passphrase()).key.id()
            store.silent = false
            assertArrayEquals(new, vault.unlock(passphrase()).key.id())
            val aside = root.listFiles()!!.single { it != dir }
            assertArrayEquals("the key of the vault set aside is still its own", old, FileVault(aside, store.guards()).unlock(unlock()).key.id())
            // The old vault takes its keys along, and no other.
            vault.eraseAside(vault.setAside().single().id)
            assertArrayEquals(new, vault.unlock(passphrase()).key.id())
            assertTrue(store.keys.keys.none { it.startsWith("user") } && store.keys.keys.count { it.startsWith("passphrase") } == 1)
            root.listFiles()!!.forEach { it.deleteRecursively() }
        }
    }

    @Test
    fun aKeyGoesWithItsOwnVaultOnly() = runBlocking<Unit> {
        val store = NamedKeys()
        val vault = FileVault(File(root, "keys"), store.guards())
        val first = vault.create(passphrase(), Unlock.WithBiometric).key.id()
        val firstKeys = store.keys.keys.toSet()
        assertEquals(2, firstKeys.size)
        vault.create(passphrase())
        assertEquals(3, store.keys.size)
        assertTrue("random names, stored with the vault", store.keys.keys.all { Regex("(passphrase|biometric)-[0-9a-f]{32}").matches(it) })
        vault.destroy()
        assertEquals(firstKeys, store.keys.keys)
        assertNull("the one set aside does not come back by itself", vault.existing())
        val aside = vault.setAside().single().id
        vault.bringBack(aside)
        assertArrayEquals(first, vault.unlock(Unlock.WithBiometric).key.id())
        vault.create(passphrase())
        vault.eraseAside(vault.setAside().single().id)
        assertEquals(1, store.keys.size)
        vault.unlock(passphrase())
        vault.destroy()
        assertTrue(store.keys.isEmpty() && root.list()!!.isEmpty())
    }

    /** What names a vault stays when its methods change: its saves go on, and its erasure finds it. */
    @Test
    fun aVaultIsTheSameOneWhenItsMethodsChange() = runBlocking<Unit> {
        for (before in listOf(false, true)) {
            val store = NamedKeys()
            val dir = File(root, "same")
            if (before) vaultBefore(dir, store.oldGuards(), screenLock = false) else FileVault(dir, store.guards()).create(passphrase())
            val vault = FileVault(dir, store.guards())
            val id = vault.inPlace()
            val opened = vault.unlock(passphrase())
            val changes = SealedChanges(listOf(SealedPage(PAGE_OF, 0u, byteArrayOf(1))), emptyList(), byteArrayOf(1))
            vault.add(passphrase(), Unlock.WithBiometric)
            opened.write(changes)
            vault.setEraseAfter(5)
            vault.remove(UnlockMethod.Biometric)
            opened.write(changes)
            // Another takes its place: no change of method is written over that one.
            vault.create(passphrase())
            val there = files(dir)
            expect(VaultFailure.WriteFailed) { opened.write(changes) }
            assertEquals(there, files(dir))
            vault.destroy(id)
            assertEquals("only the one named is erased", there, files(dir))
            assertTrue(vault.setAside().isEmpty())
            root.listFiles()!!.forEach { it.deleteRecursively() }
        }
    }

    /** The wrong tries that erase are about the vault tried, never the ones set aside. */
    @Test
    fun theLastWrongTryErasesNoOtherVault() = runBlocking<Unit> {
        val vault = FileVault(File(root, "tried"), guards = null)
        vault.create(passphrase())
        vault.create(passphrase())
        vault.setEraseAfter(5)
        repeat(4) { expect(VaultFailure.WrongPassphrase) { vault.unlock(passphrase("not the passphrase at all")) } }
        expect(VaultFailure.Erased) { vault.unlock(passphrase("not the passphrase at all")) }
        assertNull(vault.existing())
        assertEquals("the one set aside stays", 1, vault.setAside().size)
        vault.bringBack(vault.setAside().single().id)
        vault.unlock(passphrase())
    }

    /** The files that stay are the next start's: the vault is gone, not locked. */
    @Test
    fun anErasureAfterWrongTriesThatDoesNotEndIsNotALock() = runBlocking<Unit> {
        val dir = File(root, "stuck")
        val vault = FileVault(dir, guards = null)
        vault.create(passphrase())
        vault.setEraseAfter(3)
        val stuck = File(dir, "media").apply { mkdir(); File(this, "x").writeBytes(byteArrayOf(1)); assertTrue(setWritable(false)) }
        assertTrue(stuck.isDirectory)
        repeat(2) { expect(VaultFailure.WrongPassphrase) { vault.unlock(passphrase("not the passphrase at all")) } }
        expect(VaultFailure.EraseNotEnded) { vault.unlock(passphrase("not the passphrase at all")) }
        assertNull(vault.existing())
        root.walk().filter { it.isDirectory }.forEach { it.setWritable(true) }
        FileVault(dir, guards = null).finishErase()
        assertEquals(emptyList<String>(), root.list()!!.toList())
    }

    @Test
    fun aVaultLeftForAnotherIsKept() = runBlocking<Unit> {
        val vault = FileVault(File(root, "two"), guards = null)
        val old = vault.create(passphrase()).key.id()
        val new = vault.create(passphrase()).key.id()
        expect(VaultFailure.WriteFailed) { vault.bringBack("two") }
        vault.bringBack(vault.setAside().single().id)
        assertArrayEquals(old, vault.unlock(passphrase()).key.id())
        vault.bringBack(vault.setAside().single().id)
        assertArrayEquals(new, vault.unlock(passphrase()).key.id())
        assertEquals(1, vault.setAside().size)
    }

    /** An erasure stopped anywhere has first made the data useless, and the next start ends it. */
    @Test
    fun anErasureCutShortStartsWithTheKeyAndEndsAtTheNextStart() = runBlocking<Unit> {
        val store = NamedKeys()
        val dir = File(root, "cut")
        val vault = FileVault(dir, store.guards())
        vault.create(passphrase())
        // Files the disk refuses to delete, found before or after the slot.
        val stuck = listOf("media", "pages", "zz").map { File(dir, it).apply { mkdir() } }
        stuck.forEach { File(it, "x").writeBytes(byteArrayOf(1)); assertTrue(it.setWritable(false)) }
        expect(VaultFailure.WriteFailed) { vault.destroy() }
        assertTrue("the key goes first", store.keys.isEmpty())
        assertTrue("no slot is left", root.walk().none { it.name == "slot" })
        assertNull("the account does not come back", vault.existing())
        assertTrue(vault.setAside().isEmpty())
        val next = FileVault(dir, store.guards())
        root.walk().filter { it.isDirectory }.forEach { it.setWritable(true) }
        next.finishErase()
        assertEquals(emptyList<String>(), root.list()!!.toList())
    }

    @Test
    fun aDiskThatDoesNotReadIsNotDamage() = runBlocking<Unit> {
        val (dir, config) = fixture()
        val vault = FileVault(dir, guards = null)
        val opened = vault.unlock(passphrase(FIXTURE_PASSPHRASE))
        for (name in listOf("slot", "state")) {
            // A read the system refuses, as a failing disk does.
            val file = File(dir, name)
            assertTrue(file.setReadable(false))
            if (name == "slot") {
                expect(VaultFailure.ReadFailed) { vault.unlock(passphrase(FIXTURE_PASSPHRASE)) }
                expect(VaultFailure.ReadFailed) { vault.existing() }
            } else {
                expect(CoreFailure.Storage) { opened.openCore(config, Network.Offline) }
            }
            assertTrue(file.setReadable(true))
        }
        opened.openCore(config, Network.Offline).close()
    }

    private fun files(dir: File) = dir.walk().filter { it.isFile }.associate { it.relativeTo(dir).path to hex(it.readBytes()) }

    @Test
    fun aFullDiskLeavesTheOldRecordAndNoHalfOfANewOne() = runBlocking<Unit> {
        val dir = File(root, "full")
        val opened = FileVault(dir, guards = null).create(passphrase())
        val changes = QxpClient.fromVault(testConfig, opened.key, null, emptyList(), Network.Offline).use { client ->
            client.ensureDevice()
            client.takeSealedChanges()
        }
        opened.write(changes)
        val before = files(dir)
        // The temporary file cannot be written: a directory holds its name.
        val blocked = File(dir, "state.tmp").apply { mkdir() }
        expect(VaultFailure.WriteFailed) { opened.write(changes) }
        blocked.delete()
        assertEquals(before, files(dir))
        // Every write to this device is refused for want of room (ENOSPC).
        Files.createSymbolicLink(blocked.toPath(), File("/dev/full").toPath())
        expect(VaultFailure.WriteFailed) { opened.write(changes) }
        assertFalse("the half written gives its room back", Files.exists(blocked.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertEquals(before, files(dir))
    }

    /** A core still open on a vault that was replaced: what it saves is not for the one there now. */
    @Test
    fun aVaultOutOfItsPlaceWritesNoMore() = runBlocking<Unit> {
        val dir = File(root, "left")
        val vault = FileVault(dir, guards = null)
        val opened = vault.create(passphrase())
        val changes = SealedChanges(listOf(SealedPage(PAGE_OF, 0u, byteArrayOf(1))), emptyList(), byteArrayOf(1))
        opened.write(changes)
        vault.create(passphrase())
        val before = files(root)
        expect(VaultFailure.WriteFailed) { opened.write(changes) }
        assertEquals(before, files(root))
        // Nor does it bring back a folder that was erased.
        val last = vault.unlock(passphrase())
        vault.destroy()
        expect(VaultFailure.WriteFailed) { last.write(changes) }
        assertFalse(dir.exists())
    }

    /** The list still shows an account that was opened again since: its button no longer finds it. */
    @Test
    fun anOldListErasesNothingInPlace() = runBlocking<Unit> {
        val vault = FileVault(File(root, "listed"), guards = null)
        vault.create(passphrase())
        vault.create(passphrase())
        val id = vault.setAside().single().id
        vault.bringBack(id)
        val before = files(root)
        expect(VaultFailure.WriteFailed) { vault.eraseAside(id) }
        assertEquals(before, files(root))
    }

    /** Two desktop processes on one folder: each has its own count of the places. */
    @Test
    fun aVaultMovedByAnotherProcessIsNotWrittenOver() = runBlocking<Unit> {
        val dir = File(root, "shared")
        val vault = FileVault(dir, guards = null)
        vault.create(passphrase())
        val opened = vault.create(passphrase())
        val changes = SealedChanges(listOf(SealedPage(PAGE_OF, 0u, byteArrayOf(1))), emptyList(), byteArrayOf(1))
        opened.write(changes)
        FileVault(dir, guards = null).run { bringBack(setAside().single().id) }
        val before = files(root)
        expect(VaultFailure.WriteFailed) { opened.write(changes) }
        assertEquals(before, files(root))
    }

    @Test
    fun aSaveUnderWayEndsInTheFolderItBeganIn() = runBlocking<Unit> {
        val dir = File(root, "busy")
        val vault = FileVault(dir, guards = null)
        vault.create(passphrase())
        val older = vault.setAside().size
        val opened = vault.create(passphrase())
        val other = vault.setAside().single().id
        assertEquals(0, older)
        val pages = List(4_000) { SealedPage(PAGE_OF, it.toUInt(), byteArrayOf(7)) }
        val save = async(Dispatchers.IO) { opened.write(SealedChanges(pages, emptyList(), byteArrayOf(7))) }
        val first = File(dir, "pages/$PAGE_OF.0")
        withTimeout(10_000) { while (!first.exists()) kotlinx.coroutines.yield() }
        assertFalse("the save is over before anything moved", File(dir, "state").exists())
        vault.bringBack(other)
        save.await()
        assertEquals("nothing of it is in the other vault", listOf("slot"), dir.list()!!.toList())
        val left = File(root, vault.setAside().single().id)
        assertEquals(pages.size, File(left, "pages").list()!!.size)
        assertTrue(File(left, "state").exists())
    }

    /** The core gives each change once: a save whose caller goes away must not take it along. */
    @Test
    fun aSaveWhoseCallerIsCancelledStillEnds() = runBlocking<Unit> {
        val dir = File(root, "cancelled")
        val core = FileVault(dir, guards = null).create(passphrase()).openCore(testConfig, Network.Offline)
        core.persist()
        repeat(30) { n ->
            core.setAppValues(AppValues(rows = mapOf("row" to n)))
            val before = files(dir)["state"]
            launch(start = CoroutineStart.UNDISPATCHED) { core.persist() }.cancelAndJoin()
            core.persist()
            assertFalse("change $n is lost", files(dir)["state"] == before)
        }
        core.close()
    }

    @Test
    fun destroyRemovesEverything() = runBlocking<Unit> {
        val (dir, _) = fixture()
        val vault = FileVault(dir, guards = null)
        vault.destroy()
        assertFalse(dir.exists())
        assertNull(vault.existing())
    }
}
