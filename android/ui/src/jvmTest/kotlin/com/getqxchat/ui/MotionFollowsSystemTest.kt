package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.MotionLevel
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.core.ThemeFile
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.LocalSystemMotionOff
import com.getqxchat.ui.theme.QxMotionScheme
import com.getqxchat.ui.theme.QxReducedMotionScheme
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.resolvedMotion
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Motion never chosen follows the system (Android's
 * "remove animations", the desktop's setting where it can be read); an
 * explicit choice wins. A theme file from before, which always said
 * "expressive", cannot tell a choice from the default: it follows the system.
 */
@OptIn(ExperimentalTestApi::class)
class MotionFollowsSystemTest {
    private val shots = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }

    @Test
    fun neverChosenFollowsTheSystemAndAChoiceWins() {
        assertEquals(MotionLevel.Reduced, resolvedMotion(null, systemOff = true))
        assertEquals(MotionLevel.Expressive, resolvedMotion(null, systemOff = false))
        assertEquals(MotionLevel.Expressive, resolvedMotion(MotionLevel.Expressive, systemOff = true))
        assertEquals(MotionLevel.Reduced, resolvedMotion(MotionLevel.Reduced, systemOff = false))
        assertEquals(null, Appearance().motion)
    }

    private fun schemeOf(appearance: Appearance, systemOff: Boolean): MotionScheme {
        var scheme: MotionScheme? = null
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalSystemMotionOff provides systemOff) {
                    QxTheme(appearance, dark = false, contrast = Contrast.Standard, strings = English) { scheme = MaterialTheme.motionScheme }
                }
            }
            waitForIdle()
        }
        return scheme!!
    }

    @Test
    fun systemOffDrawsReducedMotion() = assertSame(QxReducedMotionScheme, schemeOf(Appearance(), systemOff = true))

    @Test
    fun anExplicitExpressiveChoiceStillAnimatesWhenTheSystemIsOff() = assertSame(QxMotionScheme, schemeOf(Appearance(motion = MotionLevel.Expressive), systemOff = true))

    @Test
    fun theDeviceFileKeepsAChoiceApartFromTheDefault() {
        val file = Files.createTempDirectory("motion").resolve("theme").toFile()
        ThemeFile(file).write(Appearance(motion = MotionLevel.Expressive))
        assertEquals(MotionLevel.Expressive, ThemeFile(file).read().motion)
        ThemeFile(file).write(Appearance())
        assertEquals(null, ThemeFile(file).read().motion)
        // Written before this choice existed: "expressive" was the default, so it follows the system.
        file.writeText("{ \"qxchatTheme\": 1, \"motion\": \"expressive\" }")
        assertEquals(null, ThemeFile(file).read().motion)
        file.writeText("{ \"qxchatTheme\": 1, \"motion\": \"reduced\" }")
        assertEquals(MotionLevel.Reduced, ThemeFile(file).read().motion)
        file.writeText("Light Blue Standard motion 115")
        assertEquals(null, ThemeFile(file).read().motion)
    }

    private val settings = SettingsState(
        login = "bobf85753", identityKey = "221543766162011716104842590948", configNumber = 1,
        account = AccountSettings(PrivacyProfile.Standard, typing = true, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        device = DeviceSettings(notificationsEnabled = false, mediaCacheMb = 500),
    )

    @Test
    fun theAppearancePageOffersSystemFirstInEveryLanguage() {
        for (lang in listOf("en", "fr", "es", "ru", "pl")) {
            val strings = Strings.forLanguage(lang)
            assertEquals(5, listOf("en", "fr", "es", "ru", "pl").map { Strings.forLanguage(it).theme.motionName(null) }.toSet().size)
            runComposeUiTest {
                var changed: SettingsState? = null
                setContent {
                    A11yScale {
                        QxTheme(dark = false, strings = strings) {
                            Surface(Modifier.size(390.dp, 844.dp)) { SettingsSectionScreen(SettingsSection.Appearance, settings, SettingsActions({ changed = it }, {}, {}), back = null, subject = "bubbles") }
                        }
                    }
                }
                onNodeWithTag(Tags.More).performScrollTo().performClick()
                onNodeWithTag(Tags.MotionGroup).performScrollTo()
                waitForIdle()
                assertAccessible("motion-system-$lang")
                shots?.let { ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(it, "a11y-motion-system-$lang-phone-app.png")) }
                if (lang == "en") {
                    onNodeWithTag(Tags.MotionGroup).performScrollTo()
                    onNodeWithText(strings.theme.motionName(MotionLevel.Expressive)).performClick()
                    assertEquals(MotionLevel.Expressive, changed?.appearance?.motion)
                }
            }
        }
    }
}
