package com.getqxchat.ui.state

import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockLimits
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.Vault
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.core.VaultId
import com.getqxchat.ui.core.pinAcceptable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [secret] typed for [method]; null when the method needs one and it is missing (then it is closed). */
internal fun unlockBy(method: UnlockMethod, secret: Secret?): Unlock? = when (method) {
    UnlockMethod.DeviceCredential, UnlockMethod.Keyring -> Unlock.WithDeviceCredential
    UnlockMethod.Biometric -> Unlock.WithBiometric
    UnlockMethod.Passphrase, UnlockMethod.Pin -> when {
        secret == null || secret.isEmpty() -> {
            secret?.close()
            null
        }
        method == UnlockMethod.Pin -> Unlock.WithPin(secret)
        else -> Unlock.WithPassphrase(secret)
    }
}

/** The lock screen of a vault that [opens] this way, now. */
internal fun lockedPhase(opens: List<UnlockMethod>, limits: UnlockLimits): Phase.Locked =
    Phase.Locked(opens.first(), Work.Idle, null, opens).within(limits)

private fun Phase.Locked.within(limits: UnlockLimits): Phase.Locked {
    val open = if (limits.onlyPassphrase && UnlockMethod.Passphrase in methods) listOf(UnlockMethod.Passphrase) else methods
    return copy(methods = open, method = method.takeIf { it in open } ?: open.first(), pinOpensAtMs = limits.pinOpensAtMs, triesLeft = limits.triesLeft)
}

/**
 * The lock screen after an unlock failed. A method whose key is gone makes
 * way for the others; null when none is left and only starting over helps.
 */
internal fun Phase.Locked.after(f: VaultFailure, limits: UnlockLimits): Phase.Locked? {
    if (f == VaultFailure.KeyLost || f == VaultFailure.Unreadable) {
        val rest = methods - method
        if (rest.isEmpty()) return null
        // Its key has no condition to lose: this may be passing trouble, and the passphrase is the way back in.
        if (method == UnlockMethod.Passphrase && f == VaultFailure.KeyLost) return copy(work = Work.Idle, problem = Problem.KeyNotGiven).within(limits)
        val next = UnlockMethod.Passphrase.takeIf { it in rest } ?: rest.first()
        return copy(method = next, methods = rest, work = Work.Idle, problem = if (method == UnlockMethod.Passphrase) Problem.PassphraseLost else Problem.MethodLost).within(limits)
    }
    // A wait was not a try, and the screen counts it down by itself.
    return copy(work = Work.Idle, problem = if (f is VaultFailure.Wait) null else vaultProblem(f)).within(limits)
}

/** How the vault opens, as the settings show and change it. */
data class ProtectionState(
    /** Methods that open the vault now; empty until read. */
    val on: List<UnlockMethod> = emptyList(),
    val offered: List<UnlockMethod> = emptyList(),
    val eraseAfter: Int? = null,
    /** See [UnlockLimits.pinOpensAtMs]. */
    val pinOpensAtMs: Long = 0,
    val ask: ProtectionAsk? = null,
    val problem: Problem? = null,
)

/** Open while a method is turned on or changed: the new secret first, then the current one. */
data class ProtectionAsk(
    val method: UnlockMethod,
    /** The new secret is chosen, or there is none to choose. */
    val confirming: Boolean,
    /** Confirmed with the passphrase; else with [other]. */
    val byPassphrase: Boolean,
    /** An old vault without a passphrase was just opened: say why one is asked. */
    val unasked: Boolean = false,
    val work: Work = Work.Idle,
    val problem: Problem? = null,
    /** Confirms where there is no passphrase, or a new one is set because it no longer opens. */
    val other: UnlockMethod? = null,
    /** With [unasked]: there is a passphrase, and it no longer opens. */
    val lost: Boolean = false,
)

/** Turns the unlock methods of [vault] on and off while it is open. Every secret passed is closed here. */
class Protection(private val vault: Vault<*>, private val scope: CoroutineScope, private val lookAgainMs: Long = 3_000) {
    /** The vault that is open: what is changed here is of it and no other. */
    private var about: VaultId? = null

    private val _state = MutableStateFlow(ProtectionState())
    val state: StateFlow<ProtectionState> = _state.asStateFlow()

    /** The new passphrase or PIN, until the current method confirms it. */
    private var fresh: Secret? = null

    /** Looks at the passphrase after an opening without it. */
    private var looking: Job? = null

    /**
     * [open] was just opened [by] a method, or made. One without a passphrase
     * (before this change), or whose passphrase no longer opens, asks for a new one:
     * nobody else would tell a person who always types the PIN.
     */
    fun opened(open: VaultId, by: UnlockMethod? = null) {
        about = open
        scope.launch {
            // The try that opened it could not be counted: said where the erasure is chosen.
            if (read().let { it.notCounted && it.eraseAfter != null }) _state.update { it.copy(problem = Problem.CountStuck) }
            if (_state.value.on.let { it.isNotEmpty() && UnlockMethod.Passphrase !in it }) change(UnlockMethod.Passphrase, unasked = true)
        }
        looking?.cancel()
        looking = if (by == null || by == UnlockMethod.Passphrase) null else scope.launch {
            if (passphraseAnswers(open)) return@launch
            // A key store may fail for a moment.
            delay(lookAgainMs)
            if (passphraseAnswers(open)) return@launch
            // What opened the vault just now confirms the new one. An ask already there stays: this one is back at the next opening.
            _state.update { if (it.ask != null) it else it.copy(ask = ProtectionAsk(UnlockMethod.Passphrase, confirming = false, byPassphrase = false, unasked = true, other = by, lost = true)) }
        }
    }

