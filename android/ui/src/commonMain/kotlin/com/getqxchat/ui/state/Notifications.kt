package com.getqxchat.ui.state

import com.getqxchat.ui.core.Notification
import com.getqxchat.ui.core.NotificationContent
import com.getqxchat.ui.i18n.AccountStrings

/**
 * Title and body of a system notification. The core has already cut the
 * content down to what the chat's setting allows (nothing by default), so
 * a name or a text appears here only when the user chose to show it.
 */
fun Notification.shown(s: AccountStrings): Pair<String, String> = when (val c = content) {
    NotificationContent.NewMessage -> s.newMessage to s.newMessages(unread)
    is NotificationContent.Sender -> c.name to s.newMessages(unread)
    is NotificationContent.SenderAndText -> c.name to c.text
}
