package com.getqxchat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.screens.BadgeImage
import java.io.File
import javax.imageio.ImageIO
import com.getqxchat.ui.screens.BadgeKind
import com.getqxchat.ui.screens.art
import com.getqxchat.ui.screens.badgeKind
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.LocalSheet
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfileSheetContent
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.LocalV1Scope
import com.getqxchat.ui.state.V1Scope
import com.getqxchat.ui.theme.BadgeArt
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.Sheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BadgeArtTest {
    // The ids of the core (qxp-core badge.rs: PROFILE_BADGES, PROTECTED_BADGES,
    // SENIORITY), then those the apps already name.
    private val marks = listOf("verified", "checked-auto", "key-changed")
    private val ids = listOf(
        "alpha", "early-user", "bug-hunter", "staff", "seniority", "system", "server-admin", "moderator",
        "ker-verified", "bot", "bot-certified", "golden-bug-hunter", "contributor", "artist", "vip", "translator",
    )

    // In a UI test: the badges' file needs the graphics library loaded, also when run alone.
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun everyBadgeIdHasItsRibbonArtAtBothSizes() = runComposeUiTest {
        for (id in ids) {
            val kind = BadgeKind.entries.single { it.id == id }
            // The ribbon set is drawn on a 960 box; the old drawings were on 24 and 16.
            for (size in listOf(16.dp, 24.dp)) assertEquals("$id at $size", 960f, kind.art(size).viewportWidth, 0f)
        }
        assertEquals((ids + marks).sorted(), BadgeKind.entries.map { it.id }.sorted())
        for (id in ids) assertEquals(id, badgeKind(id)?.id)
        // Shipped ahead of their ids.
        for (art in listOf(BadgeArt.Certified, BadgeArt.Certified16, BadgeArt.Partner, BadgeArt.Partner16)) assertEquals(960f, art.viewportWidth, 0f)
        // The verification states wear the icons' shields, never a tick of their own.
        val shields = listOf(QxIcons.Verified, QxIcons.Verified, QxIcons.Warning)
        assertEquals(shields, marks.map { id -> BadgeKind.entries.single { it.id == id }.art(16.dp) })
    }

    @Test
    fun aServerIdIsSpelledExactlyAndNeverDrawsAVerificationMark() {
        for (id in marks + listOf("early_user", "bug_hunter", "mod", "admin", "Staff")) assertNull(id, badgeKind(id))
    }

    /** Every badge at 16, 20, 24 and 48 dp on a dark, a light and coloured sheets: a picture to look at, not a check. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun picturesOfTheBadges() {
        val out = System.getenv("QXP_SHOTS")?.let(::File) ?: return
        val sheets = mapOf(
            "dark" to listOf(0xff121212), "light" to listOf(0xffffffff),
            "colour" to listOf(0xff1d4f90, 0xff005e52, 0xff75212f, 0xffb7d7ff, 0xffedd0a0),
        )
        for ((name, grounds) in sheets) runDesktopComposeUiTest(width = 19 * 56, height = grounds.size * 148) {
            setContent {
                QxTheme(dark = name != "light", strings = English) { Column(Modifier.fillMaxSize()) {
                    for (ground in grounds) CompositionLocalProvider(LocalSheet provides if (name == "colour") onColour(Color(ground)) else null) { Column(Modifier.background(Color(ground)).padding(vertical = 8.dp)) {
                        for (size in listOf(16.dp, 20.dp, 24.dp, 48.dp)) Row(Modifier.padding(vertical = 3.dp), Arrangement.spacedBy(0.dp), Alignment.CenterVertically) {
                            for (b in BadgeKind.entries) Column(Modifier.padding(horizontal = (56.dp - size) / 2), Arrangement.Center) { BadgeImage(b, size) }
                        }
                    } }
                } }
            }
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out.apply { mkdirs() }, "badges-$name.png"))
        }
    }

    private fun onColour(ground: Color): Sheet {
        val ink = if (ground.red + ground.green + ground.blue < 1.5f) Color.White else Color.Black
        return Sheet(ground, ink, ink, ground)
    }

    /** The real pages that carry badges and marks: profile sheet, a badge's sheet, chat header. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun picturesOfTheRealPages() {
        val out = System.getenv("QXP_SHOTS")?.let(::File)?.apply { mkdirs() } ?: return
        val bob = Contact(ContactId("b"), "Bob", verified = true)
        val profile = ContactProfile(bob, username = "bob", badges = listOf(BadgeKind.Staff, BadgeKind.EarlyUser))
        for (dark in listOf(true, false)) {
            val mode = if (dark) "dark" else "light"
            fun page(name: String, content: @Composable () -> Unit, act: ComposeUiTest.() -> Unit = {}) = runComposeUiTest {
                setContent {
                    CompositionLocalProvider(LocalV1Scope provides V1Scope.Full) {
                        QxTheme(dark = dark, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { content() } }
                    }
                }
                waitForIdle()
                act()
                waitForIdle()
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "badges-page-$name-$mode.png"))
            }
            val sheet: @Composable () -> Unit = { ProfileSheetContent(profile, ProfileActions({}, {}, {}, {}, {}, {})) }
            page("profile", sheet)
            page("badge-sheet", sheet) { onAllNodesWithTag(Tags.ProfileBadge, useUnmergedTree = true).onFirst().performClick() }
            page("chat", { ConversationScreen(Conversation(bob, listOf(Message(MessageId("1"), false, "hi", 0, Delivery.Received)), withheld = false, sending = false), ConversationActions({}, {}, {}, {})) })
        }
    }
}
