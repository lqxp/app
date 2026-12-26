package com.getqxchat.ui

import com.getqxchat.core.VaultKey
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.PerVaultGuard
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.core.pinAcceptable
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val PASSPHRASE = "a passphrase of 2026 for tests"
private const val PIN = "481592"
private const val WRONG = "481593"

/**
 * One vault key wrapped once per unlock method, and the count of wrong
 * tries, on disk with the real core. The keys of the Android
 * Keystore are doubles: what a real chip does is not shown here.
 */
class UnlockMethodsTest {
    private val root = Files.createTempDirectory("qxp-unlock-test").toFile()
    private val dir = File(root, "vault")
    private val device = MemoryGuard()
    private val oldDevice = MemoryGuard()
    private val screenLock = MemoryGuard()
    private val finger = MemoryGuard()
    private val pinKey = MemoryPinKey()
    private val counter = MemoryGuard()

    /** Time since the device started. */
    private var now = 1_000_000L

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    /** A new object each time: the app was restarted. */
    /** As the app does. */
    private fun named(guard: MemoryGuard) = PerVaultGuard("", guard::forVault)

    private fun vault() = FileVault(dir, KeyGuards(device, named(screenLock), oldDevice = named(oldDevice), biometric = finger, pin = pinKey, counter = counter), { now })

    private fun passphrase(text: String = PASSPHRASE) = Unlock.WithPassphrase(Secret.of(text))
    private fun pin(text: String = PIN) = Unlock.WithPin(Secret.of(text))

    private suspend fun expect(failure: VaultFailure, block: suspend () -> Any?) {
        try {
            block()
        } catch (e: VaultFailure) {
            assertEquals(failure, e)
            return
        }
        fail("expected $failure")
    }

    private suspend fun withPin() = vault().create(passphrase(), pin()).key

    private suspend fun assertOpens(key: VaultKey, unlock: Unlock) = assertArrayEquals(key.exportKey(), vault().unlock(unlock).key.exportKey())

    /** [n] wrong PINs, each after its wait. */
    private suspend fun wrongPins(n: Int) = repeat(n) {
        now += 3_600_000
        try {
            vault().unlock(pin(WRONG))
            fail("a wrong PIN opened")
        } catch (e: VaultFailure) {
            assertTrue("$e", e == VaultFailure.WrongPin || e == VaultFailure.OnlyPassphrase)
        }
    }

    @Test
    fun everyMethodOpensTheSameVaultAndCanGoWithoutRewritingIt() = runBlocking<Unit> {
        val key = withPin()
        File(dir, "state").writeText("sealed")
        vault().add(passphrase(), Unlock.WithBiometric)
        assertEquals(listOf(UnlockMethod.Biometric, UnlockMethod.Pin, UnlockMethod.Passphrase), vault().opens())
        assertOpens(key, passphrase())
        assertOpens(key, pin())
        assertOpens(key, Unlock.WithBiometric)

        vault().remove(UnlockMethod.Pin)
        assertEquals("its key goes with it", 0, pinKey.keys.size)
        vault().remove(UnlockMethod.Biometric)
        assertEquals(0, finger.keys.size)
        assertEquals(listOf(UnlockMethod.Passphrase), vault().opens())
        // The lock screen drawn before still offers them.
        expect(VaultFailure.KeyLost) { vault().unlock(pin()) }
        expect(VaultFailure.KeyLost) { vault().unlock(Unlock.WithBiometric) }
        assertOpens(key, passphrase())
        assertEquals("sealed", File(dir, "state").readText())
        expect(VaultFailure.NoPassphrase) { vault().remove(UnlockMethod.Passphrase) }
    }

