package com.getqxchat.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import com.getqxchat.ui.i18n.pages
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.BackupFreshness
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.LinkedDevice
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.core.RestoredBackup
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.PairingActions
import com.getqxchat.ui.screens.PairingContent
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.devices.DeviceTags
import com.getqxchat.ui.screens.devices.RevokeDeviceContent
import com.getqxchat.ui.state.BackupState
import com.getqxchat.ui.state.PairingSheet
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Test
import com.getqxchat.core.qrMatrix

private const val DAY = 20_420
private val phone = LinkedDevice("Pixel phone", DAY - 30, thisDevice = true, id = "p")
private val laptop = LinkedDevice("Laptop", DAY, thisDevice = false, id = "l")
private val longName = LinkedDevice("A device whose name is long enough to wrap on a phone", DAY, thisDevice = false, id = "x")
private val base = SettingsState(
    login = "alice", identityKey = "0".repeat(30), configNumber = 1,
    account = AccountSettings(PrivacyProfile.Standard, typing = true, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
    device = DeviceSettings(notificationsEnabled = false, mediaCacheMb = 500),
)
private val noPairing = PairingActions({}, {}, {}, {}, {})

private data class ShotSize(val name: String, val w: Int, val h: Int)
private val DEVICE_SIZES = listOf(ShotSize("phone", 390, 844), ShotSize("desktop", 1440, 900))

/** Linked devices and backups in the app: the revoke is asked first; every state shot. */
@OptIn(ExperimentalTestApi::class)
class DevicesScreensTest {
    private val out = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/devbackup").apply { mkdirs() }

    private fun section(section: SettingsSection, state: SettingsState, actions: SettingsActions = SettingsActions({}, {}, {}), subject: String? = null) = @Composable {
        SettingsSectionScreen(section, state, actions, back = {}, subject = subject)
    }

    @Test
    fun revokingADeviceIsAskedThenRuns() = runComposeUiTest {
        val revoked = mutableListOf<String>()
        setContent { A11yScale {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) {
                    section(SettingsSection.Devices, base.copy(devices = listOf(phone, laptop)), SettingsActions({}, {}, {}, revokeDevice = { revoked += it }))()
                }
            }
        }}
        onNodeWithContentDescription("${English.pages.remove}, Laptop").performClick()
        onNodeWithText("Revoke Laptop?").assertExists()
        assertEquals(emptyList<String>(), revoked)
        onNodeWithTag(DeviceTags.RevokeYes).performClick()
        assertEquals(listOf("l"), revoked)
    }

    @Test
    fun thisDeviceCannotBeRevoked() = runComposeUiTest {
        setContent { A11yScale {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) { section(SettingsSection.Devices, base.copy(devices = listOf(phone, laptop)))() }
            }
        }}
        onNodeWithTag(DeviceTags.row("p")).performClick()
        onNodeWithTag(DeviceTags.RevokeSheet).assertDoesNotExist()
    }

    @Test
    fun theAccountDeviceSaysWhenTheNewOneIsIn() = runComposeUiTest {
        setContent { A11yScale {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) { PairingContent(PairingSheet.Offer("QX-7F3K-PQ2M", null, listOf("4721"), chosen = true, linked = true), noPairing) }
            }
        }}
        onNodeWithText("The new device is linked", substring = true).assertExists()
        onNodeWithText("your chats one by one within a few hours", substring = true).assertExists()
        onNodeWithText("A one-to-one chat brings its last seven days of messages", substring = true).assertExists()
    }

    // ---- screenshots: every state, phone and desktop, light and dark, plus French ----

    private fun shoot(what: String, state: String, setup: ComposeUiTest.() -> Unit = {}, prefix: String = "devbackup", content: @Composable () -> Unit) {
        val combos = DEVICE_SIZES.flatMap { s -> listOf(false, true).map { Triple(s, it, false) } } + Triple(DEVICE_SIZES[0], false, true)
        for ((size, dark, fr) in combos) runDesktopComposeUiTest(size.w, size.h) {
            setContent { A11yScale {
                QxTheme(dark = dark, strings = if (fr) Strings.forLanguage("fr") else English) {
                    Surface(Modifier.size(size.w.dp, size.h.dp)) { content() }
                }
            }}
            waitForIdle()
            setup()
            waitForIdle()
            val name = "$prefix-$what-$state-${size.name}-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}-app"
            assertAccessible(name)
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
        }
    }

    @Test
    fun shotsDevices() {
        shoot("devices", "only-this-device", content = section(SettingsSection.Devices, base))
        shoot("devices", "linked", content = section(SettingsSection.Devices, base.copy(devices = listOf(phone, laptop))))
        shoot("devices", "long-name", content = section(SettingsSection.Devices, base.copy(devices = listOf(phone, laptop, longName))))
        shoot("devices", "revoke-asked", { onNode(hasContentDescription("${English.pages.remove}, Laptop") or hasContentDescription("${Strings.forLanguage("fr").pages.remove}, Laptop")).performClick() }, content = section(SettingsSection.Devices, base.copy(devices = listOf(phone, laptop))))
        shoot("revoke-sheet", "content") { RevokeDeviceContent("Laptop", {}, {}) }
    }

    /** The household line: the strings that now say what a linked device gets. */
    @Test
    fun shotsHousehold() {
        val offer = PairingSheet.Offer("QX-7F3K-PQ2M", null, listOf("4721", "0913", "5560"), chosen = true, linked = true)
        shoot("pairing", "offer-linked", prefix = "household2") { PairingContent(offer, noPairing) }
        shoot("pairing", "join-joined", prefix = "household2") { PairingContent(PairingSheet.Join("0913", started = true, confirmed = true, joined = true), noPairing) }
        shoot("devices", "three", prefix = "household2", content = section(SettingsSection.Devices, base.copy(devices = listOf(phone, laptop, longName))))
        shoot("revoke-sheet", "content", prefix = "household2") { RevokeDeviceContent("Laptop", {}, {}) }
    }

    @Test
    fun shotsPairing() {
        val code = "QX-7F3K-PQ2M"
        val qr = qrMatrix(code).let { QrMatrix(it.size.toInt(), it.dark) }
        val offer = PairingSheet.Offer(code, qr)
        shoot("pairing", "offer-waiting") { PairingContent(offer, noPairing) }
        shoot("pairing", "offer-codes") { PairingContent(offer.copy(codes = listOf("4721", "0913", "5560")), noPairing) }
        shoot("pairing", "offer-adding") { PairingContent(offer.copy(codes = listOf("4721", "0913", "5560"), chosen = true), noPairing) }
        shoot("pairing", "offer-linked") { PairingContent(offer.copy(codes = listOf("4721", "0913", "5560"), chosen = true, linked = true), noPairing) }
        shoot("pairing", "offer-wrong-pick") { PairingContent(offer.copy(problem = Problem.WrongCredentials), noPairing) }
        shoot("pairing", "offer-expired") { PairingContent(offer.copy(problem = Problem.CodeNotFound), noPairing) }
        shoot("pairing", "join-type") { PairingContent(PairingSheet.Join(null), noPairing) }
        shoot("pairing", "join-waiting") { PairingContent(PairingSheet.Join(null, started = true), noPairing) }
        shoot("pairing", "join-compare") { PairingContent(PairingSheet.Join("0913", started = true), noPairing) }
        shoot("pairing", "join-confirmed") { PairingContent(PairingSheet.Join("0913", started = true, confirmed = true), noPairing) }
        shoot("pairing", "join-joined") { PairingContent(PairingSheet.Join("0913", started = true, confirmed = true, joined = true), noPairing) }
        shoot("pairing", "join-missing-code") { PairingContent(PairingSheet.Join(null, problem = Problem.MissingFields), noPairing) }
    }

    @Test
    fun shotsBackups() {
        val s = SettingsSection.Devices
        shoot("backups", "off", content = section(s, base, subject = "words"))
        shoot("backups", "on", content = section(s, base.copy(backup = BackupState(enabled = true)), subject = "words"))
        shoot("backups", "done", content = section(s, base.copy(backup = BackupState(enabled = true, lastVersion = 7)), subject = "words"))
        shoot("backups", "working", content = section(s, base.copy(backup = BackupState(enabled = true, work = Work.Running)), subject = "words"))
        shoot("backups", "wrong-words", content = section(s, base.copy(backup = BackupState(enabled = true, problem = Problem.WrongWords)), subject = "words"))
        shoot("backups", "network", content = section(s, base.copy(backup = BackupState(enabled = true, problem = Problem.Network)), subject = "words"))
        shoot("backups", "restored", content = section(s, base.copy(backup = BackupState(enabled = true, restored = RestoredBackup(7, 12, BackupFreshness.Verified))), subject = "words"))
        shoot("backups", "restored-unverifiable", content = section(s, base.copy(backup = BackupState(enabled = true, restored = RestoredBackup(7, 12, BackupFreshness.Unverifiable))), subject = "words"))
    }
}
