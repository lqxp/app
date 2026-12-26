package com.getqxchat.ui.screens.pin

import com.getqxchat.ui.screens.sheetHere
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.screens.placeholder
import com.getqxchat.ui.screens.familyType
import com.getqxchat.ui.screens.Hollow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

/** A chat keeps at most 10 pins; the bar never shows more. */
const val MAX_PINS_SHOWN = 10

/**
 * The bar at the top of a conversation: the newest pin first; a tap jumps to the shown pin and
 * the next tap moves on to the next one, round to the first.
 */
@Composable
internal fun PinnedBar(pins: List<Message>, onJump: (MessageId) -> Unit, modifier: Modifier = Modifier, sheet: Sheet = sheetHere()) {
    val shown = pins.take(MAX_PINS_SHOWN)
    if (shown.isEmpty()) return
    val a = LocalStrings.current.acts
    var at by remember { mutableIntStateOf(0) }
    val index = at % shown.size
    val pin = shown[index]
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Hollow)).clickable(role = Role.Button) { onJump(pin.id); at = (index + 1) % shown.size }.testTag(ActsTags.pinnedBar)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(QxIcons.KeepFill, contentDescription = null, modifier = Modifier.size(20.dp), tint = sheet.ink)
        Column {
            Text(a.pinnedOf(index + 1, shown.size), style = familyType(13, 550), color = sheet.quiet)
            Text(if (pin.text != null) pin.text else placeholder(LocalStrings.current, pin), style = familyType(15, 631), color = sheet.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
