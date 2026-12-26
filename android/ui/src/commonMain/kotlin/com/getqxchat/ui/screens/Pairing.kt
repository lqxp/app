@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.linkedDevices
import com.getqxchat.ui.state.PairingSheet
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.tabular

class PairingActions(
    val offer: () -> Unit,
    val choose: (Int) -> Unit,
    val join: (String) -> Unit,
    val confirm: () -> Unit,
    val close: () -> Unit,
)

@Composable
fun PairingSheetHost(state: PairingSheet, actions: PairingActions) {
    QxSheet(actions.close, Modifier.testTag(Tags.Pairing), secret = true) { PairingContent(state, actions) }
}

/**
 * Linking a device. The device that holds the account shows a code (as
 * QR and text) and then picks, among three, the short code the new device
 * shows; the new device types the code and confirms the same short code.
 * A wrong pick ends the pairing on both sides.
 */
@Composable
fun PairingContent(state: PairingSheet, actions: PairingActions) {
    val s = LocalStrings.current
    val a = s.account
    val c = sheetHere()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
    ) {
        when (state) {
            is PairingSheet.Offer -> {
                Text(a.linkTitle, Modifier.semantics { heading() }, color = c.ink, style = familyType(24, 700, 1.2f))
                Says(a.linkScan)
                state.qr?.let { QrCode(it, c.colour, Modifier.size(160.dp).align(Alignment.CenterHorizontally)) }
                state.code?.let {
                    Text(it, style = familyType(24, 700, 1.3f).tabular(), color = c.ink, modifier = Modifier.testTag(Tags.PairCode))
                }
                val codes = state.codes
                when {
                    state.linked -> Note(s.linkedDevices.linked)
                    state.chosen -> Waiting(s.linkedDevices.adding)
                    codes == null -> Waiting(a.waiting)
                    else -> {
                        Says(a.pickCode, strong = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
                            codes.forEachIndexed { i, code -> SheetButton(code, c, full = false, modifier = Modifier.weight(1f)) { actions.choose(i) } }
                        }
                    }
                }
            }
            is PairingSheet.Join -> {
                Text(a.joinTitle, Modifier.semantics { heading() }, color = c.ink, style = familyType(24, 700, 1.2f))
                val short = state.shortCode
                when {
                    state.joined -> Note(a.joined)
                    short != null -> {
                        Text(short, style = familyType(36, 700, 1.2f).tabular(), color = c.ink)
                        if (state.confirmed) {
                            Waiting(a.waiting)
                        } else {
                            Says(a.compare)
                            SheetButton(a.sameCode, c, modifier = Modifier.testTag(Tags.PairConfirm), onClick = actions.confirm)
                        }
                    }
                    state.started -> Waiting(a.waiting)
                    else -> {
                        var code by rememberSaveable { mutableStateOf("") }
                        SheetField(code, { code = it.uppercase() }, a.joinHint, Tags.PairCode, c, keyboard = KeyboardType.Ascii) { actions.join(code) }
                        SheetButton(s.join, c, modifier = Modifier.testTag(Tags.Submit)) { actions.join(code) }
                    }
                }
            }
        }
        state.problem?.let { ProblemText(s.problem(it)) }
    }
}

@Composable
private fun Waiting(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
    LoadingIndicator()
    Text(text, style = MaterialTheme.typography.bodyMedium)
}
