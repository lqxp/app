package com.getqxchat.ui

import com.getqxchat.ui.screens.oneOfEach
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.Tick
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.pages
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.Me
import com.getqxchat.ui.screens.OpenLine
import com.getqxchat.ui.screens.PlatformFeatures
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.SettingsAround
import com.getqxchat.ui.screens.SettingsList
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.WidthClass
import com.getqxchat.ui.screens.sampleOf
import com.getqxchat.ui.state.BackupState
import com.getqxchat.ui.state.CheckupStep
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.core.LinkedDevice
import com.getqxchat.ui.state.SettingsState
import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.theme.QxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO

/** The settings: every page as the app draws it, what a page never reaches, and what is asked before it is done. */
@OptIn(ExperimentalTestApi::class)
class SettingsPagesTest {
    private val out = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/settings").apply { mkdirs() }
    private val locale = Locale.getDefault()
    private val noon = System.currentTimeMillis() / 86_400_000L * 86_400_000L + 12 * 3_600_000L

    @After
    fun giveTheLanguageBack() = Locale.setDefault(locale)

    private fun picture(colour: Int) = Picture(BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB).apply {
        val g = createGraphics()
        g.paint = GradientPaint(0f, 0f, Color(colour).brighter(), 0f, 96f, Color(colour).darker())
        g.fillRect(0, 0, 96, 96)
        g.dispose()
    }.toComposeImageBitmap())

    private fun say(id: Int, text: String?, mine: Boolean, kind: MessageKind = MessageKind.Text) =
        Message(MessageId("m$id"), mine, text, noon + id * 60_000L, if (mine) Delivery.Confirmed else Delivery.Received, tick = if (mine) Tick.Read else null, kind = kind)

    private val friend = Contact(ContactId("1"), "Clearnet", verified = true)
    private val other = Contact(ContactId("2"), "kisakay", verified = false)
    private val chat = Conversation(
        friend,
        listOf(say(0, "Le serveur est revenu ?", false), say(1, "Oui, depuis ce matin.", true), say(12, "J\u2019ai refait la page des sauvegardes", false), say(13, "Tu peux regarder quand tu veux", false), say(18, "Je regarde", true)),
        withheld = false, sending = false,
    )
    private val around = SettingsAround(Me("Snayz", picture(0x8c4a2f)), chat, listOf(friend, other), mapOf(friend.id to picture(0x2f5788)))
    private val state = SettingsState(
        login = "snayz", identityKey = "221543766162011716104842590948", configNumber = 1,
        account = AccountSettings(PrivacyProfile.Standard, typing = false, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly, NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16),
        device = DeviceSettings(notificationsEnabled = true, mediaCacheMb = 340),
        devices = listOf(LinkedDevice("Pixel 9", 20_420, thisDevice = true, id = "p"), LinkedDevice("PC du salon", 20_440, thisDevice = false, id = "l")),
        backup = BackupState(enabled = true, lastVersion = 7),
        checkup = CheckupStep.entries.take(2).toSet(),
    )
    /** A computer has the name of a computer. */
    @Composable
    private fun stateHere() = if (LocalPlatform.current.screenPrivacy) state else state.copy(devices = listOf(LinkedDevice("Portable", 20_420, thisDevice = true, id = "p"), LinkedDevice("Pixel 9", 20_440, thisDevice = false, id = "l")))
    private val silent = SettingsActions({}, {}, {})

    private fun draw(name: String?, w: Int, h: Int, dark: Boolean = true, strings: Strings = French, text: Float = 1f, phone: Boolean = w < 900, act: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) {
        Locale.setDefault(if (strings === French) Locale.FRANCE else Locale.UK)
        val scale = if (name == null) 1f else 2f
        runDesktopComposeUiTest((w * scale).toInt(), (h * scale).toInt()) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(scale, text), LocalPlatform provides PlatformFeatures(screenPrivacy = phone, wallpaperColors = phone, pickImage = { null })) {
                    QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(w.dp, h.dp)) { content() } }
                }
            }
            waitForIdle()
            act()
            waitForIdle()
            if (name != null) {
                val full = "settings-$name-${w}x$h-${if (dark) "sombre" else "clair"}${if (text != 1f) "-${(text * 100).toInt()}" else ""}"
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$full.png"))
                assertAccessible(full)
                assertWholeWords(full)
            }
        }
    }

    /** The page as a phone shows it, or beside its list on a computer. */
    @Composable
    private fun Page(section: SettingsSection, subject: String? = null, s: SettingsState = stateHere(), actions: SettingsActions = silent, near: SettingsAround = around) {
        val line = remember { OpenLine() }
        AdaptiveHome(
            Destination.Settings, {}, {},
            { m, w -> SettingsList("Snayz", "snayz", section, {}, actions, m, state = s, around = near, wide = w != WidthClass.Compact && w != WidthClass.Medium, line = line) },
            { m, w ->
                val wide = w != WidthClass.Compact && w != WidthClass.Medium
                SettingsSectionScreen(section, s, actions, if (wide) null else ({}), m, near, subject, wide, line)
            },
            me = near.me, bare = true,
        )
    }

    private val pages = listOf(
        SettingsSection.Appearance to listOf("dark", "colour", "text", "bubbles", "background"),
        SettingsSection.Calls to listOf("route", "voices"),
        SettingsSection.Privacy to listOf("level", "phone", "stay", "lock", "friends"),
        SettingsSection.Notifications to listOf("shows"),
        SettingsSection.Devices to listOf("devices", "words", "space", "download"),
        SettingsSection.About to listOf("app", "licences", "developer"),
        SettingsSection.Profile to listOf(null),
    )

    @Test
    fun theListOnAPhone() {
        val list: @Composable () -> Unit = {
            AdaptiveHome(Destination.Settings, {}, {}, { m, _ -> SettingsList("Snayz", "snayz", null, {}, silent, m, checkup = state.checkup, state = state, around = around) }, null, me = around.me)
        }
        for (dark in listOf(true, false)) draw("liste", 390, 844, dark, content = list)
        draw("liste", 320, 640, text = 2f, content = list)
        draw("liste-bas", 390, 844, act = { onNodeWithTag(Tags.section(SettingsSection.About)).performScrollTo() }, content = list)
    }

    @Test
    fun everySubjectOnAPhone() {
        for ((section, subjects) in pages) for (subject in subjects) {
            val name = "${section.name.lowercase()}${subject?.let { "-$it" }.orEmpty()}"
            draw(name, 390, 844) { Page(section, subject) }
            draw(name, 320, 640, text = 2f) { Page(section, subject) }
        }
    }

    @Test
    fun everyPageInTheLight() {
        for ((section, subjects) in pages) draw(section.name.lowercase(), 390, 844, dark = false) { Page(section, subjects.first()) }
    }

    @Test
    fun everySubjectOnAComputer() {
        for ((section, subjects) in pages) for (subject in subjects) draw("${section.name.lowercase()}${subject?.let { "-$it" }.orEmpty()}", 1440, 900) { Page(section, subject) }
        for (section in listOf(SettingsSection.Appearance, SettingsSection.Privacy)) draw(section.name.lowercase(), 1440, 900, dark = false) { Page(section) }
        draw("appearance", 1024, 700) { Page(SettingsSection.Appearance) }
    }

    @Test
    fun whatIsBehindMore() {
        val more: ComposeUiTest.() -> Unit = { onNodeWithTag(Tags.More).performScrollTo().performClick(); waitForIdle() }
        for (subject in listOf("dark", "colour", "bubbles")) draw("appearance-$subject-plus", 390, 844, act = more) { Page(SettingsSection.Appearance, subject) }
        val dim = state.copy(appearance = Appearance(wallpaper = com.getqxchat.ui.core.ChatWallpaper(pattern = com.getqxchat.ui.core.WallpaperPattern.entries.first())))
        draw("appearance-background-plus", 390, 844, act = more) { Page(SettingsSection.Appearance, "background", dim) }
        draw("privacy-maximum", 390, 844, act = { onNodeWithText(French.settings.profile(PrivacyProfile.Maximum)).performClick() }) { Page(SettingsSection.Privacy) }
        draw("about-developer-on", 390, 844) { Page(SettingsSection.About, "developer", state.copy(tree = mapOf("AB10" to 1))) }
        draw("profile-logout", 390, 844, act = { onNodeWithTag(Tags.LogOut).performScrollTo().performClick() }) { Page(SettingsSection.Profile) }
        draw("appearance-empty", 390, 844) { Page(SettingsSection.Appearance, near = SettingsAround(Me("Snayz"))) }
    }

    @Test
    fun theFiveLanguagesFitASmallPhone() {
        for (lang in listOf("en", "es", "ru", "pl")) for ((section, subject) in listOf(SettingsSection.Appearance to "bubbles", SettingsSection.Privacy to "lock", SettingsSection.Devices to "words"))
            draw("${section.name.lowercase()}-$subject-$lang", 320, 640, strings = Strings.forLanguage(lang)) { Page(section, subject) }
    }

    @Test
    fun theChatShownIsOneSurfaceWithItsChoices() {
        for (subject in listOf("colour", "bubbles")) {
            draw(null, 1440, 900, content = { Page(SettingsSection.Appearance, subject) }, act = {
                val shot = onNodeWithTag(Tags.subject(subject)).captureToImage().toAwtImage()
                val chat = onNodeWithTag(Tags.ThemePreview).fetchSemanticsNode().boundsInRoot
                val at = onNodeWithTag(Tags.subject(subject)).fetchSemanticsNode().boundsInRoot
                val right = (chat.right - at.left).toInt()
                val y = (chat.top - at.top).toInt() + 30
                assertEquals("$subject, computer: a seam", Integer.toHexString(shot.getRGB(right + 6, y)), Integer.toHexString(shot.getRGB(right - 6, y)))
            })
            draw(null, 390, 844, content = { Page(SettingsSection.Appearance, subject) }, act = {
                val shot = onNodeWithTag(Tags.subject(subject)).captureToImage().toAwtImage()
                val under = onNodeWithTag(Tags.ThemePreview).fetchSemanticsNode().size.height
                assertEquals("$subject, phone: a seam", Integer.toHexString(shot.getRGB(shot.width / 2, under + 6)), Integer.toHexString(shot.getRGB(shot.width / 2, 6)))
            })
        }
    }

    @Test
    fun theLinesOfADeviceStandInTheMiddle() = draw(null, 1440, 900, content = { Page(SettingsSection.Devices, "devices") }, act = {
        val row = onNodeWithTag(com.getqxchat.ui.screens.devices.DeviceTags.row("p")).fetchSemanticsNode().boundsInRoot
        val name = onAllNodesWithText(French.pages.thisComputer).fetchSemanticsNodes().map { it.boundsInRoot }.first { it.top >= row.top && it.bottom <= row.bottom && it.left >= row.left }
        val under = onNodeWithText("Portable").fetchSemanticsNode().boundsInRoot
        assertEquals(name.top - row.top, row.bottom - under.bottom, 1.5f)
    })

    @Test
    fun onlyPlainMessagesAreShownAndNoneAfterATimer() {
        val shown = say(1, "plain", false)
        assertEquals(listOf(shown), sampleOf(listOf(shown, say(2, null, false), say(3, "x", false, MessageKind.ExpiryChange), say(4, "soon gone", false))))
    }

    @Test
    fun thePreviewKeepsTheLastMessageOfEach() {
        val m = listOf(say(1, "a", false), say(2, "b", true), say(3, "c", true))
        assertEquals(listOf(m[0], m[2]), oneOfEach(m))
        assertEquals(listOf(m[2]), oneOfEach(m.drop(1)))
        assertEquals(emptyList<Message>(), oneOfEach(emptyList()))
    }

    @Test
    fun thePreviewIsOnlyAPicture() = draw(null, 390, 844, content = { Page(SettingsSection.Appearance) }, act = {
        // Nothing of it for a screen reader or the keyboard, and no name of a friend.
        for (m in chat.messages) assertEquals(0, onAllNodesWithText(m.text!!).fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithText("Clearnet").fetchSemanticsNodes().size)
        // A finger on it still scrolls the page.
        val before = onNodeWithTag(Tags.ThemeGroup).fetchSemanticsNode().positionInRoot.y
        onNodeWithTag(Tags.subject("dark")).performTouchInput { swipeUp(startY = 180f, endY = 20f) }
        waitForIdle()
        assertTrue(onNodeWithTag(Tags.ThemeGroup).fetchSemanticsNode().positionInRoot.y < before)
    })

    @Test
    fun maximumIsAskedAndTheWayBackIsFirst() {
        var chosen: PrivacyProfile? = null
        draw(null, 390, 844, strings = English, content = { Page(SettingsSection.Privacy, actions = SettingsActions({}, { chosen = it }, {})) }, act = {
            onNodeWithText(English.settings.profile(PrivacyProfile.Maximum)).performClick()
            onNodeWithTag(Tags.MaximumSheet).assertIsDisplayed()
            onNodeWithText(English.pages.cancel).assertIsFocused().performClick()
            waitForIdle()
            onNodeWithTag(Tags.MaximumSheet).assertDoesNotExist()
            assertNull(chosen)
            onNodeWithText(English.settings.profile(PrivacyProfile.Maximum)).performClick()
            onNodeWithTag(Tags.MaximumYes).performClick()
            assertEquals(PrivacyProfile.Maximum, chosen)
        })
    }

    @Test
    fun aWaitingSubjectOpensAndTheOpenOneWaits() = draw(null, 390, 844, content = { Page(SettingsSection.Calls) }, act = {
        onNodeWithTag(Tags.TransportGroup).assertExists()
        onNodeWithTag(Tags.VoiceGroup).assertDoesNotExist()
        onNodeWithTag(Tags.subject("voices")).performClick()
        waitForIdle()
        onNodeWithTag(Tags.VoiceGroup).assertExists()
        onNodeWithTag(Tags.TransportGroup).assertDoesNotExist()
        onNodeWithTag(Tags.subject("route")).assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
    })

    @Test
    fun theTileSaysWhetherNotificationsAreOnAndThePrivacyPageAgrees() {
        for ((s, tile) in listOf(state to "Activées, sans aperçu", state.copy(account = state.account.copy(notify = NotifyContent.Off)) to "Désactivées")) {
            draw(null, 390, 844, content = { AdaptiveHome(Destination.Settings, {}, {}, { m, _ -> SettingsList("Snayz", "snayz", null, {}, silent, m, state = s, around = around) }, null, me = around.me) }, act = {
                onNodeWithText(tile, useUnmergedTree = true).assertExists()
            })
        }
        draw(null, 390, 844, content = { Page(SettingsSection.Privacy, "level", state.copy(device = state.device.copy(notificationsEnabled = false))) }, act = {
            onNodeWithText("Tu reçois les notifications.", useUnmergedTree = true).assertDoesNotExist()
        })
    }

    @Test
    fun askingForNotificationsAgainTakesBackTheAccountsOff() {
        var now by mutableStateOf(state.copy(account = state.account.copy(notify = NotifyContent.Off)))
        draw(null, 390, 844, strings = English, content = { Page(SettingsSection.Notifications, s = now, actions = SettingsActions({ now = it }, {}, {})) }, act = {
            onNodeWithText(English.pages.nothing).assertIsSelected()
            onNodeWithText(English.pages.newMessage).performClick()
            assertEquals(NotifyContent.NewMessageOnly, now.account.notify)
            onNodeWithText(English.pages.newMessage).assertIsSelected()
        })
    }

    @Test
    fun theSearchLeadsToTheSubject() {
        var at: Pair<SettingsSection, String?>? = null
        draw(null, 390, 844, strings = English, content = { SettingsList("a", "a", null, {}, silent, state = state, around = around, openAt = { s, t -> at = s to t }) }, act = {
            onNodeWithTag(Tags.SettingsSearchOpen).performClick()
            onNodeWithTag(Tags.SettingsSearch).performTextInput("contrast")
            waitForIdle()
            onAllNodesWithTag(Tags.SettingsResult)[0].performClick()
            assertEquals(SettingsSection.Appearance to "dark", at)
        })
    }
}
