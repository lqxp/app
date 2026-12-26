package com.getqxchat.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.ForwardNeeds
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageInfo
import com.getqxchat.ui.core.RecipientInfo
import com.getqxchat.ui.core.Tick
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.Strings
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.screens.MessageStatus
import com.getqxchat.ui.screens.forward.ForwardPick
import com.getqxchat.ui.screens.forward.ForwardSheet
import com.getqxchat.ui.screens.forward.ForwardSheetContent
import com.getqxchat.ui.screens.messageactions.ActsTags
import com.getqxchat.ui.screens.messageactions.UndoableDelete
import com.getqxchat.ui.screens.messageactions.canDeleteLocal
import com.getqxchat.ui.screens.pin.PinnedBar
import com.getqxchat.ui.screens.receipts.MessageInfoContent
import com.getqxchat.ui.screens.receipts.NOT_SENT_AFTER_MS
import com.getqxchat.ui.screens.receipts.notSentAgeMs
import com.getqxchat.ui.screens.status
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val T0 = 1_767_225_600_000L
private val bob = Contact(ContactId("b"), "Bob", verified = true)
private val club = Contact(ContactId("g"), "Climbing", verified = false, group = Group(3, GroupRole.Owner, removed = false, locked = false, slowModeSeconds = 0))
private val carol = Contact(ContactId("c"), "Carol", verified = true)
private val blocked = Contact(ContactId("x"), "Mallory", verified = false, blocked = true)
private fun mine(id: String, text: String, tick: Tick, at: Long = T0, pinned: Boolean = false, forwarded: Boolean = false) =
    Message(MessageId(id), true, text, at, Delivery.Sending, tick = tick, pinned = pinned, forwarded = forwarded)
private fun theirs(id: String, text: String, at: Long = T0) = Message(MessageId(id), false, text, at, Delivery.Received)

/** Forward, pin, ticks, message info and delete for me. */
@OptIn(ExperimentalTestApi::class)
class ActsScreensTest {
    private val shots = File(System.getProperty("qxp.shots") ?: "${System.getProperty("user.dir")}/build/screenshots/android").apply { mkdirs() }

