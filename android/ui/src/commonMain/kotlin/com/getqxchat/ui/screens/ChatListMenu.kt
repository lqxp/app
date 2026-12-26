package com.getqxchat.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ChatFlags
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.theme.isDark

/** What a chat row's menu offers (a long press on the row). */
enum class ChatRowAction {
    Pin, Unpin, MarkUnread, MarkRead, Archive, Unarchive, Clear, Delete, Leave;

    /** Erases something: asked again in a sheet before it runs. */
    val asks: Boolean get() = this == Clear || this == Delete || this == Leave
}

/** The menu of a row, top to bottom: what is set can be undone; a group is left, a contact's chat deleted. */
fun chatRowActions(group: Boolean, flags: ChatFlags, unread: Boolean): List<ChatRowAction> = listOf(
    if (flags.pinned) ChatRowAction.Unpin else ChatRowAction.Pin,
    if (unread || flags.markedUnread) ChatRowAction.MarkRead else ChatRowAction.MarkUnread,
    if (flags.archived) ChatRowAction.Unarchive else ChatRowAction.Archive,
    ChatRowAction.Clear,
    if (group) ChatRowAction.Leave else ChatRowAction.Delete,
)

/** The chats in the order the list shows them: pinned first, then the newest. */
fun <T> chatOrder(chats: List<T>, pinned: (T) -> Boolean, atMs: (T) -> Long?): List<T> =
    chats.sortedWith(compareByDescending<T> { pinned(it) }.thenByDescending { atMs(it) ?: Long.MIN_VALUE })

private fun iconOf(action: ChatRowAction) = when (action) {
    ChatRowAction.Pin, ChatRowAction.Unpin -> QxIcons.Keep
    ChatRowAction.MarkUnread -> QxIcons.MarkChatUnread
    ChatRowAction.MarkRead -> QxIcons.Check
    ChatRowAction.Archive, ChatRowAction.Unarchive -> QxIcons.Archive
    ChatRowAction.Clear, ChatRowAction.Delete -> QxIcons.Delete
    ChatRowAction.Leave -> QxIcons.Logout
}

@Composable
fun ChatRowMenuSheet(contact: Contact, flags: ChatFlags, unread: Boolean, run: (ChatRowAction) -> Unit, sheet: Sheet, onDismiss: () -> Unit) {
    QxSheet(onDismiss, Modifier.testTag(Tags.ChatRowMenu), colour = sheet.colour) { ChatRowMenuContent(contact, flags, unread, sheet, run) }
}

/** A sheet of the chat's colour: its name, then one line for each thing to do. */
@Composable
fun ChatRowMenuContent(contact: Contact, flags: ChatFlags, unread: Boolean, sheet: Sheet = chatSheet(contact.displayName, null, null, MaterialTheme.isDark), run: (ChatRowAction) -> Unit) {
    val t = LocalStrings.current.chatList
    Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = SpaceTokens.Small).padding(bottom = SpaceTokens.Medium)) {
        Text(contact.displayName, style = familyType(28, 700, 1.2f), color = sheet.ink, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = SpaceTokens.Small).semantics { heading() })
        for (action in chatRowActions(contact.group != null, flags, unread)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).clickable(role = Role.Button) { run(action) }.testTag(Tags.ChatRowAction + action.name)
                    .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = SpaceTokens.Small),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Large),
            ) {
                Icon(iconOf(action), null, Modifier.size(24.dp), tint = sheet.ink)
                Text(t.action(action), style = familyType(17, 631), color = sheet.ink)
            }
        }
    }
}

/** Asks before history is cleared, a chat deleted or a group left: says what goes and what stays. */
@Composable
fun ChatRowConfirmSheet(action: ChatRowAction, name: String, confirm: () -> Unit, sheet: Sheet, onDismiss: () -> Unit) {
    QxSheet(onDismiss, Modifier.testTag(Tags.ChatRowConfirm), colour = sheet.colour) { ChatRowConfirmContent(action, name, confirm, sheet, onDismiss) }
}

@Composable
fun ChatRowConfirmContent(action: ChatRowAction, name: String, confirm: () -> Unit, sheet: Sheet = chatSheet(name, null, null, MaterialTheme.isDark), cancel: () -> Unit) {
    val t = LocalStrings.current.chatList
    val (title, body) = when (action) {
        ChatRowAction.Delete -> t.deleteTitle(name) to t.deleteBody(name)
        ChatRowAction.Leave -> t.leaveTitle(name) to t.leaveBody
        else -> t.clearTitle(name) to t.clearBody(name)
    }
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small),
    ) {
        Text(title, style = familyType(28, 700, 1.2f), color = sheet.ink, modifier = Modifier.padding(horizontal = SpaceTokens.Small).semantics { heading() })
        Text(body, style = familyType(17, 467, 1.35f), color = sheet.quiet, modifier = Modifier.padding(horizontal = SpaceTokens.Small).padding(bottom = 12.dp))
        SheetButton(t.action(action), sheet, iconOf(action), modifier = Modifier.testTag(Tags.ChatRowConfirmYes), onClick = confirm)
        SheetButton(t.cancel, sheet, full = false, onClick = cancel)
    }
}
