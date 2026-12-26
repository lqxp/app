package com.getqxchat.ui.core

import com.getqxchat.core.VaultKey
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * An HMAC-SHA256 key that lives in secure hardware and never leaves it.
 * Every PIN tried needs an answer from it, so copied files cannot be
 * searched without the device.
 */
interface PinKey {
    /** Makes the key; throws [VaultFailure.NoSecureHardware] where software would hold it, and leaves none then. */
    suspend fun make()

    /** Throws [VaultFailure.KeyLost] when the key is gone. */
    suspend fun mac(input: ByteArray): ByteArray

    /** Deletes the key, or throws. */
    suspend fun forget()

    /** The key of that name. */
    fun named(name: String): PinKey
}

/**
 * Key-store keys of the platform.
 *
 * [device] needs no user action and binds the passphrase slot to this
 * device (a copied slot cannot be attacked elsewhere); null where the
 * passphrase must keep opening the vault without a key store (the desktop
 * keyring may be gone after a reinstall). [oldDevice] is the one that
 * Android 12 to 14 deletes with the screen lock: slots under it move to
 * [device] at the next passphrase.
 *
 * [user] opens the vault through [userMethod]: the desktop keyring, or the
 * screen lock of Android vaults made before this change, which is not offered
 * any more. [biometric] and [pin] are null where they cannot be offered.
 * [counter] seals the count of wrong tries under a key replaced at each
 * write; null leaves the count in clear (no PIN there).
 *
 * [device], [biometric] and [pin] are used under a new key for each entry
 * of a slot, never one that another entry needs, and [counter] under a key
 * of each vault's own. [oldDevice] and [user] find their key in the wrap.
 */
class KeyGuards(
    val device: KeyGuard?,
    val user: KeyGuard?,
    val userMethod: UnlockMethod = UnlockMethod.DeviceCredential,
    val oldDevice: KeyGuard? = null,
    val biometric: KeyGuard? = null,
    val pin: PinKey? = null,
    val counter: KeyGuard? = null,
    /** A strong biometric is enrolled now. */
    val biometricReady: () -> Boolean = { true },
    /** Secure hardware was found for a new PIN; one that is set opens without asking. */
    val pinReady: () -> Boolean = { true },
)

/**
 * The file `slot`: one vault key wrapped once per unlock method,
 * and the file `tries`: the count of wrong tries.
 *
 * Slot, version 2: `2 ‖ erase after N wrong tries (0: never) ‖ name(16,
 * random, of this vault) ‖ check ‖ { kind ‖ length(u16 BE) ‖ payload ‖
 * check }*`. Version 1 held one method: `1 ‖ kind ‖ payload`; it is read,
 * and becomes version 2 when it is next written.
 *
 * A check is the SHA-256 of what it follows, the kind byte as written
 * included. It is there against accidents: it tells an entry damaged on the
 * disk from a wrong secret before a try is counted, as the web client does,
 * and says nothing of the secret. A damaged entry never gets a good one,
 * and no key is deleted on its word. When the first one fails, nothing is
 * erased after wrong tries.
 *
 * Reading: every byte is unsigned. A version or a kind above those known
 * here is [VaultFailure.Newer], never damage. One damaged kind or length
 * refuses the whole file, as do two entries of one method (1, 2 and 6 are
 * all the passphrase) and, under a good check, an erase limit outside 0 and
 * [ERASE_LIMITS]. A refused file is neither changed nor erased.
 *
 *   1  a passphrase slot of the core (desktop)
 *   2  such a slot wrapped by [KeyGuards.oldDevice]
 *   3  `vault id(16) ‖ data key wrapped by [KeyGuards.user]`
 *   4  PIN: `salt(16) ‖ passphrase slot of the core`, opened by the hex of
 *      [KeyGuards.pin]'s MAC over `domain ‖ salt ‖ digits`. Wrapping the
 *      slot itself in a hardware key would not do: once unwrapped, all
 *      PINs could be tried elsewhere.
 *   5  `key name(16) ‖ vault id(16) ‖ data key wrapped by [KeyGuards.biometric]`
 *   6  `key name(16) ‖ a passphrase slot wrapped by [KeyGuards.device]`
 *
 * The salt of 4 names its key. A kind with [GONE] added is an entry that
 * opens nothing any more and whose key is still to be deleted: it is written
 * with what replaces it, and leaves once the key is gone. Cut short in
 * between, the next opening ends it; until then an older copy of the file
 * still opens. Cut short before the new slot is on disk, the old one opens
 * and the new key is left over, named by nothing.
 *
 * Tries: `1 ‖ tampered ‖ failures(u32 BE) ‖ when(u64 BE, [elapsedMs]) ‖
 * check`, sealed by [KeyGuards.counter]. A bad check counts as no file:
 * without it one damaged bit of a count in clear could erase a vault.
 * Someone with root on the device can ask the PIN key directly and skip
 * the count; it holds against people who have only the screen.
 */
