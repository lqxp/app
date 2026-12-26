package com.getqxchat.desktop

import com.getqxchat.ui.core.CALL_SOUND_SAMPLES
import com.getqxchat.ui.core.CallAudioDevice
import com.getqxchat.ui.core.CallSound
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.Phase
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** The call's sound as the state holder runs it: mic out while on, voices to the speaker, all closed at the end. */
class CallSoundTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    @After
    fun stop() = scope.cancel()

    /** The core's side: frames sent, voices to hand out, whether it ended. */
    private class Sound : CallSound {
        val sent = AtomicInteger()
        val ended = AtomicBoolean()
        val voices = Channel<Pair<Int, ShortArray>>(Channel.UNLIMITED)
        override fun send(pcm: ShortArray): Boolean {
            sent.incrementAndGet()
            return !ended.get()
        }
        override suspend fun receive() = voices.receiveCatching().getOrNull()
        override fun end() {
            ended.set(true)
            voices.close()
        }
    }

    /** A microphone that gives a frame every 20 ms, and a speaker that keeps what it played. */
    private class Device : CallAudioDevice {
        val played = ConcurrentLinkedQueue<ShortArray>()
        val closed = AtomicBoolean()
        override fun read(into: ShortArray): Boolean {
            Thread.sleep(20)
            into.fill(1_000)
            return !closed.get()
        }
        override fun play(pcm: ShortArray) { played += pcm }
        override fun close() = closed.set(true)
    }

    private val sound = Sound()
    private val device = Device()
    private val transports = ConcurrentLinkedQueue<Boolean>()
    private val core: Core = object : Core by SampleCore() {
        override suspend fun startCallSound(tor: Boolean, others: Int): CallSound = sound.also { transports += tor }
    }
    private val model = AppModel(OpenVault(), { core }, scope, openCallAudio = { device })

    private fun chats(until: (Phase.Chats) -> Boolean): Phase.Chats = runBlocking {
        withTimeout(10.seconds) { model.state.first { it is Phase.Chats && until(it) } as Phase.Chats }
    }

    private fun eventually(what: String, done: () -> Boolean) = runBlocking {
        withTimeout(10.seconds) { while (!done()) delay(20) }
        assertTrue(what, done())
    }

    @Test
    fun aCallSendsTheMicWhileOnPlaysTheVoicesAndClosesAtTheEnd() {
        runBlocking { withTimeout(10.seconds) { model.state.first { it is Phase.Locked } } }
        model.unlock(Secret.of("passphrase"))
        chats { true }
        model.openConversation(bob.id)
        chats { it.open != null }
        model.startCall(CallKind.Voice)
        chats { it.call != null }
        model.placeCall()
        chats { it.call?.stage == CallStage.Outgoing }

        eventually("the microphone goes out") { sound.sent.get() >= 3 }
        assertEquals(listOf(false), transports.toList())
        sound.voices.trySend(7 to ShortArray(CALL_SOUND_SAMPLES) { 500 })
        eventually("the voice plays") { device.played.any { it.size == CALL_SOUND_SAMPLES && it[0] == 500.toShort() } }

        // Muted: nothing goes out.
        model.toggleMic()
        chats { it.call?.micOn == false }
        Thread.sleep(100)
        val muted = sound.sent.get()
        Thread.sleep(200)
        assertEquals("a muted microphone sent frames", muted, sound.sent.get())
        model.toggleMic()
        eventually("the microphone is back") { sound.sent.get() > muted }

        model.hangUp()
        eventually("the sound and the device close") { sound.ended.get() && device.closed.get() }
    }
}
