package com.getqxchat.ui.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Write to [contact] although its key changed since it was verified? */
class KeyQuestion(val contact: ContactId) {
    internal val answered = CompletableDeferred<Boolean>()

    fun answer(yes: Boolean) {
        answered.complete(yes)
    }
}

/**
 * Every call to the core goes through [asking], so that no way of sending
 * can forget the question. A yes confirms the key the core named, for its
 * contact only, and the call goes again: another held contact, or a key
 * that changed meanwhile, asks again.
 */
class KeyQuestions(private val confirm: suspend (ContactId, String) -> Unit) {
    private val _open = MutableStateFlow<KeyQuestion?>(null)
    val open: StateFlow<KeyQuestion?> = _open.asStateFlow()
    private val one = Mutex()

    suspend fun <T> asking(call: suspend () -> T): T = try {
        call()
    } catch (_: CoreFailure.KeyUnconfirmed) {
        // One question at a time; the answer to the one before may already cover this call.
        one.withLock { askUntilSent(call) }
    }

    private suspend fun <T> askUntilSent(call: suspend () -> T): T {
        while (true) {
            val held = try {
                return call()
            } catch (f: CoreFailure.KeyUnconfirmed) {
                f
            }
            if (!ask(held.contact)) throw held
            try {
                confirm(held.contact, held.key)
            } catch (_: CoreFailure.Conflict) {
                // Changed again: the next refusal names the new key.
            }
        }
    }

    private suspend fun ask(contact: ContactId): Boolean {
        val question = KeyQuestion(contact)
        _open.value = question
        return try {
            question.answered.await()
        } finally {
            _open.value = null
        }
    }

    /** The core closes: nobody can answer, so nothing leaves. */
    fun refuse() {
        _open.value?.answer(false)
    }
}
