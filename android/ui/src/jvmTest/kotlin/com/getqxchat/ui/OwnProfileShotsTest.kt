package com.getqxchat.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.OwnProfile
import com.getqxchat.ui.core.ProfileStatus
import com.getqxchat.ui.core.StatusKind
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.OwnProfileActions
import com.getqxchat.ui.screens.OwnProfileEditor
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Test

/** Screenshots of the own-profile editor: every state it has, phone and desktop, light and dark, plus French. */
@OptIn(ExperimentalTestApi::class)
class OwnProfileShotsTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }
    private val long = "https://example.org/" + "a-very-long-path-segment/".repeat(6)
    private val full = OwnProfile(
        displayName = "Ana Maria Fernandez de la Cruz-Oyarzabal the Third of Somewhere",
        bio = "Walks on Sundays. ".repeat(10), pronouns = "she/her", accent = 0x1B7F5C,
        status = ProfileStatus(StatusKind.Idle, "away"), links = List(4) { "$long$it" },
    )
    private val sample = OwnProfile(displayName = "Ana", bio = "Walks on Sundays.", pronouns = "she/her", accent = 0x2090EA, links = listOf("https://example.org/ana"))
    private val empty = OwnProfile(displayName = "Ana")

    private data class Size2(val name: String, val w: Float, val h: Float)

    private fun shoot(state: String, profile: OwnProfile, hasBanner: Boolean = false, pick: (suspend () -> ByteArray?)? = { byteArrayOf(1, 2) },
                      fail: Boolean = false, loadFails: Boolean = false, after: SkikoComposeUiTest.() -> Unit = {}, french: Boolean = false, onlyLight: Boolean = false) {
        val sizes = if (french) listOf(Size2("phone", 390f, 1500f)) else listOf(Size2("phone", 390f, 1500f), Size2("desktop", 1440f, 1100f))
        for (sz in sizes) for (dark in if (french || onlyLight) listOf(false) else listOf(false, true)) {
            val actions = OwnProfileActions(
                load = { if (loadFails) throw CoreFailure.Invalid else profile },
                save = { if (fail) throw CoreFailure.Invalid },
                banner = { if (hasBanner) byteArrayOf(1) else null },
                setBanner = { if (it != null) throw CoreFailure.Invalid },
            )
            runSkikoComposeUiTest(Size(sz.w, sz.h)) {
                setContent { A11yScale {
                    QxTheme(dark = dark, strings = if (french) French else English) {
                        CompositionLocalProvider(LocalPlatform provides PlatformFeatures(pickImage = pick)) {
                            Surface(Modifier.fillMaxSize()) { OwnProfileEditor(actions, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) }
                        }
                    }
                }}
                waitForIdle()
                after()
                waitForIdle()
                val theme = if (dark) "dark" else "light"
                assertAccessible("profile-editor-$state-${sz.name}-$theme")
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "profile-editor-$state-${sz.name}-$theme${if (french) "-fr" else ""}-app.png"))
            }
        }
    }

    @Test fun populated() = shoot("populated", sample)
    @Test fun empty() = shoot("empty", empty, pick = null)
    @Test fun overflow() = shoot("overflow", full, hasBanner = true)
    @Test fun loadError() = shoot("error-load", sample, loadFails = true)
    @Test fun badLink() = shoot("error-link", sample, fail = true, after = {
        onNodeWithTag(Tags.OwnProfileSave).performClick()
    })
    @Test fun bannerRefused() = shoot("error-banner", sample, after = { onNodeWithTag(Tags.OwnProfileBanner).performClick() })
    @Test fun saved() = shoot("saved", sample, after = {
        onNodeWithTag(Tags.OwnProfileAddLink).performClick()
        onNodeWithTag(Tags.ownProfileLink(1)).performTextInput("https://example.org/b")
        onNodeWithTag(Tags.OwnProfileSave).performClick()
    })
    @Test fun frenchRefused() = shoot("error-banner", sample, french = true, after = { onNodeWithTag(Tags.OwnProfileBanner).performClick() })
    @Test fun frenchPopulated() = shoot("populated", full, french = true, hasBanner = true)
}
