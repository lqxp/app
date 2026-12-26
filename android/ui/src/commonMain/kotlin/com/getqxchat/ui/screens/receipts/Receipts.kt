package com.getqxchat.ui.screens.receipts

import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.screens.sheetHere
import com.getqxchat.ui.screens.status
import com.getqxchat.ui.screens.statusLabel
import com.getqxchat.ui.screens.Face
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.screens.familyType
import com.getqxchat.ui.screens.alarmSheet
import com.getqxchat.ui.screens.Hollow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Lost
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageInfo
import com.getqxchat.ui.core.Tick
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.LinkRow
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.screens.SegmentedGroup
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.dateLabel
import com.getqxchat.ui.screens.timeOfDay
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

/** After this long still sending, a message says "Not sent yet". */
const val NOT_SENT_AFTER_MS = 60_000L

/** How long one of our messages has been waiting, once past [NOT_SENT_AFTER_MS]; null otherwise. */
fun notSentAgeMs(m: Message, nowMs: Long): Long? {
    val sending = m.tick == Tick.Sending || (m.tick == null && m.delivery == Delivery.Sending)
    if (!m.fromMe || !sending || m.lost != null) return null
    return (nowMs - m.sentAtMs).takeIf { it >= NOT_SENT_AFTER_MS }
}

private fun at(ms: Long) = "${dateLabel(ms)} ${timeOfDay(ms)}"

/** Sent, delivered and read times (arrival on this device); in a group, each member and how far it got there. */
@Composable
fun MessageInfoContent(
    info: MessageInfo?, names: (MemberId) -> String, onDismiss: () -> Unit,
    /** Shown while the core has not answered, and for a message we received. */
    message: Message? = null, author: String = "",
) {
    val s = LocalStrings.current
    val a = s.acts
    InfoSheet(onDismiss) { sheet ->
        if (info == null) {
            message ?: return@InfoSheet
            InfoRow(author, at(message.sentAtMs), QxIcons.Pending, sheet)
            message.status()?.let { InfoRow(statusLabel(s, it), null, QxIcons.Confirmed, sheet) }
            return@InfoSheet
        }
        InfoRow(a.sentAt, at(info.sentAtMs), QxIcons.Sent, sheet)
        if (info.recipients.none { it.member != null }) {
            val r = info.recipients.firstOrNull()
            InfoRow(a.deliveredAt, r?.deliveredAtMs?.let(::at) ?: a.notYet, QxIcons.Confirmed, sheet)
            InfoRow(a.readAt, r?.readAtMs?.let(::at) ?: a.notYet, QxIcons.Visibility, sheet)
        } else {
            Text(a.seenByHeader, Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }, style = familyType(14, 700), color = sheet.quiet)
            for (r in info.recipients.sortedByDescending { it.readAtMs ?: it.deliveredAtMs ?: 0 }) {
                val name = names(r.member ?: MemberId(""))
                val state = r.readAtMs?.let { "${a.readAt} ${at(it)}" } ?: r.deliveredAtMs?.let { "${a.deliveredAt} ${at(it)}" }
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Face(name, null, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(name, style = familyType(17, 700), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state?.let { Text(it, style = familyType(14, 550), color = sheet.quiet) }
                    }
                    if (r.read) Icon(QxIcons.Visibility, null, Modifier.size(22.dp), tint = sheet.ink) else Text(a.notYet, style = familyType(14, 550), color = sheet.quiet)
                }
            }
        }
        Text(a.arrivalNote, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = familyType(13, 550), color = sheet.quiet)
    }
}

@Composable
private fun InfoSheet(onDismiss: () -> Unit, content: @Composable (Sheet) -> Unit) {
    val sheet = sheetHere()
    QxSheet(onDismiss, Modifier.testTag(Tags.MessageInfo), colour = sheet.colour) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 16.dp)) {
            Text(LocalStrings.current.ui.messageInfo, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).semantics { heading() }, style = familyType(24, 700, 1.2f), color = sheet.ink)
            content(sheet)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?, icon: ImageVector, sheet: Sheet) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, Modifier.size(24.dp), tint = sheet.ink)
        Column {
            Text(label, style = familyType(17, 631), color = sheet.ink)
            value?.let { Text(it, style = familyType(14, 550), color = sheet.quiet) }
        }
    }
}

/** Under a message still sending after a minute: honest words and its age, never "failed"; a touch tries now. */
@Composable
fun NotSentLine(ageMs: Long, modifier: Modifier = Modifier, again: () -> Unit = {}) {
    Row(
        modifier.clip(RoundedCornerShape(Hollow)).clickable(onClickLabel = LocalStrings.current.acts.tryNow, role = Role.Button, onClick = again)
            .testTag(com.getqxchat.ui.screens.messageactions.ActsTags.notSent).heightIn(min = 48.dp).padding(end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(QxIcons.Sync, null, Modifier.size(22.dp))
        Text(LocalStrings.current.acts.notSentYet((ageMs / 60_000).toInt()), style = familyType(14, 631))
    }
}

/** Under a message the other person will never read, or not as shown here; [again] sends a file once more. */
@Composable
fun LostLine(lost: Lost, again: (() -> Unit)?, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val red = alarmSheet(MaterialTheme.isDark)
    Row(
        modifier.widthIn(max = 408.dp).semantics(mergeDescendants = true) {}.testTag(Tags.Lost).clip(RoundedCornerShape(Hollow)).background(red.colour).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(QxIcons.Error, null, Modifier.size(22.dp), tint = red.ink)
        Column(Modifier.weight(1f, fill = false)) {
            Text(s.acts.lost(lost), style = familyType(14, 631), color = red.ink)
            again?.let {
                Text(
                    s.sendAgain, Modifier.padding(top = 6.dp).clip(RoundedCornerShape(24.dp)).background(red.hollow).clickable(role = Role.Button, onClick = it).testTag(Tags.SendAgain)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    style = familyType(14, 631), color = red.ink,
                )
            }
        }
    }
}
