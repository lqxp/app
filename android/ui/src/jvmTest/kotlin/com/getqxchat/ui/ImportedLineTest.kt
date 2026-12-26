package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.ImportedHistory
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.devices.ImportedLineTag
import com.getqxchat.ui.screens.devices.importedLineAt
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val T0 = 1_764_460_800_000L
private val bob = Contact(ContactId("b"), "Bob", verified = true)
private fun mine(id: String, text: String, at: Long) = Message(MessageId(id), true, text, at, Delivery.Received)
private fun theirs(id: String, text: String, at: Long) = Message(MessageId(id), false, text, at, Delivery.Received)
private val copied = listOf(theirs("a", "Are we still on for Saturday?", T0), mine("b", "Yes, 10 at the station", T0 + 60_000), theirs("c", "Great", T0 + 120_000))
private val live = listOf(theirs("d", "Running a bit late", T0 + 3_600_000), mine("e", "No problem", T0 + 3_660_000))
private val imported = ImportedHistory("Pixel phone", 3, T0 + 120_000)

/** One line after the newest message copied from another device; every state shot. */
@OptIn(ExperimentalTestApi::class)
class ImportedLineTest {
    private val out = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/household3").apply { mkdirs() }

    @Test
    fun theLineGoesAfterTheNewestImportedMessage() {
        assertEquals(3, importedLineAt(copied + live, imported))
        assertEquals("nothing came later: at the end", 3, importedLineAt(copied, imported))
        assertNull(importedLineAt(copied + live, null))
        assertNull("nothing imported is kept", importedLineAt(copied + live, imported.copy(count = 0)))
        assertNull(importedLineAt(emptyList(), imported))
    }

    @Test
    fun theChatNamesTheDeviceTheMessagesCameFrom() = runComposeUiTest {
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat(copied + live, imported), actions) }
            }
        }
        onNodeWithTag(ImportedLineTag).assertExists()
        onNodeWithText("Messages above copied from Pixel phone").assertExists()
    }

    @Test
    fun noLineWithoutImportedMessages() = runComposeUiTest {
        setContent {
            QxTheme(dark = false, strings = English) {
                Surface(Modifier.size(390.dp, 844.dp)) { ConversationScreen(chat(live, null), actions) }
            }
        }
        onNodeWithTag(ImportedLineTag).assertDoesNotExist()
    }

    @Test
    fun shots() {
        shoot("chat-imported", chat(copied + live, imported))
        shoot("chat-imported-only", chat(copied, imported))
        shoot("chat-imported-unnamed", chat(copied + live, imported.copy(source = "")))
        shoot("chat-none", chat(live, null))
    }

    private val actions = ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})

    private fun chat(messages: List<Message>, imported: ImportedHistory?) = Conversation(bob, messages, withheld = false, sending = false, imported = imported)

    private fun shoot(what: String, state: Conversation) {
        val sizes = listOf(Triple("phone", 390, 844), Triple("desktop", 1440, 900))
        val combos = sizes.flatMap { s -> listOf(false, true).map { Triple(s, it, false) } } + Triple(sizes[0], false, true)
        for ((size, dark, fr) in combos) runDesktopComposeUiTest(size.second, size.third) {
            setContent {
                QxTheme(dark = dark, strings = if (fr) Strings.forLanguage("fr") else English) {
                    Surface(Modifier.size(size.second.dp, size.third.dp)) { ConversationScreen(state, actions) }
                }
            }
            waitForIdle()
            val name = "household3-$what-${size.first}-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}-app"
            ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
        }
    }
}
