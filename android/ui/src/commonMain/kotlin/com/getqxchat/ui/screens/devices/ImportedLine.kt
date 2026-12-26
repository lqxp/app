package com.getqxchat.ui.screens.devices

import com.getqxchat.ui.screens.FeedLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ImportedHistory
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.linkedDevices
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

// D02 in a chat: the messages this device copied from another of the
// account's devices when it was linked sit among the others, in feed
// order; one line after the newest says where they came from. They expire
// and take deletions like any other message, so the line follows what is
// still kept.

const val ImportedLineTag = "imported-line"

/**
 * Index of the message the line goes before: the first one sent after the
 * newest imported one, or [messages]`.size` when none came later; null
 * when nothing imported is kept.
 */
fun importedLineAt(messages: List<Message>, imported: ImportedHistory?): Int? {
    if (imported == null || imported.count == 0 || messages.isEmpty()) return null
    val at = messages.indexOfFirst { it.sentAtMs > imported.untilMs }
    return if (at < 0) messages.size else at
}

/** "Messages above copied from Pixel phone", a line of the feed. */
@Composable
fun ImportedLine(imported: ImportedHistory) {
    val d = LocalStrings.current.linkedDevices
    FeedLine(QxIcons.Devices, if (imported.source.isEmpty()) d.importedUnnamed else d.imported(imported.source), Modifier.testTag(ImportedLineTag))
}
