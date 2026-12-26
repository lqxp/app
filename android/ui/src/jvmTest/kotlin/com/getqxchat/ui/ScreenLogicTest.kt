package com.getqxchat.ui

import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.group
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.screens.initials
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.CallTransport
import com.getqxchat.ui.state.callDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLogicTest {
    @Test
    fun callsAreDirectByDefaultAndTheTransportIsFixedOnceStarted() {
        val pre = CallState(ContactId("b"), "Bob", CallKind.Voice, CallStage.PreJoin)
        assertEquals(CallTransport.Direct, pre.transport)
        assertTrue(pre.serverSeesAddress)
        val tor = pre.withTransport(CallTransport.Tor)
        assertFalse(tor.serverSeesAddress)
        assertEquals(CallTransport.Tor, tor.copy(stage = CallStage.Active).withTransport(CallTransport.Direct).transport)
        assertFalse(pre.cameraOn)
        assertTrue(CallState(ContactId("b"), "Bob", CallKind.Video, CallStage.PreJoin).cameraOn)
        val ended = pre.copy(stage = CallStage.Active).hangUp()
        assertEquals(CallStage.Ended, ended.stage)
        assertFalse(ended.micOn)
    }

    @Test
    fun withTorOffACallCannotBeSwitchedToTor() {
        val pre = CallState(ContactId("b"), "Bob", CallKind.Voice, CallStage.PreJoin, torAvailable = false)
        assertEquals(CallTransport.Direct, pre.withTransport(CallTransport.Tor).transport)
        assertEquals(CallTransport.Direct, pre.copy(stage = CallStage.Incoming).withTransport(CallTransport.Tor).transport)
    }

    @Test
    fun durations() {
        assertEquals("0:09", callDuration(9))
        assertEquals("1:00", callDuration(60))
        assertEquals("1:01:05", callDuration(3665))
    }

    @Test
    fun initialsOfNames() {
        assertEquals("AL", initials("Alice"))
        assertEquals("ÉM", initials(" élise Morel "))
        assertEquals("?", initials("  "))
    }

    @Test
    fun everyAlarmHasWordsInEveryLanguage() {
        for (lang in listOf(English, French, Spanish, Russian, Polish)) {
            for (kind in AlarmKind.entries) assertTrue("$kind", lang.chat.alarm(kind.group).isNotBlank())
        }
    }
}
