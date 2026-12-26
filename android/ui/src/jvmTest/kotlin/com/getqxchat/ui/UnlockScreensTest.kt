package com.getqxchat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.MotionLevel
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockLimits
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.Vault
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.core.VaultId
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.CreateVaultScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.LockedScreen
import com.getqxchat.ui.screens.PinPad
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.ProtectionForm
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.VaultActions
import com.getqxchat.ui.screens.clockText
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Protection
import com.getqxchat.ui.state.ProtectionAsk
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.state.after
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val AllMethods = listOf(UnlockMethod.Biometric, UnlockMethod.Pin, UnlockMethod.Passphrase)
private const val PASSPHRASE = "a passphrase of 2026 for tests"

/** The unlock methods on screen: the PIN keypad, the lock screen, the first run and the settings. */
@OptIn(ExperimentalTestApi::class)
class UnlockScreensTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }

    /** A vault that keeps its methods in memory. */
    private class FakeVault(var on: List<UnlockMethod>, override val methods: List<UnlockMethod> = AllMethods, var erase: Int? = null) : Vault<Unit> {
        var failure: VaultFailure? = null
        val confirmedWith = mutableListOf<Unlock>()
        var pinOpensAt = 0L
        var now = 0L
        /** What the passphrase's key says each time it is asked; then yes. */
        val answers = ArrayDeque<Boolean>()
        var asked = 0

        override fun elapsedMs() = now
        override suspend fun passphraseAnswers(vault: VaultId) = (answers.removeFirstOrNull() ?: true).also { asked++ }

        private fun fail() {
            failure?.let { throw it }
        }

        override fun existing() = on.firstOrNull()
        override fun opens() = on
        override suspend fun limits() = UnlockLimits(eraseAfter = erase, pinOpensAtMs = pinOpensAt)
        override suspend fun create(unlock: Unlock) = Unit
        override suspend fun unlock(unlock: Unlock) = Unit
        override suspend fun readable(opened: Unit) = emptyList<com.getqxchat.ui.core.StoredText>()
        override fun setAside() = emptyList<com.getqxchat.ui.core.SetAside>()
        override suspend fun bringBack(id: String) = Unit
        override fun inPlace() = com.getqxchat.ui.core.VaultId(ByteArray(0))
        override fun idOf(opened: Unit) = inPlace()
        override suspend fun destroy(vault: com.getqxchat.ui.core.VaultId?) = Unit
        override suspend fun eraseAside(id: String) = Unit
        override suspend fun finishErase() = Unit
        override suspend fun add(vault: VaultId, current: Unlock, new: Unlock) {
            confirmedWith += current
            current.close()
            fail()
            val method = when (new) {
                is Unlock.WithPassphrase -> UnlockMethod.Passphrase
                is Unlock.WithPin -> UnlockMethod.Pin
                else -> UnlockMethod.Biometric
            }
            on = AllMethods.filter { it in on || it == method } + (on - AllMethods.toSet())
        }

        override suspend fun remove(vault: VaultId, method: UnlockMethod) {
            fail()
            on = on - method
        }

        override suspend fun setEraseAfter(vault: VaultId, tries: Int?) {
            erase = tries
        }
    }

    private fun Secret.text(): String = withBytes { it.decodeToString() }

    private fun protection(vault: FakeVault) = Protection(vault, CoroutineScope(Dispatchers.Unconfined)).also { it.opened(vault.inPlace()) }

    private fun ComposeUiTest.type(pin: String) = pin.forEach { onNodeWithTag(Tags.pinKey(it - '0')).performClick() }

    private fun SemanticsNode.everything(): List<String> = listOf(config.toString()) + children.flatMap { it.everything() }

    @Test
    fun theKeypadIsLargeAndSaysHowManyDigitsNeverWhich() = runComposeUiTest {
        var typed: String? = null
        val registry = SaveableStateRegistry(null) { true }
        setContent {
            QxTheme(strings = English) {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { PinPad("Unlock", true) { typed = it.text() } }
            }
        }
        for (n in 0..9) onNodeWithTag(Tags.pinKey(n)).assertHeightIsAtLeast(72.dp).assertWidthIsAtLeast(72.dp)
        fun said() = onNodeWithTag(Tags.PinDots).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
        assertEquals(listOf(English.unlock.digitsTyped(0)), said())
        type("48159")
        assertEquals(listOf(English.unlock.digitsTyped(5)), said())
        onNodeWithTag(Tags.PinDone).assertIsNotEnabled()
        type("73")
        // Nothing on screen, read aloud or saved with the screen holds what was typed.
        val everything = onRoot().fetchSemanticsNode().everything().joinToString()
        assertFalse("48159" in everything)
        assertEquals("only the keys themselves show digits", 10, Regex("""Text : \[\d]""").findAll(everything).count())
        assertTrue("the screen state saves nothing of the keypad", registry.performSave().values.flatten().none { it is ByteArray || "$it".contains(Regex("""\d{2,}""")) })
        onNodeWithTag(Tags.PinDelete).performClick()
        onNodeWithTag(Tags.PinDone).assertIsEnabled().performClick()
        assertEquals("481597", typed)
        // Gone from the keypad once handed over.
        assertEquals(listOf(English.unlock.digitsTyped(0)), said())
        assertAccessible("pin-pad")
    }

    @Test
    fun theLockScreenWaitsThenTakesThePinAndOffersTheOtherWays() = runComposeUiTest {
        var wait by mutableStateOf(61_000L)
        var sent: String? = null
        var other: UnlockMethod? = null
        val actions = VaultActions({}, { _, _ -> }, { sent = it?.text() }, useMethod = { other = it }, pinWaitMs = { wait })
        setContent { QxTheme(strings = English) { LockedScreen(Phase.Locked(UnlockMethod.Pin, Work.Idle, Problem.WrongPin, AllMethods, 61_000), actions) } }
        onNodeWithTag(Tags.PinWait).assertExists()
        onNodeWithText("1:01").assertExists()
        onNodeWithTag(Tags.PinPad).assertDoesNotExist()
        onNodeWithTag(Tags.useMethod(UnlockMethod.Passphrase)).performClick()
        assertEquals(UnlockMethod.Passphrase, other)
        wait = 0
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag(Tags.PinWait).assertDoesNotExist()
        type("481592")
        onNodeWithTag(Tags.PinDone).performClick()
        assertEquals("481592", sent)
        assertEquals(listOf("0:01", "4:59", "1:00:00"), listOf(1L, 299_000L, 3_600_000L).map(::clockText))
    }

    @Test
    fun aWrongPinShakesTheDotsOnceWithoutMotionOnlyTheHaptic() {
        for (motion in listOf(MotionLevel.Expressive, MotionLevel.Reduced)) runComposeUiTest {
            var state by mutableStateOf(Phase.Locked(UnlockMethod.Pin, Work.Idle, Problem.WrongPin, AllMethods, 0))
            val felt = mutableListOf<HapticFeedbackType>()
            val haptics = object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    felt += hapticFeedbackType
                }
            }
            setContent {
                QxTheme(Appearance(motion = motion), strings = English) {
                    CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                        LockedScreen(state, VaultActions({}, { _, _ -> }, { state = state.copy(work = Work.Running, problem = null) }))
                    }
                }
            }
            fun left() = onNodeWithTag(Tags.PinDots).fetchSemanticsNode().boundsInRoot.left
            waitForIdle()
            val rest = left()
            assertEquals("an old error does not shake", 0, felt.size)
            type("481592")
            onNodeWithTag(Tags.PinDone).performClick()
            waitForIdle()
            mainClock.autoAdvance = false
            state = state.copy(work = Work.Idle, problem = Problem.WrongPin)
            val places = List(40) { mainClock.advanceTimeByFrame(); left() }
            assertEquals(listOf(HapticFeedbackType.Reject), felt)
            assertEquals("$motion", motion == MotionLevel.Expressive, places.any { it != places.last() })
            assertEquals("back in place", rest, places.last(), 0.5f)
        }
    }

    @Test
    fun theOtherWaysToUnlockAreNamedPlainly() = runComposeUiTest {
        var other: UnlockMethod? = null
        setContent { QxTheme(strings = French) { LockedScreen(locked(UnlockMethod.Pin), VaultActions({}, { _, _ -> }, {}, useMethod = { other = it })) } }
        onNodeWithTag(Tags.useMethod(UnlockMethod.Passphrase)).assertExists()
        onNodeWithText("Empreinte ou visage").performClick()
        assertEquals(UnlockMethod.Biometric, other)
    }

    @Test
    fun aFingerprintIsChosenThenThePassphraseOnItsOwnScreen() = runComposeUiTest {
        var sent: Pair<String?, String?>? = null
        val actions = VaultActions({}, { p, a -> sent = p?.text() to a?.text() }, {})
        setContent { QxTheme(strings = English) { CreateVaultScreen(Phase.CreateVault(AllMethods, UnlockMethod.Biometric, Work.Idle, null), actions) } }
        onNodeWithTag(Tags.Passphrase).assertDoesNotExist()
        onNodeWithTag(Tags.Submit).performClick()
        assertNull(sent)
        onNodeWithTag(Tags.MethodGroup).assertDoesNotExist()
        onNodeWithText(English.passphraseBody).assertExists()
        onNodeWithText(English.unlock.passphraseRule).assertExists()
        // What was typed does not stay when the user goes back.
        onNodeWithTag(Tags.Passphrase).performTextInput("other words")
        onNodeWithText(English.actionBack).performScrollTo().performClick()
        onNodeWithTag(Tags.Submit).performClick()
        for (field in listOf(Tags.Passphrase, Tags.PassphraseAgain)) onNodeWithTag(field).performTextInput(PASSPHRASE)
        onNodeWithTag(Tags.Submit).performScrollTo().performClick()
        assertEquals(PASSPHRASE to PASSPHRASE, sent)
    }

    @Test
    fun erasingIsChosenInASheetThatWarns() = runComposeUiTest {
        val vault = FakeVault(AllMethods)
        val protection = protection(vault)
        setContent {
            QxTheme(strings = English) { SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}, protection = protection), back = null, subject = "lock") }
        }
        onNodeWithText(English.unlock.eraseNote).assertDoesNotExist()
        onNodeWithTag(Tags.More).performScrollTo().performClick()
        for (tries in listOf(5, 20)) onNodeWithText(English.unlock.eraseAfter(tries)).assertExists()
        onNodeWithText(English.unlock.eraseAfter(10)).performScrollTo().performClick()
        onNodeWithText(English.unlock.eraseNote).assertExists()
        assertEquals(null, vault.erase)
        onNodeWithTag(Tags.EraseYes).performClick()
        waitForIdle()
        assertEquals(10, vault.erase)
        onNodeWithTag(Tags.EraseSheet).assertDoesNotExist()
        onNodeWithText(English.unlock.eraseAfter(10)).assertExists()
    }

    @Test
    fun aNewPinIsTypedTwice() = runComposeUiTest {
        var sent: Pair<String?, String?>? = null
        val actions = VaultActions({}, { _, _ -> }, {}, createPin = { pin, again -> sent = pin?.text() to again?.text() })
        setContent {
            QxTheme(strings = English) { CreateVaultScreen(Phase.CreateVault(AllMethods, UnlockMethod.Pin, Work.Idle, null, Secret.of(PASSPHRASE)), actions) }
        }
        type("481592")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        assertNull(sent)
        onNodeWithText(English.unlock.newPinAgain).assertExists()
        type("481593")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        assertEquals("481592" to "481593", sent)
    }

    @Test
    fun aMethodGoesOnOnlyWithTheCurrentPassphrase() = runComposeUiTest {
        val vault = FakeVault(listOf(UnlockMethod.Passphrase))
        val protection = protection(vault)
        setContent {
            QxTheme(strings = English) {
                SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}, protection = protection), back = null, subject = "lock")
                com.getqxchat.ui.screens.ProtectionSheet(protection)
            }
        }
        onNodeWithTag(Tags.More).performScrollTo().performClick()
        val row = onNodeWithTag(Tags.unlockRow(UnlockMethod.Pin))
        row.performScrollTo().assertIsOff().performClick()
        type("481592")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        type("481592")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        // Nothing is on before the passphrase, nor after a wrong one.
        assertTrue(vault.confirmedWith.isEmpty())
        vault.failure = VaultFailure.WrongPassphrase
        onNodeWithTag(Tags.Passphrase).performTextInput("wrong")
        onNodeWithTag(Tags.Submit).performClick()
        onNodeWithText(English.problem(Problem.WrongPassphrase)).assertExists()
        assertEquals(listOf(UnlockMethod.Passphrase), vault.on)
        vault.failure = null
        onNodeWithTag(Tags.Passphrase).performTextInput(PASSPHRASE)
        onNodeWithTag(Tags.Submit).performClick()
        waitForIdle()
        onNodeWithTag(Tags.UnlockAsk).assertDoesNotExist()
        row.performScrollTo().assertIsOn()
        assertTrue("the passphrases are wiped", vault.confirmedWith.all { (it as Unlock.WithPassphrase).passphrase.closed })
        row.performClick()
        waitForIdle()
        assertEquals(listOf(UnlockMethod.Passphrase), vault.on)
    }

    @Test
    fun anAbandonedChangeWipesWhatWasTyped() {
        val vault = FakeVault(listOf(UnlockMethod.Passphrase))
        val protection = protection(vault)
        protection.change(UnlockMethod.Pin)
        val pin = Secret.of("481592")
        val again = Secret.of("481592")
        protection.choose(pin, again)
        assertTrue(again.closed)
        assertFalse(pin.closed)
        protection.cancel()
        assertTrue(pin.closed)
        assertNull(protection.state.value.ask)
        // Refused before the vault sees them.
        protection.change(UnlockMethod.Pin)
        for ((typed, second, problem) in listOf(Triple("123456", "123456", Problem.WeakPin), Triple("481592", "481593", Problem.PinsDiffer))) {
            val first = Secret.of(typed)
            protection.choose(first, Secret.of(second))
            assertTrue(first.closed)
            assertEquals(problem, protection.state.value.ask?.problem)
        }
        // A secret for nothing asked is closed too.
        protection.cancel()
        val stray = Secret.of(PASSPHRASE)
        protection.confirm(stray)
        assertTrue(stray.closed)
        assertTrue(vault.confirmedWith.isEmpty())
    }

    @Test
    fun anOldVaultWithoutAPassphraseAsksForOneOnceOpen() {
        val vault = FakeVault(listOf(UnlockMethod.DeviceCredential))
        val protection = protection(vault)
        val ask = checkNotNull(protection.state.value.ask)
        assertTrue(ask.unasked && ask.method == UnlockMethod.Passphrase && !ask.byPassphrase)
        protection.choose(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        protection.confirm(null)
        assertEquals(listOf<Unlock>(Unlock.WithDeviceCredential), vault.confirmedWith)
        assertTrue(UnlockMethod.Passphrase in vault.on)
        assertNull(protection(FakeVault(AllMethods)).state.value.ask)
    }

    @Test
    fun aPassphraseThatNoLongerOpensIsReplacedWithThePin() = runComposeUiTest {
        val vault = FakeVault(listOf(UnlockMethod.Pin, UnlockMethod.Passphrase))
        val protection = protection(vault)
        setContent { QxTheme(strings = English) { com.getqxchat.ui.screens.ProtectionSheet(protection) } }
        protection.change(UnlockMethod.Passphrase)
        protection.choose(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        waitForIdle()
        vault.failure = VaultFailure.Unreadable
        onNodeWithTag(Tags.Passphrase).performTextInput("the old one")
        onNodeWithTag(Tags.Submit).performClick()
        waitForIdle()
        onNodeWithText("Your passphrase no longer opens QxChat on this device. Choose a new one in the settings.").assertExists()
        vault.failure = null
        type("481592")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(Tags.UnlockAsk).assertDoesNotExist()
        assertTrue((vault.confirmedWith.last() as Unlock.WithPin).pin.closed)
    }

    @Test
    fun whatStillOpensConfirmsANewPassphraseAndNothingElse() {
        val vault = FakeVault(AllMethods)
        val protection = protection(vault)
        fun begin(method: UnlockMethod, secret: String) {
            protection.change(method)
            protection.choose(Secret.of(secret), Secret.of(secret))
        }
        // Only wrong: nothing else confirms in its place.
        begin(UnlockMethod.Passphrase, PASSPHRASE)
        vault.failure = VaultFailure.WrongPassphrase
        protection.confirm(Secret.of("wrong"))
        assertTrue(protection.state.value.ask!!.byPassphrase)
        // Its key is gone, and so is the fingerprint's: the PIN is left.
        vault.failure = VaultFailure.KeyLost
        protection.confirm(Secret.of("the old one"))
        assertFalse(protection.state.value.ask!!.byPassphrase)
        protection.confirm(null)
        vault.failure = null
        protection.confirm(Secret.of("481592"))
        assertNull(protection.state.value.ask)
        assertEquals(listOf(true, true, false, false), vault.confirmedWith.map { it is Unlock.WithPassphrase })
        assertTrue(vault.confirmedWith[2] == Unlock.WithBiometric && vault.confirmedWith[3] is Unlock.WithPin)
        // Another method is never turned on that way.
        begin(UnlockMethod.Pin, "481592")
        vault.failure = VaultFailure.KeyLost
        protection.confirm(Secret.of(PASSPHRASE))
        assertTrue(protection.state.value.ask!!.byPassphrase)
        // A vault left with its PIN alone sets a passphrase with it.
        val alone = FakeVault(listOf(UnlockMethod.Pin))
        val asked = protection(alone)
        asked.choose(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        asked.confirm(Secret.of("481592"))
        assertTrue(UnlockMethod.Passphrase in alone.on)
    }

    @Test
    fun thePinThatConfirmsCountsItsWaitDown() = runComposeUiTest {
        val vault = FakeVault(listOf(UnlockMethod.Pin, UnlockMethod.Passphrase))
        val protection = protection(vault)
        protection.change(UnlockMethod.Passphrase)
        protection.choose(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        vault.failure = VaultFailure.Unreadable
        protection.confirm(Secret.of("the old one"))
        setContent { QxTheme(strings = English) { com.getqxchat.ui.screens.ProtectionSheet(protection) } }
        vault.failure = VaultFailure.Wait(30_000)
        vault.pinOpensAt = 30_000
        type("481592")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(English.problem(Problem.Unexpected)).assertDoesNotExist()
        onNodeWithTag(Tags.PinWait).assertExists()
        onNodeWithText("0:30").assertExists()
        onNodeWithTag(Tags.PinPad).assertDoesNotExist()
        vault.now = 30_000
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag(Tags.PinWait).assertDoesNotExist()
        // The old passphrase opens after all: it is asked, and the PIN no longer confirms.
        vault.failure = VaultFailure.PassphraseOpens
        type("481592")
        onNodeWithTag(Tags.PinDone).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag(Tags.PinPad).assertDoesNotExist()
        onNodeWithTag(Tags.Passphrase).assertExists()
        onNodeWithText(English.problem(Problem.KeyNotGiven)).assertExists()
    }

    @Test
    fun aDeadPassphraseIsToldAfterAnOpeningWithoutIt() = runBlocking<Unit> {
        fun opened(by: UnlockMethod?, vararg answers: Boolean): Pair<FakeVault, Protection> {
            val vault = FakeVault(AllMethods).also { it.answers += answers.toList() }
            return vault to Protection(vault, CoroutineScope(Dispatchers.Unconfined), lookAgainMs = 20).also { it.opened(vault.inPlace(), by) }
        }
        val (vault, protection) = opened(UnlockMethod.Pin, false, false)
        val ask = withTimeout(10_000) { protection.state.first { it.ask != null } }.ask!!
        assertTrue(ask.lost && ask.unasked && !ask.byPassphrase)
        assertEquals(UnlockMethod.Passphrase to UnlockMethod.Pin, ask.method to ask.other)
        // Put off, then back at the next opening.
        protection.cancel()
        assertNull(protection.state.value.ask)
        vault.answers += listOf(false, false)
        protection.opened(vault.inPlace(), UnlockMethod.Biometric)
        withTimeout(10_000) { protection.state.first { it.ask?.other == UnlockMethod.Biometric } }
        // It opens, or was only silent once; an opening with it says enough.
        for ((by, answers, asked) in listOf(Triple(UnlockMethod.Pin, listOf(true), 1), Triple(UnlockMethod.Pin, listOf(false, true), 2), Triple(UnlockMethod.Passphrase, listOf(false, false), 0), Triple(null, listOf(false, false), 0))) {
            val (other, quiet) = opened(by, *answers.toBooleanArray())
            delay(300)
            assertNull(quiet.state.value.ask)
            assertEquals(asked, other.asked)
        }
        // Locked before the second look: nothing comes up over the lock screen.
        val (_, locked) = opened(UnlockMethod.Pin, false, false)
        locked.cancel()
        delay(300)
        assertNull(locked.state.value.ask)
    }

    @Test
    fun anErasureIsSaidToBeOfThisAccountOnly() {
        // A vault set aside stays: "QxChat's data" or "this device's data" would be false.
        for ((strings, account) in listOf(English to "this account’s", French to "de ce compte sur", Spanish to "de esta cuenta en", Russian to "этого аккаунта на", Polish to "tego konta")) {
            val texts = listOf(strings.unlock.eraseNote, strings.unlock.triesLeft(3), strings.problem(Problem.LastTry), strings.problem(Problem.Erased))
            for (text in texts) assertTrue(text, account in text)
        }
        // The passphrase is not "turned on again": a new one is chosen.
        val lost = Phase.Locked(UnlockMethod.Passphrase, Work.Running, null, AllMethods).after(VaultFailure.Unreadable, UnlockLimits())!!
        assertEquals(UnlockMethod.Biometric, lost.method)
        for (strings in listOf(English, French, Spanish, Russian, Polish)) {
            assertFalse(strings.problem(lost.problem!!) == strings.problem(Problem.MethodLost))
        }
        assertTrue("Choisis-en une nouvelle" in French.problem(lost.problem!!))
    }

    // Screenshots of every state, phone and desktop, light and dark; then the five languages checked for cut text.

    private val settings = SettingsState(
        "grace", "0".repeat(30), 1,
        AccountSettings(PrivacyProfile.Standard, true, false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        DeviceSettings(true, 500),
    )
    private val quiet = VaultActions({}, { _, _ -> }, {})

    private fun shoot(name: String, height: Float = 844f, scrollTo: String? = null, prepare: SkikoComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        fun run(file: String, w: Float, h: Float, dark: Boolean, strings: Strings, save: Boolean) = runSkikoComposeUiTest(Size(w, h)) {
            setContent { A11yScale {
                QxTheme(dark = dark, strings = strings) {
                    CompositionLocalProvider(LocalPlatform provides PlatformFeatures(screenPrivacy = true)) { Surface(Modifier.fillMaxSize()) { content() } }
                }
            }}
            waitForIdle()
            prepare()
            scrollTo?.let { onNodeWithTag(it).performScrollTo() }
            waitForIdle()
            assertAccessible(file)
            if (save) ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(shots, "$file${if (A11y.fontScale != 1f) "-large" else ""}-app.png"))
        }
        for ((size, w, h) in listOf(Triple("phone", 390f, height), Triple("desktop", 1440f, 1000f))) for (dark in listOf(false, true)) {
            run("unlock-$name-$size-${if (dark) "dark" else "light"}", w, h, dark, English, save = true)
        }
        for ((language, strings) in listOf("fr" to French, "es" to Spanish, "ru" to Russian, "pl" to Polish)) {
            run("unlock-$name-phone-$language", 390f, height, dark = false, strings, save = true)
            // A small phone, with the longest words.
            if (language == "ru" || language == "pl") run("unlock-$name-small-$language", 320f, 568f, dark = false, strings, save = true)
        }
    }

    private fun locked(method: UnlockMethod, problem: Problem? = null, methods: List<UnlockMethod> = AllMethods, work: Work = Work.Idle) =
        Phase.Locked(method, work, problem, methods)

    @Test fun shotsLockScreen() {
        shoot("locked-pin", prepare = { type("481") }) { LockedScreen(locked(UnlockMethod.Pin), quiet) }
        shoot("locked-pin-busy") { LockedScreen(locked(UnlockMethod.Pin, work = Work.Running), quiet) }
        shoot("locked-passphrase") { LockedScreen(locked(UnlockMethod.Passphrase), quiet) }
        shoot("locked-pin-wrong") { LockedScreen(locked(UnlockMethod.Pin, Problem.WrongPin), quiet) }
        shoot("locked-pin-wait") { LockedScreen(locked(UnlockMethod.Pin), VaultActions({}, { _, _ -> }, {}, pinWaitMs = { 299_000 })) }
        shoot("locked-biometric") { LockedScreen(locked(UnlockMethod.Biometric), quiet) }
        shoot("locked-biometric-cancelled") { LockedScreen(locked(UnlockMethod.Biometric, Problem.UnlockCancelled), quiet) }
        shoot("locked-key-not-given") { LockedScreen(locked(UnlockMethod.Passphrase, Problem.KeyNotGiven), quiet) }
        shoot("locked-pin-tries-left") { LockedScreen(locked(UnlockMethod.Pin, Problem.WrongPin).copy(triesLeft = 3), quiet) }
        shoot("locked-not-counted") { LockedScreen(locked(UnlockMethod.Passphrase, Problem.NotCounted), quiet) }
        shoot("locked-method-lost") { LockedScreen(locked(UnlockMethod.Passphrase, Problem.MethodLost, AllMethods - UnlockMethod.Biometric), quiet) }
        shoot("locked-only-passphrase") { LockedScreen(locked(UnlockMethod.Passphrase, Problem.OnlyPassphrase, listOf(UnlockMethod.Passphrase)), quiet) }
        shoot("locked-last-try") { LockedScreen(locked(UnlockMethod.Passphrase, Problem.LastTry), quiet) }
    }

    @Test fun shotsFirstRun() {
        for (method in AllMethods) {
            val state = Phase.CreateVault(AllMethods, method, Work.Idle, null)
            shoot("create-${method.name.lowercase()}") { CreateVaultScreen(state, quiet) }
            if (method != UnlockMethod.Pin) shoot("create-${method.name.lowercase()}-passphrase", prepare = { onNodeWithTag(Tags.Submit).performScrollTo().performClick() }) { CreateVaultScreen(state, quiet) }
        }
        shoot("create-keyring") { CreateVaultScreen(Phase.CreateVault(listOf(UnlockMethod.Passphrase, UnlockMethod.Keyring), UnlockMethod.Keyring, Work.Idle, null), quiet) }
        shoot("create-passphrases-differ") { CreateVaultScreen(Phase.CreateVault(listOf(UnlockMethod.Passphrase), UnlockMethod.Passphrase, Work.Idle, Problem.PassphrasesDiffer), quiet) }
        shoot("create-pin-choose") { CreateVaultScreen(Phase.CreateVault(AllMethods, UnlockMethod.Pin, Work.Idle, null, Secret.of(PASSPHRASE)), quiet) }
        shoot("create-pin-weak") { CreateVaultScreen(Phase.CreateVault(AllMethods, UnlockMethod.Pin, Work.Idle, Problem.WeakPin, Secret.of(PASSPHRASE)), quiet) }
        shoot("create-erased") { CreateVaultScreen(Phase.CreateVault(AllMethods, UnlockMethod.Passphrase, Work.Idle, Problem.Erased), quiet) }
    }

    @Test fun shotsSettings() {
        fun settings(name: String, vault: FakeVault) = protection(vault).let { p ->
            p.cancel()
            shoot("settings-$name", height = 1400f, scrollTo = Tags.unlockRow(UnlockMethod.Passphrase), prepare = { onNodeWithTag(Tags.More).performScrollTo().performClick(); waitForIdle() }) {
                SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}, protection = p), back = null, subject = "lock")
            }
        }
        settings("passphrase", FakeVault(listOf(UnlockMethod.Passphrase)))
        settings("all", FakeVault(AllMethods, erase = 10))
        settings("old-screen-lock", FakeVault(listOf(UnlockMethod.DeviceCredential)))
    }

    @Test fun shotsSheets() {
        fun sheet(name: String, ask: ProtectionAsk) = shoot("sheet-$name") { Column { ProtectionForm(ask, protection(FakeVault(AllMethods))) } }
        sheet("new-pin", ProtectionAsk(UnlockMethod.Pin, confirming = false, byPassphrase = true))
        sheet("pins-differ", ProtectionAsk(UnlockMethod.Pin, confirming = false, byPassphrase = true, problem = Problem.PinsDiffer))
        sheet("confirm", ProtectionAsk(UnlockMethod.Biometric, confirming = true, byPassphrase = true))
        sheet("confirm-wrong", ProtectionAsk(UnlockMethod.Biometric, confirming = true, byPassphrase = true, problem = Problem.WrongPassphrase))
        sheet("no-secure-hardware", ProtectionAsk(UnlockMethod.Pin, confirming = true, byPassphrase = true, problem = Problem.NoSecureHardware))
        sheet("new-passphrase", ProtectionAsk(UnlockMethod.Passphrase, confirming = false, byPassphrase = true))
        sheet("passphrase-lost", ProtectionAsk(UnlockMethod.Passphrase, confirming = false, byPassphrase = false, unasked = true, other = UnlockMethod.Pin, lost = true))
        val byPin = ProtectionAsk(UnlockMethod.Passphrase, confirming = true, byPassphrase = false, unasked = true, other = UnlockMethod.Pin, lost = true)
        sheet("confirm-by-pin", byPin)
        sheet("confirm-by-pin-lost", byPin.copy(unasked = false, lost = false, problem = Problem.PassphraseLost))
        shoot("sheet-confirm-by-pin-wait") { Column { ProtectionForm(byPin, protection(FakeVault(AllMethods).also { it.pinOpensAt = 29_000 })) } }
        // The question before erase-after-n-tries is set, pictured and audited like the sheets around it.
        protection(FakeVault(AllMethods)).let { p ->
            shoot("sheet-erase", prepare = {
                onNodeWithTag(Tags.More).performScrollTo().performClick()
                // "20 tries", whatever the language: the choices are 5, 10, 20, never.
                onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(Tags.EraseAfter)))[2].performScrollTo().performClick()
                waitForIdle()
                onNodeWithTag(Tags.EraseSheet).assertExists()
            }) { SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}, protection = p), back = null, subject = "lock") }
        }
        sheet("old-vault", ProtectionAsk(UnlockMethod.Passphrase, confirming = false, byPassphrase = false, unasked = true))
    }
}
