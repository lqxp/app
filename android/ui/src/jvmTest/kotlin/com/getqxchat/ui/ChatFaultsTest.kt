package com.getqxchat.ui

import androidx.compose.runtime.mutableStateOf
import com.getqxchat.ui.screens.GroupSubject
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.getqxchat.core.Network
import com.getqxchat.ui.core.AttachmentShown
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.FileKind
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.Group
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.RecoveryWords
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.i18n.French
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.GroupSheet
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Work
import androidx.compose.ui.test.assertIsNotEnabled
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.GroupAbout
import com.getqxchat.ui.core.GroupLogEntry
import com.getqxchat.ui.core.InviteLink
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.MemberListFingerprint
import com.getqxchat.ui.state.problemOf
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VAULT = "a passphrase of 2026 for tests"
private val group = Contact(ContactId("g"), "Climbing", verified = false, group = Group(2, GroupRole.Admin, removed = false, locked = false, slowModeSeconds = 0))
private val ben = GroupMember(MemberId("ben"), "Ben", null, me = false, mutedUntilMs = null)
private val voice = Message(MessageId("v"), false, null, 1_767_225_600_000, Delivery.Received, kind = MessageKind.Attachment(FileKind.Voice, 900, null, 1_000), sender = ben.id)

/** One group with a voice note, over the real core offline; the server is reached and has nothing new. */
private class Quiet(core: Core, private val words: Boolean) : Core by core {
    private val real = core
    val reads = AtomicInteger()
    val opened = AtomicInteger()
    val saves = AtomicInteger()
    @Volatile var refuseLeave: CoreFailure? = null
    override suspend fun signedIn() = true
    override suspend fun recoveryRequired() = words
    override suspend fun recoveryGenerate() = RecoveryWords(Secret.words((1..24).joinToString(" ") { "word$it" }), listOf(2, 11, 20))
    override suspend fun recoveryConfirm(password: Secret, answers: Secret): Unit = throw CoreFailure.Conflict
    override suspend fun login(login: String, password: Secret) = Unit
    override suspend fun sync(idleMs: Long) = delay(idleMs)
    override suspend fun contacts() = emptyList<Contact>()
    override suspend fun groups() = listOf(group)
    override suspend fun groupMembers(group: ContactId) = listOf(ben)
    override suspend fun messages(contact: ContactId) = listOf(voice).also { reads.incrementAndGet() }
    override suspend fun attachment(message: MessageId) = AttachmentShown.Voice(listOf(ByteArray(20)), 1_000).also { opened.incrementAndGet() }
    val invites = AtomicInteger()
    override suspend fun inviteToGroup(group: ContactId, contacts: List<ContactId>) { delay(200); invites.incrementAndGet() }
    override suspend fun joinRequests(group: ContactId) = emptyList<JoinRequest>()
    override suspend fun adminLog(group: ContactId) = emptyList<GroupLogEntry>()
    override suspend fun inviteLinks(group: ContactId) = emptyList<InviteLink>()
    override suspend fun groupAbout(group: ContactId): GroupAbout? = null
    override suspend fun groupPolicy(group: ContactId) = Triple(false, 0, ExpiryTimer.Off)
    override suspend fun groupCallsEnabled(group: ContactId) = true
    override suspend fun groupCallsAdminsOnly(group: ContactId) = false
    override suspend fun groupMemberListFingerprint(group: ContactId): MemberListFingerprint? = null
    override suspend fun groupLogNames(group: ContactId) = emptyMap<MemberId, String>()
    override suspend fun ownBadges() = emptyList<String>()
    override suspend fun shownGroupBadges(group: ContactId) = emptyList<String>()
    override suspend fun leaveGroup(group: ContactId) { refuseLeave?.let { delay(200); throw it } }
    override suspend fun persist() { saves.incrementAndGet(); real.persist() }
}

/** Faults found by the reviews, each seen red before its cure. */
class ChatFaultsTest {
    private val dir = Files.createTempDirectory("qxp-chat-faults").toFile()
    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private lateinit var core: Quiet

    @After
    fun cleanUp() {
        scope.cancel()
        dir.parentFile.listFiles { f -> f.name.startsWith(dir.name) }!!.forEach { it.deleteRecursively() }
    }

