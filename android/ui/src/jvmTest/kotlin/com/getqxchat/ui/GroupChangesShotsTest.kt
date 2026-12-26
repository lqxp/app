package com.getqxchat.ui

import com.getqxchat.ui.screens.GroupSubject
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Test

private const val T0 = 1_767_225_600_000L
private val ana = MemberId("ana")
private val members = listOf(
    GroupMember(MemberId("me"), "Grace", null, me = true, mutedUntilMs = null),
    GroupMember(ana, "Ana Morel", null, me = false, mutedUntilMs = null),
)
private val climbing = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(2, null, removed = false, locked = false, slowModeSeconds = 0))
private val messages = listOf(
    Message(MessageId("a"), false, "Saturday at the crag?", T0, Delivery.Received, sender = ana),
    Message(MessageId("b"), true, "count me in, with snacks", T0 + 60_000, Delivery.Confirmed, edited = true, reactions = listOf(Reaction("👍", 1, mine = false))),
    Message(MessageId("d"), false, "great, see you there", T0 + 90_000, Delivery.Received, sender = ana, replyTo = Quote.Text(true, "count me in, with snacks", false, MessageId("b"))),
    Message(MessageId("c"), false, null, T0 + 120_000, Delivery.Received, sender = ana, kind = MessageKind.Deleted),
)

/**
 * A plain member's group chat with a reply, a reaction, an edited text and
 * a message its author deleted; the actions of our own message and of
 * another member's (no edit, no delete for everyone).
 */
@OptIn(ExperimentalTestApi::class)
class GroupChangesShotsTest {
    private val out = System.getenv("QXP_SHOTS")?.let(::File)?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.dir"), "build/screenshots/wave3").apply { mkdirs() }

    private fun shoot(state: String, setup: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit = { chat() }) {
        for ((w, h, size) in listOf(Triple(390, 844, "phone"), Triple(1440, 900, "desktop"))) for (dark in listOf(false, true)) for (fr in listOf(false, true)) {
            if (fr && (dark || size == "desktop")) continue
            runDesktopComposeUiTest(w, h) {
                setContent {
                    QxTheme(dark = dark, strings = if (fr) Strings.forLanguage("fr") else English) {
                        Surface(Modifier.size(w.dp, h.dp)) { content() }
                    }
                }
                waitForIdle()
                setup()
                waitForIdle()
                val name = "core-group-$state-$size-${if (dark) "dark" else "light"}${if (fr) "-fr" else ""}-app"
                ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
            }
        }
    }

    @Composable
    private fun chat() = ConversationScreen(
        Conversation(climbing, messages, withheld = false, sending = false, members = members),
        ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}),
    )

    /** [first]: the first node with [text] (the message, not a reply's quote of it), else the last. */
    private fun ComposeUiTest.actionsOf(text: String, first: Boolean = false) {
        val nodes = onAllNodesWithText(text, substring = true)
        (if (first) nodes.onFirst() else nodes.onLast()).performTouchInput { longClick() }
    }

    @Test
    fun shots() {
        shoot("changes")
        shoot("own-actions", setup = { actionsOf("count me in", first = true) })
        shoot("their-actions", setup = { actionsOf("Saturday at the crag?") })
        val owner = climbing.copy(group = climbing.group!!.copy(ownRole = com.getqxchat.ui.core.GroupRole.Owner))
        val links = listOf(com.getqxchat.ui.core.InviteLink("l1", 5, 2, approval = true, expiresDay = 20_500), com.getqxchat.ui.core.InviteLink("l2", 0, 0, approval = false, expiresDay = 20_501))
        val actions = GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
        shoot("links", { onNodeWithTag(Tags.groupSubject(GroupSubject.Invite)).performClick(); waitForIdle(); onNodeWithTag(Tags.inviteLink("l2")).performScrollTo() }) { GroupPage(owner, GroupSheet(members, emptyList(), emptyList(), links = links), listOf(owner), actions) }
    }

    private fun ComposeUiTest.open(deleted: (MessageId) -> Unit = {}) = setContent {
        QxTheme(dark = false, strings = English) {
            ConversationScreen(
                Conversation(climbing, messages, withheld = false, sending = false, members = members),
                ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, delete = deleted),
            )
        }
    }

    @Test
    fun anotherMembersMessageOffersNoEditNorDelete() = runDesktopComposeUiTest(390, 844) {
        open()
        actionsOf("Saturday at the crag?")
        onNodeWithTag(Tags.EditAction).assertDoesNotExist()
        onNodeWithTag(Tags.DeleteAction).performClick()
        onNodeWithTag(Tags.DeleteMessage).assertDoesNotExist()
    }

    @Test
    fun ourOwnGroupMessageIsEditedAndDeleted() = runDesktopComposeUiTest(390, 844) {
        var deleted: MessageId? = null
        open { deleted = it }
        actionsOf("count me in", first = true)
        onNodeWithTag(Tags.EditAction).assertExists()
        onNodeWithTag(Tags.DeleteAction).performClick()
        onNodeWithTag(Tags.DeleteMessage).performClick()
        assertEquals(MessageId("b"), deleted)
    }
}
