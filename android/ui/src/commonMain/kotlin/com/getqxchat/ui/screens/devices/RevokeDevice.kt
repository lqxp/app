package com.getqxchat.ui.screens.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.linkedDevices
import com.getqxchat.ui.screens.sheet
import com.getqxchat.ui.screens.LocalSheet
import com.getqxchat.ui.screens.QxSheet
import com.getqxchat.ui.screens.Says
import com.getqxchat.ui.screens.Seed
import com.getqxchat.ui.screens.SheetButton
import com.getqxchat.ui.screens.familyType

object DeviceTags {
    const val RevokeSheet = "revoke-device"
    const val RevokeYes = "revoke-device-yes"
    fun row(id: String) = "device-$id"
}

/** Asks before one of the account's devices is revoked: says what it loses. */
@Composable
fun RevokeDeviceSheet(name: String, confirm: () -> Unit, onDismiss: () -> Unit) {
    val red = Seed.Red.sheet()
    QxSheet(onDismiss, Modifier.testTag(DeviceTags.RevokeSheet), colour = red.colour) { RevokeDeviceContent(name, confirm, onDismiss) }
}

@Composable
fun RevokeDeviceContent(name: String, confirm: () -> Unit, cancel: () -> Unit) {
    val d = LocalStrings.current.linkedDevices
    val red = Seed.Red.sheet()
    CompositionLocalProvider(LocalSheet provides red) {
        Column(Modifier.fillMaxWidth().background(red.colour).navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(d.revokeTitle(name), Modifier.semantics { heading() }, color = red.ink, style = familyType(22, 700, 1.2f))
            Says(d.revokeBody(name))
            SheetButton(d.cancel, red, full = false, onClick = cancel)
            SheetButton(d.revoke, red, modifier = Modifier.testTag(DeviceTags.RevokeYes), onClick = confirm)
        }
    }
}
