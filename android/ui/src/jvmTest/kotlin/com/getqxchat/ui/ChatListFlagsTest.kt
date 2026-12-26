package com.getqxchat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.ChatFlags
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.ChatRowAction
import com.getqxchat.ui.screens.ChatRowConfirmContent
import com.getqxchat.ui.screens.ChatRowMenuContent
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.screens.chatOrder
import com.getqxchat.ui.screens.chatRowActions
import com.getqxchat.ui.state.ChatPreview
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.nickname
import com.getqxchat.ui.theme.QxTheme
import androidx.compose.foundation.layout.widthIn
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.core.FileVault
import com.getqxchat.core.Network
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

// The chat list's flags: pinned chats first, the archive, the unread mark,
// the row's menu and what it asks before it erases. Screenshots go to the
// directory named by qxp.shots (build/screenshots/chatlist otherwise).
@OptIn(ExperimentalTestApi::class)
class ChatListFlagsTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/chatlist").apply { mkdirs() }
    private val now = 1_767_225_600_000
    private val ana = Contact(ContactId("a"), "Ana", verified = true)
    private val ben = Contact(ContactId("b"), "Ben", verified = false)
    private val cleo = Contact(ContactId("c"), "Cleo", verified = false)
    private val club = Contact(ContactId("g"), "Climbing club", verified = false, group = Group(3, GroupRole.Owner, false, false, 0))
    private val previews = mapOf(
        ana.id to ChatPreview("See you at six", fromMe = false, atMs = now - 60_000),
        ben.id to ChatPreview("Thanks!", fromMe = true, atMs = now - 3_600_000),
        cleo.id to ChatPreview("Photo", fromMe = false, atMs = now - 7_200_000, unread = 2),
        club.id to ChatPreview("Count me in", fromMe = false, atMs = now - 90_000_000, sender = "Léo", group = true),
    )

    private fun chats(flags: Map<ContactId, ChatFlags>) = Phase.Chats(
        "Grace", listOf(ana, ben, cleo, club), Connection.Online, false, emptyList(), null, null, null, null, previews = previews, flags = flags,
    )

    private fun actions(
        setFlags: (ContactId, (ChatFlags) -> ChatFlags) -> Unit = { _, _ -> },
        markRead: (ContactId) -> Unit = {},
        clearHistory: (ContactId) -> Unit = {},
        delete: (ContactId) -> Unit = {},
        leave: (ContactId) -> Unit = {},
    ) = ChatsActions({}, {}, {}, { _, _ -> }, setFlags = setFlags, markRead = markRead, clearHistory = clearHistory, delete = delete, leave = leave)

    private fun ComposeUiTest.screen(content: @Composable () -> Unit) =
        setContent { A11yScale { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 844.dp)) { content() } } }}

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        assertAccessible("chatlist-$name")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(shots, "chatlist-$name-app.png"))
    }

    @Test
    fun pinnedChatsComeFirstThenTheNewest() {
        val order = chatOrder(listOf("old", "new", "pinned-old", "none"), pinned = { it.startsWith("pinned") }, atMs = { mapOf("old" to 1L, "new" to 9L, "pinned-old" to 0L)[it] })
        assertEquals(listOf("pinned-old", "new", "old", "none"), order)
    }

    @Test
    fun theMenuOffersWhatUndoesTheFlagsAndAGroupIsLeftNotDeleted() {
        assertEquals(
            listOf(ChatRowAction.Pin, ChatRowAction.MarkUnread, ChatRowAction.Archive, ChatRowAction.Clear, ChatRowAction.Delete),
            chatRowActions(group = false, ChatFlags(), unread = false),
        )
        assertEquals(
            listOf(ChatRowAction.Unpin, ChatRowAction.MarkRead, ChatRowAction.Unarchive, ChatRowAction.Clear, ChatRowAction.Leave),
            chatRowActions(group = true, ChatFlags(pinned = true, archived = true, markedUnread = true), unread = false),
        )
        assertEquals(ChatRowAction.MarkRead, chatRowActions(group = false, ChatFlags(), unread = true)[1])
    }

    @Test
    fun aNicknameIsCutToWhatTheCoreTakes() {
        assertEquals("Bobby", nickname("  Bobby "))
        assertEquals(null, nickname("   "))
        assertEquals(32, nickname("é".repeat(40))!!.length)
    }

    @Test
    fun theListShowsPinsTheUnreadMarkAndKeepsArchivedChatsApart() = runComposeUiTest {
        screen { ChatList(chats(mapOf(ben.id to ChatFlags(pinned = true, markedUnread = true), club.id to ChatFlags(archived = true))), actions()) }
        onAllNodesWithTag(Tags.ContactRow).assertCountEquals(3)
        onAllNodesWithTag(Tags.ChatRowPinned, useUnmergedTree = true).assertCountEquals(1)
        onAllNodesWithTag(Tags.ChatRowUnreadMark, useUnmergedTree = true).assertCountEquals(1)
        onNodeWithText("Climbing club", useUnmergedTree = true).assertDoesNotExist()
        // Ben is pinned: first although Ana wrote later.
        val tops = listOf("Ben", "Ana", "Cleo").map { onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
        // Two chats count as unread: Cleo's two messages and Ben's mark.
        onNodeWithText("${English.home.chatFilter(com.getqxchat.ui.state.ChatFilter.Unread)}  2", useUnmergedTree = true).assertExists()

        onNodeWithText(English.chatList.archived(1), useUnmergedTree = true).assertExists()
        onNodeWithTag(Tags.ArchivedChats).performClick()
        onAllNodesWithTag(Tags.ContactRow).assertCountEquals(1)
        onNodeWithText("Climbing club", useUnmergedTree = true).assertExists()
        onNodeWithText(English.chatList.backToChats, useUnmergedTree = true).assertExists()
    }

    @Test
    fun aLongPressOpensTheMenuAndItsActionsReachTheModel() = runComposeUiTest {
        var flags by mutableStateOf(mapOf<ContactId, ChatFlags>())
        val read = mutableListOf<ContactId>()
        screen {
            ChatList(chats(flags), actions(setFlags = { id, change -> flags = flags + (id to change(flags[id] ?: ChatFlags())) }, markRead = { read += it }))
        }
        fun pick(contact: String, action: ChatRowAction) {
            onNodeWithText(contact, useUnmergedTree = true).performTouchInput { longClick() }
            onNodeWithTag(Tags.ChatRowAction + action.name).performClick()
            waitForIdle()
        }
        pick("Ben", ChatRowAction.Pin)
        assertEquals(ChatFlags(pinned = true), flags[ben.id])
        pick("Ben", ChatRowAction.MarkUnread)
        assertEquals(ChatFlags(pinned = true, markedUnread = true), flags[ben.id])
        pick("Ben", ChatRowAction.Unpin)
        pick("Ana", ChatRowAction.Archive)
        assertEquals(ChatFlags(archived = true), flags[ana.id])
        onNodeWithText("Ana", useUnmergedTree = true).assertDoesNotExist()
        // Cleo has two new messages: the menu offers to mark them read.
        pick("Cleo", ChatRowAction.MarkRead)
        assertEquals(listOf(cleo.id), read)
    }

    @Test
    fun clearingDeletingAndLeavingAskFirst() = runComposeUiTest {
        val done = mutableListOf<String>()
        screen { ChatList(chats(emptyMap()), actions(clearHistory = { done += "clear ${it.raw}" }, delete = { done += "delete ${it.raw}" }, leave = { done += "leave ${it.raw}" })) }
        fun ask(contact: String, action: ChatRowAction) {
            onNodeWithText(contact, useUnmergedTree = true).performTouchInput { longClick() }
            onNodeWithTag(Tags.ChatRowAction + action.name).performClick()
            waitForIdle()
        }
        ask("Ana", ChatRowAction.Clear)
        onNodeWithText(English.chatList.clearTitle("Ana")).assertExists()
        // Cancelled: nothing happens.
        onNodeWithText(English.chatList.cancel).performClick()
        waitForIdle()
        assertEquals(emptyList<String>(), done)
        ask("Ana", ChatRowAction.Clear)
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        ask("Ben", ChatRowAction.Delete)
        onNodeWithText(English.chatList.deleteBody("Ben")).assertExists()
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        ask("Climbing club", ChatRowAction.Leave)
        onNodeWithText(English.chatList.leaveTitle("Climbing club")).assertExists()
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        waitForIdle()
        assertEquals(listOf("clear a", "delete b", "leave g"), done)
    }

    /** Every state of the list, the archive, the menu and the sheets: light and dark, phone and desktop, French on the phone in light. */
    @Test
    fun everyStateAsTheAppShowsIt() {
        val flagged = mapOf(ben.id to ChatFlags(pinned = true, markedUnread = true), club.id to ChatFlags(archived = true), ana.id to ChatFlags(nickname = "Annie"))
        val named = listOf(ana.copy(displayName = "Annie"), ben, cleo, club)
        val long = named + (1..30).map { Contact(ContactId("x$it"), "Contact $it Maximilian Alexander von Hohenzollern-Sigmaringen", verified = false) }
        fun phase(contacts: List<Contact> = named, connection: Connection = Connection.Online, flags: Map<ContactId, ChatFlags> = flagged, problem: Problem? = null) =
            Phase.Chats("Grace", contacts, connection, false, emptyList(), null, null, null, problem, previews = previews, flags = flags)
        val behind = phase()
        val states: List<Pair<String, @Composable () -> Unit>> = listOf(
            "list-populated" to { Content(behind) },
            "list-empty" to { Content(phase(contacts = emptyList(), flags = emptyMap())) },
            "list-loading" to { Content(phase(contacts = emptyList(), connection = Connection.Connecting, flags = emptyMap())) },
            "list-long" to { Content(phase(contacts = long, flags = flagged + (ContactId("x1") to ChatFlags(pinned = true, nickname = "x".repeat(64))))) },
            "list-offline" to { Content(phase(connection = Connection.Offline)) },
            "list-error" to { Content(phase(problem = Problem.Network)) },
            "menu-contact" to { SheetOver(behind) { ChatRowMenuContent(cleo, ChatFlags(), unread = true, run = {}) } },
            "menu-pinned" to { SheetOver(behind) { ChatRowMenuContent(ben, ChatFlags(pinned = true, markedUnread = true), unread = false, run = {}) } },
            "menu-group" to { SheetOver(behind) { ChatRowMenuContent(club, ChatFlags(archived = true), unread = false, run = {}) } },
            "clear-confirm" to { SheetOver(behind) { ChatRowConfirmContent(ChatRowAction.Clear, "Cleo", confirm = {}, cancel = {}) } },
            "delete-confirm" to { SheetOver(behind) { ChatRowConfirmContent(ChatRowAction.Delete, "Cleo", confirm = {}, cancel = {}) } },
            "leave-confirm" to { SheetOver(behind) { ChatRowConfirmContent(ChatRowAction.Leave, "Climbing club", confirm = {}, cancel = {}) } },
            "archived-populated" to { Content(behind) },
        )
        val sizes = listOf("390x844" to (390.dp to 844.dp), "1440x900" to (1440.dp to 900.dp))
        for ((size, dims) in sizes) for (dark in listOf(false, true)) for ((name, content) in states) {
            val variants = if (size == "390x844" && !dark) listOf(English to "", French to "-fr") else listOf(English to "")
            for ((strings, suffix) in variants) runComposeUiTest {
                setContent { A11yScale { QxTheme(dark = dark, strings = strings) { Surface(Modifier.size(dims.first, dims.second)) { content() } } }}
                if (name == "archived-populated") {
                    // The row is the last of the list: with large text, below the page.
                    onNodeWithTag(Tags.ChatRows).performScrollToNode(hasTestTag(Tags.ArchivedChats))
                    onNodeWithTag(Tags.ArchivedChats).performClick()
                }
                if (name == "menu-group") onNodeWithTag(Tags.ChatRowAction + ChatRowAction.Leave.name).assertExists()
                shot("$name-$size-${if (dark) "dark" else "light"}$suffix")
            }
        }
    }

    private val scope = CoroutineScope(Job())
    private val dir = Files.createTempDirectory("qxp-chatlist").toFile()
    private val model by lazy {
        val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()
        AppModel(FileVault(dir, null), { it.openCore(config, Network.Offline) }, scope)
    }

    @After
    fun stop() {
        scope.cancel()
        dir.deleteRecursively()
    }

    /** The whole chats destination as the app lays it out at this width. */
    @Composable
    private fun Content(phase: Phase.Chats) = QxChatContent(phase, model)

    /** A sheet's content over the dimmed app (the sheet's own window is not captured): at most 640 dp wide, as QxSheet. */
    @Composable
    private fun SheetOver(phase: Phase.Chats, sheet: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        Content(phase)
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)))
        Surface(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) { sheet() }
    }
}
