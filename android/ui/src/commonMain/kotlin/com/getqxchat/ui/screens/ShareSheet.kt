@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.MinTarget
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.ScreenHint
import com.getqxchat.ui.state.ScreenPreset
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

object ShareTags {
    const val Button = Tags.ShareScreen
    const val Sheet = "share-sheet"
    const val Start = "share-start"
    const val Stop = "share-stop"
}

/**
 * The share sheet: quality and what to optimise for, then Start; the
 * system's own dialog then asks what to share (no app may choose for it).
 * A problem of the last try shows on top.
 */
@Composable
fun ShareSheet(state: CallState, actions: CallActions) {
    val s = LocalStrings.current.groupCall
    QxSheet(onDismiss = { actions.update { it.copy(shareSheet = false, shareProblem = null) } }, Modifier.testTag(ShareTags.Sheet)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = SpaceTokens.Large).padding(bottom = SpaceTokens.Large),
            verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
        ) {
            Text(s.sheetTitle, style = MaterialTheme.typography.titleLargeEmphasized)
            state.shareProblem?.let { p ->
                val scheme = MaterialTheme.colorScheme
                Surface(color = scheme.errorContainer, contentColor = scheme.onErrorContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Row(Modifier.padding(SpaceTokens.Medium), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
                        Icon(QxIcons.Info, contentDescription = null)
                        Text(s.problem(p), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            SegmentedGroup(header = s.quality) {
                for (p in ScreenPreset.entries) row { _ ->
                    SelectRow(
                        s.preset(p), state.screenPreset == p, { actions.update { it.copy(screenPreset = p) } },
                        supporting = s.presetNote(p), index = p.ordinal, count = ScreenPreset.entries.size,
                    )
                }
            }
            GroupHeader(s.optimiseFor)
            ConnectedChoice(ScreenHint.entries, state.screenHint, s.hint, { h -> actions.update { it.copy(screenHint = h) } })
            Text(s.hintNote(state.screenHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(s.systemPicks, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = { actions.startSharing(state.screenPreset) },
                enabled = !state.shareAsking,
                modifier = Modifier.fillMaxWidth().heightIn(min = MinTarget).testTag(ShareTags.Start),
            ) { Text(if (state.shareAsking) s.asking else s.start) }
        }
    }
}
