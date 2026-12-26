package com.getqxchat.ui

import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Notification
import com.getqxchat.ui.core.NotificationContent
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.shown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A notification shows a name or a text only when the core put one in it. */
class NotificationsTest {
    private fun n(content: NotificationContent, unread: Int = 2) = Notification(ContactId("c"), MessageId("m"), unread, content)

    @Test
    fun theDefaultShowsNeitherNameNorText() {
        val (title, body) = n(NotificationContent.NewMessage).shown(English.account)
        assertEquals("New message", title)
        assertEquals("2 new messages", body)
        for (lang in listOf("fr", "es", "ru", "pl")) {
            val shown = n(NotificationContent.NewMessage, 5).shown(Strings.forLanguage(lang).account)
            assertFalse(lang, shown.toList().any { it.contains("Bob") })
        }
    }

    @Test
    fun aNameOrATextOnlyWhenAllowed() {
        assertEquals("Bob" to "1 new message", n(NotificationContent.Sender("Bob"), 1).shown(English.account))
        assertEquals("Bob" to "on y va", n(NotificationContent.SenderAndText("Bob", "on y va")).shown(English.account))
    }
}
