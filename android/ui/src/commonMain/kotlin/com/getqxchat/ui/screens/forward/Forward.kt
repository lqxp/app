package com.getqxchat.ui.screens.forward

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.ForwardNeeds
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.LocalSheet
import com.getqxchat.ui.screens.PickRow
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.screens.SheetButton
import com.getqxchat.ui.screens.familyType
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.surfaceSheet

/** At most this many chats at once. */
const val MAX_FORWARD_TARGETS = 8

/** The chats picked so far; a file goes to one-to-one chats only, never to a blocked chat or a group we left. */
data class ForwardPick(val file: Boolean, val selected: List<ContactId> = emptyList()) {
    fun allows(c: Contact): Boolean = !c.blocked && c.group?.removed != true && !(file && c.group != null)

    fun canAdd(id: ContactId): Boolean = id in selected || selected.size < MAX_FORWARD_TARGETS

    fun toggle(id: ContactId): ForwardPick = when {
        id in selected -> copy(selected = selected - id)
        selected.size < MAX_FORWARD_TARGETS -> copy(selected = selected + id)
        else -> this
    }
}

/**
 * The sheet's state. [needs] is null while the core is asked; [refused] when it said the message
 * cannot be forwarded (view-once, expired, deleted); [error] after a send the core refused.
 */
data class ForwardSheet(
    val message: MessageId,
    val targets: List<Contact>,
    val needs: ForwardNeeds? = null,
    val refused: Boolean = false,
    /** Why the last try left nothing. */
    val problem: Problem? = null,
)

/** The chat picker bottom sheet: several chats, a Send button counting them. */
@Composable
fun ForwardSheetContent(state: ForwardSheet, send: (List<ContactId>) -> Unit, onDismiss: () -> Unit, pictures: Map<ContactId, Picture> = emptyMap()) {
    val a = LocalStrings.current.acts
    var pick by remember(state.message, state.needs) { mutableStateOf(ForwardPick(file = state.needs?.file == true)) }
    val scheme = MaterialTheme.colorScheme
    val dark = MaterialTheme.isDark
    val c = remember(scheme, dark) { surfaceSheet(scheme.surfaceContainerHigh, scheme.onSurface, dark) }
    QxSheet(onDismiss, colour = c.colour) {
        CompositionLocalProvider(LocalSheet provides c) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(a.forwardTitle, Modifier.padding(horizontal = 8.dp).semantics { heading() }, color = c.ink, style = familyType(22, 700, 1.2f))
                if (state.refused) {
                    Text(a.forwardRefused, Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp), color = c.ink, style = familyType(16, 550, 1.4f))
                    return@Column
                }
                LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 420.dp)) {
                    items(state.targets, key = { it.id.raw }) { to ->
                        val on = to.id in pick.selected
                        val note = if (!pick.allows(to) && pick.file) a.forwardFileToGroup else null
                        PickRow(to, pictures[to.id], on, ActsTags.forwardRow(to.id.raw), enabled = on || (pick.allows(to) && pick.canAdd(to.id)), note = note) { pick = pick.toggle(to.id) }
                    }
                }
                // Said when it matters: eight are chosen, the others are out of reach.
                if (pick.selected.size == MAX_FORWARD_TARGETS) Text(a.forwardMost, Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = c.quiet, style = familyType(15, 550, 1.35f))
                state.problem?.let { Text(if (it == Problem.KeyUnconfirmed) LocalStrings.current.problem(it) else a.forwardFailed, Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Assertive }, color = scheme.error, style = familyType(16, 631, 1.35f)) }
                SheetButton(if (pick.selected.isEmpty()) a.forward else a.forwardSend(pick.selected.size), c, QxIcons.Forward, enabled = state.needs != null && pick.selected.isNotEmpty(), modifier = Modifier.testTag(ActsTags.forwardSend)) { send(pick.selected) }
            }
        }
    }
}
