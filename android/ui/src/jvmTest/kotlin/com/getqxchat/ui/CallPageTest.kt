package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.state.CallTransport
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.callPage
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.CallTags
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.UnderCall
import com.getqxchat.ui.state.CallKind
import com.getqxchat.ui.state.CallMember
import com.getqxchat.ui.state.CallStage
import com.getqxchat.ui.state.CallState
import com.getqxchat.ui.state.facePlaces
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The call screen and its layer: where faces stand, what each state offers, and the pictures of the drawings. */
@OptIn(ExperimentalTestApi::class)
class CallPageTest {
    @Test
    fun noFaceLeavesTheBoxNorCoversAnother() {
        for ((w, h) in listOf(370f to 560f, 300f to 360f, 640f to 300f, 1000f to 620f, 1440f to 700f)) for (n in 1..60) for (large in listOf(true, false)) for (text in listOf(1f, 2f)) {
            val all = facePlaces(0f, 0f, w, h, n, large, text)
            assertTrue("$w x $h, $n people", all.isNotEmpty() && all.size <= n)
            all.forEach { p -> assertTrue("$w x $h, $n, $large, $text: $p", p.x - p.d / 2 >= -1 && p.x + p.d / 2 <= w + 1) }
            for (i in all.indices) for (j in 0 until i) {
                val a = all[i]; val b = all[j]
                val apart = kotlin.math.hypot(a.x - b.x, a.y - b.y)
                assertTrue("$w x $h, $n, $large, $text: $i over $j", apart >= (a.d + b.d) / 2 - 1)
            }
        }
        assertEquals(6, facePlaces(0f, 0f, 370f, 560f, 6, true).size)
    }

    @Test
    fun sixOnAComputerStandInTwoRowsAndNobodyIsUnderOurOwnFace() {
        val six = facePlaces(10f, 0f, 1430f, 740f, 6, false, 1f, 102f)
        assertEquals(2, six.map { it.y }.distinct().size)
        assertEquals(220f, six.first().d)
        for (n in 1..60) for (large in listOf(true, false)) for (w in listOf(900f, 1430f)) facePlaces(10f, 0f, w, 740f, n, large, 1f, 102f).forEach { p ->
            assertTrue("$n, $large: $p", p.x + p.d / 2 <= w - 88 || p.y + p.d / 2 <= 740 - 88 - 22)
        }
    }

    private val none = CallActions({}, {}, {}, {}, {}, {}, {})
    private val zoe = PlaceShots.kisakay.id
    private fun call(stage: CallStage, kind: CallKind = CallKind.Voice) = CallState(zoe, "kisakay", kind, stage, CallTransport.Direct, elapsedSec = if (stage == CallStage.Active || stage == CallStage.Ended) 724 else 0)

    @Test
    fun aCallThatArrivesOnAComputerPushesThePageAndTakesNoKey() = runDesktopComposeUiTest(1280, 800) {
        var text by mutableStateOf("")
        var arrives by mutableStateOf(false)
        val said = mutableListOf<String>()
        setContent {
            QxTheme(dark = true, strings = French) {
                Surface(Modifier.size(1280.dp, 800.dp)) {
                    UnderCall(if (arrives) ({ CallScreen(call(CallStage.Incoming), "Snayz", CallActions({}, {}, {}, {}, { said += "accept" }, { said += "hangUp" }, {})) }) else null, androidx.compose.ui.graphics.Color.Black) {
                        Box(Modifier.testTag("page")) { BasicTextField(text, { text = it }, Modifier.testTag("field")) }
                    }
                }
            }
        }
        onNodeWithTag("field").performClick().performTextInput("bon")
        arrives = true
        waitForIdle()
        onNodeWithTag("field").assertIsFocused().performTextInput("jour ")
        assertEquals("bonjour ", text)
        assertEquals(emptyList<String>(), said)
        assertTrue(onNodeWithTag("page").getBoundsInRoot().top >= 196.dp)
        onNodeWithTag(Tags.Accept).performClick()
        assertEquals(listOf("accept"), said)
    }

