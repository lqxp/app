package com.getqxchat.ui

import androidx.compose.runtime.mutableStateOf
import com.getqxchat.ui.screens.GroupSubject
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.AdminAction
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupLogEntry
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.PollOption
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.DeleteAccountActions
import com.getqxchat.ui.screens.DeleteAccountContent
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.NewGroupActions
import com.getqxchat.ui.screens.NewGroupPage
import com.getqxchat.ui.screens.PollComposerContent
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.state.DeleteAccountSheet
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.NewGroupMode
import com.getqxchat.ui.state.NewGroupSheet
import com.getqxchat.ui.state.mentionsIn
import com.getqxchat.ui.theme.QxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val ana = MemberId("ana")
private val ben = MemberId("ben")
private val members = listOf(
    GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
    GroupMember(ana, "Ana Morel", GroupRole.Moderator, me = false, mutedUntilMs = null),
    GroupMember(ben, "Ben", null, me = false, mutedUntilMs = 1L),
)
private val climbing = Contact(ContactId("g1"), "Climbing", verified = false, group = Group(3, GroupRole.Owner, removed = false, locked = false, slowModeSeconds = 0))
private val poll = Poll("Saturday?", listOf(PollOption("Yes", listOf(ana)), PollOption("No", emptyList())), multi = false, closed = false, voters = 1, ownChoices = 0, canClose = true)