    private suspend inline fun <reified P : Phase> AppModel<*>.await(crossinline until: (P) -> Boolean = { true }): P =
        withTimeoutOrNull(60.seconds) { state.first { it is P && until(it) } as P } ?: throw AssertionError("no ${P::class.simpleName} as asked, but ${state.value::class.simpleName}")

    private suspend fun open(words: Boolean = false): AppModel<*> {
        val model = AppModel(FileVault(dir, null), { opened -> Quiet(opened.openCore(config, Network.Offline), words).also { core = it } }, scope)
        model.await<Phase.CreateVault>()
        model.createVault(Secret.of(VAULT), Secret.of(VAULT))
        return model
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun removingBanningAndLeavingAskFirst() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val actions = GroupActions(
            invite = {}, link = {}, decide = { _, _ -> }, setRole = { _, _ -> }, mute = { _, _ -> },
            remove = { calls += "remove" }, ban = { calls += "ban" }, leave = { calls += "leave" }, close = {},
        )
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 1200.dp)) { GroupPage(group, GroupSheet(listOf(ben), emptyList(), emptyList()), emptyList(), actions) } } }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
        onNodeWithTag(Tags.member("ben")).performClick()
        for ((label, name) in listOf(English.groups.remove to "remove", English.groups.ban to "ban")) {
            onNodeWithText(label).performScrollTo().performClick()
            assertEquals("$name at the first touch", emptyList<String>(), calls)
            onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
            assertEquals(listOf(name), calls)
            calls.clear()
        }
        repeat(2) { onNodeWithContentDescription(English.actionBack).performClick(); waitForIdle() }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Leave)).performScrollTo().performClick()
        assertEquals("leave at the first touch", emptyList<String>(), calls)
        onNodeWithTag(Tags.ChatRowConfirmYes).performClick()
        assertEquals(listOf("leave"), calls)
    }

    @Test
    fun aGroupStaysOpenUntilTheCoreLetUsLeave() = runBlocking<Unit> {
        val model = open()
        model.await<Phase.Chats>()
        model.openConversation(group.id)
        model.await<Phase.Chats> { it.open?.messages?.isNotEmpty() == true }
        core.refuseLeave = CoreFailure.Network
        for (leave in listOf<() -> Unit>({ model.leaveGroup() }, { model.leaveGroup(group.id) })) {
            leave()
            delay(50)
            assertEquals("closed before the answer", group.id, model.await<Phase.Chats>().open?.contact?.id)
            assertEquals("said why", true, model.await<Phase.Chats> { it.problem != null }.open != null)
            model.dismissProblem()
        }
        core.refuseLeave = null
        model.leaveGroup()
        assertNull(model.await<Phase.Chats> { it.open == null }.open)
    }

    @Test
    fun aFriendInvitedIsSaidToBeUntilTheyJoin() = runBlocking<Unit> {
        val model = open()
        model.await<Phase.Chats>()
        model.openConversation(group.id)
        model.await<Phase.Chats> { it.open != null }
        model.openGroupInfo()
        model.await<Phase.Chats> { it.group != null }
        model.inviteToGroup(listOf(ContactId("lina")))
        assertEquals(setOf(ContactId("lina")), model.await<Phase.Chats> { it.group?.invited?.isNotEmpty() == true }.group?.invited)
        model.closeGroupInfo()
        model.openGroupInfo()
        assertEquals(setOf(ContactId("lina")), model.await<Phase.Chats> { it.group != null }.group?.invited)
    }

    @Test
    fun aSecondTapDoesNotSendASecondInvitation() = runBlocking<Unit> {
        val model = open()
        model.await<Phase.Chats>()
        model.openConversation(group.id)
        model.await<Phase.Chats> { it.open != null }
        model.openGroupInfo()
        model.await<Phase.Chats> { it.group != null }
        repeat(2) { model.inviteToGroup(listOf(ContactId("lina"))) }
        model.await<Phase.Chats> { it.group?.invited?.isNotEmpty() == true }
        delay(600)
        assertEquals(1, core.invites.get())
    }

    /** U6: the member list shows them as invited, and the invitation is said to have gone to them. */
    @Test
    fun aFriendInvitedStandsAmongTheMembersUntilTheyJoin() {
        val actions = GroupActions(invite = {}, link = {}, decide = { _, _ -> }, setRole = { _, _ -> }, mute = { _, _ -> }, remove = {}, ban = {}, leave = {}, close = {})
        val friends = listOf(Contact(ContactId("lina"), "Lina", verified = true), Contact(ContactId("noe"), "Noe", verified = true))
        val sheet = GroupSheet(listOf(ben), emptyList(), emptyList(), invited = setOf(ContactId("lina")))
        for (dark in listOf(true, false)) for ((w, h) in listOf(390 to 844, 1440 to 900)) {
            PlaceShots.shoot("invitee-membres", w, h, dark, strings = English, check = false, act = {
                onNodeWithTag(Tags.groupSubject(GroupSubject.Members)).performScrollTo().performClick()
                waitForIdle()
                onNodeWithText("Lina", useUnmergedTree = true).assertExists()
                onNodeWithText("Invitation sent", useUnmergedTree = true).assertExists()
            }) { GroupPage(group, sheet, friends, actions, compact = w < 600) }
            PlaceShots.shoot("invitee-envoi", w, h, dark, strings = English, check = false, act = {
                onNodeWithTag(Tags.groupSubject(GroupSubject.Invite)).performScrollTo().performClick()
                waitForIdle()
                onNodeWithText("Invitation sent to Lina", useUnmergedTree = true).assertExists()
            }) { GroupPage(group, sheet, friends, actions, compact = w < 600) }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theRowOfAFriendInvitedSaysSoAndCannotBeSentASecondOne() = runComposeUiTest {
        val sent = mutableListOf<List<ContactId>>()
        val actions = GroupActions(invite = { sent += it }, link = {}, decide = { _, _ -> }, setRole = { _, _ -> }, mute = { _, _ -> }, remove = {}, ban = {}, leave = {}, close = {})
        val friends = listOf(Contact(ContactId("lina"), "Lina", verified = true), Contact(ContactId("noe"), "Noe", verified = true))
        setContent { QxTheme(dark = false, strings = English) { Surface(Modifier.size(390.dp, 1200.dp)) { GroupPage(group, GroupSheet(listOf(ben), emptyList(), emptyList(), invited = setOf(ContactId("lina"))), friends, actions) } } }
        onNodeWithTag(Tags.groupSubject(GroupSubject.Invite)).performScrollTo().performClick()
        onNodeWithText("Invitation sent", useUnmergedTree = true).assertExists()
        onNodeWithTag(Tags.member("lina")).assertIsNotEnabled()
        onNodeWithTag(Tags.member("noe")).performClick()
        onNodeWithTag(Tags.GroupInvite).performScrollTo().performClick()
        assertEquals(listOf(listOf(ContactId("noe"))), sent)
    }

    @Test
    fun whatAnOlderVersionCannotDoAsksForTheUpdate() {
        val problem = problemOf(CoreFailure.Unsupported)
        assertNotEquals(problemOf(CoreFailure.StateCorrupted), problem)
        assertTrue(English.problem(problem), "Update" in English.problem(problem))
        assertTrue(French.problem(problem), "Mets" in French.problem(problem))
    }

    @Test
    fun aRefusedConfirmationOfTheWordsIsSavedToo() = runBlocking<Unit> {
        val model = open(words = true)
        model.await<Phase.Onboarding>()
        model.signIn("alice", Secret.of("correct horse battery"))
        val setup = model.await<Phase.RecoverySetup>()
        val before = core.saves.get()
        model.confirmWords(setup.confirm.map { Secret.words("word") })
        model.await<Phase.RecoverySetup> { it.problem != null && it.work == Work.Idle }
        assertTrue("what the core learnt from the refusal is lost with the app", core.saves.get() > before)
    }

    /** With nothing new, a chat left open asks the core for little (it was every message of every chat, three times a second). */
    @Test
    fun aQuietChatIsNotReadAgainAtEverySync() = runBlocking<Unit> {
        val model = open()
        model.await<Phase.Chats>()
        model.openConversation(group.id)
        model.await<Phase.Chats> { it.open?.messages?.isNotEmpty() == true }
        delay(1_000)
        val reads = core.reads.get()
        val opened = core.opened.get()
        val cpu = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean::class.java)
        val before = cpu.processCpuTime
        delay(6_000)
        println("QUIET reads=${core.reads.get() - reads} opened=${core.opened.get() - opened} cpuMs=${(cpu.processCpuTime - before) / 1_000_000}")
        assertTrue("read ${core.reads.get() - reads} times in 6 s", core.reads.get() - reads <= 8)
        assertEquals("a voice note is opened once", 0, core.opened.get() - opened)
    }
}
