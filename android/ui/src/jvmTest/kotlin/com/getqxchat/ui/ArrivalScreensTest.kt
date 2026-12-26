package com.getqxchat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.AtNameScreen
import com.getqxchat.ui.screens.AtNames
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.OnboardingActions
import com.getqxchat.ui.screens.OnboardingScreen
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.RecoveryActions
import com.getqxchat.ui.screens.RecoveryScreen
import com.getqxchat.ui.screens.StartingScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.atNameFits
import com.getqxchat.ui.screens.loginFits
import com.getqxchat.ui.screens.wordsFile
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val WORDS = "harbor velvet copper ginger lunar meadow pencil anchor timber violin orange castle rocket winter saddle marble bridge candle forest pepper island ladder mirror sunset"

private const val INVITATION = "https://host.example/app/signup#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"

@OptIn(ExperimentalTestApi::class)
class ArrivalScreensTest {
    private val out = File(System.getenv("QXP_SHOTS") ?: "${System.getProperty("user.dir")}/build/screenshots/arrival").apply { mkdirs() }
    private val a = English.arrival

    private fun ComposeUiTest.screen(platform: PlatformFeatures = PlatformFeatures(), content: @Composable () -> Unit) = setContent {
        QxTheme { CompositionLocalProvider(LocalPlatform provides platform) { Surface(Modifier.size(390.dp, 844.dp)) { content() } } }
    }

