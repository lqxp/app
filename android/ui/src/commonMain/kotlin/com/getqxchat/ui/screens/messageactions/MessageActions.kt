package com.getqxchat.ui.screens.messageactions

import com.getqxchat.ui.theme.QxIcons
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Lost
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Tick

object ActsTags {
    const val forward = "act-forward"
    const val pin = "act-pin"
    const val save = "act-save"
    const val tryNow = "act-try-now"
    const val deleteForMe = "act-delete-for-me"
    const val undo = "act-undo"
    const val snackbar = "act-snackbar"
    const val pinnedBar = "pinned-bar"
    const val forwardSend = "forward-send"
    const val forwardMark = "forwarded-mark"
    const val notSent = "not-sent-yet"
    fun forwardRow(id: String) = "forward-row-$id"
}

/** How long the "Undo" snackbar stays: the core call waits until it closes. */
const val UNDO_MS = 5_000L

/** One of our own messages still sending cannot be deleted for me (the core refuses it). */
fun canDeleteLocal(m: Message): Boolean =
    m.lost == Lost.Message || m.lost == Lost.MaybeMessage || m.lost == Lost.Unknown || !(m.fromMe && (m.tick == Tick.Sending || (m.tick == null && m.delivery == Delivery.Sending)))

/**
 * Delete for me cannot be undone in the core, so the call waits for the end of the
 * snackbar: [flush] commits [pending] once, [undo] drops it, a new [start] closes the previous one.
 */
class UndoableDelete(private val commit: (MessageId) -> Unit) {
    var pending by mutableStateOf<MessageId?>(null)
        private set

    fun start(id: MessageId) {
        flush()
        pending = id
    }

    fun undo() {
        pending = null
    }

    fun flush() {
        val id = pending ?: return
        pending = null
        commit(id)
    }
}

/** "Forwarded" above a forwarded message; it never says from whom or where. */
@Composable
fun ForwardedMark(modifier: Modifier = Modifier) {
    val quiet = com.getqxchat.ui.screens.sheetHere().quiet
    Row(modifier.testTag(ActsTags.forwardMark), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(QxIcons.Forward, null, Modifier.size(17.dp), tint = quiet)
        Text(LocalStrings.current.acts.forwarded, style = com.getqxchat.ui.screens.familyType(13, 631), color = quiet)
    }
}
