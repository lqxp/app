package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.core.Network
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.NotifyDetail
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.ScreenPrivacy
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.state.autoLockAfterMs
import com.getqxchat.ui.state.screenPrivacyOf
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import java.nio.file.Files
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PASSPHRASE = "a passphrase of 2026 for tests"
private const val MIN = 60_000L

/**
 * The OPSEC rows: lock now and the
 * automatic lock, the screen privacy switches as the window reads them,
 * and a chat's notification content.
 */
@OptIn(ExperimentalTestApi::class)
class OpsecTest {
    private val dir = Files.createTempDirectory("qxp-opsec").toFile()
    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()
    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun cleanUp() {
        scopes.forEach { it.cancel() }
        dir.deleteRecursively()
    }

    private fun model(): AppModel<FileVault.Opened> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1)).also { scopes += it }
        return AppModel(FileVault(dir, null), { it.openCore(config, Network.Offline) }, scope)
    }

    private suspend inline fun <reified P : Phase> AppModel<*>.await(crossinline until: (P) -> Boolean = { true }): P =
        withTimeout(60.seconds) { state.first { it is P && until(it) } as P }

    private suspend fun AppModel<*>.opened() {
        await<Phase.CreateVault>()
        createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        await<Phase.Onboarding>()
    }

    @Test
    fun screenPrivacyIsOnUntilTheUserTurnsItOff() {
        assertEquals(ScreenPrivacy(blockScreenshots = true, hideInRecents = true, incognitoKeyboard = true), screenPrivacyOf(emptyMap()))
        assertEquals(ScreenPrivacy(blockScreenshots = false, hideInRecents = true, incognitoKeyboard = false), screenPrivacyOf(mapOf("SE40" to 0, "SE41" to 0)))
        assertEquals(ScreenPrivacy(blockScreenshots = true, hideInRecents = false, incognitoKeyboard = true), screenPrivacyOf(mapOf("SE42" to 0)))
        // A value the catalogue does not accept never turns protection off.
        assertEquals(ScreenPrivacy(), screenPrivacyOf(mapOf("SE40" to 7, "SE41" to -1)))
    }

    @Test
    fun theAutomaticLockFollowsItsChoice() {
        // 1 min / 10 min / 30 min / 1 h / 2 h / 5 h / On exit / Never; 10 min by default.
        assertEquals(10 * MIN, autoLockAfterMs(emptyMap()))
        val delays = (0..7).map { autoLockAfterMs(mapOf("SE32" to it)) }
        assertEquals(listOf(MIN, 10 * MIN, 30 * MIN, 60 * MIN, 120 * MIN, 300 * MIN, 0L, null), delays)
        assertEquals(10 * MIN, autoLockAfterMs(mapOf("SE32" to 8)))
    }

    @Test
    fun lockNowClosesTheCoreAndTheVaultAsksAgain() = runBlocking<Unit> {
        val m = model()
        m.opened()
        m.lock()
        m.await<Phase.Locked>()
        m.unlock(Secret.of("not the passphrase at all"))
        m.await<Phase.Locked> { it.problem != null }
        m.unlock(Secret.of(PASSPHRASE))
        m.await<Phase.Onboarding>()
    }

    @Test
    fun theAppLocksWhenItWasAwayLongerThanTheDelay() = runBlocking<Unit> {
        val m = model()
        m.opened()
        m.appHidden(atMs = 1_000)
        m.appShown(atMs = 1_000 + 10 * MIN - 1)
        delay(500)
        assertTrue("back before the delay: still open", m.state.value is Phase.Onboarding)
        m.appHidden(atMs = 2 * 10 * MIN)
        m.appShown(atMs = 3 * 10 * MIN)
        m.await<Phase.Locked>()
        // Hidden and shown again on the lock screen: nothing to lock, nothing breaks.
        m.appHidden(atMs = 0)
        m.appShown(atMs = 60 * MIN)
        m.unlock(Secret.of(PASSPHRASE))
        m.await<Phase.Onboarding>()
    }

    private val settings = SettingsState(
        "grace", "0".repeat(30), 1,
        AccountSettings(PrivacyProfile.Standard, true, false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        DeviceSettings(true, 500),
    )

    private fun ComposeUiTest.screen(platform: PlatformFeatures = PlatformFeatures(), content: @Composable () -> Unit) = setContent {
        QxTheme(dark = true, strings = English) {
            CompositionLocalProvider(LocalPlatform provides platform) { Surface(Modifier.size(390.dp, 844.dp)) { content() } }
        }
    }

    @Test
    fun lockNowIsARowThatLocks() = runComposeUiTest {
        var locked = 0
        screen { SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}, lockNow = { locked++ }), back = null, subject = "lock") }
        onNodeWithTag(Tags.setting("SE33")).performScrollTo().performClick()
        assertEquals(1, locked)
    }

    @Test
    fun whereTheWindowCannotBeProtectedNothingIsOffered() = runComposeUiTest {
        screen(PlatformFeatures(screenPrivacy = false)) { SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}), back = null, subject = "phone") }
        onNodeWithTag(Tags.setting("NW02")).assertExists()
        for (id in listOf("SE40", "SE41", "SE42")) onNodeWithTag(Tags.setting(id)).assertDoesNotExist()
    }

    @Test
    fun aChatChoosesWhatItsNotificationsShow() = runComposeUiTest {
        val bob = Contact(ContactId("b"), "Bob", verified = false)
        var chosen: NotifyDetail? = null
        val actions = ProfileActions({}, {}, {}, {}, {}, {}, notifyDetail = { chosen = it })
        screen { ProfileSheetContent(ContactProfile(bob, notifyDetail = NotifyDetail.Hidden), actions) }
        onNodeWithText(English.opsec.notifySender).performScrollTo().performClick()
        assertEquals(NotifyDetail.Sender, chosen)
    }

    @Test
    fun underMaximumTheChoiceIsLockedToHidden() = runComposeUiTest {
        val bob = Contact(ContactId("b"), "Bob", verified = false)
        var chosen: NotifyDetail? = null
        val actions = ProfileActions({}, {}, {}, {}, {}, {}, notifyDetail = { chosen = it })
        screen { ProfileSheetContent(ContactProfile(bob, notifyDetail = NotifyDetail.SenderAndText, notifyLocked = true), actions) }
        onNodeWithText(English.opsec.notifyMaximum).performScrollTo().assertExists()
        onNodeWithText(English.opsec.notifyFull).performScrollTo().assertIsNotEnabled()
        assertNull(chosen)
    }
}
