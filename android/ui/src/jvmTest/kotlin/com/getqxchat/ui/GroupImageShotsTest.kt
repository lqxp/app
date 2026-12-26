package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.SquareImagePx
import com.getqxchat.ui.core.encodeProfileImage
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.state.ChatPreview
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.theme.QxTheme
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Test

/** The group image in the chat list and the chat header, with and without one. */
@OptIn(ExperimentalTestApi::class)
class GroupImageShotsTest {
    private val out = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/wave3").apply { mkdirs() }

    /** What the app sends: a picked PNG through the re-encoder. */
    private val webp: ByteArray = run {
        val img = BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.paint = GradientPaint(0f, 0f, Color(0x2E7D6B), 800f, 600f, Color(0xE0A458))
        g.fillRect(0, 0, 800, 600)
        g.dispose()
        requireNotNull(encodeProfileImage(ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray(), SquareImagePx, SquareImagePx))
    }
    private val now = 1_767_225_600_000
    private fun group(id: String, name: String, image: ByteArray?) = Contact(ContactId(id), name, verified = false, group = Group(4, GroupRole.Owner, false, false, 0, image = image))
    private val climbing = group("g1", "Climbing", webp)
    private val choir = group("g2", "Choir", null)
    private val ana = Contact(ContactId("a"), "Ana", verified = true)
    private val list = Phase.Chats(
        "Grace", listOf(climbing, choir, ana), Connection.Online, false, emptyList(), null, null, null, null,
        previews = mapOf(
            climbing.id to ChatPreview("Saturday at nine", fromMe = false, atMs = now - 60_000, sender = "Léo", group = true),
            choir.id to ChatPreview("Rehearsal moved", fromMe = false, atMs = now - 3_600_000, sender = "Ana", group = true),
            ana.id to ChatPreview("See you", fromMe = true, atMs = now - 7_200_000),
        ),
    )

    private fun shoot(state: String, content: @Composable () -> Unit) {
        for ((w, h, size) in listOf(Triple(390, 844, "phone"), Triple(1440, 900, "desktop"))) for (dark in listOf(false, true)) for (fr in listOf(false, true)) {
            if (fr && (dark || size == "desktop")) continue
            runDesktopComposeUiTest(w, h) {
                setContent { QxTheme(dark = dark, strings = if (fr) Strings.forLanguage("fr") else English) { Surface(Modifier.size(w.dp, h.dp)) { content() } } }
                waitForIdle()
                val name = "img-$state-$size-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}-app"
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
            }
        }
    }

    @Test
    fun shots() {
        shoot("chat-list") { ChatList(list, ChatsActions({}, {}, {}, { _, _ -> })) }
        val actions = ConversationActions(back = {}, send = {}, verify = {}, dismissWithheld = {})
        shoot("header-image") { ConversationScreen(Conversation(climbing, emptyList(), withheld = false, sending = false), actions) }
        shoot("header-initials") { ConversationScreen(Conversation(choir, emptyList(), withheld = false, sending = false), actions) }
    }
}
