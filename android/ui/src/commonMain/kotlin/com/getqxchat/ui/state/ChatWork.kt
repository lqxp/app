package com.getqxchat.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.screens.messageactions.UndoableDelete

/** A poll being written. */
class PollDraft(question: String = "", options: List<String> = listOf("", ""), multi: Boolean = false) {
    var question by mutableStateOf(question)
    val options = options.toMutableStateList()
    var multi by mutableStateOf(multi)
}

enum class UnsentKind { Voice, Image, File }

/** A voice note, picture or file the core refused, waiting to be sent again; [name] of a file only. */
class Unsent(val kind: UnsentKind, val name: String?, val send: suspend () -> Unit)

/**
 * What the person has under way in one chat: it waits there while another
 * chat is open. The model keeps one per chat, in memory only (never in the
 * saved instance state, which the system may write to disk in the clear),
 * and drops them at lock and logout.
 */
class ChatWork(deleteForMe: (MessageId) -> Unit = {}) {
    var text by mutableStateOf("")
    /** The message [text] answers. */
    var replyTo by mutableStateOf<Message?>(null)
    /** Our message being edited, with its new text. */
    var editing by mutableStateOf<Message?>(null)
    var editText by mutableStateOf("")
    /** The poll composer, while open. */
    var poll by mutableStateOf<PollDraft?>(null)
    /** The poll its composer was closed on. */
    var pollKept by mutableStateOf<PollDraft?>(null)
    /** What was refused here and can be sent again. */
    val unsent = mutableStateListOf<Unsent>()
    /** For a group: who was invited from here and has not taken it yet. The core does not say whom a link was for. */
    val invited = mutableSetOf<ContactId>()
    /** Text typed in each thread. */
    val threads = mutableStateMapOf<MessageId, String>()
    /** A delete for me waits for its undo snackbar; the message is hidden meanwhile. */
    val undo = UndoableDelete(deleteForMe)

    /** Empties it in place: a screen still fading out may hold this object after a lock. */
    fun wipe() {
        text = ""
        replyTo = null
        editing = null
        editText = ""
        poll = null
        pollKept = null
        unsent.clear()
        threads.clear()
        invited.clear()
    }

    /** The new text [sent] of [edited] was refused: its editor opens again with it. */
    fun giveBackEdit(sent: String, edited: Message?) {
        if (editing != null || edited == null) return giveBack(sent, null)
        editing = edited
        editText = sent
    }

    /** [sent] was refused: it goes back in front of what was typed since. */
    fun giveBack(sent: String, answered: Message?) {
        if (text.isBlank()) {
            text = sent
            if (replyTo == null) replyTo = answered
        } else {
            text = "$sent\n$text"
        }
    }
}
