package com.getqxchat.ui.core

enum class UnlockMethod {
    /** Fingerprint, face or the screen lock, through the platform key store. */
    DeviceCredential,
    /** The desktop's keyring (freedesktop Secret Service), open while the user is signed in. */
    Keyring,
    Passphrase,
    /** Digits only this phone's secure hardware can check; always beside a passphrase. */
    Pin,
    /** Fingerprint or face, without the screen lock as a second way; always beside a passphrase. */
    Biometric,
}

sealed interface Unlock {
    /** The vault closes [passphrase] once it has used it. */
    class WithPassphrase(val passphrase: Secret) : Unlock
    /** Through the platform key store: [UnlockMethod.DeviceCredential] or [UnlockMethod.Keyring]. */
    data object WithDeviceCredential : Unlock
    /** ASCII digits. */
    class WithPin(val pin: Secret) : Unlock
    data object WithBiometric : Unlock

    fun close() {
        when (this) {
            is WithPassphrase -> passphrase.close()
            is WithPin -> pin.close()
            WithDeviceCredential, WithBiometric -> {}
        }
    }
}

const val MIN_PIN = 6
const val MAX_PIN = 12

/** Digits only, long enough, and not a run such as 000000, 123456 or 987654. */
fun pinAcceptable(pin: ByteArray): Boolean {
    if (pin.size !in MIN_PIN..MAX_PIN || pin.any { it !in '0'.code..'9'.code }) return false
    val step = (pin[1] - pin[0]).mod(10)
    return (2 until pin.size).any { (pin[it] - pin[it - 1]).mod(10) != step }
}

/** What stands between the user and the next try. */
data class UnlockLimits(
    /** Too many wrong tries, or their count was tampered with: PIN and biometrics wait for the passphrase. */
    val onlyPassphrase: Boolean = false,
    /** The PIN is refused until [Vault.elapsedMs] reaches this. */
    val pinOpensAtMs: Long = 0,
    /** The vault is erased after this many wrong tries in a row; null: never. */
    val eraseAfter: Int? = null,
    /** How many of them are left once one was wrong; null: no erasure, or none was wrong. */
    val triesLeft: Int? = null,
    /** The last count could not be written: that try erased nothing, and an older count may stand. */
    val notCounted: Boolean = false,
)

/** Typed failures of the vault. */
sealed class VaultFailure : Exception() {
    data object WrongPassphrase : VaultFailure()
    data object WeakPassphrase : VaultFailure()
    /** The user dismissed the device prompt. */
    data object Cancelled : VaultFailure()
    /**
     * The key store did not give the key: gone for good (screen lock
     * removed, new biometrics enrolled) or only this time, it cannot say.
     */
    data object KeyLost : VaultFailure()
    /** The key slot is damaged or of an unknown kind. */
    data object Unreadable : VaultFailure()
    /** Written by a newer version of the app. */
    data object Newer : VaultFailure()
    /** The disk refused a write; the write is retried. */
    data object WriteFailed : VaultFailure()
    data object WrongPin : VaultFailure()
    data object WeakPin : VaultFailure()
    /** The PIN is refused for [ms] more; this was not a try. */
    data class Wait(val ms: Long) : VaultFailure()
    /** See [UnlockLimits.onlyPassphrase]. */
    data object OnlyPassphrase : VaultFailure()
    /** Wrong, this try would erase the vault the open app needs: refused untried. */
    data object LastTry : VaultFailure()
    /** The last allowed try was wrong: the vault is gone. */
    data object Erased : VaultFailure()
    /** As [Erased], but files are left, which the next start deletes ([Vault.finishErase]). */
    data object EraseNotEnded : VaultFailure()
    /** Wrong, and the try could not be counted: it erases nothing. */
    data object NotCounted : VaultFailure()
    /** A PIN or biometrics never stand alone. */
    data object NoPassphrase : VaultFailure()
    /** A new passphrase was confirmed by another method while the old one still opens. */
    data object PassphraseOpens : VaultFailure()
    /** The key store keeps its keys in software: a PIN would not hold. */
    data object NoSecureHardware : VaultFailure()
    /** The disk refused a read: it says nothing of the data. */
    data object ReadFailed : VaultFailure()
    /** An erasure stopped before it changed anything, or the vault to erase was not found. */
    data object EraseNotBegun : VaultFailure()
}

