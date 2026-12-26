package com.getqxchat.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/**
 * Keeps the app's state holder, and with it the core and its feed, for
 * the life of the process instead of one screen: on Android the
 * foreground service keeps the process, so swiping the task away no
 * longer stops delivery. The model is made on first use with [scope];
 * [close] ends both.
 */
class ModelHolder<O>(private val scope: CoroutineScope, private val create: (CoroutineScope) -> AppModel<O>) {
    private var current: AppModel<O>? = null

    val model: AppModel<O>
        get() = current ?: create(scope).also { current = it }

    /** Stops the core and every loop of the model. */
    fun close() {
        current?.close()
        current = null
        scope.cancel()
    }
}
