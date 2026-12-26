package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.theme.QxTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

/** A page's header goes on behind the clock, never over the banner that stands above the pages. */
@OptIn(ExperimentalTestApi::class)
class BannerTest {
    @Test
    fun aPagesHeaderLeavesTheUnsignedBannerWhole() = runDesktopComposeUiTest(390, 844) {
        setContent {
            QxTheme(dark = false) {
                Surface(Modifier.size(390.dp, 844.dp)) {
                    PlaceShots.App(PlaceShots.phase())
                    @Suppress("UNCHECKED_CAST")
                    (AppModel::class.java.getDeclaredField("_unsignedRelease").apply { isAccessible = true }.get(PlaceShots.model) as MutableStateFlow<Boolean>).value = true
                }
            }
        }
        // The whole banner, pixel by pixel.
        fun banner(): List<Int> {
            waitForIdle()
            val bottom = onNodeWithTag(Tags.UnsignedRelease).getBoundsInRoot().bottom.value.toInt()
            val image = onAllNodes(isRoot())[0].captureToImage().toAwtImage()
            return (0 until bottom).flatMap { y -> (0 until image.width).map { x -> image.getRGB(x, y) } }
        }
        val before = banner()
        onNodeWithTag(Tags.nav(Destination.Settings)).performClick()
        onNodeWithTag(Tags.section(SettingsSection.Privacy)).performClick()
        onNodeWithTag(Tags.SettingsSection).assertExists()
        val after = banner()
        assertEquals("pixels of the banner painted over", 0, before.indices.count { before[it] != after[it] })
    }
}
