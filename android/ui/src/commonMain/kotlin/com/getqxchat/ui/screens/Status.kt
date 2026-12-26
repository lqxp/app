@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.StoredText
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.UnreadableStrings
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.ReadableWidth
import com.getqxchat.ui.theme.SpaceTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The first start shows the cube at once; a later wait only once it lasts. */
@Composable
fun StartingScreen() = CubeHost {
    val stage = LocalCubeStage.current
    var shown by remember { mutableStateOf(stage?.fresh == true) }
    LaunchedEffect(Unit) {
        delay(CUBE_AFTER_MS)
        shown = true
    }
    val s = LocalStrings.current
    if (shown) LoadingCube(Modifier.testTag(Tags.Working).semantics { contentDescription = s.working })
}

@Composable
fun UnavailableScreen(failure: CoreFailure, startAgain: () -> Unit = {}) {
    val s = LocalStrings.current
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = ReadableWidth).padding(SpaceTokens.XLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Large),
        ) {
            Icon(QxIcons.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Text(s.unavailableTitle, style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                when (failure) {
                    is CoreFailure.ConfigRefused -> s.configRefused(failure.fault)
                    CoreFailure.NotProduction -> s.notProduction
                    CoreFailure.Unsupported -> s.newerData
                    CoreFailure.Storage -> s.problem(Problem.ReadFailed)
                    else -> s.unavailable
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(Tags.UnavailableReason),
            )
            Choice(s.unreadable.retry, true, Tags.Submit, startAgain)
        }
    }
}

/** What the user may do with saved data that does not open. */
class UnreadableActions(
    val tryAgain: () -> Unit,
    /** Every text still readable; shown as an export only where the platform can save a file. */
    val messages: suspend () -> List<StoredText>,
    val restore: () -> Unit,
    val erase: () -> Unit,
)

@Composable
fun StateCorruptedScreen(state: Phase.StateCorrupted, actions: UnreadableActions) {
    val s = LocalStrings.current
    val t = s.unreadable
    val scope = rememberCoroutineScope()
    val saveFile = LocalPlatform.current.saveFile
    var exporting by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val idle = state.work == Work.Idle && !exporting
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = ReadableWidth).verticalScroll(rememberScrollState()).padding(SpaceTokens.XLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
        ) {
            Icon(QxIcons.Recovery, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Text(s.corruptedTitle, style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(if (state.newer) s.newerData else if (state.keyMissing) t.keyMissing else t.body, style = MaterialTheme.typography.bodyLarge)
            Choice(t.retry, idle, Tags.Submit, actions.tryAgain)
            // The key may come back at the next try: nothing else is offered before it.
            if (state.keyMissing && !state.retried) return@Column
            if (!state.newer) Choice(s.startOver, idle, Tags.RestoreAccount, actions.restore, tonal = true, hint = t.restoreHint)
            if (state.readable && saveFile != null) {
                Choice(t.export, idle, Tags.ExportReadable, tonal = true, hint = t.hint, onClick = {
                    exporting = true
                    note = null
                    scope.launch {
                        try {
                            val messages = actions.messages()
                            note = when {
                                messages.isEmpty() -> t.nothing
                                // Null: the user closed the picker, nothing to say.
                                else -> when (saveFile("qxchat-messages.txt", readableText(messages, t).encodeToByteArray())) {
                                    true -> t.exported(messages.size)
                                    false -> t.failed
                                    null -> null
                                }
                            }
                        } finally {
                            exporting = false
                        }
                    }
                })
            }
            note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            // Updating the app opens this account again: starting over is no equal choice.
            if (state.newer) {
                TextButton(onClick = actions.restore, enabled = idle, modifier = Modifier.testTag(Tags.RestoreAccount)) { Text(s.startOver) }
                Text(t.restoreHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { confirming = true }, enabled = idle, modifier = Modifier.testTag(Tags.EraseAccount)) {
                Text(t.erase, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirming) EraseSheet({ confirming = false }, actions.erase)
}

/** Asks before an account leaves this device. */
@Composable
internal fun EraseSheet(dismiss: () -> Unit, erase: () -> Unit) {
    val t = LocalStrings.current.unreadable
    QxSheet(dismiss) {
        Column(Modifier.padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
            Text(t.eraseConfirm, style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = { dismiss(); erase() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.fillMaxWidth().testTag(Tags.EraseConfirm),
            ) { Text(t.eraseYes) }
            TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth()) { Text(t.cancel) }
        }
    }
}

/** An erasure the user asked for did not end: how far it went, and again. */
@Composable
fun EraseFailedScreen(state: Phase.EraseFailed, again: () -> Unit, leave: () -> Unit) {
    val t = LocalStrings.current.unreadable
    val idle = state.work == Work.Idle
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = ReadableWidth).verticalScroll(rememberScrollState()).padding(SpaceTokens.XLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
        ) {
            Icon(QxIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Text(t.eraseFailedTitle, style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(if (state.whole) t.eraseFailedWhole else t.eraseFailedPart, style = MaterialTheme.typography.bodyLarge)
            Choice(t.retry, idle, Tags.Submit, again)
            Choice(t.leave, idle, Tags.LeaveErase, leave, tonal = true)
        }
    }
}

@Composable
private fun Choice(label: String, enabled: Boolean, tag: String, onClick: () -> Unit, tonal: Boolean = false, hint: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
        val modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight).testTag(tag)
        if (tonal) {
            FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier, enabled = enabled) { Text(label) }
        } else {
            Button(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier, enabled = enabled) { Text(label) }
        }
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Line breaks of any kind. */
private val Breaks = Regex("\r\n|[\n\r\u000B\u000C\u0085\u2028\u2029]")

/**
 * Plain text: what is left out, then one conversation after the other; the
 * names were in what does not open. Only a message starts at the margin:
 * the further lines of a text are set in, so no text passes for a message.
 */
internal fun readableText(messages: List<StoredText>, t: UnreadableStrings): String =
    t.leftOut + "\n\n" + messages.groupBy { it.conversation }.entries.joinToString("\n\n", postfix = "\n") { (id, list) ->
        t.conversation(id) + "\n\n" + list.joinToString("\n") { m ->
            "[${kotlin.time.Instant.fromEpochMilliseconds(m.sentAtMs)}] ${if (m.fromMe) t.me else t.contact}: ${m.text.replace(Breaks, "\n    ")}"
        }
    }