/**
 * Which vault: the random name in its key slot, the same wherever the vault
 * is and whichever methods open it. Two vaults never have the same.
 */
class VaultId(internal val name: ByteArray)

/** A vault set aside by a newer one: [id] names it here, [sinceMs] is when that was. */
data class SetAside(val id: String, val sinceMs: Long)

/** A message read without its account: the contact's name is in the state that does not open. */
data class StoredText(val conversation: String, val fromMe: Boolean, val sentAtMs: Long, val text: String)

/**
 * What opening the account mended ([repaired]) and could not read;
 * [settingsReset]: the app's own values (names given to contacts, private
 * notes, settings) did not decode. All zero when nothing was wrong.
 */
data class StoreRepairs(val repaired: Int, val lostMessages: Int, val unreadablePages: Int, val settingsReset: Boolean = false)

/**
 * The encrypted store of the client state on this device. [O] is the
 * opened vault the platform's core is built from.
 */
interface Vault<O> {
    /** Unlock methods offered here, preferred first; the passphrase is always one. */
    val methods: List<UnlockMethod>

    /** How the vault on disk opens, by its preferred method; null when there is none. Throws [VaultFailure.ReadFailed]. */
    fun existing(): UnlockMethod?

    /** Every method that opens the vault on disk, preferred first. */
    fun opens(): List<UnlockMethod> = listOfNotNull(existing())

    /** The clock of [UnlockLimits.pinOpensAtMs]: time since the device started, which nobody can set back. */
    fun elapsedMs(): Long = 0

    suspend fun limits(): UnlockLimits = UnlockLimits()

    /** Whether [passphrase] is strong enough for a vault; it stays the caller's. */
    fun acceptable(passphrase: Secret): Boolean = true

    /** The vault in place. Throws [VaultFailure.ReadFailed], also when there is none. */
    fun inPlace(): VaultId

    fun idOf(opened: O): VaultId

    /** A new vault. One already there is set aside with its key and its data, never deleted. */
    suspend fun create(unlock: Unlock): O

    /** A vault that opens with a passphrase and with [also], both or neither. [also] stays the caller's to close. */
    suspend fun create(passphrase: Unlock.WithPassphrase, also: Unlock): O = create(passphrase)

    /** Closes the secret of [unlock]. */
    suspend fun unlock(unlock: Unlock): O

    /** Whether [unlock] opens this vault, which may be open: throws what [unlock] throws, changes nothing. */
    suspend fun check(unlock: Unlock) {
        this.unlock(unlock)
    }

    /**
     * Sets the method of [new], or replaces it, once [current] has opened
     * the vault. Closes the secret of [current]; [new] stays the caller's.
     * This and the two below are about [vault], the one that is open: with
     * another in its place they fail and change nothing. A new passphrase
     * needs the old one, unless that no longer opens ([VaultFailure.PassphraseOpens]).
     */
    suspend fun add(vault: VaultId, current: Unlock, new: Unlock) {}

    /** Turns a method off, with its key. The passphrase cannot be turned off. */
    suspend fun remove(vault: VaultId, method: UnlockMethod) {}

    /** Whether the passphrase's entry is whole and its key answers now; the passphrase is not asked. */
    suspend fun passphraseAnswers(vault: VaultId): Boolean = true

    /** The count of wrong tries starts again. */
    suspend fun setEraseAfter(vault: VaultId, tries: Int?) {}

    /** The message texts an opened vault still gives when the core refuses its state. */
    suspend fun readable(opened: O): List<StoredText>

    /** The vaults [create] or [bringBack] set aside, newest first. */
    fun setAside(): List<SetAside>

    /** Puts the vault set aside as [id] back in its place. The one there now is set aside in turn, never erased. */
    suspend fun bringBack(id: String)

    /**
     * Erases [vault], in its place or set aside since, its key first; the
     * others stay. Without [vault], the one in place: never for a screen,
     * which is about one vault and must name it. Only for a
     * log-out or an erasure the user asked for: never because something
     * cannot be read. Cut short or failed at any point, it is either not
     * begun ([VaultFailure.EraseNotBegun]) or ended by [finishErase].
     */
    suspend fun destroy(vault: VaultId? = null)

    /** Erases the vault set aside as [id], as [destroy] does. */
    suspend fun eraseAside(id: String)

    /** Ends the erasures begun; called at each start. */
    suspend fun finishErase()
}
