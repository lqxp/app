package com.getqxchat.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runSkikoComposeUiTest
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.NotifyDetail
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfilePane
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Test

/** Screenshots of the OPSEC rows: each state, phone and desktop, light and dark. */
@OptIn(ExperimentalTestApi::class)
class OpsecShotsTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }
    private val bob = Contact(ContactId("b"), "Bob", verified = false)
    private val settings = SettingsState(
        "grace", "0".repeat(30), 1,
        AccountSettings(PrivacyProfile.Standard, true, false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        DeviceSettings(true, 500),
    )
    private val profileActions = ProfileActions({}, {}, {}, {}, {}, {})

    private fun shoot(name: String, platform: PlatformFeatures = PlatformFeatures(), scrollTo: String? = null, content: @Composable (wide: Boolean) -> Unit) {
        for ((size, w, h) in listOf(Triple("phone", 390f, 1400f), Triple("desktop", 1440f, 1000f))) for (dark in listOf(false, true)) {
            runSkikoComposeUiTest(Size(w, h)) {
                setContent { A11yScale {
                    QxTheme(dark = dark, strings = English) {
                        CompositionLocalProvider(LocalPlatform provides platform) { Surface(Modifier.fillMaxSize()) { content(size == "desktop") } }
                    }
                }}
                waitForIdle()
                scrollTo?.let { onNodeWithTag(it).performScrollTo() }
                waitForIdle()
                assertAccessible("opsec-$name-$size-${if (dark) "dark" else "light"}")
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "opsec-$name-$size-${if (dark) "dark" else "light"}-app.png"))
            }
        }
    }

    @Composable
    private fun profile(p: ContactProfile, wide: Boolean) = if (wide) ProfilePane(p, profileActions) else ProfileSheetContent(p, profileActions)

    @Test fun notifyHidden() = shoot("notify-hidden", scrollTo = Tags.NotifyDetail) { profile(ContactProfile(bob, notifyDetail = NotifyDetail.Hidden), it) }

    @Test fun notifyFull() = shoot("notify-full", scrollTo = Tags.NotifyDetail) { profile(ContactProfile(bob, notifyDetail = NotifyDetail.SenderAndText), it) }

    @Test fun notifyMaximum() = shoot("notify-maximum", scrollTo = Tags.NotifyDetail) {
        profile(ContactProfile(bob, notifyDetail = NotifyDetail.SenderAndText, notifyLocked = true), it)
    }

    @Test fun lockAndScreenAndroid() = shoot("privacy-android", PlatformFeatures(screenPrivacy = true), scrollTo = Tags.setting("SE40")) {
        SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}), back = null, subject = "phone")
    }

    @Test fun lockAndScreenDesktop() = shoot("privacy-desktop") {
        SettingsSectionScreen(SettingsSection.Privacy, settings, SettingsActions({}, {}, {}), back = null, subject = "phone")
    }
}
