package com.getqxchat.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.AtNameScreen
import com.getqxchat.ui.screens.AtNames
import com.getqxchat.ui.screens.CreateVaultScreen
import com.getqxchat.ui.screens.LockedScreen
import com.getqxchat.ui.screens.OnboardingActions
import com.getqxchat.ui.screens.OnboardingScreen
import com.getqxchat.ui.screens.RecoveryActions
import com.getqxchat.ui.screens.RecoveryScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.VaultActions
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val KEYBOARD = 330

/** The on-screen keyboard hides neither the field being filled, nor its error, nor its button. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class ArrivalKeyboardTest {
    private var up by mutableIntStateOf(0)
    private var problem by mutableStateOf<Problem?>(null)

    private fun edges(foot: () -> Int) = object : PlatformInsets {
        override val left = 0
        override val top = 0
        override val right = 0
        override val bottom get() = foot()
    }

    private val insets = object : PlatformWindowInsets {
        override val ime = edges { up }
        override val statusBars = PlatformInsets(top = 24)
        override val systemBars = PlatformInsets(top = 24)
    }

    private fun ComposeUiTest.rows(tag: String): ClosedFloatingPointRange<Float> =
        onNodeWithTag(tag).fetchSemanticsNode().run { positionInRoot.y..positionInRoot.y + size.height }

    private fun ComposeUiTest.settle() {
        waitForIdle()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
    }

    /** Fills every one of [fields] with the keyboard up, at each size. [wrong]: a refusal, and the title it gives. */
    private fun page(fields: List<String>, wrong: Pair<Problem, String>? = null, open: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        for ((w, h) in listOf(390 to 844, 320 to 568)) for (text in listOf(1f, 2f)) runSkikoComposeUiTest(Size(w.toFloat(), h.toFloat()), Density(1f, text)) {
            up = 0
            problem = null
            setContent {
                CompositionLocalProvider(LocalPlatformWindowInsets provides insets) { QxTheme(strings = English) { Surface(Modifier.fillMaxSize()) { content() } } }
            }
            open()
            settle()
            val foot = h - KEYBOARD.toFloat()
            fun seen(tag: String, said: String) {
                val at = "$tag, $said, $w x $h, text $text"
                val field = rows(tag)
                val button = rows(Tags.Submit)
                val room = foot - 24
                if (field.endInclusive - field.start <= room) assertTrue("the field: $at: $field", field.start >= 23.5f && field.endInclusive <= foot + 0.5f)
                else assertTrue("a part of the field: $at: $field", field.start < foot && field.endInclusive > 24)
                val both = button.endInclusive - field.start + 8 <= room
                if (h == 844 && text == 1f) assertTrue("there is room for the button: $at", both)
                if (both) assertTrue("the button: $at: $button", button.endInclusive <= foot + 0.5f)
            }
            for (tag in fields) {
                val before = rows(tag)
                onNodeWithTag(tag).performSemanticsAction(SemanticsActions.RequestFocus)
                settle()
                // It rises in some frames, as on a phone.
                for (part in 1..5) {
                    up = KEYBOARD * part / 5
                    mainClock.advanceTimeByFrame()
                }
                settle()
                seen(tag, "opened")
                up = 0
                settle()
                if (h == 844 && text == 1f) assertEquals("$tag is back in its place", before.start, rows(tag).start, 1f)
            }
            // From one to the next without closing it.
            up = KEYBOARD
            for (tag in fields + fields.first()) {
                onNodeWithTag(tag).performSemanticsAction(SemanticsActions.RequestFocus)
                settle()
                seen(tag, "next")
            }
            if (wrong != null) {
                problem = wrong.first
                settle()
                val title = onNode(hasText(wrong.second) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNode()
                val field = rows(fields.first())
                val top = title.positionInRoot.y
                if (field.endInclusive - top + 48 <= foot - 24) assertTrue("the error: $w x $h, text $text: $top", top >= 23.5f && field.endInclusive <= foot + 0.5f)
                else assertTrue("the field under its error: $field", field.start < foot && field.endInclusive > 24)
            }
            up = 0
        }
    }

    private fun ComposeUiTest.type(tag: String, text: String) = onNodeWithTag(tag).performTextReplacement(text)
    private fun ComposeUiTest.next() = onNodeWithTag(Tags.Submit).performScrollTo().performClick()

    @Composable
    private fun Arrival(mode: OnboardingMode, invited: Boolean = true, unfinished: String? = null) =
        OnboardingScreen(Phase.Onboarding(mode, Work.Idle, problem, unfinished), OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> }, invited = invited))

    @Test fun who() = page(listOf(Tags.Login, Tags.DisplayName), Problem.LoginTaken to English.arrival.taken) { Arrival(OnboardingMode.Create) }

    @Test fun invitation() = page(listOf(Tags.Invitation), Problem.InvitationRefused to English.problem(Problem.InvitationRefused)) { Arrival(OnboardingMode.Create, invited = false) }

    @Test fun password() = page(listOf(Tags.Password, Tags.PasswordAgain), open = { type(Tags.Login, "lea.m"); type(Tags.DisplayName, "Léa"); next() }) { Arrival(OnboardingMode.Create) }

    @Test fun signIn() = page(
        listOf(Tags.Login, Tags.Password), Problem.WrongCredentials to English.arrival.refused, { onNodeWithTag(Tags.HaveAccount).performScrollTo().performClick() },
    ) { Arrival(OnboardingMode.SignIn, invited = false) }

    @Test fun recover() = page(listOf(Tags.Login, Tags.Words), Problem.WrongWords to English.arrival.wrongWord) { Arrival(OnboardingMode.Recover) }

    @Test fun unfinished() = page(listOf(Tags.Password), Problem.WrongCredentials to English.arrival.refused) { Arrival(OnboardingMode.SignIn, unfinished = "lea.m") }

    @Test fun threeWords() = page(List(3) { "${Tags.ConfirmWord}-$it" }, Problem.WrongWords to English.arrival.wrongWord) {
        RecoveryScreen(Phase.RecoverySetup(Secret.words(List(24) { "abandon" }.joinToString(" ")), listOf(2, 11, 20), RecoveryStep.Confirm, Work.Idle, problem), RecoveryActions({}, {}, {}))
    }

    @Test fun atName() = page(listOf(Tags.AtName)) {
        AtNameScreen(object : AtNames {
            override suspend fun check(name: String) = true
            override suspend fun claim(name: String) = true
        }) {}
    }

    @Test fun newVault() = page(listOf(Tags.Passphrase, Tags.PassphraseAgain)) {
        CreateVaultScreen(Phase.CreateVault(listOf(UnlockMethod.Passphrase), UnlockMethod.Passphrase, Work.Idle, problem), VaultActions({}, { _, _ -> }, {}))
    }

    @Test fun lock() = page(listOf(Tags.Passphrase)) {
        LockedScreen(Phase.Locked(UnlockMethod.Passphrase, Work.Idle, problem, listOf(UnlockMethod.Pin, UnlockMethod.Passphrase), 0, null), VaultActions({}, { _, _ -> }, {}))
    }
}
