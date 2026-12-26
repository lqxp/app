package com.getqxchat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.SharedItem
import com.getqxchat.ui.core.SharedKind
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.i18n.Polish
import com.getqxchat.ui.i18n.Russian
import com.getqxchat.ui.i18n.Spanish
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.i18n.sharedMedia
import com.getqxchat.ui.screens.SharedMediaActions
import com.getqxchat.ui.screens.SharedMediaContent
import com.getqxchat.ui.screens.SharedMediaTags
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.SharedMediaSheet
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

private val chat = ContactId("c1")

private fun file(id: String, kind: FileKind, name: String? = null, fromMe: Boolean = false) = SharedItem(
    Message(MessageId(id), fromMe, null, 1_760_000_000_000, Delivery.Received, kind = MessageKind.Attachment(kind, 2_400_000, name, null)),
)

private fun link(id: String, vararg links: String) =
    SharedItem(Message(MessageId(id), false, links.joinToString(" "), 1_760_000_000_000, Delivery.Received), links.toList())

/** The shared media sheet: each tab shows its items, drives the model's calls, and says when it is empty. */
@OptIn(ExperimentalTestApi::class)
class SharedMediaTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }
    private val calls = mutableListOf<String>()
    private val actions = SharedMediaActions(
        show = { calls += "show $it" }, older = { calls += "older" }, fetch = { calls += "fetch ${it.raw}" },
        showInChat = { calls += "chat ${it.raw}" }, close = { calls += "close" },
    )

    private fun ComposeUiTest.screen(sheet: SharedMediaSheet, strings: Strings = English, dark: Boolean = false, width: Int = 390, height: Int = 844) = setContent { A11yScale {
        QxTheme(dark = dark, strings = strings) {
            // The sheet is at most 640 dp wide and centred, as QxSheet draws it.
            Surface(Modifier.size(width.dp, height.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 640.dp)) { SharedMediaContent(sheet, { if (it.message.fromMe) "You" else "Ana" }, actions) }
                }
            }
        }
    }}

    /** One state in both sizes and both themes: media-<state>-<size>-<theme>[-fr]-app.png. */
    private fun every(state: String, sheet: SharedMediaSheet, strings: Strings = English, fr: Boolean = false) {
        for ((size, wh) in listOf("phone" to (390 to 844), "desktop" to (1440 to 900))) for (dark in listOf(false, true)) runDesktopComposeUiTest(wh.first, wh.second) {
            screen(sheet, strings, dark, wh.first, wh.second)
            shot("$state-$size-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}")
        }
    }

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        assertAccessible("media-$name")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "media-$name-app.png"))
    }

    @Test
    fun everyTabSaysWhenItIsEmptyAndNothingBeforeItIsRead() {
        for (kind in SharedKind.entries) runComposeUiTest {
            screen(SharedMediaSheet(chat, kind, loaded = true))
            onNodeWithTag(SharedMediaTags.Empty).assertExists()
            onNodeWithText(English.sharedMedia.empty(kind)).assertExists()
            onNodeWithTag(SharedMediaTags.tab(kind)).assertIsSelected()
        }
        runComposeUiTest {
            screen(SharedMediaSheet(chat, SharedKind.Media, loaded = false))
            onNodeWithTag(SharedMediaTags.Empty).assertDoesNotExist()
        }
    }

    @Test
    fun tabsAskTheModelForTheirKind() = runComposeUiTest {
        screen(SharedMediaSheet(chat, loaded = true))
        for (kind in SharedKind.entries) onNodeWithTag(SharedMediaTags.tab(kind)).performClick()
        assertEquals(SharedKind.entries.map { "show $it" }, calls)
    }

    @Test
    fun aPhotoNotFetchedOffersTheDownloadAndTheWayToItsMessage() = runComposeUiTest {
        val photo = file("p1", FileKind.Image)
        val mine = file("p2", FileKind.Image, fromMe = true)
        screen(
            SharedMediaSheet(
                chat, SharedKind.Media, listOf(mine, photo), next = MessageId("p1"), loaded = true,
                shown = mapOf(photo.message.id to AttachmentShown.Remote, mine.message.id to AttachmentShown.Saved),
            ),
        )
        onNodeWithTag(SharedMediaTags.item(photo.message.id)).assertExists()
        onNodeWithText("You", substring = true).assertExists()
        assertEquals(1, onAllNodesWithTag(Tags.FetchAttachment).fetchSemanticsNodes().size)
        onNodeWithTag(Tags.FetchAttachment).performClick()
        onNodeWithTag(SharedMediaTags.jump(photo.message.id)).performClick()
        onNodeWithTag(SharedMediaTags.Older).performScrollTo().performClick()
        assertEquals(listOf("fetch p1", "chat p1", "older"), calls)
    }

    @Test
    fun filesShowTheirNames() = runComposeUiTest {
        screen(SharedMediaSheet(chat, SharedKind.Files, listOf(file("f1", FileKind.File, "plan.pdf"), file("f2", FileKind.File, "notes.txt")), loaded = true))
        onNodeWithText("plan.pdf").assertExists()
        onNodeWithText("notes.txt").assertExists()
        onNodeWithTag(SharedMediaTags.Older).assertDoesNotExist()
    }

    @Test
    fun aLinkIsTextThatLeadsToItsMessage() = runComposeUiTest {
        screen(SharedMediaSheet(chat, SharedKind.Links, listOf(link("l1", "https://example.org/plan?v=2", "https://example.org/b"), link("l2", "https://qxchat.example")), loaded = true))
        onNodeWithText("https://example.org/plan?v=2").assertExists()
        onNodeWithText("https://example.org/b").assertExists()
        onNodeWithText(English.sharedMedia.linksNote).assertExists()
        onNodeWithText("https://qxchat.example").performClick()
        // Choosing a link goes to the message; nothing else is asked (no fetch, no open).
        assertEquals(listOf("chat l2"), calls)
    }

    @Test
    fun everyLanguageHasItsOwnWords() {
        val titles = listOf(English, French, Spanish, Russian, Polish).map { it.sharedMedia.title }
        assertEquals(5, titles.toSet().size)
        for (s in listOf(French, Spanish, Russian, Polish)) for (kind in SharedKind.entries) {
            assertNotEquals(English.sharedMedia.empty(kind), s.sharedMedia.empty(kind))
        }
        runComposeUiTest {
            screen(SharedMediaSheet(chat, SharedKind.Links, loaded = true), strings = French, dark = true)
            onNodeWithText(French.sharedMedia.empty(SharedKind.Links)).assertExists()
        }
    }

    private fun png(w: Int, h: Int, seed: Int): ByteArray {
        val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, java.awt.Color(((x + seed * 40) * 255 / w) and 255, (y * 255 / h) and 255, (150 + seed * 20) and 255).rgb)
        return java.io.ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }

    private val longName = "Quarterly-report-final-FINAL-v7-reviewed-by-legal-and-finance-2026-Q3-appendix-B.pdf"
    private val longLink = "https://example.org/" + "a-very-long-path-segment-".repeat(8) + "end?utm=" + "x".repeat(60)

    /** Every state of the sheet, for the review: empty, loading, each tab, overflow, in progress, success, error, one French. */
    @Test
    fun screenshotsOfEveryState() {
        every("empty", SharedMediaSheet(chat, SharedKind.Media, loaded = true))
        every("empty-voice", SharedMediaSheet(chat, SharedKind.Voice, loaded = true))
        every("loading", SharedMediaSheet(chat, SharedKind.Files, loaded = false))
        val photos = (1..6).map { file("p$it", FileKind.Image, "IMG_$it.jpg", fromMe = it % 2 == 0) }
        every("photos", SharedMediaSheet(chat, SharedKind.Media, photos.take(3), loaded = true, shown = photos.withIndex().associate { (i, p) -> p.message.id to AttachmentShown.Image(png(320, 240, i)) }))
        every("photos-overflow", SharedMediaSheet(chat, SharedKind.Media, photos, next = MessageId("p6"), loaded = true, shown = photos.withIndex().associate { (i, p) -> p.message.id to AttachmentShown.Image(png(320, 240, i)) }))
        every("photos-placeholder", SharedMediaSheet(chat, SharedKind.Media, photos.take(3), loaded = true, shown = photos.associate { it.message.id to AttachmentShown.Remote }))
        val files = listOf(file("f1", FileKind.File, "plan.pdf"), file("f2", FileKind.File, "notes.txt", fromMe = true))
        every("files", SharedMediaSheet(chat, SharedKind.Files, files, loaded = true, shown = files.associate { it.message.id to AttachmentShown.Saved }))
        val many = listOf(file("f3", FileKind.File, longName)) + (4..12).map { file("f$it", FileKind.File, "report-$it.pdf") }
        every("files-overflow", SharedMediaSheet(chat, SharedKind.Files, many, next = MessageId("f12"), loaded = true, shown = many.associate { it.message.id to AttachmentShown.Remote }))
        every("files-download", SharedMediaSheet(chat, SharedKind.Files, files, loaded = true, shown = files.associate { it.message.id to AttachmentShown.Remote }))
        every("progress", SharedMediaSheet(chat, SharedKind.Files, files, loaded = true, shown = files.associate { it.message.id to AttachmentShown.Fetching(4, 10) }))
        every("success", SharedMediaSheet(chat, SharedKind.Files, files.take(1), loaded = true, shown = mapOf(files[0].message.id to AttachmentShown.Saved)))
        every("error", SharedMediaSheet(chat, SharedKind.Files, files, loaded = true, shown = files.associate { it.message.id to AttachmentShown.Gone }))
        val links = listOf(link("l1", "https://example.org/plan?v=2", "https://example.org/b"), link("l2", "https://qxchat.example"))
        every("links", SharedMediaSheet(chat, SharedKind.Links, links, loaded = true))
        every("links-overflow", SharedMediaSheet(chat, SharedKind.Links, listOf(link("l0", longLink)) + (1..12).map { link("m$it", "https://example.org/page/$it") }, next = MessageId("m12"), loaded = true))
        val voice = (1..3).map { SharedItem(Message(MessageId("v$it"), it == 2, null, 1_760_000_000_000, Delivery.Received, kind = MessageKind.Attachment(FileKind.Voice, 40_000, null, 7_000))) }
        every("voice", SharedMediaSheet(chat, SharedKind.Voice, voice, loaded = true, shown = voice.associate { it.message.id to AttachmentShown.Voice(emptyList(), 7_000) }))
        every("empty", SharedMediaSheet(chat, SharedKind.Links, loaded = true), French, fr = true)
        every("photos", SharedMediaSheet(chat, SharedKind.Media, photos.take(3), loaded = true, shown = photos.withIndex().associate { (i, p) -> p.message.id to AttachmentShown.Image(png(320, 240, i)) }), French, fr = true)
        every("files", SharedMediaSheet(chat, SharedKind.Files, files, loaded = true, shown = files.associate { it.message.id to AttachmentShown.Remote }), French, fr = true)
        every("links", SharedMediaSheet(chat, SharedKind.Links, links, loaded = true), French, fr = true)
    }
}
