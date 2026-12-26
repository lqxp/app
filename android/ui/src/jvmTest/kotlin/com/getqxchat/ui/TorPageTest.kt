package com.getqxchat.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.core.TorRelay
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.EnglishTor
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.TorPage
import com.getqxchat.ui.screens.TorReader
import com.getqxchat.ui.screens.TorSheet
import com.getqxchat.ui.screens.TorSheetContent
import com.getqxchat.ui.screens.equalEarth
import com.getqxchat.ui.screens.parseWorldMap
import com.getqxchat.ui.screens.worldMap
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stock-Arti Tor page: the switch, circuit map and consensus relay list. */
@OptIn(ExperimentalTestApi::class)
class TorPageTest {
    private fun relay(nick: String, cc: String, kbs: Int, exit: Boolean = true, badExit: Boolean = false, guard: Boolean = false) =
        TorRelay(nick, nick.uppercase().padEnd(40, '0'), cc, kbs, guard = guard, exit = exit, badExit = badExit)

    private val relays = listOf(
        relay("guardde", "DE", 9_000, exit = false, guard = true),
        relay("middlenl", "NL", 5_000, exit = false),
        relay("exitse", "SE", 2_000),
        relay("exitde", "DE", 4_000),
        relay("exitus", "US", 3_000),
        relay("exitus2", "US", 1_000),
        relay("badfr", "FR", 50_000, badExit = true),
        relay("nowhere", "", 7_000),
        relay("guardse", "SE", 3_000, exit = false, guard = true),
    )
    private val circuit = relays.take(2) + relays[2]

    private fun Modifier.page() = size(480.dp, 2400.dp)

    @Composable
    private fun Page(content: @Composable () -> Unit) = QxTheme(dark = false, strings = English) {
        Surface(Modifier.page()) { Column(Modifier.verticalScroll(rememberScrollState())) { content() } }
    }

    @Test
    fun theBundledMapHasTheWorldsCountriesWhereTheyAre() {
        val map = runBlocking { worldMap() }
        assertTrue("${map.size} countries", map.size > 200)
        val byCode = map.associateBy { it.code }
        for (cc in listOf("FR", "US", "DE", "SE", "RU", "BR", "JP", "AU", "ZA", "IN")) assertTrue(cc, cc in byCode)
        val fr = byCode.getValue("FR")
        assertTrue("France's marker at ${fr.labelLon}, ${fr.labelLat}", fr.labelLon in -5f..8f && fr.labelLat in 42f..51f)
        assertTrue(map.all { c -> c.rings.isNotEmpty() && c.rings.all { it.size >= 6 && it.size % 2 == 0 } })
        assertEquals(2.7064, equalEarth(180f, 0f).x.toDouble(), 1e-3)
        assertEquals(-1.3173, equalEarth(0f, 90f).y.toDouble(), 1e-3)
    }

    @Test(expected = IllegalArgumentException::class)
    fun anythingButTheMapIsRefused() {
        parseWorldMap("PNG not a map".encodeToByteArray())
    }

    @Test
    fun withTorOffThePageExplainsTheIpCostAndOffersNoRelayLookup() = runComposeUiTest {
        var tor: Boolean? = null
        setContent { Page { TorPage(false, null, null, false, { tor = it }, {}) } }
        onNodeWithText(EnglishTor.offNote).assertExists()
        onNodeWithText(English.ipNotice).assertExists()
        onNodeWithTag(Tags.TorRelays).assertHasNoClickAction()
        onNodeWithTag(Tags.TorCircuit).assertDoesNotExist()
        onNodeWithTag(Tags.setting("NW02")).performClick()
        assertEquals(true, tor)
    }

    @Test
    fun withTorOnTheCircuitAndTheRelaysShowWithoutAdvancedPathControls() = runComposeUiTest {
        var opened: TorSheet? = null
        setContent { Page { TorPage(true, relays, circuit, false, {}, { opened = it }) } }
        onNodeWithText("Entry · Germany").assertExists()
        onNodeWithText("Middle · Netherlands").assertExists()
        onNodeWithText("Exit · Sweden").assertExists()
        onNodeWithText(EnglishTor.relayCount(relays.size)).assertExists()
        onNodeWithTag(Tags.TorMap).assertExists()
        onNodeWithTag(Tags.TorExclude).assertDoesNotExist()
        onNodeWithTag(Tags.TorExitCountry).assertDoesNotExist()
        onNodeWithTag(Tags.TorPinned).assertDoesNotExist()
        onNodeWithTag(Tags.TorCost).assertDoesNotExist()
        onNodeWithTag(Tags.TorRelays).performScrollTo().assertHasClickAction().performClick()
        assertEquals(TorSheet.Relays, opened)
    }

    @Test
    fun theRelayListIsSearched() = runComposeUiTest {
        setContent { Page { TorSheetContent(TorSheet.Relays, relays) } }
        onNodeWithTag(Tags.torRelay(relays[0].fingerprint)).assertExists()
        onNodeWithText("Bad exit, never used", substring = true).assertExists()
        onNodeWithTag(Tags.TorRelaySearch).performTextInput("sweden")
        onNodeWithTag(Tags.torRelay(relays[2].fingerprint)).assertExists()
        onNodeWithTag(Tags.torRelay(relays[0].fingerprint)).assertDoesNotExist()
        onNodeWithTag(Tags.TorRelaySearch).performTextInput("zzz")
        onNodeWithText(EnglishTor.noRelayFound).assertExists()
    }

    @Test
    fun thePageReadsArtiOnlyWhileTorIsOnAndSaysWhenItCannot() = runComposeUiTest {
        var reads = 0
        var state by mutableStateOf(SettingsState(
            login = "grace", identityKey = "", configNumber = 1,
            account = AccountSettings(PrivacyProfile.Standard, typing = true, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
            device = DeviceSettings(notificationsEnabled = false, mediaCacheMb = 500),
        ))
        var fail = false
        val reader = TorReader(
            relays = { reads++; if (fail) throw CoreFailure.Network else relays },
            circuit = { circuit },
            refreshMs = null,
        )
        val actions = SettingsActions({ state = it }, {}, {}, tor = reader)
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.page()) { SettingsSectionScreen(SettingsSection.Tor, state, actions, back = {}) } } }
        waitForIdle()
        assertEquals(0, reads)
        onNodeWithTag(Tags.setting("NW02")).performClick()
        assertEquals(1, state.tree["NW02"])
        waitUntil(timeoutMillis = 5_000) { reads == 1 }
        onNodeWithText("Exit · Sweden").assertExists()
        fail = true
        onNodeWithTag(Tags.setting("NW02")).performClick()
        onNodeWithTag(Tags.setting("NW02")).performClick()
        waitUntil(timeoutMillis = 5_000) { reads == 2 }
        onNodeWithText(EnglishTor.relaysFailed).assertExists()
        onNodeWithText(EnglishTor.title).assertExists()
    }
}