    private fun Secret.text() = withBytes { it.decodeToString() }
    private fun ComposeUiTest.type(tag: String, text: String) = onNodeWithTag(tag).performTextReplacement(text)
    private fun ComposeUiTest.press(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()
    private fun ComposeUiTest.holds(tag: String, text: String) =
        onNodeWithTag(tag).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text)))

    private fun setup(step: RecoveryStep = RecoveryStep.Write, saved: Boolean = false, again: Boolean = false, problem: Problem? = null, work: Work = Work.Idle) =
        Phase.RecoverySetup(Secret.words(WORDS), listOf(2, 11, 20), step, work, problem, saved, again)

    // ---- The words ----

    @Test
    fun onlyAFileReallySavedOpensTheWay() = runComposeUiTest {
        var phase by mutableStateOf(setup())
        var answer: Boolean? = null
        var file = ""
        var gone = 0
        screen(PlatformFeatures(saveFile = { _, bytes -> file = bytes.decodeToString(); answer })) {
            RecoveryScreen(phase, RecoveryActions({}, {}, {}, saved = { phase = setup(saved = true) }, confirmSaved = { gone++ }))
        }
        onNodeWithTag(Tags.Submit).assertDoesNotExist()
        press(Tags.SaveWords)
        onNodeWithTag(Tags.Submit).assertDoesNotExist()
        onNodeWithText(a.downloadFailed).assertDoesNotExist()
        answer = false
        press(Tags.SaveWords)
        onNodeWithText(a.downloadFailed).assertExists()
        onNodeWithTag(Tags.Submit).assertDoesNotExist()
        answer = true
        press(Tags.SaveWords)
        onNodeWithText(a.downloadFailed).assertDoesNotExist()
        onNodeWithTag(Tags.Submit).assertIsEnabled()
        assertEquals(0, gone)
        press(Tags.Submit)
        assertEquals(1, gone)
        assertTrue(file.contains("1. harbor\n") && file.contains("24. sunset\n"))
    }

    @Test
    fun aRefusalBringsTheSameWordsBackWithItsError() = runComposeUiTest {
        val start = setup(saved = true)
        var phase by mutableStateOf(start)
        screen { RecoveryScreen(phase, RecoveryActions({}, {}, {})) }
        phase = start.copy(work = Work.Running)
        mainClock.advanceTimeBy(1_000)
        onNodeWithTag("${Tags.RecoveryWord}-0").assertDoesNotExist()
        onNodeWithTag(Tags.Working).assertExists()
        phase = start.copy(problem = Problem.Network)
        mainClock.advanceTimeBy(1_000)
        onNodeWithText(English.problem(Problem.Network)).assertExists()
        onNodeWithTag("${Tags.RecoveryWord}-0").assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("1. harbor"))))
        onNodeWithText(a.oldFile).assertDoesNotExist()
        onNodeWithTag(Tags.Submit).assertIsEnabled()
    }

    @Test
    fun wordsShownAgainSayTheOldFileIsVoid() = runComposeUiTest {
        var phase by mutableStateOf(setup())
        screen { RecoveryScreen(phase, RecoveryActions({}, {}, {})) }
        onNodeWithText(a.oldFile).assertDoesNotExist()
        phase = setup(again = true)
        onNodeWithText(a.oldFile).assertExists()
    }

    @Test
    fun theFileHasOneWordALine() {
        assertEquals("QxChat\n\n1. abandon\n2. ability\n", wordsFile(listOf("abandon", "ability")).decodeToString())
    }

    // ---- Sign-up ----

    @Test
    fun aNewPasswordIsTypedTwice() = runComposeUiTest {
        var sent: String? = null
        screen { OnboardingScreen(Phase.Onboarding(OnboardingMode.Create, Work.Idle, null), OnboardingActions({}, { _, p, _ -> sent = p.text() }, { _, _ -> }, { _, _, _ -> }, invited = true)) }
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.Login, "lea.m")
        type(Tags.DisplayName, "Léa")
        press(Tags.Submit)
        type(Tags.Password, "short")
        type(Tags.PasswordAgain, "short")
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.Password, "long enough now")
        type(Tags.PasswordAgain, "long enough")
        onNodeWithText(a.passwordsDiffer).assertDoesNotExist()
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.PasswordAgain, "long enoughh")
        onNodeWithText(a.passwordsDiffer).assertExists()
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.PasswordAgain, "long enough now")
        press(Tags.Submit)
        assertEquals("long enough now", sent)
    }

    @Test
    fun aRecoveredAccountTypesItsNewPasswordTwice() = runComposeUiTest {
        var sent = 0
        screen { OnboardingScreen(Phase.Onboarding(OnboardingMode.Recover, Work.Idle, null), OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> sent++ })) }
        type(Tags.Login, "lea.m")
        type(Tags.Words, WORDS.substringBeforeLast(' '))
        onNodeWithText(a.wordCount(23)).assertExists()
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.Words, WORDS)
        press(Tags.Submit)
        type(Tags.Password, "long enough now")
        type(Tags.PasswordAgain, "something else")
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.PasswordAgain, "long enough now")
        press(Tags.Submit)
        assertEquals(1, sent)
    }

    @Test
    fun aTakenLoginComesBackWithTheRestKept() = runComposeUiTest {
        var phase by mutableStateOf(Phase.Onboarding(OnboardingMode.Create, Work.Idle, null))
        val sent = mutableListOf<String>()
        screen { OnboardingScreen(phase, OnboardingActions({}, { l, p, n -> sent += "$l ${p.text()} $n" }, { _, _ -> }, { _, _, _ -> }, invited = true)) }
        type(Tags.Login, "lea")
        type(Tags.DisplayName, "Léa")
        press(Tags.Submit)
        type(Tags.Password, "long enough now")
        type(Tags.PasswordAgain, "long enough now")
        press(Tags.Submit)
        phase = phase.copy(work = Work.Running)
        waitForIdle()
        phase = phase.copy(work = Work.Idle, problem = Problem.LoginTaken)
        waitForIdle()
        onNodeWithText(a.taken).assertIsDisplayed()
        holds(Tags.DisplayName, "Léa")
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.Login, "lea.m")
        onNodeWithText(a.taken).assertDoesNotExist()
        press(Tags.Submit)
        press(Tags.Submit)
        assertEquals(listOf("lea long enough now Léa", "lea.m long enough now Léa"), sent)
    }

    @Test
    fun anAccountLeftHalfWayAsksItsPasswordAlone() = runComposeUiTest {
        var sent: Pair<String, String>? = null
        screen {
            OnboardingScreen(Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null, unfinished = "lea.m"), OnboardingActions({}, { _, _, _ -> }, { l, p -> sent = l to p.text() }, { _, _, _ -> }))
        }
        onNodeWithText(a.oldFile).assertIsDisplayed()
        onNodeWithTag(Tags.Login).assertDoesNotExist()
        type(Tags.Password, "long enough now")
        press(Tags.Submit)
        assertEquals("lea.m" to "long enough now", sent)
        holds(Tags.Password, "")
    }

    @Test
    fun aRefusedSignInIsSaidUntilSomethingIsTyped() = runComposeUiTest {
        var phase by mutableStateOf(Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null))
        screen { OnboardingScreen(phase, OnboardingActions({}, { _, _, _ -> }, { _, p -> p.close() }, { _, _, _ -> })) }
        press(Tags.HaveAccount)
        type(Tags.Login, "lea.m")
        type(Tags.Password, "a wrong one")
        press(Tags.Submit)
        phase = phase.copy(work = Work.Running)
        waitForIdle()
        phase = phase.copy(work = Work.Idle, problem = Problem.WrongCredentials)
        waitForIdle()
        onNodeWithText(a.refused).assertIsDisplayed()
        holds(Tags.Login, "lea.m")
        type(Tags.Password, "another")
        onNodeWithText(a.refused).assertDoesNotExist()
    }

    @Test
    fun workUnderThreeTenthsOfASecondShowsNoCube() = runComposeUiTest {
        var phase by mutableStateOf(Phase.Onboarding(OnboardingMode.Create, Work.Idle, null))
        screen { OnboardingScreen(phase, OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> }, invited = true)) }
        waitForIdle()
        mainClock.autoAdvance = false
        phase = phase.copy(work = Work.Running)
        mainClock.advanceTimeBy(250)
        onNodeWithTag(Tags.Working).assertDoesNotExist()
        onNodeWithTag(Tags.Login).assertExists()
        mainClock.advanceTimeBy(500)
        onNodeWithTag(Tags.Working).assertExists()
    }

    @Test
    fun aPhotoIsOptionalAndSaidWhenItCannotServe() = runComposeUiTest {
        val picture = png()
        var picked: ByteArray? = byteArrayOf(1)
        var kept: ByteArray? = null
        var made = 0
        screen(PlatformFeatures(pickImage = { picked })) {
            OnboardingScreen(
                Phase.Onboarding(OnboardingMode.Create, Work.Idle, null),
                OnboardingActions({}, { _, _, _ -> made++ }, { _, _ -> }, { _, _, _ -> }, choosePhoto = { b -> b.takeIf { it.size > 1 }?.also { kept = it } }, invited = true),
            )
        }
        type(Tags.Login, "lea.m")
        type(Tags.DisplayName, "Léa")
        press(Tags.Submit)
        type(Tags.Password, "long enough now")
        type(Tags.PasswordAgain, "long enough now")
        press(Tags.Submit)
        assertEquals("the account waits for the photo page", 0, made)
        press(Tags.ChoosePhoto)
        onNodeWithText(a.photoRefused).assertExists()
        picked = picture
        press(Tags.ChoosePhoto)
        onNodeWithText(a.photoRefused).assertDoesNotExist()
        onNodeWithText(a.changePhoto).assertExists()
        assertArrayEquals(picture, kept)
        press(Tags.Submit)
        assertEquals(1, made)
    }

    @Test
    fun aRefusedInvitationIsReplacedWithoutTypingAgain() = runComposeUiTest {
        var phase by mutableStateOf(Phase.Onboarding(OnboardingMode.Create, Work.Idle, null))
        var invited by mutableStateOf(true)
        var sent = 0
        val links = mutableListOf<String>()
        screen {
            OnboardingScreen(phase, OnboardingActions({}, { _, _, _ -> sent++ }, { _, _ -> }, { _, _, _ -> }, invited = invited, invite = { links += it.toString(); invited = true; true }))
        }
        onNodeWithText(a.invitationReady).assertIsDisplayed()
        toPhoto()
        assertEquals(1, sent)
        invited = false
        phase = phase.copy(problem = Problem.InvitationRefused)
        waitForIdle()
        onNodeWithText(English.problem(Problem.InvitationRefused)).assertIsDisplayed()
        onNodeWithTag(Tags.NoInvitation).assertDoesNotExist()
        type(Tags.Invitation, INVITATION.dropLast(3))
        onNodeWithText(a.invitationCut).assertExists()
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.Invitation, INVITATION)
        press(Tags.Submit)
        assertEquals(listOf(INVITATION), links)
        assertEquals("sent again at once, nothing typed twice", 2, sent)
    }

    @Test
    fun aLinkOpenedOnAFirstPageLeadsToTheSignUp() = runComposeUiTest {
        var invited by mutableStateOf(false)
        screen { OnboardingScreen(Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null), OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> }, invited = invited)) }
        press(Tags.CreateAccount)
        onNodeWithTag(Tags.Invitation).assertExists()
        invited = true
        waitForIdle()
        onNodeWithTag(Tags.DisplayName).assertExists()
        onNodeWithText(a.invitationReady).assertIsDisplayed()
    }

    @Test
    fun aLinkOpenedWhileSigningInLeavesThatPasswordBehind() = runComposeUiTest {
        var invited by mutableStateOf(false)
        screen { OnboardingScreen(Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null), OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> }, invited = invited)) }
        press(Tags.HaveAccount)
        type(Tags.Password, "the old password")
        invited = true
        waitForIdle()
        toPassword()
        // Only the second field is typed: had the old password stayed, the two would match.
        type(Tags.PasswordAgain, "the old password")
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
    }

    @Test
    fun aTakenLoginMayBeOnesOwn() = runComposeUiTest {
        screen { Arrival(OnboardingMode.Create, Problem.LoginTaken) }
        press(Tags.Mine)
        onNodeWithTag(Tags.Forgot).assertExists()
    }

    @Test
    fun loginsAreJudgedAsTheCoreDoes() {
        for (good in listOf("ab", "lea.m", " lea.m ", "é".repeat(64))) assertTrue(good, loginFits(good))
        for (bad in listOf("", "a", "lea m", "a\u0007b", "a".repeat(65))) assertFalse(bad, loginFits(bad))
    }

    // ---- The public name, and the friend ----

    private class FakeNames(val taken: Set<String> = setOf("lea"), val claims: Boolean? = true) : AtNames {
        val asked = mutableListOf<String>()
        override suspend fun check(name: String): Boolean { asked += name; return name !in taken }
        override suspend fun claim(name: String) = claims
    }

    @Test
    fun publicNamesFollowTheRule() {
        for (good in listOf("ab", "a1", "lea.m", "lea_m", "a.b_c", "42")) assertTrue(good, atNameFits(good))
        for (bad in listOf("", "a", ".ab", "ab.", "_a", "a__b", "a._b", "a b", "léa", "a-b", "a\n", "ab\n")) assertFalse(bad, atNameFits(bad))
    }

    @Test
    fun aPublicNameIsCheckedWhileTypedThenClaimed() = runComposeUiTest {
        val names = FakeNames()
        var done: String? = "nothing yet"
        screen { AtNameScreen(names) { done = it } }
        type(Tags.AtName, "lea.")
        mainClock.advanceTimeBy(1_000)
        onNodeWithText(a.atRule).assertExists()
        assertEquals("a name against the rule is not asked", emptyList<String>(), names.asked)
        type(Tags.AtName, "lea")
        mainClock.advanceTimeBy(1_000)
        onNodeWithText(a.taken).assertExists()
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        type(Tags.AtName, "lea.m")
        onNodeWithTag(Tags.Submit).assertIsNotEnabled()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText(a.atFree).assertExists()
        press(Tags.Submit)
        waitForIdle()
        assertEquals("lea.m", done)
        press(Tags.Later)
        assertEquals(null, done)
    }

    @Test
    fun aNameTakenMeanwhileIsSaid() = runComposeUiTest {
        var done = false
        screen { AtNameScreen(FakeNames(claims = false)) { done = true } }
        type(Tags.AtName, "lea.m")
        mainClock.advanceTimeBy(1_000)
        press(Tags.Submit)
        waitForIdle()
        onNodeWithText(a.taken).assertExists()
        assertFalse(done)
    }

    // ---- The look ----

    /** The colour the sheet has beside its title. */
    private fun ComposeUiTest.ground(title: String): Color {
        val box = onNode(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNode().boundsInRoot
        return onRoot().captureToImage().toPixelMap()[4, box.center.y.toInt()]
    }

    private val Color.isRed get() = red > blue * 1.5f && red > green * 1.5f

    @Test
    fun anErrorIsTheTitleOfARedSheetAndNothingElseIsRed() {
        fun page(calm: String, wrong: String, problem: Problem?, mode: OnboardingMode, drive: ComposeUiTest.() -> Unit = {}, after: ComposeUiTest.() -> Unit = {}) = runDesktopComposeUiTest(390, 844) {
            var said by mutableStateOf<Problem?>(null)
            setContent { QxTheme(dark = true, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { Arrival(mode, said) } } }
            drive()
            waitForIdle()
            assertFalse(calm, ground(calm).isRed)
            said = problem
            after()
            waitForIdle()
            assertTrue(wrong, ground(wrong).isRed)
            onNode(hasText(calm) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertDoesNotExist()
        }
        page(a.whoTitle, a.taken, Problem.LoginTaken, OnboardingMode.Create)
        page(a.signInTitle, a.refused, Problem.WrongCredentials, OnboardingMode.SignIn, { press(Tags.HaveAccount) })
        page(a.recoverTitle, a.wrongWord, Problem.WrongWords, OnboardingMode.Recover)
        page(a.recoverTitle, a.networkByTor, Problem.Network, OnboardingMode.Recover)
        page(a.passwordTitle, a.passwordsDiffer, null, OnboardingMode.Create, { toPassword() }, { type(Tags.Password, "long enough now"); type(Tags.PasswordAgain, "other") })
    }

    @Test
    fun aServerOutOfReachThroughTorLeadsToTheSwitch() {
        for ((mode, unfinished) in listOf(OnboardingMode.Create to null, OnboardingMode.Recover to null, OnboardingMode.SignIn to "lea.m")) runDesktopComposeUiTest(390, 844) {
            var tor by mutableStateOf(true)
            setContent {
                QxTheme(strings = English) {
                    Surface(Modifier.size(390.dp, 844.dp)) {
                        OnboardingScreen(
                            Phase.Onboarding(mode, Work.Idle, Problem.Network, unfinished),
                            OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> }, useTor = tor, setTor = { tor = it }, invited = true),
                        )
                    }
                }
            }
            onNodeWithText(a.networkByTor).assertIsDisplayed()
            press(Tags.NetworkRow)
            waitForIdle()
            onNodeWithTag(Tags.setting("NW02")).performClick()
            waitForIdle()
            assertFalse(tor)
            // Without Tor it is the network itself.
            onNodeWithText(a.networkByTor).assertDoesNotExist()
            onNodeWithText(English.problem(Problem.Network)).assertExists()
            onNodeWithTag(Tags.NetworkRow).assertDoesNotExist()
        }
    }

    @Test
    fun theOneMainButtonIsWhiteOrBlackAndAsWideAsThePage() {
        for (dark in listOf(true, false)) runDesktopComposeUiTest(390, 844) {
            setContent { QxTheme(dark = dark, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { Arrival(OnboardingMode.Create) } } }
            type(Tags.Login, "lea.m")
            type(Tags.DisplayName, "Léa")
            waitForIdle()
            val box = onNodeWithTag(Tags.Submit).fetchSemanticsNode().boundsInRoot
            assertEquals(350f, box.width, 1f)
            assertEquals(if (dark) Color.White else Color.Black, onRoot().captureToImage().toPixelMap()[box.left.toInt() + 30, box.center.y.toInt()])
            assertEquals("fields go from edge to edge", 390f, onNodeWithTag(Tags.DisplayName).fetchSemanticsNode().boundsInRoot.width, 1f)
        }
    }

    @Test
    fun whatWasAnsweredStaysAboveTheNextPages() = runComposeUiTest {
        screen { Arrival(OnboardingMode.Create) }
        toPassword()
        onNodeWithText("Léa").assertIsDisplayed()
        onNodeWithText("lea.m").assertIsDisplayed()
        press(Tags.PageBack)
        holds(Tags.DisplayName, "Léa")
    }

    @Test
    fun theLongestWordsStayInTheirColumn() {
        // "mushroom" is the widest of the list, and the numbers have two digits.
        for ((w, h) in listOf(390 to 844, 320 to 568, 1240 to 740)) for (text in listOf(1f, 2f)) runDesktopComposeUiTest(w, h) {
            A11y.fontScale = text
            try {
                setContent {
                    A11yScale { QxTheme(strings = English) { Surface(Modifier.size(w.dp, h.dp)) { RecoveryScreen(Phase.RecoverySetup(Secret.words(List(24) { "mushroom" }.joinToString(" ")), listOf(2, 11, 20), RecoveryStep.Write, Work.Idle, null), RecoveryActions({}, {}, {})) } } }
                }
                waitForIdle()
                val drawn = onRoot().captureToImage().toPixelMap()
                for (n in 0 until 24) {
                    val cell = onNodeWithTag("${Tags.RecoveryWord}-$n").fetchSemanticsNode().boundsInRoot
                    // Its end is as empty as the margin of the page.
                    for (y in cell.top.toInt() until minOf(cell.bottom.toInt(), h)) for (x in 1..3) {
                        assertEquals("word $n at $w, text $text", drawn[2, y], drawn[cell.right.toInt() - x, y])
                    }
                }
            } finally {
                A11y.fontScale = 1f
            }
        }
    }

    // ---- Every state, looked at ----

    private fun png() = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB).apply { createGraphics().apply { color = java.awt.Color(0xC98A4B); fillRect(0, 0, 64, 64) } }, "png", it) }.toByteArray()

    private data class Look(val size: String, val w: Int, val h: Int, val dark: Boolean, val language: String = "fr", val scale: Float = 1f) {
        val name get() = "$size-${if (dark) "dark" else "light"}-$language${if (scale != 1f) "-x2" else ""}"
    }

    private val looks = buildList {
        for ((n, w, h) in listOf(Triple("phone", 390, 844), Triple("small", 320, 568), Triple("desktop", 1270, 794))) for (dark in listOf(true, false)) add(Look(n, w, h, dark))
        for (l in listOf("en", "es", "ru", "pl")) for ((n, w, h) in listOf(Triple("phone", 390, 844), Triple("small", 320, 568), Triple("desktop", 1270, 794))) add(Look(n, w, h, true, l))
        add(Look("phone", 390, 844, true, scale = 2f))
        add(Look("small", 320, 568, true, "ru", 2f))
        add(Look("desktop", 1270, 794, true, scale = 2f))
    }

    /** Draws [content] in every size, theme and language, once [drive] brought it to its state; nothing may be cut or unnamed. */
    private fun shoot(state: String, drive: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        val wrong = mutableListOf<String>()
        for (look in looks) runDesktopComposeUiTest(look.w, look.h) {
            A11y.fontScale = look.scale
            try {
                setContent {
                    A11yScale {
                        QxTheme(dark = look.dark, strings = Strings.forLanguage(look.language)) {
                            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(pickImage = { png() }, saveFile = { _, _ -> true })) {
                                Surface(Modifier.size(look.w.dp, look.h.dp)) { content() }
                            }
                        }
                    }
                }
                waitForIdle()
                drive()
                waitForIdle()
                wrong += accessibilityProblems().distinct().map { "$state ${look.name}: $it" }
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "arrival-$state-${look.name}.png"))
            } finally {
                A11y.fontScale = 1f
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private val none = OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> }, choosePhoto = { it }, invited = true)
    private val noInvitation = OnboardingActions({}, { _, _, _ -> }, { _, _ -> }, { _, _, _ -> })

    @Composable
    private fun Arrival(mode: OnboardingMode, problem: Problem? = null, unfinished: String? = null) =
        // An opened invitation leaves the welcome page for the sign-up: the pictures of signing in have none.
        OnboardingScreen(Phase.Onboarding(mode, Work.Idle, problem, unfinished), if (mode == OnboardingMode.SignIn) noInvitation else none)

    private fun ComposeUiTest.toPassword() {
        type(Tags.Login, "lea.m")
        type(Tags.DisplayName, "Léa")
        press(Tags.Submit)
    }

    private fun ComposeUiTest.toPhoto() {
        toPassword()
        type(Tags.Password, "long enough now")
        type(Tags.PasswordAgain, "long enough now")
        press(Tags.Submit)
    }

    @Test fun shotsWelcome() = shoot("welcome") { Arrival(OnboardingMode.SignIn) }

    @Test fun shotsWho() {
        shoot("who") { Arrival(OnboardingMode.Create) }
        shoot("who-typed", { type(Tags.Login, "lea.m"); type(Tags.DisplayName, "Léa") }) { Arrival(OnboardingMode.Create) }
        shoot("who-tor") { Arrival(OnboardingMode.Create, Problem.Network) }
        shoot("who-taken") { Arrival(OnboardingMode.Create, Problem.LoginTaken) }
    }

    @Test fun shotsInvitation() {
        val invitation = { problem: Problem? -> @Composable { OnboardingScreen(Phase.Onboarding(OnboardingMode.Create, Work.Idle, problem), noInvitation) } }
        shoot("invitation", content = invitation(null))
        shoot("invitation-pasted", { type(Tags.Invitation, INVITATION) }, invitation(null))
        shoot("invitation-cut", { type(Tags.Invitation, INVITATION.dropLast(9)) }, invitation(null))
        shoot("invitation-refused", content = invitation(Problem.InvitationRefused))
        shoot("invitation-needed", content = invitation(Problem.InvitationNeeded))
        shoot("signup-closed", content = invitation(Problem.SignUpClosed))
    }

    @Test fun shotsPassword() {
        shoot("password", { toPassword(); type(Tags.Password, "long enough now") }) { Arrival(OnboardingMode.Create) }
        shoot("password-differs", { toPassword(); type(Tags.Password, "long enough now"); type(Tags.PasswordAgain, "long and other") }) { Arrival(OnboardingMode.Create) }
    }

    @Test fun shotsPhoto() {
        shoot("photo", { toPhoto() }) { Arrival(OnboardingMode.Create) }
        shoot("photo-chosen", { toPhoto(); press(Tags.ChoosePhoto) }) { Arrival(OnboardingMode.Create) }
    }

    @Test fun shotsWords() {
        val actions = RecoveryActions({}, {}, {})
        shoot("words") { RecoveryScreen(setup(), actions) }
        shoot("words-saved") { RecoveryScreen(setup(saved = true), actions) }
        shoot("words-again") { RecoveryScreen(setup(again = true, problem = Problem.Network), actions) }
        shoot("words-typed-back") { RecoveryScreen(setup(RecoveryStep.Confirm, problem = Problem.WrongWords), actions) }
    }

    @Test fun shotsSignIn() {
        shoot("signin", { press(Tags.HaveAccount); type(Tags.Login, "lea.m") }) { Arrival(OnboardingMode.SignIn) }
        shoot("unfinished") { Arrival(OnboardingMode.SignIn, unfinished = "lea.m") }
        var problem by mutableStateOf<Problem?>(null)
        shoot("signin-refused", { problem = null; press(Tags.HaveAccount); type(Tags.Login, "lea.m"); waitForIdle(); problem = Problem.WrongCredentials }) { Arrival(OnboardingMode.SignIn, problem) }
    }

    @Test fun shotsRecover() {
        shoot("recover", { type(Tags.Login, "lea.m"); type(Tags.Words, WORDS.split(' ').take(17).joinToString(" ")) }) { Arrival(OnboardingMode.Recover) }
        shoot("recover-refused") { Arrival(OnboardingMode.Recover, Problem.WrongWords) }
        shoot("new-password", { type(Tags.Login, "lea.m"); type(Tags.Words, WORDS); press(Tags.Submit) }) { Arrival(OnboardingMode.Recover) }
    }

    @Test fun shotsAtName() {
        shoot("at", { type(Tags.AtName, "lea.m"); mainClock.advanceTimeBy(1_000) }) { AtNameScreen(FakeNames()) {} }
        shoot("at-taken", { type(Tags.AtName, "lea"); mainClock.advanceTimeBy(1_000) }) { AtNameScreen(FakeNames()) {} }
    }

    /** The cube on a real clock: the start, then its landing on the welcome page, image by image. */
    @Test fun shotsOfTheStart() {
        for ((size, w, h) in listOf(Triple("phone", 390, 844), Triple("desktop", 1270, 794))) {
            var ready by mutableStateOf(false)
            val scene = ImageComposeScene(w, h, Density(1f)) {
                QxTheme(dark = true, strings = Strings.forLanguage("fr")) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                        com.getqxchat.ui.screens.CubeHost { if (ready) Arrival(OnboardingMode.SignIn) else StartingScreen() }
                    }
                }
            }
            try {
                val at = mapOf(300 to "0.3", 1_000 to "1.0", 2_000 to "2.0", 2_200 to "land-0.2", 2_400 to "land-0.4", 2_600 to "land-0.6", 2_700 to "land-0.7", 2_800 to "land-0.8", 3_600 to "land-end")
                for (t in 0..3_600 step 20) {
                    if (t == 2_020) ready = true
                    val image = scene.render(t * 1_000_000L)
                    at[t]?.let { File(out, "arrival-start-$size-$it.png").writeBytes(image.encodeToData()!!.bytes) }
                }
            } finally {
                scene.close()
            }
        }
    }
}
