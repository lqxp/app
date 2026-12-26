package com.getqxchat.desktop

import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The desktop keys drive the shared state holder as the buttons do. */
class ShortcutsTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    @After
    fun stop() = scope.cancel()

    private val model = AppModel(OpenVault(), { SampleCore() }, scope)
    private val keys = Shortcuts(model)

    private fun press(key: Key, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) =
        keys.handle(key, ctrl = ctrl, shift = shift, alt = alt)

    private fun chats(until: (Phase.Chats) -> Boolean = { true }): Phase.Chats = runBlocking {
        withTimeout(10.seconds) { model.state.first { it is Phase.Chats && until(it) } as Phase.Chats }
    }

    private fun signIn(): Phase.Chats {
        runBlocking { withTimeout(10.seconds) { model.state.first { it is Phase.Locked } } }
        model.unlock(Secret.of("passphrase"))
        return chats()
    }

    @Test
    fun keysDoNothingBeforeTheChats() {
        runBlocking { withTimeout(10.seconds) { model.state.first { it is Phase.Locked } } }
        assertFalse(press(Key.N, ctrl = true))
        assertFalse(press(Key.Escape))
    }

    @Test
    fun ctrlKAsksForTheSearch() {
        signIn()
        assertTrue(press(Key.K, ctrl = true))
        assertTrue(model.searchAsked.value)
    }

    @Test
    fun altArrowsWalkTheListAndWrap() {
        signIn()
        assertTrue(press(Key.DirectionDown, alt = true))
        assertEquals(alice.id, chats { it.open != null }.open?.contact?.id)
        press(Key.DirectionUp, alt = true)
        assertEquals(frank.id, chats { it.open?.contact == frank }.open?.contact?.id)
        press(Key.DirectionDown, alt = true)
        assertEquals(alice.id, chats { it.open?.contact == alice }.open?.contact?.id)
    }

    @Test
    fun escapeClosesTheTopLayerFirst() {
        signIn()
        model.openConversation(bob.id)
        chats { it.open != null }
        press(Key.Comma, ctrl = true)
        chats { it.settings != null }
        press(Key.Slash, ctrl = true)
        assertTrue(keys.helpOpen)
        press(Key.Escape)
        assertFalse(keys.helpOpen)
        press(Key.Escape)
        val noSettings = chats { it.settings == null }
        assertEquals(bob, noSettings.open?.contact)
        press(Key.Escape)
        assertNull(chats { it.open == null }.open)
        assertFalse(press(Key.Escape))
    }

    @Test
    fun callKeysFollowTheCallStage() {
        signIn()
        model.openConversation(bob.id)
        chats { it.open != null }
        press(Key.U, ctrl = true, shift = true)
        val preJoin = chats { it.call != null }.call!!
        assertEquals(CallKind.Video, preJoin.kind)
        assertEquals(CallStage.PreJoin, preJoin.stage)
        // Mute only applies to a call that runs.
        assertFalse(press(Key.M, ctrl = true, shift = true))
        model.placeCall()
        val micBefore = chats { it.call?.stage == CallStage.Outgoing }.call!!.micOn
        press(Key.M, ctrl = true, shift = true)
        chats { it.call?.micOn == !micBefore }
        press(Key.H, ctrl = true, shift = true)
        chats { it.call?.stage == CallStage.Ended }
        press(Key.Escape)
        assertNull(chats { it.call == null }.call)
    }

    @Test
    fun inviteOpensAndEscapeClosesIt() {
        signIn()
        press(Key.N, ctrl = true)
        chats { it.invite != null }
        press(Key.Escape)
        chats { it.invite == null }
    }
}
