package com.getqxchat.ui

import com.getqxchat.ui.core.CallEvent
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.CallPhase
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreEvents
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Notification
import com.getqxchat.ui.core.NotificationContent
import com.getqxchat.ui.state.deliverEvents
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The feed loop and the call loop take the core's events through one
 * function: a device-list change taken while a call runs reads the list
 * again, as one taken by the feed loop does (it used to be dropped).
 */
class EventDeliveryTest {
    @Test
    fun aDeviceListChangeIsKeptWhicheverLoopTakesIt() = runBlocking {
        var reads = 0
        val calls = mutableListOf<CallEvent>()
        val notified = mutableListOf<Notification>()
        val phase = CallEvent.Phase(CallId("call"), CallPhase.Active)
        val note = Notification(ContactId("bob"), MessageId("m"), 1, NotificationContent.NewMessage)
        val shown = ContactId("ana")
        deliverEvents(CoreEvents(devicesChanged = true, calls = listOf(phase), notifications = listOf(note)), shown, notified::add, calls::add) { reads++ }
        assertEquals(1, reads)
        assertEquals(listOf<CallEvent>(phase), calls)
        assertEquals(listOf(note), notified)
        // Nothing changed: the list is not read again; the open chat is not notified.
        deliverEvents(CoreEvents(notifications = listOf(note.copy(contact = shown))), shown, notified::add, calls::add) { reads++ }
        assertEquals(1, reads)
        assertEquals(1, notified.size)
    }
}