    @Test
    fun aMethodIsTurnedOnOnlyWithTheCurrentOne() = runBlocking<Unit> {
        val key = vault().create(passphrase()).key
        val before = File(dir, "slot").readBytes()
        expect(VaultFailure.WrongPassphrase) { vault().add(passphrase("another passphrase of 2026"), pin()) }
        expect(VaultFailure.WrongPassphrase) { vault().add(passphrase("another passphrase of 2026"), Unlock.WithBiometric) }
        expect(VaultFailure.WrongPassphrase) { vault().add(passphrase("another passphrase of 2026"), passphrase("a new passphrase of 2027")) }
        assertArrayEquals(before, File(dir, "slot").readBytes())
        vault().add(passphrase(), pin())
        vault().add(passphrase(), passphrase("a new passphrase of 2027"))
        expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase()) }
        assertOpens(key, passphrase("a new passphrase of 2027"))
        assertOpens(key, pin())
    }

    @Test
    fun aCancelledPromptOrARefusedPinChangesNothing() = runBlocking<Unit> {
        val key = withPin()
        val before = File(dir, "slot").readBytes()
        finger.dismissed = true
        expect(VaultFailure.Cancelled) { vault().add(passphrase(), Unlock.WithBiometric) }
        for (weak in listOf("12345", "000000", "123456", "987654", "890123", "1234567890123", "12a456")) {
            expect(VaultFailure.WeakPin) { vault().add(passphrase(), pin(weak)) }
        }
        assertArrayEquals(before, File(dir, "slot").readBytes())
        assertOpens(key, pin())
        finger.dismissed = false
        vault().add(passphrase(), Unlock.WithBiometric)
        finger.dismissed = true
        expect(VaultFailure.Cancelled) { vault().unlock(Unlock.WithBiometric) }
        assertOpens(key, passphrase())
        assertTrue(pinAcceptable("112358".toByteArray()))
    }

    @Test
    fun aPinNeedsSecureHardware() = runBlocking<Unit> {
        val key = vault().create(passphrase()).key
        pinKey.secure = false
        expect(VaultFailure.NoSecureHardware) { vault().add(passphrase(), pin()) }
        assertEquals(listOf(UnlockMethod.Passphrase), vault().opens())
        assertOpens(key, passphrase())
    }

    @Test
    fun copiedFilesDoNotOpenWithTheRightPin() = runBlocking<Unit> {
        withPin()
        val elsewhere = MemoryPinKey().apply { named(pinKey.keys.keys.single()).make() }
        // Even with the count and the other keys: the PIN key never left the phone.
        val thief = FileVault(dir, KeyGuards(device, null, pin = elsewhere, counter = counter)) { now }
        expect(VaultFailure.WrongPin) { thief.unlock(pin()) }
        expect(VaultFailure.KeyLost) { FileVault(dir, KeyGuards(device, null, pin = MemoryPinKey(), counter = counter)) { now }.unlock(pin()) }
    }

    @Test
    fun eachVaultHasItsOwnKeys() = runBlocking<Unit> {
        val key = withPin()
        vault().add(passphrase(), Unlock.WithBiometric)
        wrongPins(3)
        val aside = File(root, "aside").also { dir.copyRecursively(it) }
        // Another vault, with the same methods, is made, used and deleted beside it.
        val other = FileVault(File(root, "other"), KeyGuards(device, named(screenLock), oldDevice = named(oldDevice), biometric = finger, pin = pinKey, counter = counter)) { now }
        other.create(passphrase("another passphrase of 2026"), pin(WRONG))
        other.add(passphrase("another passphrase of 2026"), Unlock.WithBiometric)
        other.unlock(pin(WRONG))
        assertEquals(listOf(2, 2, 2, 2), listOf(device.keys.size, finger.keys.size, pinKey.keys.size, counter.keys.size))
        other.destroy()
        assertEquals(listOf(1, 1, 1, 1), listOf(device.keys.size, finger.keys.size, pinKey.keys.size, counter.keys.size))
        dir.deleteRecursively()
        aside.copyRecursively(dir)
        assertFalse(vault().limits().onlyPassphrase)
        assertOpens(key, pin())
        assertOpens(key, Unlock.WithBiometric)
        assertOpens(key, passphrase())
    }

    @Test
    fun aTryIsCountedBeforeItIsMadeAndAcrossARestart() = runBlocking<Unit> {
        withPin()
        wrongPins(4)
        class Killed : Error()
        // The process ends while the fifth PIN is being checked.
        pinKey.onMac = { throw Killed() }
        try {
            vault().unlock(pin(WRONG))
            fail("not killed")
        } catch (_: Killed) {
        }
        pinKey.onMac = {}
        expect(VaultFailure.Wait(30_000)) { vault().unlock(pin()) }
        now += 30_000
        vault().unlock(pin())
        // The right one starts the count again.
        wrongPins(4)
        vault().unlock(pin())
    }

    @Test
    fun triesAtTheSameTimeAreEachCounted() = runBlocking<Unit> {
        withPin()
        val vault = vault()
        val results = List(8) { async { runCatching { vault.unlock(pin(WRONG)) }.exceptionOrNull() } }.awaitAll()
        assertEquals(5, results.count { it == VaultFailure.WrongPin })
        assertEquals(3, results.count { it is VaultFailure.Wait })
    }

    @Test
    fun waitsGrowAndNeitherTheClockNorARestartShortensThem() = runBlocking<Unit> {
        val key = withPin()
        wrongPins(4)
        for (wait in listOf(30_000L, 60_000L, 300_000L, 900_000L, 3_600_000L)) {
            now += 3_600_000
            expect(VaultFailure.WrongPin) { vault().unlock(pin(WRONG)) }
            assertEquals(now + wait, vault().limits().pinOpensAtMs)
            // A wait is not a try: asking early costs nothing.
            repeat(3) { expect(VaultFailure.Wait(wait)) { vault().unlock(pin()) } }
            now += wait - 1
            expect(VaultFailure.Wait(1)) { vault().unlock(pin()) }
        }
        // The phone restarts: its time since the start goes back, and counts from there.
        now = 5_000
        expect(VaultFailure.Wait(3_595_000)) { vault().unlock(pin()) }
        // The passphrase never waits.
        assertOpens(key, passphrase())
        assertOpens(key, pin())
    }

    @Test
    fun aClockSetBackByARestartDoesNotOpenThePin() = runBlocking<Unit> {
        withPin()
        wrongPins(5)
        // The clock is the time since the start, which only a restart sets back: the whole wait begins again.
        for (moved in listOf(now, 0L, 1L, 29_999L)) {
            now = moved
            try {
                vault().unlock(pin())
                fail("opened at $moved")
            } catch (e: VaultFailure) {
                assertTrue("$e", e is VaultFailure.Wait)
            }
        }
        now = 30_000
        vault().unlock(pin())
    }

    @Test
    fun afterTheLastTryOnlyThePassphraseOpens() = runBlocking<Unit> {
        val key = withPin()
        vault().add(passphrase(), Unlock.WithBiometric)
        wrongPins(9)
        now += 3_600_000
        expect(VaultFailure.OnlyPassphrase) { vault().unlock(pin(WRONG)) }
        now += 100 * 3_600_000L
        expect(VaultFailure.OnlyPassphrase) { vault().unlock(pin()) }
        expect(VaultFailure.OnlyPassphrase) { vault().unlock(Unlock.WithBiometric) }
        assertTrue(vault().limits().onlyPassphrase)
        assertOpens(key, passphrase())
        assertOpens(key, pin())
        assertOpens(key, Unlock.WithBiometric)
    }

    @Test
    fun aCountDeletedDamagedOrRestoredClosesThePin() = runBlocking<Unit> {
        val key = withPin()
        val tries = File(dir, "tries")
        val old = tries.readBytes()
        val attacks = mapOf<String, () -> Unit>(
            "deleted" to { tries.delete() },
            "restored" to { tries.writeBytes(old) },
            "damaged" to { tries.writeBytes(tries.readBytes().also { it[20] = (it[20].toInt() xor 1).toByte() }) },
            "emptied" to { tries.writeBytes(ByteArray(0)) },
        )
        for ((name, attack) in attacks) {
            wrongPins(3)
            attack()
            now += 3_600_000
            assertTrue(name, vault().limits().onlyPassphrase)
            expect(VaultFailure.OnlyPassphrase) { vault().unlock(pin()) }
            // Wrong passphrases do not reopen it either.
            expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase("another passphrase of 2026")) }
            expect(VaultFailure.OnlyPassphrase) { vault().unlock(pin()) }
            assertOpens(key, passphrase())
            assertOpens(key, pin())
        }
    }

    @Test
    fun nothingIsErasedUnlessAsked() = runBlocking<Unit> {
        val key = withPin()
        wrongPins(10)
        repeat(12) { expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase("another passphrase of 2026")) } }
        assertEquals(null, vault().limits().eraseAfter)
        assertOpens(key, passphrase())
    }

    @Test
    fun theLastAllowedTryErasesOnlyWhenItIsWrongAndNeverUnderAnOpenVault() = runBlocking<Unit> {
        val key = withPin()
        File(dir, "state").writeText("sealed")
        vault().setEraseAfter(5)
        wrongPins(4)
        // Behind a call, or in the settings: the open core needs the vault.
        expect(VaultFailure.LastTry) { vault().check(pin(WRONG)) }
        expect(VaultFailure.LastTry) { vault().add(passphrase("another passphrase of 2026"), Unlock.WithBiometric) }
        // Not a try, so the right one still opens, and starts the count again.
        assertOpens(key, pin())
        wrongPins(3)
        expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase("another passphrase of 2026")) }
        now += 3_600_000
        expect(VaultFailure.Erased) { vault().unlock(pin(WRONG)) }
        assertFalse(dir.exists())
        assertEquals("the PIN key is gone too", 0, pinKey.keys.size)
        assertEquals(emptyList<UnlockMethod>(), vault().opens())
    }

    @Test
    fun aLostKeyDuringTheLastTryDoesNotErase() = runBlocking<Unit> {
        val key = withPin()
        vault().setEraseAfter(5)
        wrongPins(4)
        now += 3_600_000
        pinKey.keys.clear()
        expect(VaultFailure.KeyLost) { vault().unlock(pin()) }
        assertOpens(key, passphrase())
    }

    @Test
    fun onlyWrongTriesInARowErase() = runBlocking<Unit> {
        val key = withPin()
        vault().add(passphrase(), Unlock.WithBiometric)
        vault().setEraseAfter(5)
        // One mistake now and then, with the fingerprint in between.
        repeat(6) {
            wrongPins(1)
            assertOpens(key, Unlock.WithBiometric)
        }
        // Mistakes from before the choice.
        vault().setEraseAfter(null)
        wrongPins(6)
        for (tries in listOf(5, 10)) {
            vault().setEraseAfter(tries)
            assertEquals(null, vault().limits().triesLeft)
            wrongPins(1)
            assertEquals(tries - 1, vault().limits().triesLeft)
            wrongPins(3)
        }
        assertOpens(key, pin())

        // The desktop's keyring opens as the fingerprint does.
        val desktop = FileVault(File(root, "desktop"), KeyGuards(null, MemoryGuard(), UnlockMethod.Keyring))
        desktop.create(passphrase(), Unlock.WithDeviceCredential)
        desktop.setEraseAfter(5)
        repeat(6) {
            expect(VaultFailure.WrongPassphrase) { desktop.unlock(passphrase("another passphrase of 2026")) }
            desktop.unlock(Unlock.WithDeviceCredential)
        }
    }

    @Test
    fun aTryThatFailsForAnotherReasonIsGivenBack() = runBlocking<Unit> {
        val key = withPin()
        vault().setEraseAfter(5)
        wrongPins(1)
        now += 3_600_000
        pinKey.silent = true
        device.silent = true
        repeat(6) {
            expect(VaultFailure.KeyLost) { vault().unlock(pin()) }
            expect(VaultFailure.KeyLost) { vault().unlock(passphrase()) }
        }
        pinKey.silent = false
        device.silent = false
        assertEquals(4, vault().limits().triesLeft)
        wrongPins(3)
        assertOpens(key, pin())
    }

    /** The bytes of [kind]'s entry in a slot file, without its kind, length and check. */
    private fun entryAt(slot: ByteArray, kind: Int): IntRange {
        var at = 50
        while (true) {
            val length = (slot[at + 1].toInt() and 255 shl 8) + (slot[at + 2].toInt() and 255)
            if (slot[at].toInt() == kind) return at + 3 until at + 3 + length
            at += 3 + length + 32
        }
    }

    private fun flip(file: File, at: Int) = file.writeBytes(file.readBytes().also { it[at] = (it[at].toInt() xor 1).toByte() })

    @Test
    fun aDamagedEntryIsNoWrongTry() = runBlocking<Unit> {
        val key = withPin()
        vault().setEraseAfter(5)
        val slot = File(dir, "slot")
        val good = slot.readBytes()
        // The name of its key, the core's slot, and the check itself.
        val entry = entryAt(good, 4)
        for (at in listOf(entry.first, entry.first + 30, entry.last, entry.last + 1)) {
            slot.writeBytes(good)
            flip(slot, at)
            repeat(6) { expect(VaultFailure.Unreadable) { vault().unlock(pin()) } }
            assertEquals(null, vault().limits().triesLeft)
        }
        // Written again with the rest, it is still known as damaged.
        vault().setEraseAfter(10)
        repeat(12) { expect(VaultFailure.Unreadable) { vault().unlock(pin()) } }
        assertOpens(key, passphrase())
        vault().add(passphrase(), pin())
        assertOpens(key, pin())

        // On a desktop the passphrase entry is the core's own slot.
        val home = File(root, "desktop")
        val desktop = FileVault(home, guards = null)
        val other = desktop.create(passphrase()).key
        desktop.setEraseAfter(5)
        val at = entryAt(File(home, "slot").readBytes(), 1).last
        flip(File(home, "slot"), at)
        repeat(6) { expect(VaultFailure.Unreadable) { desktop.unlock(passphrase()) } }
        flip(File(home, "slot"), at)
        assertArrayEquals(other.exportKey(), desktop.unlock(passphrase()).key.exportKey())
        // A number of tries that damage wrote erases nothing.
        desktop.setEraseAfter(null)
        flip(File(home, "slot"), 1)
        repeat(3) { expect(VaultFailure.WrongPassphrase) { desktop.unlock(passphrase("another passphrase of 2026")) } }
        desktop.unlock(passphrase())
    }

    @Test
    fun aTryThatWasNoneLeavesTheCountAsItWas() = runBlocking<Unit> {
        val key = withPin()
        vault().setEraseAfter(5)
        wrongPins(1)
        now += 3_600_000
        pinKey.silent = true
        expect(VaultFailure.KeyLost) { vault().unlock(pin()) }
        assertEquals(4, vault().limits().triesLeft)
        device.silent = true
        expect(VaultFailure.KeyLost) { vault().unlock(passphrase()) }
        assertEquals(4, vault().limits().triesLeft)
        device.silent = false
        assertOpens(key, passphrase())
    }

    @Test
    fun aPassphraseThatNoLongerOpensIsNoWayBackIn() = runBlocking<Unit> {
        val slot = File(dir, "slot")
        for (damaged in listOf(true, false)) for (other in listOf({ pin() }, { Unlock.WithBiometric })) {
            val key = vault().create(passphrase(), other()).key
            val method = if (other() is Unlock.WithPin) UnlockMethod.Pin else UnlockMethod.Biometric
            if (damaged) flip(slot, entryAt(slot.readBytes(), 6).last) else device.keys.clear()
            val before = slot.readBytes()
            expect(VaultFailure.NoPassphrase) { vault().remove(method) }
            assertArrayEquals(before, slot.readBytes())
            assertOpens(key, other())
            // A new one is set with what still opens, and is a way back in.
            vault().add(other(), passphrase("a new passphrase of 2027"))
            vault().remove(method)
            assertEquals(listOf(UnlockMethod.Passphrase), vault().opens())
            assertOpens(key, passphrase("a new passphrase of 2027"))
        }
    }

    @Test
    fun aPassphraseThatStillOpensIsNotReplacedOnTheWordOfAnother() = runBlocking<Unit> {
        val key = withPin()
        vault().add(passphrase(), Unlock.WithBiometric)
        val before = File(dir, "slot").readBytes()
        assertTrue(vault().run { passphraseAnswers(inPlace()) })
        for (other in listOf({ pin() }, { Unlock.WithBiometric })) {
            expect(VaultFailure.PassphraseOpens) { vault().add(other(), passphrase("a new passphrase of 2027")) }
        }
        assertArrayEquals(before, File(dir, "slot").readBytes())
        assertOpens(key, passphrase())
    }

    @Test
    fun oneSilenceOfTheKeyStoreIsNoDeadPassphrase() = runBlocking<Unit> {
        val key = withPin()
        val before = File(dir, "slot").readBytes()
        // Its key is not given at the first question, and is at the next.
        var asked = 0
        device.onUnwrap = { device.silent = asked++ == 0 }
        expect(VaultFailure.PassphraseOpens) { vault().add(pin(), passphrase("a new passphrase of 2027")) }
        assertEquals(2, asked)
        device.onUnwrap = {}
        assertArrayEquals(before, File(dir, "slot").readBytes())
        assertEquals("the new one's key went", 1, device.keys.size)
        assertOpens(key, passphrase())
        // Damaged or without its key, it is said to be dead.
        val slot = File(dir, "slot")
        flip(slot, entryAt(slot.readBytes(), 6).last)
        assertFalse(vault().run { passphraseAnswers(inPlace()) })
        slot.writeBytes(before)
        device.keys.clear()
        assertFalse(vault().run { passphraseAnswers(inPlace()) })
    }

    @Test
    fun aCountDeletedWhileThePinIsHiddenStillClosesIt() = runBlocking<Unit> {
        val key = withPin()
        vault().setEraseAfter(20)
        wrongPins(10)
        val slot = File(dir, "slot")
        val full = slot.readBytes()
        val entry = entryAt(full, 4)
        // The PIN's entry is taken off the file, the count is deleted, and the app counts anew.
        slot.writeBytes(full.copyOf(entry.first - 3) + full.copyOfRange(entry.last + 1 + 32, full.size))
        assertTrue(File(dir, "tries").delete())
        expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase("another passphrase of 2026")) }
        slot.writeBytes(full)
        now += 3_600_000
        expect(VaultFailure.OnlyPassphrase) { vault().unlock(pin()) }
        assertOpens(key, passphrase())
        assertOpens(key, pin())
    }

    @Test
    fun aVaultThatNeverCountedIsNotClosed() = runBlocking<Unit> {
        // Just made, without a PIN: there is no count yet, and none is needed.
        val key = vault().create(passphrase(), Unlock.WithBiometric).key
        assertFalse(File(dir, "tries").exists())
        assertFalse(vault().limits().onlyPassphrase)
        assertOpens(key, Unlock.WithBiometric)
        assertOpens(key, passphrase())
        assertOpens(key, Unlock.WithBiometric)
        assertFalse(File(dir, "tries").exists())
        dir.deleteRecursively()
        val old = oldPassphraseVault()
        assertFalse(vault().limits().onlyPassphrase)
        assertOpens(old, passphrase())
        vault().add(passphrase(), Unlock.WithBiometric)
        assertOpens(old, Unlock.WithBiometric)
        vault().add(passphrase(), pin())
        assertOpens(old, pin())
    }

    @Test
    fun noKeyIsDeletedOnTheWordOfADamagedEntry() = runBlocking<Unit> {
        val key = withPin()
        val slot = File(dir, "slot")
        fun flipMark(kind: Int) = slot.writeBytes(slot.readBytes().also { bytes -> (entryAt(bytes, kind).first - 3).let { bytes[it] = (bytes[it].toInt() xor 0x40).toByte() } })
        // One bit says that the passphrase was replaced: it was not.
        flipMark(6)
        assertEquals(listOf(UnlockMethod.Pin), vault().opens())
        assertOpens(key, pin())
        vault().setEraseAfter(5)
        assertOpens(key, pin())
        assertEquals(1, device.keys.size)
        flipMark(0x46)
        assertOpens(key, passphrase())
        // Damaged, then replaced: what names its key cannot be trusted.
        flip(slot, entryAt(slot.readBytes(), 4).last)
        vault().add(passphrase(), pin("271828"))
        assertOpens(key, pin("271828"))
        assertEquals(2, pinKey.keys.size)
        vault().destroy()
        assertEquals("an erasure takes them all", listOf(0, 0), listOf(device.keys.size, pinKey.keys.size))
    }

    @Test
    fun aChangeCutBeforeTheOldKeyGoesIsEndedAtTheNextOpening() = runBlocking<Unit> {
        class Killed : Error()
        val key = withPin()
        device.onForget = { throw Killed() }
        try {
            vault().add(passphrase(), passphrase("a new passphrase of 2027"))
            fail("not killed")
        } catch (_: Killed) {
        }
        device.onForget = {}
        assertEquals("the new slot is saved, the old key is still there", 2, device.keys.size)
        expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase()) }
        assertOpens(key, passphrase("a new passphrase of 2027"))
        assertEquals(1, device.keys.size)
        assertOpens(key, passphrase("a new passphrase of 2027"))
        assertOpens(key, pin())
    }

    @Test
    fun aChangeInPlaceWhoseFolderDidNotSyncIsNoFailure() = runBlocking<Unit> {
        val key = vault().create(passphrase()).key
        val old = File(dir, "slot").readBytes()
        // The rename is done, then the folder cannot be opened to be synced.
        assertTrue(dir.setReadable(false))
        try {
            vault().add(passphrase(), passphrase("a new passphrase of 2027"))
        } finally {
            dir.setReadable(true)
        }
        // A power cut may still bring the old slot back: it opens.
        val new = File(dir, "slot").readBytes()
        File(dir, "slot").writeBytes(old)
        assertOpens(key, passphrase())
        File(dir, "slot").writeBytes(new)
        assertOpens(key, passphrase("a new passphrase of 2027"))
        assertEquals("the old key went at that opening", 1, device.keys.size)
    }

    @Test
    fun aChangeOfMethodsIsOfTheVaultItBeganOn() = runBlocking<Unit> {
        val vault = vault()
        val older = "the passphrase of the older one"
        vault.create(passphrase(older), pin("112358"))
        val began = withPin()
        val about = vault.inPlace()
        fun slots() = root.walk().filter { it.name == "slot" }.map { it.readBytes().toList() }.toSet()
        val before = slots()
        suspend fun swap() = vault.bringBack(vault.setAside().single().id)
        val once = { hook: () -> Unit -> var done = false; { if (!done) { done = true; hook() } } }

        // The other one takes the place after the current secret was checked, or while the new one is made.
        val changes = listOf<suspend () -> Unlock>({ passphrase("a new passphrase of 2027") }, { pin("271828") }, { Unlock.WithBiometric })
        for (change in changes) for (late in listOf(false, true)) {
            val hook = once { runBlocking { swap() } }
            val new = change()
            if (!late) device.onUnwrap = hook else if (new is Unlock.WithPin) pinKey.onMac = hook else (if (new is Unlock.WithBiometric) finger else device).onWrap = hook
            expect(VaultFailure.WriteFailed) { vault.add(about, passphrase(), new) }
            device.onUnwrap = {}
            device.onWrap = {}
            finger.onWrap = {}
            pinKey.onMac = {}
            assertEquals("$new, $late", before, slots())
            // In place now: the older one, untouched.
            for (action in listOf<suspend () -> Unit>({ vault.remove(about, UnlockMethod.Pin) }, { vault.setEraseAfter(about, 5) }, { vault.add(about, passphrase(older), new) })) {
                expect(VaultFailure.WriteFailed) { action() }
            }
            assertEquals(before, slots())
            vault.unlock(passphrase(older))
            vault.unlock(pin("112358"))
            swap()
            assertOpens(began, passphrase())
            assertOpens(began, pin())
        }
        assertEquals("no key is left of what was refused", listOf(2, 0, 2), listOf(device.keys.size, finger.keys.size, pinKey.keys.size))
    }

    @Test
    fun noKeyIsReplacedBeforeTheNewSlotIsSaved() = runBlocking<Unit> {
        val key = withPin()
        val blocked = File(dir, "slot.tmp/x").apply { mkdirs() }.parentFile
        // The key store does not give the passphrase's key back, then the disk refuses the new slot.
        device.silent = true
        expect(VaultFailure.WriteFailed) { vault().add(pin(), passphrase("a new passphrase of 2027")) }
        device.silent = false
        expect(VaultFailure.WriteFailed) { vault().add(passphrase(), pin("271828")) }
        blocked.deleteRecursively()
        assertOpens(key, passphrase())
        assertOpens(key, pin())
        assertEquals(listOf(1, 1), listOf(device.keys.size, pinKey.keys.size))
    }

    @Test
    fun aCountThatCannotBeWrittenKeepsNoRightPassphraseOut() = runBlocking<Unit> {
        withPin()
        val vault = vault()
        vault.setEraseAfter(5)
        val blocked = File(dir, "tries.tmp")
        val troubles = listOf<Pair<() -> Unit, () -> Unit>>({ File(blocked, "x").mkdirs(); Unit } to { blocked.deleteRecursively(); Unit }, { counter.dismissed = true } to { counter.dismissed = false })
        for ((begin, end) in troubles) {
            begin()
            repeat(6) { expect(VaultFailure.NotCounted) { vault.unlock(passphrase("another passphrase of 2026")) } }
            try {
                vault.unlock(pin())
                fail("a PIN opened uncounted")
            } catch (e: VaultFailure) {
                assertTrue("$e", e == VaultFailure.WriteFailed || e == VaultFailure.Cancelled || e == VaultFailure.OnlyPassphrase)
            }
            vault.unlock(passphrase())
            assertTrue("it is told", vault.limits().notCounted)
            end()
            vault.unlock(passphrase())
            assertFalse(vault.limits().notCounted)
            vault.unlock(pin())
        }
    }

    @Test
    fun aCountWhoseKeyIsNotReplacedRefusesThePin() = runBlocking<Unit> {
        val key = withPin()
        val old = File(dir, "tries").readBytes()
        counter.stuck = true
        repeat(3) { expect(VaultFailure.WriteFailed) { vault().unlock(pin(WRONG)) } }
        expect(VaultFailure.WriteFailed) { vault().unlock(pin()) }
        counter.stuck = false
        wrongPins(3)
        File(dir, "tries").writeBytes(old)
        expect(VaultFailure.OnlyPassphrase) { vault().unlock(pin()) }
        assertOpens(key, passphrase())
    }

    @Test
    fun anOldSlotPutBackOpensWithNoReplacedSecret() = runBlocking<Unit> {
        val key = withPin()
        val slot = File(dir, "slot")
        val old = slot.readBytes()
        vault().add(passphrase(), passphrase("a new passphrase of 2027"))
        // The key store refuses to delete: the change holds, and the key goes at a later opening.
        pinKey.stuck = true
        vault().add(passphrase("a new passphrase of 2027"), pin("271828"))
        assertEquals(2, pinKey.keys.size)
        pinKey.stuck = false
        vault().setEraseAfter(5)
        assertOpens(key, pin("271828"))
        assertEquals(listOf(1, 1), listOf(device.keys.size, pinKey.keys.size))
        val new = slot.readBytes()
        slot.writeBytes(old)
        expect(VaultFailure.KeyLost) { vault().unlock(passphrase()) }
        expect(VaultFailure.KeyLost) { vault().unlock(pin()) }
        slot.writeBytes(new)
        assertOpens(key, passphrase("a new passphrase of 2027"))
        // An erasure takes the keys too, also those still waiting to go.
        pinKey.stuck = true
        vault().remove(UnlockMethod.Pin)
        assertEquals(1, pinKey.keys.size)
        pinKey.stuck = false
        vault().destroy()
        assertEquals(listOf(0, 0, 0), listOf(device.keys.size, pinKey.keys.size, counter.keys.size))
    }

    @Test
    fun aCheckBehindACallObeysTheSameRules() = runBlocking<Unit> {
        withPin()
        val vault = vault()
        vault.check(pin())
        repeat(5) { expect(VaultFailure.WrongPin) { vault.check(pin(WRONG)) } }
        expect(VaultFailure.Wait(30_000)) { vault.check(pin()) }
        val typed = passphrase()
        vault.check(typed)
        assertTrue(typed.passphrase.closed)
        vault.check(pin())
    }

    @Test
    fun aRemovedScreenLockOrANewFingerLeavesThePassphrase() = runBlocking<Unit> {
        val key = withPin()
        vault().add(passphrase(), Unlock.WithBiometric)
        // The system destroys these keys; the passphrase's own key has no condition to lose.
        finger.keys.clear()
        pinKey.keys.clear()
        expect(VaultFailure.KeyLost) { vault().unlock(Unlock.WithBiometric) }
        expect(VaultFailure.KeyLost) { vault().unlock(pin()) }
        assertOpens(key, passphrase())
        // Turned on again with the passphrase, under new keys.
        vault().add(passphrase(), Unlock.WithBiometric)
        vault().add(passphrase(), pin())
        assertOpens(key, Unlock.WithBiometric)
        assertOpens(key, pin())
    }

    private suspend fun oldPassphraseVault(): VaultKey {
        val key = VaultKey.create()
        dir.mkdirs()
        File(dir, "slot").writeBytes(byteArrayOf(1, 2) + oldDevice.wrap(key.sealPassphraseSlot(PASSPHRASE.toByteArray())))
        return key
    }

    @Test
    fun anOldPassphraseVaultMovesAwayFromTheKeyTheScreenLockTakesAlong() = runBlocking<Unit> {
        val key = oldPassphraseVault()
        val old = File(dir, "slot").readBytes()
        assertEquals(listOf(UnlockMethod.Passphrase), vault().opens())
        // A wrong passphrase changes nothing.
        expect(VaultFailure.WrongPassphrase) { vault().unlock(passphrase("another passphrase of 2026")) }
        assertArrayEquals(old, File(dir, "slot").readBytes())
        // The move cannot be written: the vault opens all the same, from the old slot.
        val blocked = File(dir, "slot.tmp").apply { mkdirs() }
        assertOpens(key, passphrase())
        assertArrayEquals(old, File(dir, "slot").readBytes())
        blocked.delete()

        assertOpens(key, passphrase())
        assertEquals(2, File(dir, "slot").readBytes()[0].toInt())
        assertOpens(key, passphrase())
        // Its key went with it: the old file put back opens nothing.
        assertEquals(0, oldDevice.keys.size)
        File(dir, "slot").writeBytes(old)
        expect(VaultFailure.KeyLost) { vault().unlock(passphrase()) }
    }

    @Test
    fun aKeyAnOlderVaultSharesStaysUntilThatOneIsGone() = runBlocking<Unit> {
        val key = oldPassphraseVault()
        val aside = File(root, "vault.aside-1")
        dir.copyRecursively(aside)
        assertOpens(key, passphrase())
        assertEquals("the one set aside still opens with it", 1, oldDevice.keys.size)
        vault().eraseAside(aside.name)
        assertOpens(key, passphrase())
        assertEquals(0, oldDevice.keys.size)
    }

    @Test
    fun aMoveCutShortLeavesAVaultThatOpens() = runBlocking<Unit> {
        val key = oldPassphraseVault()
        // Cut in the middle of the temporary file, before it took the slot's place.
        File(dir, "slot.tmp").writeBytes(byteArrayOf(2, 0, 6, 0))
        assertOpens(key, passphrase())
        assertOpens(key, passphrase())
    }

    @Test
    fun anOldScreenLockVaultOpensAndGetsAPassphrase() = runBlocking<Unit> {
        val key = VaultKey.create()
        dir.mkdirs()
        val old = byteArrayOf(1, 3) + key.id() + screenLock.wrap(key.exportKey())
        File(dir, "slot").writeBytes(old)
        assertOpens(key, Unlock.WithDeviceCredential)
        // Nothing stands without a passphrase, and the only way in does not go.
        expect(VaultFailure.NoPassphrase) { vault().add(Unlock.WithDeviceCredential, pin()) }
        expect(VaultFailure.NoPassphrase) { vault().remove(UnlockMethod.DeviceCredential) }
        vault().add(Unlock.WithDeviceCredential, passphrase())
        assertOpens(key, Unlock.WithDeviceCredential)
        assertOpens(key, passphrase())
        // Biometrics take the place of the screen lock, which the phone's code opens.
        vault().add(passphrase(), Unlock.WithBiometric)
        assertEquals(listOf(UnlockMethod.Biometric, UnlockMethod.Passphrase), vault().opens())
        assertOpens(key, Unlock.WithBiometric)
        // The slot from before put back: the phone's code opens nothing any more.
        File(dir, "slot").writeBytes(old)
        expect(VaultFailure.KeyLost) { vault().unlock(Unlock.WithDeviceCredential) }
    }

    @Test
    fun secretsAreWipedOnceUsed() = runBlocking<Unit> {
        val also = pin()
        vault().create(passphrase(), also)
        val right = pin()
        vault().unlock(right)
        assertTrue(right.pin.closed)
        val wrong = pin(WRONG)
        expect(VaultFailure.WrongPin) { vault().unlock(wrong) }
        assertTrue(wrong.pin.closed)
        val current = passphrase()
        vault().add(current, also)
        assertTrue(current.passphrase.closed)
        assertFalse("the caller may show the form again", also.pin.closed)
        assertEquals(8, pinKey.seen.size)
        assertTrue("PIN and MAC are zeroed", pinKey.seen.all { bytes -> bytes.all { it == 0.toByte() } })
    }

    @Test
    fun noFileAndNoTextHoldsTheDigits() = runBlocking<Unit> {
        withPin()
        val failure = runCatching { vault().unlock(pin(WRONG)) }.exceptionOrNull()
        for (file in dir.walk().filter { it.isFile }) assertFalse(file.name, PIN in file.readBytes().decodeToString() || WRONG in file.readBytes().decodeToString())
        for (text in listOf("$failure", failure?.stackTraceToString(), "${pin()}", "${Secret.of(PIN)}")) assertFalse("$text", PIN in "$text" || WRONG in "$text")
    }

    @Test
    fun damagedSlotFilesAreRefused() = runBlocking<Unit> {
        withPin()
        val slot = File(dir, "slot")
        val good = slot.readBytes()
        for ((bytes, failure) in listOf(
            ByteArray(0) to VaultFailure.Unreadable, byteArrayOf(2, 0) to VaultFailure.Unreadable,
            good.copyOf(good.size - 1) to VaultFailure.Unreadable, good + byteArrayOf(6, 0, 0) to VaultFailure.Unreadable,
            good + byteArrayOf(7, 0, 0) to VaultFailure.Newer, byteArrayOf(3) + good to VaultFailure.Newer,
        )) {
            slot.writeBytes(bytes)
            expect(failure) { vault().unlock(passphrase()) }
        }
    }
}
