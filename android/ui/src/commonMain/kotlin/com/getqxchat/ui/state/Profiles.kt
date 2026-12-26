package com.getqxchat.ui.state

import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.screens.BadgeKind

/** What a chat row shows under the name: the last message, its time, and what is new. */
data class ChatPreview(
    val text: String?,
    val fromMe: Boolean,
    val atMs: Long,
    /** Messages received since the chat was last opened on this device. */
    val unread: Int = 0,
    val mention: Boolean = false,
    val draft: String? = null,
    val muted: Boolean = false,
    val group: Boolean = false,
    /** Who wrote it, in a group. */
    val sender: String? = null,
    /** What it is when it has no text of its own. */
    val kind: com.getqxchat.ui.core.MessageKind = com.getqxchat.ui.core.MessageKind.Text,
)

fun Message.preview(unread: Int, group: Boolean = false, sender: String? = null) =
    ChatPreview(text, fromMe, sentAtMs, unread, group = group, sender = sender, kind = kind)

/** The chat list filters; archived chats sit in the overflow menu. */
enum class ChatFilter { All, Unread, Groups }

/** What a contact shared, laid over a card (no groups in common: member keys are per group, nothing links them). */
fun ContactProfile.with(shared: com.getqxchat.ui.core.SharedProfile) = copy(
    pronouns = shared.pronouns, about = shared.bio, links = shared.links, accent = shared.accent,
    status = shared.status?.text, statusKind = shared.status?.kind, banner = shared.banner,
)

/** A contact's profile card. What the core cannot tell yet stays null or empty, and the card leaves it out. */
data class ContactProfile(
    val contact: Contact,
    /** The user's own name for this contact; it wins everywhere the contact is named. */
    val localName: String? = null,
    /** A note that stays on this device, never sent. */
    val note: String = "",
    /** The public @username, when the contact has claimed one (opt-in). */
    val username: String? = null,
    val pronouns: String? = null,
    val status: String? = null,
    val about: String? = null,
    val badges: List<BadgeKind> = emptyList(),
    /** Year only. */
    val memberSince: Int? = null,
    val groupsInCommon: List<String> = emptyList(),
    val links: List<String> = emptyList(),
    /** The colour the contact picked for their card; the banner fades from it. */
    val accent: Int? = null,
    /** Which manual status the contact set; [status] is its text. */
    val statusKind: com.getqxchat.ui.core.StatusKind? = null,
    /** The contact's banner, a decrypted WebP, once fetched. */
    val banner: ByteArray? = null,
    val mediaCount: Int = 0,
    val fileCount: Int = 0,
    /** Another contact or member of the open chat has the same display name. */
    val sameName: Boolean = false,
    /** What this chat's notifications show; null for a group or before it is read. */
    val notifyDetail: com.getqxchat.ui.core.NotifyDetail? = null,
    /** The Maximum profile: notifications say "New message" only, whatever [notifyDetail] says. */
    val notifyLocked: Boolean = false,
) {
    val shownName: String get() = localName ?: contact.displayName
}

/**
 * Where profiles come from.
 */
fun interface ProfileSource {
    suspend fun profile(contact: Contact, all: List<Contact>): ContactProfile

    object FromContacts : ProfileSource {
        override suspend fun profile(contact: Contact, all: List<Contact>) =
            ContactProfile(contact, sameName = all.count { it.displayName == contact.displayName } > 1)
    }
}

private const val SUFFIX_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"

/**
 * Three letters told apart from the contact's id, shown after a display
 * name that someone else in view also has ("Alice ·k7q"). The id is stable
 * for the contact, so the suffix is too.
 */
fun keySuffix(id: ContactId): String {
    var h = 0x811C9DC5.toInt()
    for (b in id.raw.encodeToByteArray()) h = (h xor b.toInt()) * 0x01000193
    return (0 until 3).map { SUFFIX_ALPHABET[(h ushr (it * 5)) and 31] }.joinToString("")
}
