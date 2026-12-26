package com.getqxchat.ui.state

import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.SharedItem
import com.getqxchat.ui.core.SharedKind

/** The shared media of the open chat: one tab at a time, read from this device's messages. */
data class SharedMediaSheet(
    val contact: ContactId,
    val kind: SharedKind = SharedKind.Media,
    val items: List<SharedItem> = emptyList(),
    /** Asks for the older page; null when [items] reach the oldest. */
    val next: MessageId? = null,
    /** False until the first page of [kind] is read: nothing says "empty" before. */
    val loaded: Boolean = false,
    /** What each file shows now, as in the chat. */
    val shown: Map<MessageId, AttachmentShown> = emptyMap(),
)
