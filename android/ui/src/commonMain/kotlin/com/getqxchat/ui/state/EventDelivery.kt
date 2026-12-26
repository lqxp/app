package com.getqxchat.ui.state

import com.getqxchat.ui.core.Alarm
import com.getqxchat.ui.core.CallEvent
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreEvents
import com.getqxchat.ui.core.Notification

/**
 * What both loops do with the core's events, the feed loop and the call
 * loop alike (each takes them while it runs): notifies, except about the
 * chat on screen ([showing]); follows calls; reads the device list again
 * when it changed. Returns the alarms for the caller to show.
 */
suspend fun deliverEvents(
    events: CoreEvents,
    showing: ContactId?,
    notify: (Notification) -> Unit,
    onCall: (CallEvent) -> Unit,
    refreshDevices: suspend () -> Unit,
): List<Alarm> {
    events.notifications.filter { it.contact != showing }.forEach(notify)
    events.calls.forEach(onCall)
    // Another device's add or revocation reaches this one through the household.
    if (events.devicesChanged) refreshDevices()
    return events.alarms
}
