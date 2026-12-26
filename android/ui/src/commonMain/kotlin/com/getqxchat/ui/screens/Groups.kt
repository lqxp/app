@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.GroupStrings
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.groupPage
import com.getqxchat.ui.state.DeleteAccountSheet
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.theme.SpaceTokens

class NewGroupActions(val create: (String) -> Unit, val join: (String) -> Unit, val close: () -> Unit, val preview: (String) -> Unit = {})

class GroupActions(
    val invite: (List<ContactId>) -> Unit,
    val link: (approval: Boolean) -> Unit,
    val decide: (request: String, accept: Boolean) -> Unit,
    val setRole: (MemberId, GroupRole?) -> Unit,
    val mute: (MemberId, Long?) -> Unit,
    val remove: (MemberId) -> Unit,
    val ban: (MemberId) -> Unit,
    val leave: () -> Unit,
    val close: () -> Unit,
    /** Only admins write. */
    val lock: (Boolean) -> Unit = {},
    val slowMode: (Int) -> Unit = {},
    val timer: (ExpiryTimer) -> Unit = {},
    /** Opens the group's shared media. */
    val media: () -> Unit = {},
    /** The search in this group's chat, and its own look. */
    val searchChat: () -> Unit = {},
    val theme: () -> Unit = {},
    /** Revokes one of our open links (`InviteLink.invite`). */
    val revokeLink: (String) -> Unit = {},
    /** The description and the image; they throw the core's refusal ([CoreFailure]) to the editor. */
    val setDescription: suspend (String) -> Unit = {},
    val setImage: suspend (ByteArray?) -> Unit = {},
    /** Opens the words to compare with a member (null closes them). */
    val verify: (MemberId?) -> Unit = {},
    val markVerified: (MemberId, Boolean) -> Unit = { _, _ -> },
    /** Group calls on or off (owners and admins). */
    val calls: (Boolean) -> Unit = {},
    /** Calls for admins only, or for everyone (owners and admins). */
    val callsAdminsOnly: (Boolean) -> Unit = {},
    /** Shows one of the account's badges to the group, or stops. */
    val badge: (String, Boolean) -> Unit = { _, _ -> },
    /** The code to scan for an invite link. */
    val qr: ((String) -> com.getqxchat.ui.core.QrMatrix)? = null,
)

/** Test tags of the group rows. */
object GroupRestTags {
    const val Preview = "group-link-preview"
    const val Calls = "group-calls"
    const val CallsAdminsOnly = "group-calls-admins-only"
    const val ListCheck = "group-member-list-check"
    const val ListWords = "group-member-list-words"
    const val Search = "group-member-search"
    const val NoMatch = "group-member-none"
    const val AcceptAll = "group-accept-all"
    const val Badges = "group-badges"
}

/** The slow-mode pauses offered, in seconds (0: off). */
val SlowModes = listOf(0, 10, 30, 60, 300, 900, 3600)

fun GroupStrings.role(r: GroupRole): String = when (r) {
    GroupRole.Owner -> owner
    GroupRole.Admin -> admin
    GroupRole.Moderator -> moderator
}

/** Asks before what cannot be undone: the question, what follows from it, yes and no. */
@Composable
internal fun AskSheet(title: String, body: String, yes: String, sheet: Sheet, onDismiss: () -> Unit, run: () -> Unit) {
    QxSheet(onDismiss, Modifier.testTag(Tags.ChatRowConfirm), colour = sheet.colour) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small),
        ) {
            Text(title, style = familyType(28, 700, 1.2f), color = sheet.ink, modifier = Modifier.padding(horizontal = SpaceTokens.Small).semantics { heading() })
            Text(body, style = familyType(17, 467, 1.35f), color = sheet.quiet, modifier = Modifier.padding(horizontal = SpaceTokens.Small).padding(bottom = 12.dp))
            SheetButton(yes, sheet, modifier = Modifier.testTag(Tags.ChatRowConfirmYes)) { onDismiss(); run() }
            SheetButton(LocalStrings.current.chatList.cancel, sheet, full = false, onClick = onDismiss)
        }
    }
}

class DeleteAccountActions(val delete: (Secret) -> Unit, val close: () -> Unit)

/** Deletes the account after the password is typed again; nothing can undo it. */
@Composable
fun DeleteAccountBottomSheet(state: DeleteAccountSheet, actions: DeleteAccountActions) {
    // A password is on screen: the sheet's own window is protected too.
    QxSheet(actions.close, Modifier.testTag(Tags.DeleteAccount), secret = true, colour = Seed.Red.sheet().colour) { DeleteAccountContent(state, actions) }
}

@Composable
fun DeleteAccountContent(state: DeleteAccountSheet, actions: DeleteAccountActions) {
    val s = LocalStrings.current
    val a = s.account
    val c = Seed.Red.sheet()
    val busy = state.work != Work.Idle
    val password = remember { TextFieldState() }
    CompositionLocalProvider(LocalSheet provides c) {
        Column(
            Modifier.fillMaxWidth().background(c.colour).imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(a.deleteAccount, Modifier.padding(horizontal = 8.dp).semantics { heading() }, color = c.ink, style = familyType(28, 700, 1.15f))
            Text(a.deleteAccountNote, Modifier.padding(horizontal = 8.dp), color = c.ink, style = familyType(16, 550, 1.4f))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Round)).background(c.hollow).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(QxIcons.Lock, null, Modifier.size(24.dp), tint = c.ink)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (password.text.isEmpty()) Text(a.password, Modifier.clearAndSetSemantics {}, color = c.ink, style = familyType(17, 631))
                    BasicSecureTextField(
                        password, Modifier.fillMaxWidth().onlyDots(password).testTag(Tags.Password).semantics { contentDescription = a.password }, enabled = !busy,
                        textStyle = familyType(17, 631).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
                    )
                }
            }
            state.problem?.let { Text(s.problem(it), Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Assertive }, color = c.ink, style = familyType(16, 700, 1.35f)) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.ink, trackColor = c.hollow)
            SheetButton(a.deleteForever, c, QxIcons.Delete, enabled = !busy && password.text.isNotEmpty(), modifier = Modifier.testTag(Tags.Submit)) { actions.delete(password.takeSecret()) }
            SheetButton(s.groupPage.keepAccount, c, full = false, enabled = !busy, onClick = actions.close)
        }
    }
}
