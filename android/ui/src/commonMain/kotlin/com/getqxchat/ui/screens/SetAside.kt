@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.state.SetAsideVaults
import com.getqxchat.ui.theme.CornerTokens
import com.getqxchat.ui.theme.MinTarget
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

/** The older accounts still on this device, each by the id its vault has here. */
class AsideActions(val vaults: SetAsideVaults, val open: (id: String) -> Unit, val erase: (id: String) -> Unit)

/** One card for each account set aside: open it again, or erase it once confirmed. Nothing without one. */
@Composable
fun SetAsideCard(actions: AsideActions, enabled: Boolean, modifier: Modifier = Modifier, accountOpen: Boolean = false) {
    val s = LocalStrings.current
    val t = s.unreadable
    val scheme = MaterialTheme.colorScheme
    val sheet = LocalToneSheet.current
    var erasing by remember { mutableStateOf<String?>(null) }
    for (vault in actions.vaults.vaults) {
        Surface(modifier.fillMaxWidth().testTag(Tags.SetAside), shape = RoundedCornerShape(if (sheet == null) CornerTokens.ExtraLarge else 0.dp), color = sheet?.ground ?: scheme.secondaryContainer, contentColor = sheet?.ink ?: scheme.onSecondaryContainer) {
            Column(Modifier.padding(if (sheet == null) SpaceTokens.Large else 0.dp), verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
                    Surface(shape = CircleShape, color = sheet?.strong ?: scheme.secondary, contentColor = sheet?.ink ?: scheme.onSecondary) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(QxIcons.Archive, contentDescription = null, modifier = Modifier.size(24.dp)) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(t.asideTitle, style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(t.asideSince(dateLabel(vault.sinceMs)), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (accountOpen) Text(t.asideOpenHint, style = MaterialTheme.typography.bodyMedium)
                actions.vaults.problem?.let { ProblemText(s.problem(it)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
                    FilledTonalButton(
                        onClick = { actions.open(vault.id) }, enabled = enabled, shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = sheet?.strong ?: scheme.surface, contentColor = sheet?.ink ?: scheme.onSurface),
                        modifier = Modifier.heightIn(min = MinTarget).testTag(Tags.AsideOpen),
                    ) { Text(t.asideOpen) }
                    TextButton(
                        onClick = { erasing = vault.id }, enabled = enabled, shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.textButtonColors(contentColor = sheet?.ink ?: scheme.error),
                        modifier = Modifier.heightIn(min = MinTarget).testTag(Tags.AsideErase),
                    ) { Text(t.asideErase) }
                }
            }
        }
    }
    erasing?.let { id -> EraseSheet({ erasing = null }) { actions.erase(id) } }
}
