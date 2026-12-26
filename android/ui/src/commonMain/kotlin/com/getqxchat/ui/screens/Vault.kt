@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.i18n.Said
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens
import com.getqxchat.ui.theme.WeightTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

/** The secrets passed belong to the receiver, which closes them. */
class VaultActions(
    val selectMethod: (UnlockMethod) -> Unit,
    val create: (passphrase: Secret?, again: Secret?) -> Unit,
    /** A passphrase or a PIN, or null where the system asks. */
    val unlock: (secret: Secret?) -> Unit,
    /** The older accounts set aside; null where none is offered. */
    val aside: AsideActions? = null,
    /** The PIN of the new vault, twice; nulls go back to the passphrase. */
    val createPin: (pin: Secret?, again: Secret?) -> Unit = { _, _ -> },
    /** Another way to unlock, on the lock screen. */
    val useMethod: (UnlockMethod) -> Unit = {},
    /** How long the PIN still waits after wrong tries. */
    val pinWaitMs: () -> Long = { 0 },
    /** Leaves the welcome page of a first start for what was chosen there; null goes back to it. */
    val begin: (OnboardingMode?) -> Unit = {},
)

/** Pages of the new vault, in their order; the cube alone while it is made. */
private enum class VaultStep { Working, Welcome, Choice, Passphrase, Pin }

internal fun UnlockMethod.icon(): ImageVector = when (this) {
    UnlockMethod.Biometric -> QxIcons.Fingerprint
    UnlockMethod.Pin -> QxIcons.Dialpad
    UnlockMethod.Passphrase -> QxIcons.Password
    UnlockMethod.Keyring -> QxIcons.Key
    UnlockMethod.DeviceCredential -> QxIcons.Lock
}

/** What to say of [problem] on a page of the vault. */
internal fun Strings.said(problem: Problem): Said = unlock.said(problem) ?: Said(problem(problem))

/** Pages of the pile: the way to open QxChat, then its passphrase, then a PIN. On a first start the welcome page, with [arrival], comes before. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CreateVaultScreen(state: Phase.CreateVault, actions: VaultActions, arrival: OnboardingActions? = null) = CubeHost {
    val s = LocalStrings.current
    val busy = state.work != Work.Idle
    val passphrase = remember { TextFieldState() }
    val again = remember { TextFieldState() }
    val choice = state.methods.size > 1
    var picked by rememberSaveable { mutableStateOf(false) }
    val step = when {
        lasting(busy) -> VaultStep.Working
        state.passphrase != null -> VaultStep.Pin
        state.welcome && arrival != null -> VaultStep.Welcome
        choice && !picked -> VaultStep.Choice
        else -> VaultStep.Passphrase
    }
    // Red until something is typed.
    var typed by remember { mutableStateOf(false) }
    LaunchedEffect(state.problem, state.work) { typed = false }
    LaunchedEffect(Unit) { snapshotFlow { passphrase.text.length + again.text.length }.drop(1).collect { if (it > 0) typed = true } }
    val said = state.problem?.let(s::said)
    val alarm = said?.title.takeIf { !typed }

    // Only system back leads there: the first page of the vault keeps its drawing, without an arrow.
    val toWelcome = {
        passphrase.takeSecret().close()
        again.takeSecret().close()
        actions.begin(null)
    }.takeIf { arrival != null && state.begun }
    val back: (() -> Unit)? = when (step) {
        VaultStep.Choice -> toWelcome
        VaultStep.Pin -> ({ actions.createPin(null, null) })
        VaultStep.Passphrase -> if (choice) ({
            passphrase.takeSecret().close()
            again.takeSecret().close()
            // Clears the error with it.
            actions.selectMethod(state.method)
            picked = false
        }) else toWelcome
        else -> null
    }
    BackHandler(enabled = back != null && !busy) { back?.invoke() }
    val aside = actions.aside?.takeIf { it.vaults.vaults.isNotEmpty() }
    val ways: (@Composable ColumnScope.() -> Unit)? = if (aside == null) null else ({ SetAsideCard(aside, enabled = !busy) })
    val sentence = @Composable { said?.sentence?.let { SheetNote(it) } }

    PilePages(step, { it.ordinal }) { page ->
        when (page) {
            VaultStep.Working -> Working(state.work)
            VaultStep.Welcome -> if (arrival != null) {
                // An opened invitation leads to the sign-up, as on the pages after.
                LaunchedEffect(arrival.invited) { if (arrival.invited) actions.begin(OnboardingMode.Create) }
                Welcome(arrival, busy, { actions.begin(OnboardingMode.Create) }, { actions.begin(OnboardingMode.SignIn) })
            }
            VaultStep.Choice -> PilePage(SheetTone.Blue, s.vaultTitle, alarm, ways = ways) {
                sentence()
                Column(Modifier.selectableGroup().testTag(Tags.MethodGroup), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (method in state.methods) {
                        SheetChoice(
                            s.methodName(method), method.icon(), method == state.method, s.keyringBody.takeIf { method == UnlockMethod.Keyring },
                            Modifier.selectable(method == state.method, enabled = !busy, role = Role.RadioButton) { actions.selectMethod(method) },
                        )
                    }
                }
                SheetFoot { BigButton(s.actionContinue, { picked = true }, Tags.Submit, enabled = !busy) }
            }
            VaultStep.Passphrase -> {
                val alone = state.method == UnlockMethod.Passphrase
                PilePage(
                    SheetTone.Slate, if (alone) s.methodName(UnlockMethod.Passphrase) else s.unlock.passphraseBackup, alarm,
                    back = if (choice) ({ back?.invoke() }) else null, enabled = !busy, ways = ways.takeIf { !choice },
                ) {
                    sentence()
                    val ready = !busy && passphrase.text.isNotEmpty() && again.text.isNotEmpty()
                    val send = { actions.create(passphrase.takeSecret(), again.takeSecret()) }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        BigField(passphrase, s.fieldPassphrase, Tags.Passphrase, secret = true, enabled = !busy, last = false, problem = alarm)
                        BigField(again, s.fieldPassphraseAgain, Tags.PassphraseAgain, secret = true, enabled = !busy, problem = alarm, enter = { if (ready) send() })
                    }
                    SheetRule(s.unlock.passphraseRule, kept = passphrase.text.length >= MIN_PASSPHRASE)
                    SheetNote(s.passphraseBody, Modifier.padding(top = SpaceTokens.Medium))
                    SheetFoot { BigButton(s.actionContinue, send, Tags.Submit, enabled = ready) }
                }
            }
            VaultStep.Pin -> NewPin(actions.createPin) { second, pad ->
                PilePage(
                    SheetTone.Green, if (second) s.unlock.newPinAgain else s.unlock.newPin, alarm.takeIf { !second },
                    back = { back?.invoke() }, above = SheetTone.Slate, enabled = !busy, titleTag = Tags.NewPin,
                ) {
                    if (!second) sentence()
                    Text(
                        s.unlock.pinRule, Modifier.padding(horizontal = LocalPile.current.side).padding(bottom = SpaceTokens.Large),
                        color = currentSheet().quiet, style = sheetStyle(LocalPile.current.rule, WeightTokens.Emphasized),
                    )
                    // The first dot stands under the first letter.
                    Box(Modifier.widthIn(max = 460.dp + LocalPile.current.side).padding(start = LocalPile.current.side - 8.dp, end = 14.dp)) { pad(!busy) { typed = true } }
                }
            }
        }
    }
}

/** As the rule under the field says; the vault has the last word. */
private const val MIN_PASSPHRASE = 12

