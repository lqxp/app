package com.getqxchat.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.SetAside
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.AsideActions
import com.getqxchat.ui.screens.CreateVaultScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.LockedScreen
import com.getqxchat.ui.screens.NewPassphrase
import com.getqxchat.ui.screens.OnboardingActions
import com.getqxchat.ui.screens.OnboardingScreen
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.VaultActions
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.SetAsideVaults
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val Three = listOf(UnlockMethod.Biometric, UnlockMethod.Pin, UnlockMethod.Passphrase)
private val AllStrings = listOf(English, French, Spanish, Russian, Polish)
private const val WORDS = "a passphrase of 2026 for tests"

/** What a page of the vault shows, and how it looks: the pile for a new vault, the lock's panel. */
@OptIn(ExperimentalTestApi::class)
class VaultLookTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }

    private fun window(w: Int, h: Int, text: Float = 1f, scale: Float = 1f, test: SkikoComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(size = Size(w * scale, h * scale), density = Density(scale, text), block = test)

    private fun ComposeUiTest.type(pin: String) = pin.forEach { onNodeWithTag(Tags.pinKey(it - '0')).performClick() }

    private fun locked(method: UnlockMethod, problem: Problem? = null, work: Work = Work.Idle, tries: Int? = null, methods: List<UnlockMethod> = Three, at: Long = 0) =
        Phase.Locked(method, work, problem, methods, at, tries)

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    private fun ComposeUiTest.words() = onRoot().fetchSemanticsNode().all().flatMap { n ->
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }

    private fun ComposeUiTest.bounds(tag: String): Rect = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** Dots counted on the pixels: the runs of ink on the line through their middle. */
    private fun ComposeUiTest.dots(): Int {
        val picture = onNodeWithTag(Tags.PinDots).captureToImage()
        val map = picture.toPixelMap()
        // Rings and discs both have ink on their top edge; the line just under it crosses each once.
        val rows = (0 until map.height).filter { y -> (0 until map.width).any { map[it, y] != map[map.width - 1, 0] } }
        val y = rows.first() + 1
        val ink = (0 until map.width).map { map[it, y] != map[map.width - 1, 0] }
        return ink.indices.count { ink[it] && (it == 0 || !ink[it - 1]) }
    }

    @Test
    fun theDotsAreSixRingsThenOneEach() = window(320, 640) {
        var state by mutableStateOf(locked(UnlockMethod.Pin))
        setContent { QxTheme(strings = English) { LockedScreen(state, VaultActions({}, { _, _ -> }, { it?.close() })) } }
        assertEquals("none typed", 6, dots())
        type("481592")
        waitForIdle()
        assertEquals("six", 6, dots())
        type("7")
        waitForIdle()
        assertEquals("seven", 7, dots())
        type("30481")
        waitForIdle()
        assertEquals("twelve", 12, dots())
        assertTrue(bounds(Tags.PinDots).right <= 320)
        onNodeWithTag(Tags.PinDone).performClick()
        state = locked(UnlockMethod.Pin, Problem.WrongPin)
        waitForIdle()
        assertEquals("after a wrong one", 6, dots())
    }

    @Test
    fun nothingTellsHowLongThePinIs() {
        for (strings in AllStrings) window(390, 844) {
            setContent { QxTheme(strings = strings) { LockedScreen(locked(UnlockMethod.Pin), VaultActions({}, { _, _ -> }, {})) } }
            val words = words()
            assertTrue("$words", words.none { Regex("""\d\d|\b6 |\d ?/ ?\d""").containsMatchIn(it) })
            onNodeWithTag(Tags.PinDone).assertIsNotEnabled()
            type("48159")
            onNodeWithTag(Tags.PinDone).assertIsNotEnabled()
            type("2")
            onNodeWithTag(Tags.PinDone).assertIsEnabled()
        }
    }

    @Test
    fun everyOtherWayIsThereOnceAndWhole() {
        for (strings in AllStrings) for (text in listOf(1f, 2f)) for (method in Three) window(320, 568, text) {
            setContent { QxTheme(strings = strings) { LockedScreen(locked(method), VaultActions({}, { _, _ -> }, {})) } }
            for (other in Three) assertEquals("$other on $method", if (other == method) 0 else 1, onAllNodesWithTag(Tags.useMethod(other)).fetchSemanticsNodes().size)
            for (other in Three - method) assertTrue(bounds(Tags.useMethod(other)).run { left >= 0 && right <= 320 })
            assertAccessible("lock-$method-$text")
        }
    }

    @Test
    fun whileItChecksOnlyTheMarkIsNew() {
        for (method in Three) window(390, 844) {
            var state by mutableStateOf(locked(method))
            var sent = 0
            setContent { QxTheme(strings = English) { LockedScreen(state, VaultActions({}, { _, _ -> }, { it?.close(); sent++ })) } }
            val button = if (method == UnlockMethod.Pin) Tags.PinDone else Tags.Submit
            if (method == UnlockMethod.Pin) type("481592")
            if (method == UnlockMethod.Passphrase) onNodeWithTag(Tags.Passphrase).performTextInput(WORDS)
            val tags = listOf(button) + (Three - method).map(Tags::useMethod) + if (method == UnlockMethod.Pin) listOf(Tags.PinDots, Tags.pinKey(5)) else emptyList()
            val before = tags.map { bounds(it) }
            // The finger was asked for at once already.
            val first = if (method == UnlockMethod.Biometric) 1 else 0
            assertEquals(first, sent)
            onNodeWithTag(button).performClick()
            assertEquals(first + 1, sent)
            state = locked(method, work = Work.Running)
            mainClock.advanceTimeBy(600)
            assertEquals("$method", before, tags.map { bounds(it) })
            if (method != UnlockMethod.Biometric) onNodeWithTag(Tags.Working, useUnmergedTree = true).assertExists()
            onNodeWithTag(button).assertIsNotEnabled().performClick()
            assertEquals("a second press sends nothing", first + 1, sent)
        }
    }

    @Test
    fun everyErrorIsATitleThenWhatIsTrue() {
        val cases = listOf(
            locked(UnlockMethod.Pin, Problem.WrongPin) to listOf("Code faux"),
            locked(UnlockMethod.Pin, Problem.WrongPin, tries = 2) to listOf("Code faux", French.unlock.triesLeft(2)),
            locked(UnlockMethod.Pin, Problem.LastTry, tries = 1) to listOf("Dernier essai", French.unlock.said(Problem.LastTry)!!.sentence!!),
            locked(UnlockMethod.Passphrase, Problem.WrongPassphrase) to listOf("Phrase fausse"),
            locked(UnlockMethod.Passphrase, Problem.OnlyPassphrase, methods = listOf(UnlockMethod.Passphrase)) to listOf("Trop d’erreurs", "Seule ta phrase secrète ouvre QxChat maintenant."),
            locked(UnlockMethod.Passphrase, Problem.MethodLost, methods = Three.drop(1)) to listOf("Empreinte perdue"),
            locked(UnlockMethod.Passphrase, Problem.MethodLost, methods = Three.takeLast(1)) to listOf("Ouvre autrement"),
            locked(UnlockMethod.Biometric, Problem.UnlockCancelled) to listOf("Empreinte annulée", "Toucher pour réessayer"),
        )
        for ((state, expected) in cases) window(390, 844) {
            setContent { QxTheme(strings = French) { Fingerprint { LockedScreen(state, VaultActions({}, { _, _ -> }, {})) } } }
            for (line in expected) onNodeWithText(line).assertExists()
            if (state.triesLeft == null) assertTrue("no number without a count", words().none { Regex("essai.*\\d|\\d.*essai").containsMatchIn(it) })
            if (state.problem == Problem.OnlyPassphrase) for (gone in Three.take(2)) onNodeWithTag(Tags.useMethod(gone)).assertDoesNotExist()
        }
    }

    /** A phone whose biometrics are a fingerprint only, as in the approved pictures. */
    @Composable
    private fun Fingerprint(content: @Composable () -> Unit) = CompositionLocalProvider(LocalPlatform provides PlatformFeatures(onlyFingerprint = true), content = content)

    @Test
    fun aPhoneThatMayUseTheFaceSaysBoth() {
        val texts = mapOf(English to "face", French to "visage", Spanish to "cara", Russian to "лицом", Polish to "twarzą")
        for ((strings, face) in texts) for (finger in listOf(true, false)) window(320, 568, 2f) {
            var state by mutableStateOf(locked(UnlockMethod.Biometric))
            val lock = @Composable { LockedScreen(state, VaultActions({}, { _, _ -> }, {})) }
            setContent { QxTheme(strings = strings) { if (finger) Fingerprint(lock) else lock() } }
            assertEquals("the button, ${strings.unlock.openBiometric}", !finger, words().any { face in it && it != strings.unlock.biometric })
            assertAccessible("lock-face-$finger")
            if (finger) return@window
            for ((method, problem) in listOf(UnlockMethod.Biometric to Problem.UnlockCancelled, UnlockMethod.Pin to Problem.MethodLost)) {
                state = locked(method, problem, methods = if (method == UnlockMethod.Pin) Three.drop(1) else Three)
                waitForIdle()
                onNodeWithText(strings.unlock.biometricCancelled).assertDoesNotExist()
                onNodeWithText(strings.unlock.biometricLost).assertDoesNotExist()
            }
        }
    }

    /** The line of dots or letters as it is laid out, against the room it has. */
    @Test
    fun aLongPassphraseNeverLosesItsFirstDot() {
        for (lock in listOf(true, false)) for (text in listOf(1f, 2f)) window(320, 640, text) {
            val tag = Tags.Passphrase
            setContent {
                QxTheme(strings = English) {
                    if (lock) LockedScreen(locked(UnlockMethod.Passphrase), VaultActions({}, { _, _ -> }, {}))
                    else CreateVaultScreen(Phase.CreateVault(Three.takeLast(1), UnlockMethod.Passphrase, Work.Idle, null), VaultActions({}, { _, _ -> }, {}))
                }
            }
            onNodeWithTag(tag).performTextInput("w".repeat(45))
            mainClock.advanceTimeBy(3_000)
            val field = onNodeWithTag(tag).fetchSemanticsNode()
            val laid = mutableListOf<TextLayoutResult>()
            field.config[SemanticsActions.GetTextLayoutResult].action!!(laid)
            val line = laid.single().run { getLineRight(0) - getLineLeft(0) }
            // 22 dp of margin before the text, 48 of button after it.
            assertTrue("lock $lock, text $text: $line of ${field.size.width}", line <= field.size.width - 22)
        }
    }

    /** Everything a service that reads the screen may ask of the page. */
    private fun ComposeUiTest.readable(): String = listOf(true, false).flatMap { onRoot(useUnmergedTree = it).fetchSemanticsNode().all() }.flatMap { n -> n.config.map { "${it.key.name}=${it.value}" } }.joinToString("\n")

    @Test
    fun aServiceThatReadsTheScreenGetsDotsOnly() {
        val secret = "zebra-quartz"
        val quiet = VaultActions({}, { _, _ -> }, {})
        val pages = mapOf<String, @Composable () -> Unit>(
            "lock" to { LockedScreen(locked(UnlockMethod.Passphrase), quiet) },
            "new vault" to { CreateVaultScreen(Phase.CreateVault(Three.takeLast(1), UnlockMethod.Passphrase, Work.Idle, null), quiet) },
            "sign in" to { OnboardingScreen(Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null, unfinished = "lea"), OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> })) },
            "protection" to { NewPassphrase(remember { TextFieldState() }, remember { TextFieldState() }, true) },
        )
        for ((name, page) in pages) window(390, 844) {
            setContent { QxTheme(strings = English) { page() } }
            val tag = if (name == "sign in") Tags.Password else Tags.Passphrase
            mainClock.autoAdvance = false
            onNodeWithTag(tag).performTextInput(secret)
            // Also while the last letter still shows.
            repeat(3) {
                mainClock.advanceTimeByFrame()
                assertFalse("$name:\n${readable()}", secret in readable())
                assertEquals(name, "•".repeat(secret.length), onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
            }
            mainClock.autoAdvance = true
            assertTrue(name, SemanticsProperties.Password in onNodeWithTag(tag).fetchSemanticsNode().config)
            if (name == "protection") return@window
            // The eye was pressed: what is on the screen may be read.
            onAllNodesWithContentDescription(English.arrival.showPassword)[0].performClick()
            waitForIdle()
            assertEquals(name, secret, onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        }
    }

    @Test
    fun theFingerIsAskedForAtOnceAndOnlyOnce() = window(390, 844) {
        var asked = 0
        var state by mutableStateOf(locked(UnlockMethod.Biometric))
        setContent { QxTheme(strings = English) { LockedScreen(state, VaultActions({}, { _, _ -> }, { assertEquals(null, it); asked++ })) } }
        waitForIdle()
        assertEquals(1, asked)
        state = locked(UnlockMethod.Biometric, work = Work.Running)
        waitForIdle()
        state = locked(UnlockMethod.Biometric, Problem.UnlockCancelled)
        waitForIdle()
        assertEquals("dismissed: it waits for the button", 1, asked)
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals(2, asked)
        state = locked(UnlockMethod.Passphrase)
        waitForIdle()
        assertEquals("a passphrase is never sent by itself", 2, asked)
    }

    /** The ground at the foot of the window, where nothing is written. */
    private fun ComposeUiTest.ground() = onRoot().captureToImage().toPixelMap().let { it[it.width / 2, it.height - 4] }

    @Test
    fun redIsForErrorsAndLeavesWithTheNextDigit() = window(390, 844) {
        var state by mutableStateOf(locked(UnlockMethod.Pin))
        setContent { QxTheme(Appearance(theme = ThemeChoice.Dark), strings = English) { LockedScreen(state, VaultActions({}, { _, _ -> }, {})) } }
        val calm = ground()
        state = locked(UnlockMethod.Pin, Problem.WrongPin)
        waitForIdle()
        val red = ground()
        assertTrue("red", red.red > red.blue * 1.5f && red != calm)
        type("4")
        waitForIdle()
        assertEquals(calm, ground())
        state = locked(UnlockMethod.Pin, Problem.UnlockCancelled)
        waitForIdle()
        assertEquals("giving up is no error", calm, ground())
    }

    // ---- pictures, to look at

    private fun picture(name: String, strings: Strings = French, setUp: ComposeUiTest.() -> Unit = {}, screen: @androidx.compose.runtime.Composable () -> Unit) {
        for ((size, w, h, text) in listOf(Frame("", 390, 844, 1f), Frame("-320", 320, 568, 1f), Frame("-large", 390, 844, 2f), Frame("-wide", 1240, 740, 1f)))
            for (mode in listOf(ThemeChoice.Dark, ThemeChoice.Light)) {
                // Light on a phone and on a computer; the narrow and the large ones differ by their size only.
                if (mode == ThemeChoice.Light && size in listOf("-320", "-large")) continue
                window(w, h, text, if (w > 1000) 1f else 2f) {
                    setContent { QxTheme(Appearance(theme = mode), strings = strings) { screen() } }
                    setUp()
                    mainClock.advanceTimeBy(700)
                    ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "look-$name$size-${mode.name.lowercase()}.png"))
                }
            }
    }

    /** What keeps moving stops under the test's clock: these are drawn frame by frame, [at] these milliseconds. */
    private fun moving(name: String, at: List<Int>, screen: @androidx.compose.runtime.Composable (ms: Int) -> Unit) {
        var ms by mutableStateOf(0)
        val scene = ImageComposeScene(780, 1688, Density(2f)) { QxTheme(Appearance(theme = ThemeChoice.Dark), strings = French) { Surface { screen(ms) } } }
        try {
            for (t in 0..at.last() step 16) {
                ms = t
                val image = scene.render(t * 1_000_000L)
                if (at.any { it in t until t + 16 }) File(shots, "look-$name-$t.png").writeBytes(image.encodeToData()!!.bytes)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun picturesOfWhatMoves() {
        for (method in listOf(UnlockMethod.Pin, UnlockMethod.Passphrase)) {
            moving("moving-lock-$method", listOf(800)) { LockedScreen(locked(method, work = Work.Running), VaultActions({}, { _, _ -> }, {})) }
        }
        val idle = Phase.CreateVault(Three, UnlockMethod.Pin, Work.Idle, null)
        moving("moving-working", listOf(1200)) { CreateVaultScreen(idle.copy(work = Work.Running), VaultActions({}, { _, _ -> }, {})) }
        val pin = idle.copy(passphrase = Secret.of(WORDS))
        moving("moving-pages", listOf(600, 740, 900, 1700, 1900)) { ms ->
            CreateVaultScreen(if (ms in 600..1600) pin else idle, VaultActions({}, { _, _ -> }, {}))
        }
    }

    private data class Frame(val name: String, val w: Int, val h: Int, val text: Float)

    @Test
    fun picturesOfTheLock() {
        fun lock(name: String, state: Phase.Locked, wait: Long = 0, setUp: ComposeUiTest.() -> Unit = {}) =
            picture("lock-$name", setUp = setUp) { Fingerprint { LockedScreen(state, VaultActions({}, { _, _ -> }, {}, pinWaitMs = { wait })) } }
        lock("pin", locked(UnlockMethod.Pin))
        lock("pin-typed", locked(UnlockMethod.Pin)) { type("4815927") }
        lock("pin-wrong", locked(UnlockMethod.Pin, Problem.WrongPin, tries = 2))
        lock("pin-running", locked(UnlockMethod.Pin, work = Work.Running))
        lock("pin-wait", locked(UnlockMethod.Pin, Problem.WrongPin, at = 61_000), 61_000)
        lock("pin-last", locked(UnlockMethod.Pin, Problem.LastTry, tries = 1))
        lock("finger", locked(UnlockMethod.Biometric))
        picture("lock-finger-or-face") { LockedScreen(locked(UnlockMethod.Biometric), VaultActions({}, { _, _ -> }, {})) }
        lock("finger-cancelled", locked(UnlockMethod.Biometric, Problem.UnlockCancelled))
        lock("words", locked(UnlockMethod.Passphrase))
        lock("words-typed", locked(UnlockMethod.Passphrase)) { onNodeWithTag(Tags.Passphrase).performTextInput(WORDS) }
        lock("words-wrong", locked(UnlockMethod.Passphrase, Problem.WrongPassphrase))
        lock("words-only", locked(UnlockMethod.Passphrase, Problem.OnlyPassphrase, methods = listOf(UnlockMethod.Passphrase)))
        lock("words-running", locked(UnlockMethod.Passphrase, work = Work.Running))
    }

    @Test
    fun picturesOfTheNewVault() {
        fun page(name: String, state: Phase.CreateVault, aside: AsideActions? = null, setUp: ComposeUiTest.() -> Unit = {}) =
            picture("new-$name", setUp = setUp) { CreateVaultScreen(state, VaultActions({}, { _, _ -> }, {}, aside = aside)) }
        val idle = Phase.CreateVault(Three, UnlockMethod.Biometric, Work.Idle, null)
        page("choice", idle)
        page("choice-lost", idle.copy(problem = Problem.NoSecureHardware))
        page("choice-aside", idle, AsideActions(SetAsideVaults(listOf(SetAside("v", 1_766_000_000_000))), {}, {}))
        val next: ComposeUiTest.() -> Unit = { onNodeWithTag(Tags.Submit).performClick(); waitForIdle() }
        page("words", idle, setUp = next)
        page("words-typed", idle) {
            next()
            for (field in listOf(Tags.Passphrase, Tags.PassphraseAgain)) onNodeWithTag(field).performTextInput(WORDS)
        }
        page("words-differ", idle.copy(problem = Problem.PassphrasesDiffer), setUp = next)
        page("words-weak", idle.copy(problem = Problem.WeakPassphrase), setUp = next)
        val pin = idle.copy(method = UnlockMethod.Pin, passphrase = Secret.of(WORDS))
        page("pin", pin)
        page("pin-again", pin) { type("481592"); onNodeWithTag(Tags.PinDone).performClick() }
        page("pin-differ", pin.copy(problem = Problem.PinsDiffer))
        page("working", idle.copy(work = Work.Running))
    }
}