    @Test
    fun aVideoCallCanBeAnsweredWithoutTheCamera() = runDesktopComposeUiTest(390, 844) {
        val said = mutableListOf<String>()
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { CallScreen(call(CallStage.Incoming, CallKind.Video), "Snayz", CallActions({}, { said += "camera" }, {}, {}, { said += "accept" }, {}, {})) } } }
        onNodeWithTag(CallTags.WithoutVideo).performClick()
        assertEquals(listOf("camera", "accept"), said)
    }

    @Test
    fun initialsNeverMeltIntoTheirSurface() {
        val own = androidx.compose.ui.graphics.Color(0xff000000.toInt() or com.getqxchat.ui.theme.nameColour("Yann Le Bihan"))
        val sheet = com.getqxchat.ui.theme.chatSheet("LAN à Brest", null, null, true)
        assertEquals(own, com.getqxchat.ui.screens.faceGround("Yann Le Bihan", sheet.copy(colour = own)))
        assertEquals(androidx.compose.ui.graphics.Color.Unspecified, com.getqxchat.ui.screens.faceGround("ips", sheet.copy(colour = own)))
    }

    @Test
    fun beforeACallTheBlockIsCentredOnAComputer() = runDesktopComposeUiTest(1440, 900) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(1440.dp, 900.dp)) { CallScreen(call(CallStage.PreJoin), "Snayz", none) } } }
        // The back row ends at 64; the face (150) and its gap stand above the name, a gap and a spacer under the button.
        val above = onNodeWithText("kisakay").getBoundsInRoot().top - 64.dp - 164.dp
        val below = 900.dp - onNodeWithTag(Tags.CallNow).getBoundsInRoot().bottom - 26.dp
        assertTrue("$above above, $below under", above > 40.dp && kotlin.math.abs((above - below).value) <= 3)
    }

    @Test
    fun beforeACallThePhoneStartsAtTheTop() = runDesktopComposeUiTest(390, 844) {
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { CallScreen(call(CallStage.PreJoin), "Snayz", none) } } }
        assertTrue(onNodeWithText("kisakay").getBoundsInRoot().top <= 64.dp + 164.dp + 3.dp)
    }

    @Test
    fun theEndClosesByItself() = runDesktopComposeUiTest(390, 844) {
        var closed = 0
        mainClock.autoAdvance = false
        setContent { QxTheme(dark = true, strings = French) { Surface(Modifier.size(390.dp, 844.dp)) { CallScreen(call(CallStage.Ended), "Snayz", CallActions({}, {}, {}, {}, {}, {}, { closed++ })) } } }
        mainClock.advanceTimeBy(1_000)
        onNodeWithText(French.callPage.ended).assertIsDisplayed()
        assertEquals(0, closed)
        mainClock.advanceTimeBy(8_000)
        assertEquals(1, closed)
    }

    private val six = listOf("ips", "Clearnet", "Maëlys Le Gall", "iHorizon", "101", "Yann Le Bihan").mapIndexed { i, n -> CallMember(n, verified = i % 2 == 0, micOn = i != 5, peer = i) }
    private fun group(n: Int = 6, speaking: Boolean = false) = CallState(ContactId("g"), "LAN à Brest", CallKind.Voice, CallStage.Active, CallTransport.Direct, elapsedSec = 724, groupCall = true, others = (six + (6 until maxOf(6, n)).map { CallMember("Membre $it", verified = false, micOn = it % 2 == 0, peer = it) }).take(n).mapIndexed { i, m -> m.copy(speaking = speaking && i == 0) })

    @Test
    fun pictures() {
        val kisakay = Contact(zoe, "kisakay", verified = true)
        fun app(state: CallState): @androidx.compose.runtime.Composable () -> Unit = { PlaceShots.App(phase(open = kisakay).copy(call = state)) }
        for (dark in listOf(true, false)) for ((w, h) in listOf(390 to 844, 1440 to 900)) {
            shoot("appel-sonne", w, h, dark, content = app(call(CallStage.Outgoing)))
            shoot("appel-recu", w, h, dark, content = app(call(CallStage.Incoming)))
            shoot("appel-deux", w, h, dark, content = app(call(CallStage.Active)))
            shoot("appel-six", w, h, dark, content = app(group()))
            shoot("appel-couche", w, h, dark, content = app(call(CallStage.Active).copy(docked = true)))
        }
        for ((w, h) in listOf(390 to 844, 1440 to 900)) {
            shoot("appel-recu-video", w, h, true, content = app(call(CallStage.Incoming, CallKind.Video)))
            shoot("appel-parle", w, h, true, content = app(group(speaking = true)))
            shoot("appel-48", w, h, true, content = app(group(48)))
            shoot("appel-seul", w, h, true, content = app(group(0)))
            shoot("appel-cle", w, h, true, content = app(call(CallStage.Active).copy(contactKeyChanged = true)))
            shoot("appel-micro", w, h, true, content = app(call(CallStage.Active).copy(micOn = false)))
            shoot("appel-partage", w, h, true, content = app(group().copy(sharing = true)))
            shoot("appel-ecran", w, h, true, content = app(group().let { g -> g.copy(others = g.others.map { it.copy(sharing = it.peer == 1) }) }))
            shoot("appel-fini", w, h, true, content = app(call(CallStage.Ended)))
            shoot("appel-avant", w, h, true, content = app(call(CallStage.PreJoin)))
            shoot("appel-avant", w, h, false, content = app(call(CallStage.PreJoin)))
        }
        shoot("appel-recu", 390, 844, true, text = 2f, content = app(call(CallStage.Incoming)))
        shoot("appel-six", 390, 844, true, text = 2f, content = app(group()))
        shoot("appel-couche", 390, 844, true, text = 2f, content = app(group().copy(docked = true)))
        shoot("appel-deux", 320, 640, true, content = app(call(CallStage.Active)))
        shoot("appel-recu-russe", 320, 640, true, strings = Russian, content = app(call(CallStage.Incoming, CallKind.Video)))
        shoot("appel-deux", 844, 390, true, content = app(call(CallStage.Active)))
        shoot("appel-six", 800, 390, true, content = app(group(speaking = true)))
        shoot("appel-recu", 800, 390, true, content = app(call(CallStage.Incoming, CallKind.Video)))
    }
}
