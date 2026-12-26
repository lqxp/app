@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)

package com.getqxchat.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.PollOption
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PollCard
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.QxTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

private val people = listOf("Ana Morel", "Léo Martin", "Sofia Kowalska", "Ben Dubois", "Mia Rossi", "Tom Weber", "Iris Novak", "Grace")
private fun ids(vararg n: Int) = n.map { MemberId(people[it]) }
private val names: (MemberId) -> String = { it.raw }

/** The poll card in its four states: open, my vote, several answers, closed. */
private val states = listOf(
    "Open" to Poll("Where do we climb on Saturday?", listOf(PollOption("Fontainebleau", ids(0, 1, 2)), PollOption("The indoor gym", ids(3, 4)), PollOption("Rest day", emptyList())), false, false, 5, 0, true),
    "My vote" to Poll("Where do we climb on Saturday?", listOf(PollOption("Fontainebleau", ids(0, 1, 2, 7)), PollOption("The indoor gym", ids(3, 4)), PollOption("Rest day", emptyList())), false, false, 6, 1, true),
    "Several answers" to Poll(
        "What should we bring?",
        listOf(PollOption("Rope", ids(0, 1, 2, 3, 4, 7)), PollOption("Quickdraws", ids(0, 1)), PollOption("Crash pad", ids(2, 3, 4, 5, 7)), PollOption("Snacks", ids(0, 1, 2, 3, 4, 5, 6))),
        true, false, 8, 0b101, true,
    ),
    "Closed" to Poll("Which date for the trip?", listOf(PollOption("12 April", ids(0, 1)), PollOption("19 April", ids(1, 2, 3, 4, 7)), PollOption("26 April", ids(6))), false, true, 7, 0b10, false),
)

class PollStatesTest {
    private val out = File(System.getProperty("qxp.screensDir") ?: "build/screens").apply { mkdirs() }

    private fun shoot(name: String, width: Int, height: Int, dark: Boolean, content: @Composable () -> Unit): List<String> {
        val scene = ImageComposeScene(width, height, Density(1f)) {
            QxTheme(Appearance(), dark, Contrast.Standard, English) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    CompositionLocalProvider(LocalPlatform provides DesktopFeatures, content = content)
                }
            }
        }
        try {
            for (t in 0L..1_000L step 100L) scene.render(t * 1_000_000)
            val image = scene.render(1_500_000_000)
            val pixels = IntArray(width * height).also { image.toComposeImageBitmap().readPixels(it) }
            val problems = ContrastCheck(width, height, pixels).check(scene.semanticsOwners).map { "$name: $it" }
            File(out, "$name.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
            return problems
        } finally {
            scene.close()
        }
    }

    @Composable
    private fun Labelled(label: String, p: Poll) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PollCard(p, names, {}, {})
    }

    @Test
    fun drawsThePollInItsFourStates() {
        val problems = mutableListOf<String>()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            problems += shoot("poll-states-phone-$theme", 390, 1700, dark) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) { for ((l, p) in states) Labelled(l, p) }
            }
            problems += shoot("poll-states-desktop-$theme", 1440, 1000, dark) {
                FlowRow(Modifier.padding(40.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(32.dp), maxItemsInEachRow = 3) {
                    for ((l, p) in states) Box(Modifier.width(420.dp)) { Labelled(l, p) }
                }
            }
        }
        assertEquals(emptyList<String>(), problems)
    }
}
