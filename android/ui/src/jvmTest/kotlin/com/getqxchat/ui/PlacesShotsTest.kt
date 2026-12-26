package com.getqxchat.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.getqxchat.ui.PlaceShots.clearnet
import com.getqxchat.ui.PlaceShots.gwenn
import com.getqxchat.ui.PlaceShots.ihorizon
import com.getqxchat.ui.PlaceShots.ips
import com.getqxchat.ui.PlaceShots.kisakay
import com.getqxchat.ui.PlaceShots.lan
import com.getqxchat.ui.PlaceShots.long
import com.getqxchat.ui.PlaceShots.maelys
import com.getqxchat.ui.PlaceShots.office
import com.getqxchat.ui.PlaceShots.phase
import com.getqxchat.ui.PlaceShots.shoot
import com.getqxchat.ui.PlaceShots.word
import com.getqxchat.ui.PlaceShots.yann
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.CallLogEntry
import com.getqxchat.ui.core.CallOutcome
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.PeopleTags
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.callhist.CallHistoryTags
import org.junit.Test

/** The calls in the real window, with the people and the calls of the approved drawings. */
@OptIn(ExperimentalTestApi::class)
class PlacesShotsTest {
    private val now = System.currentTimeMillis()
    private val hour = 3_600_000L
    private var n = 0

    private fun call(c: Contact, agoHours: Double, outgoing: Boolean = false, video: Boolean = false, outcome: CallOutcome = CallOutcome.Talked, sec: Long = 258, timer: Boolean = false) =
        CallLogEntry(CallId("c${n++}"), c.id, outgoing, video, outcome, now - (agoHours * hour).toLong(), if (outcome == CallOutcome.Talked) sec * 1000 else 0, outcome == CallOutcome.Missed, if (timer) now + hour else null)

    private val drawn = listOf(
        call(kisakay, 0.1, video = true, outcome = CallOutcome.Missed), call(maelys, 0.2, outgoing = true), call(clearnet, 0.3),
        call(ips, 24.0, video = true), call(kisakay, 25.0, outgoing = true, timer = true), call(ihorizon, 26.0, outcome = CallOutcome.Missed), call(gwenn, 27.0, outgoing = true, outcome = CallOutcome.NoAnswer),
        call(yann, 50.0), call(kisakay, 73.0, video = true), call(kisakay, 24.0 * 14, outgoing = true, outcome = CallOutcome.NoAnswer), call(kisakay, 24.0 * 400),
    )
    private val longs = listOf(
        call(long, 0.1, video = true), call(word, 0.2, outcome = CallOutcome.Elsewhere), call(office, 0.3, outgoing = true), call(lan, 0.4), call(maelys, 25.0, outgoing = true, outcome = CallOutcome.NoAnswer), call(long, 26.0, video = true, outcome = CallOutcome.Missed),
    )

    private fun ComposeUiTest.calls() {
        onNodeWithTag(Tags.nav(Destination.Calls)).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.person(row: Int = 0, entry: Int? = null) {
        calls()
        onAllNodesWithTag(CallHistoryTags.Row)[row].performClick()
        waitForIdle()
        if (entry != null) onAllNodesWithTag(CallHistoryTags.Entry)[entry].performClick()
    }

    @Composable private fun Drawn() = PlaceShots.App(phase(), drawn)

    @Test
    fun callsOnAPhone() {
        for (dark in listOf(true, false)) {
            shoot("appels", 390, 844, dark, act = { calls() }) { Drawn() }
            shoot("appels-personne", 390, 844, dark, act = { person(entry = 1) }) { Drawn() }
            shoot("appels-vide", 390, 844, dark, act = { calls() }) { PlaceShots.App(phase()) }
        }
        shoot("appels-longs", 390, 844, true, act = { calls() }) { PlaceShots.App(phase(), longs) }
        shoot("appels-groupe", 390, 844, true, act = { person(3) }) { PlaceShots.App(phase(), longs) }
        shoot("appels-nom-long", 390, 844, true, act = { person() }) { PlaceShots.App(phase(), longs) }
        shoot("appels", 390, 844, true, text = 2f, act = { calls() }) { Drawn() }
        shoot("appels-longs", 390, 844, true, text = 2f, act = { calls() }) { PlaceShots.App(phase(), longs) }
        shoot("appels-personne", 390, 844, true, text = 2f, act = { person(entry = 1) }) { Drawn() }
        shoot("appels-vide", 390, 844, true, text = 2f, act = { calls() }) { PlaceShots.App(phase()) }
        shoot("appels", 320, 640, true, act = { calls() }) { Drawn() }
        shoot("appels-longs", 320, 640, true, act = { calls() }) { PlaceShots.App(phase(), longs) }
        shoot("appels-personne", 320, 640, true, act = { person(entry = 0) }) { Drawn() }
        shoot("appels-vide", 320, 640, true, act = { calls() }) { PlaceShots.App(phase()) }
        shoot("appels", 320, 640, true, text = 2f, act = { calls() }) { Drawn() }
    }

    @Test
    fun callsOnAComputer() {
        for (dark in listOf(true, false)) shoot("appels", 1440, 900, dark, act = { calls() }) { Drawn() }
        shoot("appels-longs", 1440, 900, true, act = { calls() }) { PlaceShots.App(phase(), longs) }
        shoot("appels-vide", 1440, 900, true, act = { calls() }) { PlaceShots.App(phase()) }
        shoot("appels", 1440, 900, true, text = 2f, act = { calls() }) { Drawn() }
        shoot("appels", 700, 900, true, act = { calls() }) { Drawn() }
        shoot("appels-personne", 700, 900, true, act = { person() }) { Drawn() }
    }

    private fun ComposeUiTest.people(row: Int? = null) {
        onNodeWithTag(Tags.nav(Destination.People)).performClick()
        waitForIdle()
        if (row != null) onAllNodesWithTag(PeopleTags.Row)[row].performClick()
    }

    @Test
    fun peopleOnAComputer() {
        val changed = kisakay.copy(verified = false, keyChanged = true)
        for (dark in listOf(true, false)) shoot("personnes", 1440, 900, dark, act = { people() }) { PlaceShots.App(phase()) }
        shoot("personnes-photo", 1440, 900, true, act = { people(3) }) { PlaceShots.App(phase()) }
        shoot("personnes-nom-long", 1440, 900, true, act = { people(6) }) { PlaceShots.App(phase()) }
        shoot("personnes-cle-changee", 1440, 900, true, act = { people(1) }) { PlaceShots.App(phase(listOf(clearnet, changed, yann.copy(blocked = true)))) }
        shoot("personnes-vide", 1440, 900, true, act = { people() }) { PlaceShots.App(phase(listOf(lan))) }
        shoot("personnes", 1440, 900, true, text = 2f, act = { people() }) { PlaceShots.App(phase()) }
        shoot("personnes", 700, 900, true, act = { people() }) { PlaceShots.App(phase()) }
        shoot("personnes-une", 700, 900, true, act = { people(0) }) { PlaceShots.App(phase()) }
        shoot("personnes", 1000, 560, true, act = { people() }) { PlaceShots.App(phase()) }
    }
}