    private suspend fun passphraseAnswers(open: VaultId) = try {
        vault.passphraseAnswers(open)
    } catch (_: VaultFailure) {
        // The file does not read just now: that says nothing of the passphrase.
        true
    }

    /** How long the PIN still waits. */
    fun pinWaitMs(): Long = _state.value.pinOpensAtMs - vault.elapsedMs()

    private suspend fun read(): UnlockLimits {
        val limits = vault.limits()
        _state.update { it.copy(on = vault.opens(), offered = vault.methods, eraseAfter = limits.eraseAfter, pinOpensAtMs = limits.pinOpensAtMs) }
        return limits
    }

    /** Asks for what [method] needs to be turned on, or changed when it is on. */
    fun change(method: UnlockMethod, unasked: Boolean = false) {
        cancel()
        // Not read yet: how to confirm is unknown.
        if (_state.value.on.isEmpty()) return
        val chooses = method == UnlockMethod.Passphrase || method == UnlockMethod.Pin
        _state.update { it.copy(ask = ProtectionAsk(method, !chooses, UnlockMethod.Passphrase in it.on, unasked, other = (it.on - UnlockMethod.Passphrase).firstOrNull()), problem = null) }
    }

    fun choose(secret: Secret, again: Secret) {
        val method = _state.value.ask?.method
        val problem = when {
            secret.isEmpty() -> Problem.MissingFields
            !secret.contentEquals(again) -> if (method == UnlockMethod.Pin) Problem.PinsDiffer else Problem.PassphrasesDiffer
            method == UnlockMethod.Pin && !secret.withBytes(::pinAcceptable) -> Problem.WeakPin
            else -> null
        }
        again.close()
        fresh?.close()
        fresh = secret.takeIf { problem == null && method != null }
        if (fresh == null) secret.close()
        ask { it.copy(confirming = problem == null, problem = problem) }
    }

    /** Turns the method on: [secret] is the current passphrase, or the PIN where that confirms; null where the system asks instead. */
    fun confirm(secret: Secret?) {
        val ask = _state.value.ask?.takeIf { it.confirming && it.work == Work.Idle }
        val current = ask?.other?.takeIf { !ask.byPassphrase } ?: UnlockMethod.Passphrase
        val unlock = unlockBy(current, secret)
        val new = ask?.let { unlockBy(it.method, fresh) }
        val open = about
        if (ask == null || new == null || open == null) {
            unlock?.close()
            return
        }
        if (unlock == null) return ask { it.copy(problem = Problem.MissingFields) }
        ask { it.copy(work = Work.Running, problem = null) }
        scope.launch {
            try {
                vault.add(open, unlock, new)
                new.close()
                if (fresh === secretOf(new)) fresh = null
                read()
                _state.update { it.copy(ask = null) }
            } catch (f: VaultFailure) {
                val asked = _state.value.ask
                if (asked == null) new.close()
                val weak = f == VaultFailure.WeakPassphrase || f == VaultFailure.WeakPin
                val lost = f == VaultFailure.KeyLost || f == VaultFailure.Unreadable
                // A passphrase that no longer opens is replaced on the word of what still does.
                val next = (_state.value.on - UnlockMethod.Passphrase).let { it.getOrNull(it.indexOf(current) + 1) }.takeIf { lost && asked?.method == UnlockMethod.Passphrase }
                val problem = when {
                    lost && current == UnlockMethod.Passphrase -> Problem.PassphraseLost
                    // The screen counts it down.
                    f is VaultFailure.Wait -> null
                    else -> vaultProblem(f)
                }
                val opensAt = vault.limits().pinOpensAtMs
                _state.update { it.copy(pinOpensAtMs = opensAt) }
                ask { it.copy(work = Work.Idle, confirming = !weak, problem = problem, byPassphrase = f == VaultFailure.PassphraseOpens || it.byPassphrase && next == null, other = next ?: it.other) }
            }
        }
    }

    /** The user, or the lock, ends the change; a running one still finishes. */
    fun cancel() {
        looking?.cancel()
        val running = _state.value.ask?.work == Work.Running
        if (!running) {
            fresh?.close()
            fresh = null
        }
        _state.update { it.copy(ask = null) }
    }

    fun turnOff(method: UnlockMethod) = write { vault.remove(it, method) }

    fun setEraseAfter(tries: Int?) = write { vault.setEraseAfter(it, tries) }

    private fun write(change: suspend (VaultId) -> Unit) {
        val open = about ?: return
        scope.launch {
            val problem = try {
                change(open)
                null
            } catch (f: VaultFailure) {
                vaultProblem(f)
            }
            read()
            _state.update { it.copy(problem = problem) }
        }
    }

    private fun secretOf(unlock: Unlock) = (unlock as? Unlock.WithPassphrase)?.passphrase ?: (unlock as? Unlock.WithPin)?.pin

    private inline fun ask(change: (ProtectionAsk) -> ProtectionAsk) = _state.update { it.copy(ask = it.ask?.let(change)) }
}