/** The group, poll and account screens drive the model's calls with the right arguments. */
@OptIn(ExperimentalTestApi::class)
class GroupScreensTest {
    private fun ComposeUiTest.screen(content: @Composable () -> Unit) =
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 1200.dp)) { content() } } }

    @Test
    fun anOwnerMakesAModeratorMutesAndReadsTheLog() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val actions = GroupActions(
            invite = { calls += "invite $it" }, link = { calls += "link $it" }, decide = { r, a -> calls += "decide $r $a" },
            setRole = { m, r -> calls += "role ${m.raw} $r" }, mute = { m, u -> calls += "mute ${m.raw} ${u != null}" },
            remove = { calls += "remove ${it.raw}" }, ban = { calls += "ban ${it.raw}" }, leave = { calls += "leave" }, close = {},
        )
        val log = listOf(GroupLogEntry(1_767_225_600_000, MemberId("me"), AdminAction.RoleChanged(ana, GroupRole.Moderator)))
        var group by mutableStateOf(climbing)
        screen { GroupPage(group, GroupSheet(members, emptyList(), log), listOf(climbing), actions) }
        fun back() { onNodeWithContentDescription(English.actionBack).performClick(); waitForIdle() }
        // An owner cannot go, the group would have none: nothing offers it.
        onNodeWithTag(Tags.groupSubject(GroupSubject.Leave)).assertDoesNotExist()
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member(ben.raw)).performClick()
        onNodeWithText(English.groups.moderator).performClick()
        onNodeWithText(English.groups.unmute).performClick()
        // Both ask before they act.
        onNodeWithText(English.groups.ban).performClick()
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        back(); back()
        onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).performScrollTo().performClick()
        onNodeWithText(English.groups.logRole("Ana Morel")).performScrollTo()
        back()
        group = climbing.copy(group = climbing.group!!.copy(ownRole = GroupRole.Admin))
        onNodeWithTag(Tags.groupSubject(GroupSubject.Leave)).performScrollTo().performClick()
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        assertEquals(listOf("role ben Moderator", "mute ben false", "ban ben", "leave"), calls)
    }

    @Test
    fun anAdminLocksTheChatSetsSlowModeAndTheTimer() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val actions = GroupActions(
            invite = {}, link = {}, decide = { _, _ -> }, setRole = { _, _ -> }, mute = { _, _ -> }, remove = {}, ban = {}, leave = {}, close = {},
            lock = { calls += "lock $it" }, slowMode = { calls += "slow $it" }, timer = { calls += "timer $it" },
        )
        val policy = com.getqxchat.ui.state.GroupPolicy(locked = false, slowModeSeconds = 0, timer = com.getqxchat.ui.core.ExpiryTimer.Off)
        screen { GroupPage(climbing, GroupSheet(members, emptyList(), emptyList(), policy = policy), listOf(climbing), actions) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).performScrollTo().performClick()
        onNodeWithTag(Tags.GroupLock).performScrollTo().performClick()
        onNodeWithText(English.groups.slowModeValue(30)).performScrollTo().performClick()
        onNodeWithContentDescription(English.actionBack).performClick()
        onNodeWithTag(Tags.groupSubject(GroupSubject.Messages)).performScrollTo().performClick()
        onNodeWithText(English.settings.disappearingValue(com.getqxchat.ui.core.ExpiryTimer.Day1)).performScrollTo().performClick()
        assertEquals(listOf("lock true", "slow 30", "timer Day1"), calls)
    }

    @Test
    fun anOwnerSeesItsOpenLinksAndRevokesOne() = runComposeUiTest {
        val revoked = mutableListOf<String>()
        val actions = GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, revokeLink = { revoked += it })
        val links = listOf(com.getqxchat.ui.core.InviteLink("l1", 5, 2, approval = true, expiresDay = 20_500), com.getqxchat.ui.core.InviteLink("l2", 0, 0, approval = false, expiresDay = 20_501))
        screen { GroupPage(climbing, GroupSheet(members, emptyList(), emptyList(), links = links), listOf(climbing), actions) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Invite)).performScrollTo().performClick()
        onNodeWithText(English.groups.linkUses(2, 5)).performScrollTo()
        onNodeWithText(English.groups.linkUnlimited(0)).performScrollTo()
        onNodeWithTag(Tags.inviteLink("l2")).performScrollTo()
        onAllNodesWithText(English.groups.revokeLink).onFirst().performClick()
        assertEquals(listOf("l1"), revoked)
    }

    @Test
    fun aMemberWithoutARoleSeesNoGroupSettings() = runComposeUiTest {
        val plain = climbing.copy(group = climbing.group!!.copy(ownRole = null))
        val policy = com.getqxchat.ui.state.GroupPolicy(locked = true, slowModeSeconds = 30, timer = com.getqxchat.ui.core.ExpiryTimer.Off)
        screen { GroupPage(plain, GroupSheet(members, emptyList(), emptyList(), policy = policy), listOf(plain), GroupActions({}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})) }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Rights)).assertDoesNotExist()
        onNodeWithTag(Tags.groupSubject(GroupSubject.Messages)).assertDoesNotExist()
        onNodeWithTag(Tags.GroupLock).assertDoesNotExist()
    }

    @Test
    fun aGroupIsNamedOrJoinedFromItsLink() = runComposeUiTest {
        var created: String? = null
        screen { NewGroupPage(NewGroupSheet(NewGroupMode.Create), NewGroupActions({ created = it }, {}, {})) }
        onNodeWithTag(Tags.GroupField).performTextInput("Climbing")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals("Climbing", created)
    }

    @Test
    fun aPollNeedsAQuestionAndTwoOptions() = runComposeUiTest {
        var posted: Triple<String, List<String>, Boolean>? = null
        screen { PollComposerContent({ q, o, m -> posted = Triple(q, o, m) }, {}) }
        onNodeWithTag(Tags.PollQuestion).performTextInput("Saturday?")
        onNodeWithTag(Tags.pollOption(0)).performTextInput("Yes")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals("one option is not a poll", null, posted)
        onNodeWithTag(Tags.pollOption(1)).performTextInput("No")
        onNodeWithTag(Tags.Submit).performClick()
        assertEquals("Saturday?", posted?.first)
        assertEquals(listOf("Yes", "No"), posted?.second?.filter(String::isNotEmpty))
    }

    @Test
    fun aGroupChatShowsAuthorsAPollAndOwnMessageActions() = runComposeUiTest {
        val votes = mutableListOf<Int>()
        var deleted: MessageId? = null
        var edited: String? = null
        val messages = listOf(
            Message(MessageId("p"), false, null, 1_767_225_600_000, Delivery.Received, kind = MessageKind.Poll("Saturday?"), sender = ana),
            Message(MessageId("m"), true, "on y va", 1_767_225_660_000, Delivery.Confirmed),
        )
        val open = Conversation(climbing, messages, withheld = false, sending = false, polls = mapOf(MessageId("p") to poll), members = members)
        screen {
            ConversationScreen(
                open,
                ConversationActions(
                    back = null, send = {}, verify = {}, dismissWithheld = {},
                    vote = { _, c -> votes += c }, delete = { deleted = it }, edit = { _, t -> edited = t },
                ),
            )
        }
        onNodeWithTag(Tags.PollCard, useUnmergedTree = true).performScrollTo()
        onNodeWithTag(Tags.pollOption(1), useUnmergedTree = true).performClick()
        assertEquals("a single choice replaces the vote with option 2's bit", listOf(2), votes)
        onNodeWithText("on y va").performTouchInput { longClick() }
        onNodeWithTag(Tags.DeleteAction).performClick()
        onNodeWithTag(Tags.DeleteMessage).performClick()
        assertEquals(MessageId("m"), deleted)
        onNodeWithText("on y va").performTouchInput { longClick() }
        onNodeWithTag(Tags.EditAction).performClick()
        onNodeWithTag(Tags.MessageField).performTextReplacement("on y va, vite")
        onNodeWithTag(Tags.SendButton).performClick()
        assertEquals("on y va, vite", edited)
    }

    @Test
    fun aReceivedPictureIsFetchedOnATap() = runComposeUiTest {
        var fetched: MessageId? = null
        val photo = Message(MessageId("a"), false, null, 1_767_225_600_000, Delivery.Received, kind = MessageKind.Attachment(com.getqxchat.ui.core.FileKind.Image, 2_103, null, null))
        val bob = Contact(ContactId("b"), "Bob", verified = true)
        val open = Conversation(bob, listOf(photo), withheld = false, sending = false, attachments = mapOf(photo.id to com.getqxchat.ui.core.AttachmentShown.Remote))
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, fetch = { fetched = it })) }
        onNodeWithTag(Tags.FetchAttachment, useUnmergedTree = true).performClick()
        assertEquals(photo.id, fetched)
    }

    @Test
    fun deletingTheAccountTakesThePasswordAsASecret() = runComposeUiTest {
        var given: Secret? = null
        screen { DeleteAccountContent(DeleteAccountSheet(), DeleteAccountActions({ given = it }, {})) }
        onNodeWithTag(Tags.Password).performTextInput("correct horse")
        onNodeWithTag(Tags.Submit).performClick()
        val secret = checkNotNull(given)
        assertTrue(secret.withBytes { it.decodeToString() } == "correct horse")
        secret.close()
    }

    @Test
    fun mentionsNameMembersAndEveryone() {
        assertEquals(listOf(ben) to true, mentionsIn("@everyone and @Ben, hi", members))
        assertEquals(emptyList<MemberId>() to false, mentionsIn("mail me at a@b", members))
        assertEquals(listOf(ana) to false, mentionsIn("@ana_morel look", members))
        assertEquals("our own name is never a mention", emptyList<MemberId>() to false, mentionsIn("@grace", members))
    }
}
