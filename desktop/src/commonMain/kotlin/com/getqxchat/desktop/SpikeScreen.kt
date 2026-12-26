package com.getqxchat.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SpikeScreen(state: CheckState, renderInfo: String, onRerun: () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
        motionScheme = MotionScheme.expressive(),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("qxp-core through UniFFI", style = MaterialTheme.typography.headlineMediumEmphasized)
                Text(renderInfo, style = MaterialTheme.typography.bodySmall)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (state) {
                            CheckState.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                                LoadingIndicator()
                                Text("Creating device keys")
                            }
                            is CheckState.Failed -> Text("Failed: ${state.reason}", color = MaterialTheme.colorScheme.error)
                            is CheckState.Done -> ReportRows(state.report)
                        }
                    }
                }
                Button(onClick = onRerun, enabled = state != CheckState.Running, shapes = ButtonDefaults.shapes()) {
                    Text("Run again")
                }
            }
        }
    }
}

@Composable
private fun ReportRows(r: CoreReport) {
    Text("Identity key: ${r.identityPrefix}… (${r.identityBytes} B)")
    Text("Signed config verified in ${r.openMillis} ms")
    Text("Device keys created in ${r.deviceMillis} ms")
    Text("Exported state: ${r.stateBytes} B; reopened with same identity: ${r.reopened}")
    Text("Safety number: ${r.safetyNumber}", style = MaterialTheme.typography.bodyMedium)
}
