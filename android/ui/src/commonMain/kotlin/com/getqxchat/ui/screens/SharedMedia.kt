@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.SharedItem
import com.getqxchat.ui.core.SharedKind
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.sharedMedia
import com.getqxchat.ui.state.SharedMediaSheet
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

class SharedMediaActions(
    val show: (SharedKind) -> Unit,
    /** The older page of the open tab. */
    val older: () -> Unit,
    /** Downloads a file not on this device yet, as a tap in the chat does. */
    val fetch: (MessageId) -> Unit,
    /** Closes the sheet and shows the message in the chat. */
    val showInChat: (MessageId) -> Unit,
    val close: () -> Unit,
)

object SharedMediaTags {
    const val Sheet = "shared-media"
    const val Empty = "shared-media-empty"
    const val Older = "shared-media-older"
    fun tab(kind: SharedKind) = "shared-media-tab-${kind.name}"
    fun item(id: MessageId) = "shared-media-item-${id.raw}"
    fun jump(id: MessageId) = "shared-media-jump-${id.raw}"
}

/**
 * The shared media of the open chat: photos and videos, files,
 * links and voice messages, each in its tab, newest first. The core lists
 * them from the messages kept on this device. A link is text: nothing
 * opens it, a tap goes to its message.
 */
@Composable
fun SharedMediaBottomSheet(sheet: SharedMediaSheet, names: (SharedItem) -> String, actions: SharedMediaActions) {
    QxSheet(actions.close, Modifier.testTag(SharedMediaTags.Sheet)) { SharedMediaContent(sheet, names, actions) }
}

private fun icon(kind: SharedKind) = when (kind) {
    SharedKind.Media -> QxIcons.Image
    SharedKind.Files -> QxIcons.File
    SharedKind.Links -> QxIcons.Link
    SharedKind.Voice -> QxIcons.Mic
}

/** What the sheet holds; [names] gives the author of an item as the chat names them. */
@Composable
fun SharedMediaContent(sheet: SharedMediaSheet, names: (SharedItem) -> String, actions: SharedMediaActions) {
    val s = LocalStrings.current
    val t = s.sharedMedia
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(horizontal = SpaceTokens.Large).padding(bottom = SpaceTokens.XLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
    ) {
        Text(t.title, style = MaterialTheme.typography.headlineSmallEmphasized)
        // One row of tabs, as the web has: it scrolls when a language needs more than the phone is wide.
        PrimaryScrollableTabRow(selectedTabIndex = SharedKind.entries.indexOf(sheet.kind), edgePadding = 0.dp, containerColor = Color.Transparent) {
            for (kind in SharedKind.entries) {
                Tab(
                    selected = sheet.kind == kind, onClick = { actions.show(kind) },
                    text = { FitText(t.tab(kind)) }, modifier = Modifier.testTag(SharedMediaTags.tab(kind)),
                )
            }
        }
        if (!sheet.loaded) LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
        if (sheet.loaded && sheet.items.isEmpty()) {
            EmptyState(icon(sheet.kind), t.empty(sheet.kind), t.emptyBody, Modifier.testTag(SharedMediaTags.Empty))
        }
        if (sheet.kind == SharedKind.Links) {
            if (sheet.items.isNotEmpty()) Text(t.linksNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SegmentedGroup {
                for (item in sheet.items) for (link in item.links) row { shapes ->
                    LinkRow(
                        shapes, link, supporting = "${names(item)}, ${dateLabel(item.message.sentAtMs)}", icon = QxIcons.Link,
                        modifier = Modifier.testTag(SharedMediaTags.item(item.message.id)), onClick = { actions.showInChat(item.message.id) },
                    )
                }
            }
        } else {
            for (item in sheet.items) {
                val m = item.message
                val a = m.kind as? MessageKind.Attachment ?: continue
                Column(Modifier.fillMaxWidth().testTag(SharedMediaTags.item(m.id))) {
                    AttachmentBody(s, m.id, a, sheet.shown[m.id]) { actions.fetch(m.id) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${names(item)}, ${dateLabel(m.sentAtMs)}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { actions.showInChat(m.id) }, modifier = Modifier.testTag(SharedMediaTags.jump(m.id))) {
                            Icon(QxIcons.Chat, contentDescription = t.showInChat)
                        }
                    }
                }
            }
        }
        if (sheet.next != null) {
            FilledTonalButton(onClick = actions.older, modifier = Modifier.align(Alignment.CenterHorizontally).testTag(SharedMediaTags.Older)) { Text(t.older) }
        }
    }
}