@Composable
internal fun NewPassphrase(passphrase: TextFieldState, again: TextFieldState, enabled: Boolean) {
    val s = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small)) {
        OutlinedSecureTextField(
            passphrase, Modifier.fillMaxWidth().onlyDots(passphrase).testTag(Tags.Passphrase),
            label = { Text(s.fieldPassphrase) }, supportingText = { Text(s.unlock.passphraseRule) }, enabled = enabled,
        )
        OutlinedSecureTextField(
            again, Modifier.fillMaxWidth().onlyDots(again).testTag(Tags.PassphraseAgain),
            label = { Text(s.fieldPassphraseAgain) }, enabled = enabled,
        )
    }
}

/** What is left of the PIN's wait, which ends at [opensAtMs]; zero or less when it may be typed. */
@Composable
internal fun pinWait(opensAtMs: Long, left: () -> Long): Long {
    val wait by produceState(left(), opensAtMs) {
        while (true) {
            value = left()
            if (value <= 0) break
            delay(500)
        }
    }
    return wait
}

@Composable
internal fun NextTry(wait: Long) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    // Said once by a screen reader, not at every second.
    Text(
        LocalStrings.current.unlock.pinNextTry, style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag(Tags.PinWait).semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(clockText(wait), style = MaterialTheme.typography.displaySmall)
}

/** 4:59, or 1:00:00 from an hour up; the last second shows as 0:01. */
internal fun clockText(ms: Long): String {
    val seconds = (ms + 999) / 1000
    fun two(n: Long) = n.toString().padStart(2, '0')
    return if (seconds >= 3600) "${seconds / 3600}:${two(seconds / 60 % 60)}:${two(seconds % 60)}" else "${seconds / 60}:${two(seconds % 60)}"
}

/** The title, one sentence and what went wrong, close together. [steady] keeps the line of the error, so nothing below moves. */
@Composable
internal fun Heading(
    title: String, sentence: String?, problem: Problem?, modifier: Modifier = Modifier, steady: Boolean = false,
) {
    val s = LocalStrings.current
    Column(
        Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SpaceTokens.Small),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center, modifier = modifier.semantics { heading() })
        sentence?.let { Text(it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
        if (problem != null || steady) Box(Modifier.heightIn(min = 24.dp)) {
            problem?.let { ProblemText(s.problem(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, TextAlign.Center) }
        }
    }
}

@Composable
internal fun Footer(s: Strings, problem: Problem?, busy: Boolean, label: String, submit: () -> Unit) {
    problem?.let { ProblemText(s.problem(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    Button(
        onClick = submit,
        enabled = !busy,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight).testTag(Tags.Submit),
    ) {
        // In the button, so that nothing moves while the vault works.
        if (busy) LoadingIndicator(Modifier.size(32.dp).semantics { contentDescription = label }) else Text(label)
    }
}
