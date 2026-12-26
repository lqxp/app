@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.talk
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.theme.LocalMessageStyle
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.isDark

/** Offered first on a long press, before the full picker. */
val QuickReactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

/** One thing to do with a message. */
internal class MenuAction(val icon: ImageVector, val text: String, val tag: String, val erases: Boolean = false, val run: () -> Unit)

/** Free corners at the outer ends, hollow ones where two parts meet. */
private fun joined(first: Boolean, last: Boolean) = RoundedCornerShape(
    topStart = if (first) Round else Hollow, bottomStart = if (first) Round else Hollow, topEnd = if (last) Round else Hollow, bottomEnd = if (last) Round else Hollow,
)

/** What can be done with one message: react, reply, and the rest two by two. */
@Composable
internal fun MessageMenuSheet(title: String, sheet: Sheet, react: ((String) -> Unit)?, reply: (() -> Unit)?, actions: List<MenuAction>, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val emoji = LocalEmojiRenderer.current
    var all by remember { mutableStateOf(false) }
    QxSheet(onDismiss, Modifier.testTag(Tags.MessageMenu), colour = sheet.colour, width = MenuWidth) {
        Column(
            // Once every emoji is asked for they have the sheet, down to its foot.
            Modifier.then(if (all) Modifier else Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())).padding(horizontal = 12.dp).padding(bottom = if (all) 0.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, Modifier.padding(horizontal = 8.dp).semantics { heading() }, style = familyType(15, 631), color = sheet.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (react != null) {
                Row(Modifier.fillMaxWidth().testTag(Tags.QuickReactions), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    val shown = QuickReactions.take(5)
                    shown.forEachIndexed { i, e ->
                        Box(
                            Modifier.weight(1f).clip(joined(i == 0, false)).background(sheet.hollow).clickable(role = Role.Button) { react(e) }.semantics { contentDescription = e }.height(56.dp),
                            contentAlignment = Alignment.Center,
                        ) { emoji.Draw(e, 28.dp, Modifier) }
                    }
                    Box(
                        Modifier.weight(1f).clip(joined(false, true)).background(if (all) sheet.ink else sheet.hollow).clickable(role = Role.Button) { all = !all }.height(56.dp),
                        contentAlignment = Alignment.Center,
                    ) { Icon(QxIcons.Add, s.talk.moreReactions, Modifier.size(24.dp), tint = if (all) sheet.colour else sheet.ink) }
                }
            }
            if (all) return@Column
            reply?.let {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(sheet.ink).clickable(role = Role.Button, onClick = it).testTag(Tags.ReplyAction).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(QxIcons.Reply, null, Modifier.size(24.dp), tint = sheet.colour)
                    Text(s.chat.reply, style = familyType(17, 700), color = sheet.colour)
                }
            }
            // With a large text one to a line, so no word is cut.
            val columns = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
            val rows = actions.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEachIndexed { y, row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEachIndexed { x, a ->
                            val top = y == 0
                            val bottom = y == rows.lastIndex
                            val shape = RoundedCornerShape(
                                topStart = if (top && x == 0) Round else Hollow, topEnd = if (top && x == row.lastIndex) Round else Hollow,
                                bottomStart = if (bottom && x == 0) Round else Hollow, bottomEnd = if (bottom && x == row.lastIndex) Round else Hollow,
                            )
                            val ink = if (a.erases) redOn(sheet) else sheet.ink
                            Row(
                                Modifier.weight(1f).fillMaxHeight().clip(shape).background(sheet.hollow).clickable(role = Role.Button, onClick = a.run).testTag(a.tag)
                                    .heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(a.icon, null, Modifier.size(22.dp), tint = ink)
                                Text(a.text, style = familyType(15, 631, 1.2f), color = ink)
                            }
                        }
                    }
                }
            }
        }
        if (all && react != null) EmojiPicker(react, Modifier.navigationBarsPadding(), sheet)
    }
}

/** Red words on the hollow of a coloured [sheet], if they read there; the sign says it either way. */
@Composable
internal fun redOn(sheet: Sheet): Color {
    val dark = MaterialTheme.isDark
    return remember(sheet, dark) {
        val red = if (dark) Color(0xffffb4ab) else Color(0xff8c1d18)
        if (com.getqxchat.ui.theme.mcu.contrastRatio(red.toArgbInt(), sheet.hollow.toArgbInt()) >= 4.5) red else sheet.ink
    }
}

private fun Color.toArgbInt() = (0xff shl 24) or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

/** Asks before a message goes: for all where we may, else on this device, and says where it stays. */
@Composable
internal fun DeleteMessageSheet(peer: String, group: Boolean, sheet: Sheet, forAll: (() -> Unit)?, here: (() -> Unit)?, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val t = s.talk
    QxSheet(onDismiss, Modifier.testTag(Tags.DeleteAsk), colour = sheet.colour) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (forAll != null) (if (group) t.askGroup else t.askContact(peer)) else if (group) t.staysWithGroup else t.staysWith(peer),
                Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp), style = familyType(17, 550, 1.35f), color = sheet.ink,
            )
            if (forAll != null) {
                SheetButton(if (group) t.deleteForGroup else t.deleteForAll, sheet, QxIcons.Delete, modifier = Modifier.testTag(Tags.DeleteMessage), onClick = forAll)
                here?.let { SheetButton(t.deleteHere, sheet, full = false, modifier = Modifier.testTag(ActsTags.deleteForMe), onClick = it) }
            } else {
                here?.let { SheetButton(t.deleteHereOnly, sheet, QxIcons.Delete, modifier = Modifier.testTag(ActsTags.deleteForMe), onClick = it) }
            }
            SheetButton(s.chatList.cancel, sheet, full = false, onClick = onDismiss)
        }
    }
}

/** What a message said before each edit, the newest first; the last one is what was first sent. */
@Composable
fun EditHistorySheet(texts: List<String>, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val sheet = sheetHere()
    QxSheet(onDismiss, Modifier.testTag(Tags.EditHistory), colour = sheet.colour) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.groups.history, Modifier.padding(horizontal = 8.dp).semantics { heading() }, style = familyType(24, 700, 1.2f), color = sheet.ink)
            texts.asReversed().forEachIndexed { i, text ->
                Column(Modifier.clip(RoundedCornerShape(Round)).background(sheet.hollow).padding(horizontal = 16.dp, vertical = 11.dp)) {
                    Text(text, style = LocalMessageStyle.current, color = sheet.ink)
                    if (i == texts.lastIndex) Text(s.talk.original, style = familyType(12, 550, 1.65f), color = sheet.quiet)
                }
            }
        }
    }
}