    private fun ComposeUiTest.screen(strings: Strings = English, content: @Composable () -> Unit) =
        setContent { A11yScale { QxTheme(dark = false, strings = strings) { Surface(Modifier.size(390.dp, 844.dp)) { content() } } }}

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        assertAccessible(name)
        ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(shots, "$name.png"))
    }

    // ---- forward ----

    @Test
    fun aForwardPicksAtMostEightChats() {
        var pick = ForwardPick(file = false)
        val ids = (1..9).map { ContactId("c$it") }
        for (id in ids) pick = pick.toggle(id)
        assertEquals(ids.take(8), pick.selected)
        assertFalse(pick.canAdd(ids[8]))
        pick = pick.toggle(ids[0])
        assertEquals(7, pick.selected.size)
        assertTrue(pick.canAdd(ids[8]))
    }

    @Test
    fun aFileGoesToOneToOneChatsOnlyAndNeverToBlockedOrLeftOnes() {
        val file = ForwardPick(file = true)
        assertTrue(file.allows(bob))
        assertFalse(file.allows(club))
        assertFalse(file.allows(blocked))
        assertTrue(ForwardPick(file = false).allows(club))
        assertFalse(ForwardPick(file = false).allows(club.copy(group = club.group!!.copy(removed = true))))
    }

    @Test
    fun theForwardSheetSendsToTheChatsPickedAndRefusesAFileForAGroupInWords() = runComposeUiTest {
        var sent: List<ContactId>? = null
        val state = ForwardSheet(MessageId("m"), listOf(bob, carol, club), ForwardNeeds(file = true, thumbnail = false))
        screen { ForwardSheetContent(state, { sent = it }, {}) }
        onNodeWithTag(ActsTags.forwardSend).assertIsNotEnabled()
        onNodeWithTag(ActsTags.forwardRow("g")).assertIsNotEnabled()
        onNodeWithText(English.acts.forwardFileToGroup).assertExists()
        onNodeWithTag(ActsTags.forwardRow("b")).performClick()
        onNodeWithTag(ActsTags.forwardRow("c")).performClick()
        onNodeWithTag(ActsTags.forwardSend).assertIsEnabled().performClick()
        assertEquals(listOf(ContactId("b"), ContactId("c")), sent)
        shot("acts-forward-app")
    }

    @Test
    fun aMessageThatCannotBeForwardedSaysWhyAndOffersNoSend() = runComposeUiTest {
        screen { ForwardSheetContent(ForwardSheet(MessageId("m"), listOf(bob), needs = null, refused = true), {}, {}) }
        onNodeWithText(English.acts.forwardRefused).assertExists()
        onAllNodesWithTag(ActsTags.forwardSend).assertCountEquals(0)
    }

    @Test
    fun aForwardedBubbleCarriesTheMark() = runComposeUiTest {
        val open = Conversation(bob, listOf(theirs("a", "hello").copy(forwarded = true), theirs("b", "plain")), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onAllNodesWithText(English.acts.forwarded).assertCountEquals(1)
    }

    // ---- pin ----

    @Test
    fun theActionsOfAMessageOfferForwardAndPinOnlyWhenAllowed() = runComposeUiTest {
        val asked = mutableListOf<String>()
        val open = Conversation(bob, listOf(theirs("a", "hello")), withheld = false, sending = false, canPin = true)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, openForward = { asked += "fwd ${it.raw}" }, pin = { m, on -> asked += "pin ${m.raw} $on" })) }
        onNodeWithText("hello").performTouchInput { longClick() }
        onNodeWithTag(ActsTags.pin).performClick()
        assertEquals(listOf("pin a true"), asked)
        onNodeWithText("hello").performTouchInput { longClick() }
        onNodeWithTag(ActsTags.forward).performClick()
        assertEquals("fwd a", asked.last())
    }

    @Test
    fun withoutTheRightToPinThereIsNoPinAction() = runComposeUiTest {
        val open = Conversation(club, listOf(theirs("a", "hello")), withheld = false, sending = false, canPin = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {})) }
        onNodeWithText("hello").performTouchInput { longClick() }
        onAllNodesWithTag(ActsTags.pin).assertCountEquals(0)
    }

    @Test
    fun aPinnedMessageOffersUnpin() = runComposeUiTest {
        var asked: Pair<String, Boolean>? = null
        val open = Conversation(bob, listOf(theirs("a", "hello").copy(pinned = true)), withheld = false, sending = false, canPin = true, pins = listOf(theirs("a", "hello").copy(pinned = true)))
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, pin = { m, on -> asked = m.raw to on })) }
        onAllNodesWithText("hello").onLast().performTouchInput { longClick() }
        onNodeWithText(English.acts.unpin).performClick()
        assertEquals("a" to false, asked)
    }

    @Test
    fun thePinnedBarJumpsAndCyclesThroughSeveralPins() = runComposeUiTest {
        val jumped = mutableListOf<String>()
        val pins = listOf(theirs("c", "third"), theirs("b", "second"), theirs("a", "first"))
        screen { PinnedBar(pins, { jumped += it.raw }) }
        onNodeWithText("third").assertExists()
        onNodeWithText(English.acts.pinnedOf(1, 3)).assertExists()
        onNodeWithTag(ActsTags.pinnedBar).performClick()
        onNodeWithText("second").assertExists()
        onNodeWithTag(ActsTags.pinnedBar).performClick()
        onNodeWithTag(ActsTags.pinnedBar).performClick()
        onNodeWithText("third").assertExists()
        assertEquals(listOf("c", "b", "a"), jumped)
        shot("acts-pinned-bar-app")
    }

    @Test
    fun thePinnedBarShowsTenAtMostAndNothingWithoutPins() = runComposeUiTest {
        val pins = (1..12).map { theirs("p$it", "pin $it") }
        screen { PinnedBar(pins, {}) }
        onNodeWithText(English.acts.pinnedOf(1, 10)).assertExists()
        assertEquals(10, com.getqxchat.ui.screens.pin.MAX_PINS_SHOWN)
    }

    @Test
    fun noPinsNoBar() = runComposeUiTest {
        screen { PinnedBar(emptyList(), {}) }
        onAllNodesWithTag(ActsTags.pinnedBar).assertCountEquals(0)
    }

    // ---- ticks and "not sent yet" ----

    @Test
    fun theTickFollowsTheCoreStateAndThereIsNoFailedTick() {
        assertEquals(MessageStatus.Sending, mine("a", "x", Tick.Sending).status())
        assertEquals(MessageStatus.Sent, mine("a", "x", Tick.Sent).status())
        assertEquals(MessageStatus.Delivered, mine("a", "x", Tick.Delivered).status())
        assertEquals(MessageStatus.Read, mine("a", "x", Tick.Read).status())
        assertNull(theirs("a", "x").status())
        // An exhaustive `when`: adding a Failed status breaks this at compile time.
        fun name(s: MessageStatus) = when (s) { MessageStatus.Sending -> "sending"; MessageStatus.Sent -> "sent"; MessageStatus.Delivered -> "delivered"; MessageStatus.Read -> "read"; is MessageStatus.SeenBy -> "seen" }
        assertEquals("read", name(MessageStatus.Read))
    }

    @Test
    fun aMessageStillSendingAfterSixtySecondsIsNotSentYetWithItsAge() {
        val m = mine("a", "x", Tick.Sending, at = T0)
        assertNull(notSentAgeMs(m, T0 + NOT_SENT_AFTER_MS - 1))
        assertEquals(NOT_SENT_AFTER_MS, notSentAgeMs(m, T0 + NOT_SENT_AFTER_MS))
        assertNull(notSentAgeMs(mine("a", "x", Tick.Sent, at = T0), T0 + 10 * NOT_SENT_AFTER_MS))
        assertNull(notSentAgeMs(theirs("a", "x"), T0 + 10 * NOT_SENT_AFTER_MS))
        assertEquals(60_000L, NOT_SENT_AFTER_MS)
    }

    @Test
    fun tryNowRunsMaintenanceAndFailedIsNeverShown() = runComposeUiTest {
        var tried = 0
        val open = Conversation(bob, listOf(mine("a", "stuck", Tick.Sending, at = T0), mine("b", "fine", Tick.Sent, at = T0 + 1)), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, retryNow = { tried++ }, now = { T0 + 150_000 })) }
        onNodeWithText(English.acts.notSentYet(2)).assertExists()
        onAllNodesWithText(English.acts.notSentYet(2)).assertCountEquals(1)
        onNodeWithText("stuck").performTouchInput { longClick() }
        onNodeWithTag(ActsTags.tryNow).performClick()
        assertEquals(1, tried)
        shot("acts-not-sent-yet-app")
    }

    @Test
    fun aMessageNotYetOldEnoughHasNoTryNow() = runComposeUiTest {
        val open = Conversation(bob, listOf(mine("a", "fresh", Tick.Sending, at = T0)), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, now = { T0 + 5_000 })) }
        onAllNodesWithText(English.acts.notSentYet(0)).assertCountEquals(0)
        onNodeWithText("fresh").performTouchInput { longClick() }
        onAllNodesWithTag(ActsTags.tryNow).assertCountEquals(0)
    }

    // ---- message info ----

    @Test
    fun theInfoSheetGivesArrivalTimesAndTheGroupSeenByList() = runComposeUiTest {
        val ana = MemberId("ana")
        val info = MessageInfo(
            MessageId("a"), Tick.Read, T0,
            listOf(RecipientInfo(ana, delivered = true, deliveredAtMs = T0 + 60_000, read = true, readAtMs = T0 + 120_000), RecipientInfo(MemberId("ben"), delivered = true, deliveredAtMs = T0 + 61_000, read = false, readAtMs = null)),
        )
        screen { MessageInfoContent(info, names = { if (it == ana) "Ana Morel" else "Ben" }, onDismiss = {}) }
        onNodeWithText(English.acts.sentAt).assertExists()
        onNodeWithText(English.acts.arrivalNote).assertExists()
        onNodeWithText("Ana Morel").assertExists()
        onNodeWithText("Ben").assertExists()
        onAllNodesWithText(English.acts.notYet).assertCountEquals(1)
        shot("acts-message-info-app")
    }

    @Test
    fun theInfoSheetOfAChatReadsDeliveredAndReadWithoutNames() = runComposeUiTest {
        val info = MessageInfo(MessageId("a"), Tick.Delivered, T0, listOf(RecipientInfo(null, delivered = true, deliveredAtMs = T0 + 5_000, read = false, readAtMs = null)))
        screen { MessageInfoContent(info, names = { "" }, onDismiss = {}) }
        onNodeWithText(English.acts.deliveredAt).assertExists()
        onNodeWithText(English.acts.readAt).assertExists()
        onNodeWithText(English.acts.notYet).assertExists()
    }

    // ---- delete for me ----

    @Test
    fun theCoreIsCalledOnlyWhenTheUndoCloses() {
        val done = mutableListOf<String>()
        val undo = UndoableDelete { done += it.raw }
        undo.start(MessageId("a"))
        assertEquals(MessageId("a"), undo.pending)
        undo.undo()
        assertNull(undo.pending)
        undo.flush()
        assertTrue("an undone delete never reaches the core", done.isEmpty())
        undo.start(MessageId("b"))
        undo.flush()
        undo.flush()
        assertEquals(listOf("b"), done)
        undo.start(MessageId("c"))
        undo.start(MessageId("d"))
        assertEquals("a second delete closes the first snackbar", listOf("b", "c"), done)
    }

    @Test
    fun ownMessagesStillSendingCannotBeDeletedForMe() {
        assertFalse(canDeleteLocal(mine("a", "x", Tick.Sending)))
        assertTrue(canDeleteLocal(mine("a", "x", Tick.Sent)))
        assertTrue(canDeleteLocal(theirs("a", "x")))
    }

    @Test
    fun deleteForMeHidesTheMessageAtOnceAndUndoBringsItBack() = runComposeUiTest {
        val called = mutableListOf<String>()
        val open = Conversation(bob, listOf(theirs("a", "keep me"), theirs("b", "drop me")), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, deleteForMe = { called += it.raw })) }
        onNodeWithText("drop me").performTouchInput { longClick() }
        onNodeWithTag(com.getqxchat.ui.screens.Tags.DeleteAction).performClick()
        onNodeWithTag(ActsTags.deleteForMe).performClick()
        onAllNodesWithText("drop me").assertCountEquals(0)
        onNodeWithText(English.acts.deletedForMe).assertExists()
        assertTrue(called.isEmpty())
        shot("acts-delete-for-me-app")
        onNodeWithTag(ActsTags.undo).performClick()
        onNodeWithText("drop me").assertExists()
        mainClock.advanceTimeBy(10_000)
        assertTrue("undo means the core is never called", called.isEmpty())
    }

    @Test
    fun deleteForMeReachesTheCoreWhenTheSnackbarCloses() = runComposeUiTest {
        val called = mutableListOf<String>()
        val open = Conversation(bob, listOf(theirs("a", "keep me"), theirs("b", "drop me")), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, deleteForMe = { called += it.raw })) }
        onNodeWithText("drop me").performTouchInput { longClick() }
        onNodeWithTag(com.getqxchat.ui.screens.Tags.DeleteAction).performClick()
        onNodeWithTag(ActsTags.deleteForMe).performClick()
        mainClock.advanceTimeBy(com.getqxchat.ui.screens.messageactions.UNDO_MS + 500)
        waitForIdle()
        assertEquals(listOf("b"), called)
        onAllNodesWithText(English.acts.deletedForMe).assertCountEquals(0)
    }

    // ---- delete for everyone and edit on a one-to-one chat (parity with the web) ----

    @Test
    fun aChatOffersEditAndDeleteForEveryoneOnOwnMessages() = runComposeUiTest {
        var deleted: MessageId? = null
        val open = Conversation(bob, listOf(mine("a", "oops", Tick.Delivered)), withheld = false, sending = false)
        screen { ConversationScreen(open, ConversationActions(back = null, send = {}, verify = {}, dismissWithheld = {}, delete = { deleted = it })) }
        onNodeWithText("oops").performTouchInput { longClick() }
        onNodeWithTag(com.getqxchat.ui.screens.Tags.EditAction).assertExists()
        onNodeWithTag(com.getqxchat.ui.screens.Tags.DeleteAction).performClick()
        assertNull("asked first", deleted)
        onNodeWithTag(com.getqxchat.ui.screens.Tags.DeleteMessage).performClick()
        assertEquals(MessageId("a"), deleted)
    }

    // ---- words ----

    @Test
    fun everyLanguageSaysIt() {
        val said = listOf("en", "fr", "es", "ru", "pl").map { Strings.forLanguage(it).acts }
        assertEquals(5, said.map { it.forward }.toSet().size)
        assertEquals(5, said.map { it.tryNow }.toSet().size)
        assertEquals(5, said.map { it.deleteForMe }.toSet().size)
        assertEquals(5, said.map { it.forwarded }.toSet().size)
        for (a in said) {
            val all = listOf(a.forward, a.forwardTitle, a.forwarded, a.forwardRefused, a.forwardFileToGroup, a.forwardMost, a.pin, a.unpin, a.sentAt, a.deliveredAt, a.readAt, a.notYet, a.arrivalNote, a.seenByHeader, a.tryNow, a.deleteForMe, a.deletedForMe, a.undo, a.delivered)
            assertTrue(all.all { it.isNotBlank() })
            assertTrue(a.forwardSend(2).contains("2") && a.pinnedOf(2, 5).contains("5") && a.notSentYet(3).contains("3"))
        }
    }
}
