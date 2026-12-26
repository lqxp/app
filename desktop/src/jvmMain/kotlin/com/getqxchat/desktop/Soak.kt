package com.getqxchat.desktop

import androidx.compose.runtime.mutableStateListOf
import com.getqxchat.core.QxpClient
import com.getqxchat.core.QxpException
import java.security.SecureRandom
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

/**
 * Long idle-and-chat run against a local server: two accounts in this process exchange a
 * message every [intervalMs] and keep their feeds open in between, as an open app does. The
 * received messages go to the screen and to a notification, so the UI, the core and the bus
 * all keep working for the whole run. Progress lines go to stdout for the soak script.
 */
class Soak(private val signedConfig: ByteArray, private val notifier: Notifier?, private val intervalMs: Long) {
    /** Last [SHOWN] messages, newest last. */
    val shown = mutableStateListOf<SampleMessage>()
    private var sentCount = 0
    private var receivedCount = 0
    private var syncErrors = 0L
    private var lastSyncError: String? = null

    suspend fun run() {
        val network = checkNotNull(soakNetwork) { "soak runs need qxp-ffi built with the direct transport (-PqxpFfiFeatures=direct)" }
        val alice = QxpClient.fromSignedConfig(signedConfig, null, network)
        val bob = QxpClient.fromSignedConfig(signedConfig, null, network)
        val tag = randomTag()
        println("soak step clients-open")
        alice.register("soak-a-$tag", "soak passphrase a $tag".encodeToByteArray(), "Alice")
        bob.register("soak-b-$tag", "soak passphrase b $tag".encodeToByteArray(), "Bob")
        println("soak step registered")
        alice.login("soak-a-$tag", "soak passphrase a $tag".encodeToByteArray())
        bob.login("soak-b-$tag", "soak passphrase b $tag".encodeToByteArray())
        println("soak step logged-in")
        // As the bindings test does: a first sync opens the feeds and fills the token stores.
        alice.sync(100u)
        bob.sync(100u)
        val bobContact = bob.acceptInvite(alice.createInvite())
        println("soak step invited")
        syncUntil(alice, bob) { alice.contacts().isNotEmpty() }
        val aliceContact = alice.contacts().first().id
        println("soak ready epoch-ms=${System.currentTimeMillis()}")

        while (true) {
            val text = "soak ${++sentCount} at ${LocalTime.now().format(DateTimeFormatter.ISO_LOCAL_TIME)}"
            val started = System.nanoTime()
            alice.sendText(aliceContact, text)
            syncUntil(bob, alice) { bob.messages(bobContact).any { !it.fromMe && it.text == text } }
            receivedCount++
            val latencyMs = (System.nanoTime() - started) / 1_000_000
            shown += SampleMessage(receivedCount, "Alice", false, text, LocalTime.now().withNano(0).toString())
            if (shown.size > SHOWN) shown.removeRange(0, shown.size - SHOWN)
            notifier?.show("QxChat", text, "Open")
            println(
                "soak msg n=$receivedCount latency-ms=$latencyMs sync-errors=$syncErrors " +
                    "notify-sent=${notifier?.sent?.get()} notify-failed=${notifier?.failures?.get()} last-sync-error=$lastSyncError",
            )
            // The feeds stay open while idle: one long sync per side, as the app does between events.
            val idleUntil = System.nanoTime() + intervalMs * 1_000_000
            while (System.nanoTime() < idleUntil) {
                for (c in listOf(alice, bob)) {
                    syncOnce(c, 5_000u)
                }
                delay(100)
            }
        }
    }

    /** Errors are retried until the deadline: a refused feed or a pending refill clears later. */
    private suspend fun syncUntil(first: QxpClient, second: QxpClient, done: suspend () -> Boolean) {
        withTimeout(DEADLINE_MS) {
            while (!done()) {
                for (c in listOf(first, second)) {
                    syncOnce(c, 150u)
                }
            }
        }
    }

    private suspend fun syncOnce(client: QxpClient, idleMs: ULong) {
        try {
            client.sync(idleMs)
        } catch (e: QxpException) {
            syncErrors++
            lastSyncError = e.toString().take(160)
        }
    }

    private fun randomTag(): String {
        val bytes = ByteArray(6).also(SecureRandom()::nextBytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val SHOWN = 200
        private const val DEADLINE_MS = 120_000L
    }
}
