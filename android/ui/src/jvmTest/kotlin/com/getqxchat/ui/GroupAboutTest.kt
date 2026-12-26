package com.getqxchat.ui

import com.getqxchat.ui.screens.GroupSubject
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupAbout
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.theme.QxTheme
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Test

private val members = listOf(
    GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
    GroupMember(MemberId("ana"), "Ana Morel", GroupRole.Moderator, me = false, mutedUntilMs = null),
)
private fun climbing(role: GroupRole?) = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(2, role, removed = false, locked = false, slowModeSeconds = 0))

/** A picture to decode (the screens draw any image the platform decodes; the core only ever stores WebP). */
private val picture: ByteArray = run {
    val img = BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB)
    val g = img.createGraphics()
    g.paint = GradientPaint(0f, 0f, Color(0x2E7D6B), 256f, 256f, Color(0xE0A458))
    g.fillRect(0, 0, 256, 256)
    g.dispose()
    ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
}
private const val ABOUT = "Saturday climbs at the crag. Bring a rope and snacks."

/** The group's description and image: what each role sees, the edit sheet, its refusal. */
@OptIn(ExperimentalTestApi::class)
class GroupAboutTest {
    private val out = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/wave3").apply { mkdirs() }

    private fun actions(calls: MutableList<String> = mutableListOf(), fail: Boolean = false) = GroupActions(
        {}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {},
        setDescription = { if (fail) throw CoreFailure.Other("refused"); calls += "description $it" },
        setImage = { if (fail) throw CoreFailure.Invalid; calls += "image ${it?.size}" },
    )

    @Composable
    private fun view(role: GroupRole?, about: GroupAbout, actions: GroupActions, compact: Boolean = true) {
        val c = climbing(role)
        CompositionLocalProvider(LocalPlatform provides PlatformFeatures(pickImage = { picture })) {
            GroupPage(c, GroupSheet(members, emptyList(), emptyList(), about = about), listOf(c), actions, compact = compact)
        }
    }

    private fun ComposeUiTest.aboutPage() { onNodeWithTag(Tags.GroupAboutLine).performClick(); waitForIdle() }

    private fun shoot(state: String, role: GroupRole?, about: GroupAbout, fail: Boolean = false, setup: ComposeUiTest.() -> Unit = {}) {
        for ((w, h, size) in listOf(Triple(390, 844, "phone"), Triple(1440, 900, "desktop"))) for (dark in listOf(false, true)) for (fr in listOf(false, true)) {
            if (fr && (dark || size == "desktop")) continue
            runDesktopComposeUiTest(w, h) {
                setContent {
                    QxTheme(dark = dark, strings = if (fr) Strings.forLanguage("fr") else English) {
                        Surface(Modifier.size(w.dp, h.dp)) { view(role, about, actions(fail = fail), w < 900) }
                    }
                }
                waitForIdle()
                if (w < 900) aboutPage()
                setup()
                waitForIdle()
                val name = "meta-group-info-$state-$size-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}-app"
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
            }
        }
    }

    private val full = GroupAbout(ABOUT, picture, hasImage = true, mayEdit = true)

    @Test
    fun shots() {
        shoot("view", GroupRole.Owner, full)
        shoot("empty", GroupRole.Owner, GroupAbout(null, null, hasImage = false, mayEdit = true))
        shoot("member", null, full.let { GroupAbout(it.description, it.image, true, mayEdit = false) })
        shoot("edit", GroupRole.Owner, full, setup = { onNodeWithTag(Tags.GroupAboutField).performTextReplacement("Only on Sundays") })
        shoot("edit-error", GroupRole.Owner, full, fail = true, setup = {
            onNodeWithTag(Tags.GroupAboutField).performTextReplacement("Only on Sundays")
            onNodeWithTag(Tags.GroupAboutSave).performClick()
        })
    }

    private fun ComposeUiTest.open(role: GroupRole?, about: GroupAbout, actions: GroupActions) =
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 1200.dp)) { view(role, about, actions) } } }.also { aboutPage() }

    @Test
    fun anAdminSavesTheDescriptionAndPicksAndRemovesTheImage() = runDesktopComposeUiTest(390, 1200) {
        val calls = mutableListOf<String>()
        open(GroupRole.Owner, full, actions(calls))
        onNodeWithText(ABOUT).assertExists()
        onNodeWithTag(Tags.GroupAboutSave).assertExists()
        onNodeWithTag(Tags.GroupAboutField).performTextReplacement("Sundays")
        onNodeWithTag(Tags.GroupAboutSave).performClick()
        waitForIdle()
        onNodeWithTag(Tags.GroupAboutImage).performClick()
        waitForIdle()
        onNodeWithTag(Tags.GroupAboutRemove).performClick()
        waitForIdle()
        assertEquals(listOf("description Sundays", "image ${picture.size}", "image null"), calls)
    }

    @Test
    fun theDescriptionOverTheLimitCannotBeSaved() = runDesktopComposeUiTest(390, 1200) {
        open(GroupRole.Owner, full, actions())
        onNodeWithTag(Tags.GroupAboutField).performTextReplacement("é".repeat(257))
        onNodeWithText(English.groups.aboutBytes(514, 512)).assertExists()
        onNodeWithTag(Tags.GroupAboutSave).assertIsNotEnabled()
    }

    @Test
    fun aRefusalIsShownInTheSheet() = runDesktopComposeUiTest(390, 1200) {
        open(GroupRole.Owner, full, actions(fail = true))
        onNodeWithTag(Tags.GroupAboutField).performTextReplacement("x")
        onNodeWithTag(Tags.GroupAboutSave).performClick()
        waitForIdle()
        onNodeWithText(English.groups.aboutRefused).assertExists()
    }

    @Test
    fun aPlainMemberReadsButHasNoEditAction() = runDesktopComposeUiTest(390, 1200) {
        open(null, GroupAbout(ABOUT, picture, true, mayEdit = false), actions())
        onNodeWithText(ABOUT).assertExists()
        onNodeWithText(English.groups.aboutAdminsOnly).assertExists()
        for (t in listOf(Tags.GroupAboutField, Tags.GroupAboutImage, Tags.GroupAboutRemove, Tags.GroupAboutSave)) onNodeWithTag(t).assertDoesNotExist()
    }
}
