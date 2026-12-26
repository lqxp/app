package com.getqxchat.ui

import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.OwnProfile
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.OwnProfileActions
import com.getqxchat.ui.screens.OwnProfileEditor
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Test

/** The editor of our own profile against a fake core: links, accent, and an honest refusal of a banner that is not WebP. */
@OptIn(ExperimentalTestApi::class)
class OwnProfileTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }
    private val saved = mutableListOf<OwnProfile>()
    private var bannerCalls = 0
    private val actions = OwnProfileActions(
        load = { OwnProfile(displayName = "Ana", links = listOf("https://example.org/ana")) },
        save = { saved += it },
        banner = { null },
        setBanner = { bannerCalls++; if (it != null && it.size < 4) throw CoreFailure.Invalid },
    )

    private fun SkikoComposeUiTest.content(pick: (suspend () -> ByteArray?)?) = setContent {
        QxTheme(dark = false, strings = English) {
            CompositionLocalProvider(LocalPlatform provides PlatformFeatures(pickImage = pick)) {
                Surface(Modifier.size(390.dp, 1400.dp)) { OwnProfileEditor(actions, Modifier.verticalScroll(rememberScrollState())) }
            }
        }
    }

    @Test
    fun savesLinksAndAccent() = runSkikoComposeUiTest(Size(390f, 1400f)) {
        content(null)
        waitForIdle()
        onNodeWithTag(Tags.ownProfileLink(0)).assertExists()
        onNodeWithTag(Tags.OwnProfileAddLink).performScrollTo().performClick()
        onNodeWithTag(Tags.ownProfileLink(1)).performTextInput("https://example.org/b")
        onNodeWithTag(Tags.ownProfileAccent(0x1B7F5C)).performScrollTo().performClick()
        onNodeWithTag(Tags.OwnProfileSave).performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf("https://example.org/ana", "https://example.org/b"), saved.single().links)
        assertEquals(0x1B7F5C, saved.single().accent)
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "profile-editor-app.png"))
    }

    @Test
    fun aBannerTheCoreRefusesIsSaidPlainly() = runSkikoComposeUiTest(Size(390f, 1400f)) {
        content { byteArrayOf(1, 2) }
        waitForIdle()
        onNodeWithTag(Tags.OwnProfileBanner).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(English.ownProfile.bannerRefused).assertExists()
        assertEquals(1, bannerCalls)
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "profile-banner-refused-app.png"))
    }
}
