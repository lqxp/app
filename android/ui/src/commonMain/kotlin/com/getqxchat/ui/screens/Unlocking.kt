@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.pages
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.i18n.UnlockStrings
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Protection
import com.getqxchat.ui.state.ProtectionAsk
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.MinTarget
import com.getqxchat.ui.theme.SizeTokens
import com.getqxchat.ui.theme.SpaceTokens

/** The same choices as the web client; null: never. */
private val EraseChoices = listOf(5, 10, 20, null)

/** How this device's vault opens: the passphrase, and what is added to it. */
@Composable
internal fun UnlockingSection(protection: Protection) {
    val strings = LocalStrings.current
    val s = strings.unlock
    val state by protection.state.collectAsState()
    if (state.on.isEmpty()) return
    val hasPassphrase = UnlockMethod.Passphrase in state.on
    SmallTitle(s.title)
    Way(if (hasPassphrase) s.changePassphrase else strings.methodName(UnlockMethod.Passphrase), QxIcons.Password, Modifier.testTag(Tags.unlockRow(UnlockMethod.Passphrase))) { protection.change(UnlockMethod.Passphrase) }
    if (!hasPassphrase) Says(s.passphraseMissing)
    // A method that is on stays listed even where it can no longer be offered, to turn it off.
    for (method in (state.offered + state.on).distinct() - UnlockMethod.Passphrase) {
        val on = method in state.on
        // Nothing is added to a passphrase that does not exist, and the only way in cannot go.
        Tick(strings.methodName(method), on, { if (it) protection.change(method) else protection.turnOff(method) }, Modifier.testTag(Tags.unlockRow(method)), enabled = hasPassphrase)
        when (method) {
            UnlockMethod.Pin, UnlockMethod.Biometric -> {}
            UnlockMethod.Keyring -> Says(strings.keyringBody)
            else -> Says(s.oldScreenLock)
        }
        if (on && method == UnlockMethod.Pin) Way(s.changePin, QxIcons.Dialpad) { protection.change(method) }
    }
    state.problem?.let { Says(strings.problem(it), strong = true) }
    if (!hasPassphrase) return
    var asked by remember { mutableStateOf<Int?>(null) }
    SmallTitle(strings.pages.tooMany)
    Choices(EraseChoices, state.eraseAfter, { eraseName(s, it) }, { if (it == null) protection.setEraseAfter(null) else if (it != state.eraseAfter) asked = it }, Modifier.testTag(Tags.EraseAfter))
    asked?.let { tries -> AskSheet(s.erase, listOf(s.eraseNote), eraseName(s, tries), { asked = null; protection.setEraseAfter(tries) }, { asked = null }, Tags.EraseSheet, yesTag = Tags.EraseYes) }
}

private fun eraseName(s: UnlockStrings, tries: Int?) = tries?.let(s.eraseAfter) ?: s.eraseNever

/** Open while a method is turned on or changed. */
@Composable
fun ProtectionSheet(protection: Protection) {
    val state by protection.state.collectAsState()
    val ask = state.ask ?: return
    QxSheet({ if (ask.work == Work.Idle) protection.cancel() }, Modifier.testTag(Tags.UnlockAsk), secret = true) {
        ProtectionForm(ask, protection)
    }
}

@Composable
internal fun ColumnScope.ProtectionForm(ask: ProtectionAsk, protection: Protection) {
    val strings = LocalStrings.current
    val s = strings.unlock
    val busy = ask.work != Work.Idle
    Column(
        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = SpaceTokens.XLarge).padding(bottom = SpaceTokens.XLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Large),
    ) {
        val newPin = ask.method == UnlockMethod.Pin && !ask.confirming
        val byPin = ask.confirming && !ask.byPassphrase && ask.other == UnlockMethod.Pin
        // The keypad has its own heading.
        if (!newPin && !byPin) Text(strings.methodName(ask.method), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        if (ask.unasked && !(ask.lost && ask.confirming)) Text(if (ask.lost) s.passphraseLostBody else s.passphraseMissingBody, style = MaterialTheme.typography.bodyLarge)
        when {
            byPin -> {
                val state by protection.state.collectAsState()
                val wait = pinWait(state.pinOpensAtMs, protection::pinWaitMs)
                if (wait > 0) {
                    Heading(s.pinWaits, null, ask.problem.takeIf { it != Problem.WrongPin })
                    NextTry(wait)
                } else {
                    Heading(s.enterPin, null, ask.problem, steady = true)
                    PinPad(strings.actionContinue, !busy, wrong = ask.problem == Problem.WrongPin) { protection.confirm(it) }
                }
            }
            ask.confirming -> {
                val current = remember { TextFieldState() }
                Text(if (ask.byPassphrase) s.confirm else s.confirmSystem, style = MaterialTheme.typography.bodyLarge)
                if (ask.byPassphrase) OutlinedSecureTextField(
                    current, Modifier.fillMaxWidth().onlyDots(current).testTag(Tags.Passphrase),
                    label = { Text(s.currentPassphrase) }, enabled = !busy,
                )
                Footer(strings, ask.problem, busy, strings.actionContinue) { protection.confirm(if (ask.byPassphrase) current.takeSecret() else null) }
            }
            newPin -> NewPin(!busy, ask.problem, protection::choose)
            else -> {
                val new = remember { TextFieldState() }
                val again = remember { TextFieldState() }
                Text(strings.passphraseBody, style = MaterialTheme.typography.bodyLarge)
                NewPassphrase(new, again, !busy)
                Footer(strings, ask.problem, busy, strings.actionContinue) { protection.choose(new.takeSecret(), again.takeSecret()) }
            }
        }
        if (ask.unasked) TextButton(
            onClick = protection::cancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = MinTarget),
        ) { Text(s.later) }
    }
}