internal class KeySlots(
    dir: File,
    private val guards: KeyGuards?,
    private val elapsedMs: () -> Long,
    /** The slot files of the other vaults here. */
    private val others: () -> List<File> = { emptyList() },
    /** Runs a write into the folder, or throws [IOException] when it no longer holds that vault. */
    private val writing: suspend (VaultId, write: () -> Unit) -> Unit = { _, write -> withContext(Dispatchers.IO) { write() } },
) {
    private val slotFile = File(dir, "slot")
    private val triesFile = File(dir, "tries")
    private val random = SecureRandom()

    /** One change of the slot file at a time. */
    private val changing = Mutex()

    /** One counted try at a time: two at once would count as one. */
    private val trying = Mutex()

    /** The last count could not be written ([UnlockLimits.notCounted]). */
    @Volatile
    private var notCounted = false

    /** [written]: the kind as in the file, [GONE] included. */
    private class Entry(val written: Byte, val payload: ByteArray, val check: ByteArray = checkOf(written, payload)) {
        val gone = written > GONE
        val kind = if (gone) (written - GONE).toByte() else written
        val intact get() = check.contentEquals(checkOf(written, payload))

        /** The check is made anew for an intact entry only. */
        fun asGone() = (written + GONE).toByte().let { if (intact) Entry(it, payload) else Entry(it, payload, check) }

        /** Asked before a try is counted: no secret opens a damaged entry. */
        fun requireIntact() {
            if (!intact) throw VaultFailure.Unreadable
        }
    }

    /** [name]: see [idOf]. [gone]: replaced or turned off, their keys to be deleted. [old]: version 1, which counted no try. */
    private class Slot(val eraseAfter: Int?, val name: ByteArray, val entries: List<Entry>, val gone: List<Entry> = emptyList(), val old: Boolean = false) {
        /** Always of version 2. */
        fun with(entries: List<Entry> = this.entries, gone: List<Entry> = this.gone, eraseAfter: Int? = this.eraseAfter) = Slot(eraseAfter, name, entries, gone)
        fun of(vararg kinds: Byte) = entries.firstOrNull { it.kind in kinds }
        val passphrase get() = of(PASSPHRASE, OLD_DEVICE_PASSPHRASE, DEVICE_PASSPHRASE)
    }

    private fun Slot.counter() = guards?.counter?.forVault(name.toHexString())

    val offered: List<UnlockMethod>
        get() = listOfNotNull(
            UnlockMethod.Biometric.takeIf { guards?.biometric != null && guards.biometricReady() },
            UnlockMethod.Pin.takeIf { guards?.pin != null && guards.pinReady() },
            UnlockMethod.Keyring.takeIf { guards?.user != null && guards.userMethod == UnlockMethod.Keyring },
            UnlockMethod.Passphrase,
        )

    fun opens(): List<UnlockMethod> {
        if (!slotFile.exists()) return emptyList()
        val slot = try {
            decode(slotFile.readBytes())
        } catch (_: IOException) {
            throw VaultFailure.ReadFailed
        } catch (_: VaultFailure) {
            // Unlocking says what is wrong with it.
            return listOf(UnlockMethod.Passphrase)
        }
        return slot.entries.map { methodOf(it.kind) }.distinct().sortedBy(ORDER::indexOf)
    }

    private fun methodOf(kind: Byte) = when (kind) {
        USER -> guards?.userMethod ?: UnlockMethod.DeviceCredential
        PIN -> UnlockMethod.Pin
        BIOMETRIC -> UnlockMethod.Biometric
        else -> UnlockMethod.Passphrase
    }

    suspend fun limits(): UnlockLimits {
        val slot = try {
            read()
        } catch (_: VaultFailure) {
            return UnlockLimits()
        }
        val tries = trying.withLock { readTries(slot) }
        val left = slot.eraseAfter?.takeIf { tries.failures > 0 }?.let { (it - tries.failures).coerceAtLeast(1) }
        return UnlockLimits(slot.closedBy(tries), elapsedMs() + tries.waitMs(), slot.eraseAfter, left, notCounted)
    }

    /** The slot of a new vault; nothing is written. */
    suspend fun first(key: VaultKey, passphrase: Unlock, also: Unlock?): ByteArray {
        if (passphrase !is Unlock.WithPassphrase) throw VaultFailure.NoPassphrase
        val made = mutableListOf(seal(key, passphrase))
        try {
            also?.let { made += seal(key, it) }
        } catch (e: Throwable) {
            // The prompt was dismissed, for example: no vault will name these keys.
            made.forEach { forgetNow(it) }
            throw e
        }
        return encode(Slot(null, newName(), made))
    }

    /** Writes [slot] into the empty folder of a new vault. */
    suspend fun install(slot: ByteArray) {
        // The count exists before the PIN it guards.
        decode(slot).run {
            if (of(PIN) != null) writeTries(Tries())
            if (!save(this)) throw VaultFailure.WriteFailed
        }
    }

    /**
     * The vault key, opened by [unlock], whose secret stays the caller's.
     * A try that could erase the vault is refused when [mayErase] is not set.
     * [bytes]: the slot file, when it was just read.
     */
    suspend fun open(unlock: Unlock, mayErase: Boolean, bytes: ByteArray? = null): VaultKey = open(unlock, mayErase, bytes?.let(::decode) ?: read())

    private suspend fun open(unlock: Unlock, mayErase: Boolean, slot: Slot): VaultKey {
        val key = when (unlock) {
            is Unlock.WithPassphrase -> {
                val entry = slot.passphrase ?: throw VaultFailure.Unreadable
                counted(slot, entry, mayErase) { openPassphrase(entry, unlock.passphrase) }
            }
            is Unlock.WithPin -> {
                val entry = slot.of(PIN) ?: throw VaultFailure.KeyLost
                counted(slot, entry, mayErase) { openPin(entry.payload, unlock.pin) }
            }
            Unlock.WithDeviceCredential -> openWrapped(slot, USER)
            Unlock.WithBiometric -> openWrapped(slot, BIOMETRIC)
        }
        tidy(slot)
        return key
    }

    /** The guard that wrapped [entry], and the wrap. */
    private fun unwrapping(entry: Entry): Pair<KeyGuard, ByteArray> {
        val p = entry.payload
        fun named(guard: KeyGuard?): Pair<KeyGuard, ByteArray> {
            if (guard == null) throw VaultFailure.KeyLost
            if (p.size <= ID_LEN) throw VaultFailure.Unreadable
            return guard.forVault(p.copyOf(ID_LEN).toHexString()) to p.copyOfRange(ID_LEN, p.size)
        }
        return when (entry.kind) {
            DEVICE_PASSPHRASE -> named(guards?.device)
            BIOMETRIC -> named(guards?.biometric)
            OLD_DEVICE_PASSPHRASE -> (guards?.oldDevice ?: guards?.device ?: throw VaultFailure.KeyLost) to p
            else -> (guards?.user ?: throw VaultFailure.KeyLost) to p
        }
    }

    private suspend fun openWrapped(slot: Slot, kind: Byte): VaultKey {
        // Turned off since the lock screen was drawn, or its key store is gone.
        val entry = slot.of(kind) ?: throw VaultFailure.KeyLost
        if (slot.passphrase != null && slot.closedBy(trying.withLock { readTries(slot) })) throw VaultFailure.OnlyPassphrase
        entry.requireIntact()
        val (guard, wrap) = unwrapping(entry)
        if (wrap.size <= ID_LEN) throw VaultFailure.Unreadable
        val raw = guard.unwrap(wrap.copyOfRange(ID_LEN, wrap.size))
        val key = try {
            vaultCall { VaultKey.fromParts(wrap.copyOf(ID_LEN), raw) }
        } finally {
            raw.fill(0)
        }
        // Wrong tries are counted in a row: this ends the row.
        trying.withLock { if (readTries(slot).failures > 0) startCountAgain(slot) }
        return key
    }

    private suspend fun openPassphrase(entry: Entry, passphrase: Secret): VaultKey {
        val inner = if (entry.kind == PASSPHRASE) entry.payload else unwrapping(entry).let { (guard, wrap) -> guard.unwrap(wrap) }
        return withContext(Dispatchers.Default) { passphrase.withBytes { vaultCall { VaultKey.openPassphraseSlot(inner, it) } } }
    }

    private suspend fun openPin(payload: ByteArray, pin: Secret): VaultKey {
        if (payload.size <= SALT_LEN) throw VaultFailure.Unreadable
        return withPinSecret(payload.copyOf(SALT_LEN), pin) { VaultKey.openPassphraseSlot(payload.copyOfRange(SALT_LEN, payload.size), it) }
    }

    private fun pinKey(salt: ByteArray) = guards?.pin?.named(salt.toHexString())

    private suspend fun <T> withPinSecret(salt: ByteArray, pin: Secret, block: (ByteArray) -> T): T {
        val guard = pinKey(salt) ?: throw VaultFailure.KeyLost
        val input = pin.withBytes { PIN_DOMAIN + salt + it }
        var mac = ByteArray(0)
        var hex = ByteArray(0)
        try {
            mac = guard.mac(input)
            hex = ByteArray(mac.size * 2) { HEX[(mac[it / 2].toInt() shr (if (it % 2 == 0) 4 else 0)) and 15] }
            return withContext(Dispatchers.Default) { vaultCall { block(hex) } }
        } finally {
            input.fill(0)
            mac.fill(0)
            hex.fill(0)
        }
    }

    /**
     * Counts the try on disk, then makes it, so ending the app in the middle
     * does not give it back. A try that fails for another reason than the
     * secret is given back.
     */
    private suspend fun counted(slot: Slot, entry: Entry, mayErase: Boolean, attempt: suspend () -> VaultKey): VaultKey = trying.withLock {
        entry.requireIntact()
        val isPin = entry.kind == PIN
        val tries = readTries(slot)
        if (isPin) {
            if (slot.closedBy(tries)) throw VaultFailure.OnlyPassphrase
            tries.waitMs().let { if (it > 0) throw VaultFailure.Wait(it) }
        }
        val failures = tries.failures + 1
        val last = slot.eraseAfter != null && failures >= slot.eraseAfter
        if (last && !mayErase) throw VaultFailure.LastTry
        // A passphrase is too long to guess: its tries count only towards the erasure.
        val counts = isPin || slot.eraseAfter != null
        notCounted = false
        if (counts) try {
            slot.writeTries(Tries(failures, tries.tampered, elapsedMs()))
        } catch (e: VaultFailure) {
            // A full disk must not keep the right passphrase out: this try is made, and never erases.
            if (isPin) throw e
            notCounted = true
        }
        val key = try {
            attempt()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e != VaultFailure.WrongPassphrase) {
                if (counts && !notCounted) quietly { slot.writeTries(tries) }
                throw e
            }
            throw when {
                notCounted -> VaultFailure.NotCounted
                last -> VaultFailure.Erased
                !isPin -> e
                failures >= PIN_TRIES -> VaultFailure.OnlyPassphrase
                else -> VaultFailure.WrongPin
            }
        }
        if (counts || slot.closedBy(tries) || tries.failures > 0) startCountAgain(slot)
        key
    }

    /** The vault is open whatever happens here; a count that stays too high is told ([notCounted]). */
    private suspend fun startCountAgain(slot: Slot) = try {
        slot.writeTries(Tries())
    } catch (_: VaultFailure) {
        notCounted = true
    }

    /** Best effort. */
    private inline fun quietly(block: () -> Unit) = try {
        block()
    } catch (_: VaultFailure) {
    }

    /** Every change below is of [vault], the one that was open when it was asked, from the first read to the last write. */
    suspend fun add(vault: VaultId, current: Unlock, new: Unlock) {
        open(current, mayErase = false, read(vault)).use { key ->
            changing.withLock {
                val slot = read(vault)
                if (new !is Unlock.WithPassphrase && slot.passphrase == null) throw VaultFailure.NoPassphrase
                val replaced = when (new) {
                    is Unlock.WithPassphrase -> listOf(PASSPHRASE, OLD_DEVICE_PASSPHRASE, DEVICE_PASSPHRASE)
                    is Unlock.WithPin -> listOf(PIN)
                    Unlock.WithDeviceCredential -> listOf(USER)
                    // Biometrics take the place of the old screen lock method, which the phone's code opens too.
                    Unlock.WithBiometric -> if (guards?.userMethod == UnlockMethod.DeviceCredential) listOf(BIOMETRIC, USER) else listOf(BIOMETRIC)
                }
                if (new is Unlock.WithPin) trying.withLock { slot.writeTries(Tries()) }
                // On the word of another method only while the old passphrase opens nothing: else its owner would be shut out.
                // Asked twice, as a key store may fail for a moment.
                val instead = new is Unlock.WithPassphrase && current !is Unlock.WithPassphrase && slot.passphrase != null
                if (instead && passphraseAnswers(slot)) throw VaultFailure.PassphraseOpens
                val sealed = seal(key, new)
                if (instead && passphraseAnswers(slot)) {
                    forgetNow(sealed)
                    throw VaultFailure.PassphraseOpens
                }
                replace(slot, sealed) { it.kind in replaced }
            }
        }
    }

    suspend fun remove(vault: VaultId, method: UnlockMethod) = changing.withLock {
        if (method == UnlockMethod.Passphrase) throw VaultFailure.NoPassphrase
        val slot = read(vault)
        requirePassphrase(slot)
        replace(slot, null) { methodOf(it.kind) == method }
    }

    /** Nothing may leave the vault without a way in: the passphrase's entry is whole and its key answers. The passphrase itself is not asked. */
    private suspend fun requirePassphrase(slot: Slot) {
        val entry = slot.passphrase ?: throw VaultFailure.NoPassphrase
        try {
            entry.requireIntact()
            if (entry.kind != PASSPHRASE) unwrapping(entry).let { (guard, wrap) -> guard.unwrap(wrap) }
        } catch (_: VaultFailure) {
            throw VaultFailure.NoPassphrase
        }
    }

    private suspend fun passphraseAnswers(slot: Slot) = try {
        requirePassphrase(slot)
        true
    } catch (_: VaultFailure) {
        false
    }

    suspend fun passphraseAnswers(vault: VaultId): Boolean = passphraseAnswers(read(vault))

    suspend fun setEraseAfter(vault: VaultId, tries: Int?): Unit = changing.withLock {
        require(tries == null || tries in ERASE_LIMITS)
        val slot = read(vault)
        // Tries from before the choice are not in a row after it.
        try {
            trying.withLock { slot.writeTries(Tries()) }
        } catch (e: VaultFailure) {
            if (tries != null) throw e
        }
        save(slot.with(eraseAfter = tries))
    }

    /** Puts [new] in the place of the entries that are [out], on disk before any key goes. */
    private suspend fun replace(slot: Slot, new: Entry?, out: (Entry) -> Boolean) {
        val (gone, kept) = slot.entries.partition(out)
        val next = slot.with(kept + listOfNotNull(new), slot.gone + gone.filter { it.kind != PASSPHRASE }.map(Entry::asGone))
        val synced = try {
            save(next)
        } catch (e: VaultFailure) {
            // Only when the disk shows that no slot needs it: a rename may have been done before what failed.
            if (new != null && !named(others() + slotFile) { it.payload.contentEquals(new.payload) }) forgetNow(new)
            throw e
        }
        // Else a power cut may bring the old slot back: its keys go at the next opening.
        if (synced) settle(next)
    }

    /** Deletes the keys of what [slot] no longer opens with, never on the word of a damaged entry; one that stays is tried again at the next opening. */
    private suspend fun settle(slot: Slot) {
        val left = slot.gone.filterNot { it.intact && !neededElsewhere(it) && forgetNow(it) }
        if (left.size < slot.gone.size) quietly { save(slot.with(gone = left)) }
    }

    /** Vaults of the first versions named no key: another one here may be under the same. */
    private fun neededElsewhere(entry: Entry): Boolean {
        fun Entry.unnamed() = when (kind) {
            OLD_DEVICE_PASSPHRASE -> !PerVaultGuard.names(payload)
            USER -> guards?.userMethod == UnlockMethod.DeviceCredential && payload.size > ID_LEN && !PerVaultGuard.names(payload.copyOfRange(ID_LEN, payload.size))
            else -> false
        }
        return entry.unnamed() && named(others()) { it.kind == entry.kind && it.unnamed() }
    }

    /** Whether one of these slot files has such an entry; so too when one does not read. */
    private fun named(slots: List<File>, such: (Entry) -> Boolean) = slots.any { file ->
        try {
            decode(file.readBytes()).entries.any(such)
        } catch (_: IOException) {
            true
        } catch (_: VaultFailure) {
            true
        }
    }

    /** Deletes from the key store the keys the slot file [bytes] names: its vault's own, no other has them. */
    suspend fun forgetAll(bytes: ByteArray) {
        val slot = try {
            decode(bytes)
        } catch (_: VaultFailure) {
            return
        }
        // A key store out of reach (a desktop keyring) must not keep the data here: it goes next.
        for (entry in slot.entries + slot.gone) if (!neededElsewhere(entry)) forgetNow(entry)
        if (!slot.old) quietly { slot.counter()?.forget(ByteArray(0)) }
    }

    /** False when the key store refuses. */
    private suspend fun forgetNow(entry: Entry): Boolean = try {
        when (entry.kind) {
            PASSPHRASE -> {}
            PIN -> pinKey(entry.payload.copyOf(SALT_LEN))?.forget()
            else -> {
                val (guard, wrap) = unwrapping(entry)
                if (entry.kind != USER) guard.forget(wrap) else if (wrap.size > ID_LEN) guard.forget(wrap.copyOfRange(ID_LEN, wrap.size))
            }
        }
        true
    } catch (_: VaultFailure) {
        false
    }

    private fun newName() = ByteArray(ID_LEN).also(random::nextBytes)

    private suspend fun seal(key: VaultKey, unlock: Unlock): Entry = when (unlock) {
        is Unlock.WithPassphrase -> {
            val sealed = withContext(Dispatchers.Default) { unlock.passphrase.withBytes { vaultCall { key.sealPassphraseSlot(it) } } }
            guards?.device?.let { Entry(DEVICE_PASSPHRASE, wrapUnderNewKey(it) { wrap(sealed) }) } ?: Entry(PASSPHRASE, sealed)
        }
        is Unlock.WithPin -> {
            if (!unlock.pin.withBytes(::pinAcceptable)) throw VaultFailure.WeakPin
            val salt = newName()
            val guard = pinKey(salt) ?: throw VaultFailure.NoSecureHardware
            guard.make()
            try {
                Entry(PIN, salt + withPinSecret(salt, unlock.pin) { key.sealPassphraseSlot(it) })
            } catch (e: Throwable) {
                quietly { guard.forget() }
                throw e
            }
        }
        Unlock.WithDeviceCredential -> Entry(USER, wrapKey(key, guards?.user ?: throw VaultFailure.Unreadable))
        Unlock.WithBiometric -> Entry(BIOMETRIC, wrapUnderNewKey(guards?.biometric ?: throw VaultFailure.Unreadable) { wrapKey(key, this) })
    }

    /** `name ‖ wrap`, under a key made for it: an entry still on disk keeps its own. */
    private suspend fun wrapUnderNewKey(guards: KeyGuard, wrap: suspend KeyGuard.() -> ByteArray): ByteArray {
        val name = newName()
        val guard = guards.forVault(name.toHexString())
        try {
            return name + guard.wrap()
        } catch (e: Throwable) {
            // The prompt was dismissed, for example.
            quietly { guard.forget(ByteArray(0)) }
            throw e
        }
    }

    private suspend fun wrapKey(key: VaultKey, guard: KeyGuard): ByteArray {
        val raw = key.exportKey()
        try {
            return key.id() + guard.wrap(raw)
        } finally {
            raw.fill(0)
        }
    }

    /** What [opened] left to do: the passphrase leaves the key the screen lock takes along, and old keys go. Best effort: until then the old ones open. */
    private suspend fun tidy(opened: Slot) {
        if (opened.gone.isEmpty() && (guards?.device == null || guards.oldDevice == null || opened.of(OLD_DEVICE_PASSPHRASE) == null)) return
        quietly {
            changing.withLock {
                val slot = read(VaultId(opened.name))
                val entry = slot.of(OLD_DEVICE_PASSPHRASE)
                val device = guards?.device
                if (entry == null || device == null || guards.oldDevice == null) return settle(slot)
                val inner = guards.oldDevice.unwrap(entry.payload)
                replace(slot, Entry(DEVICE_PASSPHRASE, wrapUnderNewKey(device) { wrap(inner) })) { it === entry }
            }
        }
    }

    /** The slot in place, and only if it is of [vault] when one is named. */
    private suspend fun read(vault: VaultId? = null): Slot {
        val slot = decode(
            try {
                withContext(Dispatchers.IO) { slotFile.readBytes() }
            } catch (_: IOException) {
                throw VaultFailure.ReadFailed
            },
        )
        if (vault != null && !slot.name.contentEquals(vault.name)) throw VaultFailure.WriteFailed
        return slot
    }

    /** False when the new slot is in place and only the sync of its folder failed: the change holds. */
    private suspend fun save(slot: Slot): Boolean {
        val bytes = encode(slot)
        try {
            slot.write(slotFile, bytes)
            return true
        } catch (e: VaultFailure) {
            val there = withContext(Dispatchers.IO) { runCatching { slotFile.readBytes() }.getOrNull() }
            if (there == null || !there.contentEquals(bytes)) throw e
            return false
        }
    }

    private suspend fun Slot.write(file: File, bytes: ByteArray) = try {
        writing(VaultId(name)) { writeAtomically(file, bytes) }
    } catch (_: IOException) {
        throw VaultFailure.WriteFailed
    }

    private fun encode(slot: Slot): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).run {
            writeByte(SLOT_VERSION)
            writeByte(slot.eraseAfter ?: 0)
            write(slot.name)
            write(sha256(out.toByteArray()))
            for (e in slot.entries + slot.gone) {
                check(e.payload.size <= 0xffff)
                writeByte(e.written.toInt())
                writeShort(e.payload.size)
                write(e.payload)
                write(e.check)
            }
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): Slot {
        val version = if (bytes.isEmpty()) 0 else bytes[0].toInt() and 0xff
        if (version > SLOT_VERSION) throw VaultFailure.Newer
        if (version < 1 || bytes.size < 2) throw VaultFailure.Unreadable
        if (version == 1) {
            if (bytes[1] !in PASSPHRASE..USER) throw VaultFailure.Unreadable
            return Slot(null, idOf(bytes).name, listOf(Entry(bytes[1], bytes.copyOfRange(2, bytes.size))), old = true)
        }
        if (bytes.size < HEAD_LEN + CHECK_LEN) throw VaultFailure.Unreadable
        val head = bytes.copyOf(HEAD_LEN)
        val entries = mutableListOf<Entry>()
        val buffer = ByteBuffer.wrap(bytes, HEAD_LEN, bytes.size - HEAD_LEN)
        fun take(length: Int) = ByteArray(length).also { buffer.get(it) }
        val whole = take(CHECK_LEN).contentEquals(sha256(head))
        while (buffer.hasRemaining()) {
            if (buffer.remaining() < 3) throw VaultFailure.Unreadable
            val written = buffer.get().toInt() and 0xff
            val length = buffer.getShort().toInt() and 0xffff
            if ((if (written > GONE) written - GONE else written) > DEVICE_PASSPHRASE) throw VaultFailure.Newer
            if (written < PASSPHRASE || length + CHECK_LEN > buffer.remaining()) throw VaultFailure.Unreadable
            entries += Entry(written.toByte(), take(length), take(CHECK_LEN))
        }
        val (gone, live) = entries.partition { it.gone }
        if (live.isEmpty() || live.distinctBy { methodOf(it.kind) }.size < live.size) throw VaultFailure.Unreadable
        val eraseAfter = (head[1].toInt() and 0xff).takeIf { it != 0 && whole }
        if (eraseAfter != null && eraseAfter !in ERASE_LIMITS) throw VaultFailure.Unreadable
        return Slot(eraseAfter, head.copyOfRange(2, HEAD_LEN), live, gone)
    }

    private class Tries(val failures: Int = 0, val tampered: Boolean = false, val atMs: Long = 0)

    /** Only the passphrase opens now. */
    private fun Slot.closedBy(tries: Tries) = tries.failures >= PIN_TRIES || tries.tampered && of(PIN) != null

    /**
     * Only the time since the device started counts, never the clock the
     * user can set. A restart sets it to zero: what has passed since the
     * restart is then less than what has really passed, so a restart can
     * make the wait longer and never shorter.
     */
    private fun Tries.waitMs(): Long {
        val now = elapsedMs()
        val passed = if (now >= atMs) now - atMs else now
        return (WAITS_MS.getOrElse(failures) { 0 } - passed).coerceAtLeast(0)
    }

    private suspend fun readTries(slot: Slot): Tries {
        if (slot.old) return Tries()
        // Also without a PIN, which it does not close: its entry may have been taken off the file, to be put back later.
        val missing = Tries(tampered = slot.of(PIN) != null || slot.counter() != null)
        val stored = withContext(Dispatchers.IO) { if (triesFile.exists()) runCatching { triesFile.readBytes() }.getOrNull() else null } ?: return missing
        val plain = try {
            slot.counter()?.unwrap(stored) ?: stored
        } catch (_: VaultFailure) {
            // Changed, or an older copy: its key was replaced since.
            return missing
        }
        if (plain.size != TRIES_LEN + CHECK_LEN || !sha256(plain.copyOf(TRIES_LEN)).contentEquals(plain.copyOfRange(TRIES_LEN, plain.size))) return missing
        if (plain[0].toInt() != 1) return missing
        val buffer = ByteBuffer.wrap(plain, 1, TRIES_LEN - 1)
        val tampered = buffer.get().toInt() != 0
        val failures = buffer.getInt()
        return if (failures < 0) missing else Tries(failures, tampered, buffer.getLong())
    }

    private suspend fun Slot.writeTries(tries: Tries) {
        val counted = ByteBuffer.allocate(TRIES_LEN).put(1).put(if (tries.tampered) 1 else 0).putInt(tries.failures).putLong(tries.atMs).array()
        val plain = counted + sha256(counted)
        val guard = counter() ?: return write(triesFile, plain)
        val before = withContext(Dispatchers.IO) { runCatching { triesFile.readBytes() }.getOrNull() }
        // Cut between the two, the new key does not open the old count: the PIN closes, the passphrase does not.
        val sealed = guard.wrap(plain)
        // A key store that kept the old key would let the old count be put back.
        if (before != null && runCatching { guard.unwrap(before) }.isSuccess) throw VaultFailure.WriteFailed
        write(triesFile, sealed)
    }

    internal companion object {
        /**
         * The name of the vault a slot file belongs to, which no change of its
         * methods changes. A slot of version 1 has none: it gets the one its
         * first bytes give, so it is the same vault once it is of version 2.
         */
        fun idOf(slot: ByteArray) = VaultId(
            if (slot.size >= 2 + ID_LEN && slot[0].toInt() == SLOT_VERSION) slot.copyOfRange(2, 2 + ID_LEN)
            else sha256(slot).copyOf(ID_LEN),
        )

        private fun sha256(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run {
            parts.forEach(::update)
            digest()
        }

        /** Against accidents only: see [KeySlots]. */
        private fun checkOf(kind: Byte, payload: ByteArray) = sha256(byteArrayOf(kind), payload)

        const val SLOT_VERSION = 2
        const val PASSPHRASE: Byte = 1
        const val OLD_DEVICE_PASSPHRASE: Byte = 2
        const val USER: Byte = 3
        const val PIN: Byte = 4
        const val BIOMETRIC: Byte = 5
        const val DEVICE_PASSPHRASE: Byte = 6
        /** Added to a kind: see [KeySlots]. */
        const val GONE = 0x40
        const val ID_LEN = 16
        const val HEAD_LEN = 2 + ID_LEN
        const val CHECK_LEN = 32
        const val SALT_LEN = 16
        /** Without its check. */
        const val TRIES_LEN = 14
        val ERASE_LIMITS = 3..100

        /** Wrong PINs in a row before only the passphrase opens. */
        const val PIN_TRIES = 10

        /** The wait after n wrong tries. */
        val WAITS_MS = listOf(0L, 0L, 0L, 0L, 0L, 30_000L, 60_000L, 300_000L, 900_000L, 3_600_000L)
        val PIN_DOMAIN = "qxp-app-vault/pin/1".encodeToByteArray()
        val HEX = "0123456789abcdef".encodeToByteArray()
        val ORDER = listOf(UnlockMethod.Biometric, UnlockMethod.Pin, UnlockMethod.DeviceCredential, UnlockMethod.Keyring, UnlockMethod.Passphrase)
    }
}
