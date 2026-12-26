package com.getqxchat.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.getqxchat.core.Network
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.isWebp
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.NotificationContent
import com.getqxchat.ui.core.NotifyDetail
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.core.Reaction
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.TorSwitchFile
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.screens.messageactions.canDeleteLocal
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Registration proof-of-work difficulty of the test server (1 024 evaluations on average, a few seconds: long enough to see progress). */
private const val POW_BITS = 10
private val STEP = 120.seconds

/**
 * Two apps' state holders against a real `qxp serve` on 127.0.0.1 (started
 * by `qxp-local-server`, which needs `QXP_TEST_POSTGRES_URL`), over the
 * direct transport: protect the device with a passphrase vault, register
 * with a proof of work, set up the recovery words, join by short code,
 * verify, exchange messages, and reopen the app from its vault.
 */
class LocalServerTest {
    private lateinit var server: Process
    private lateinit var config: ByteArray
    /** One store per app, so one app can be stopped and started again. */
    private val stores = mutableMapOf<String, ViewModelStore>()
    private val vaults = Files.createTempDirectory("qxp-vaults").toFile()
    // One thread, as the main dispatcher the app runs the model on.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    /** What each app showed as system notifications. */
    private val notified = java.util.concurrent.ConcurrentHashMap<String, MutableList<com.getqxchat.ui.core.Notification>>()

    @Before
    fun startServer() {
        val tool = requireNotNull(System.getProperty("qxp.localServer")) { "run through Gradle" }
        val out = File.createTempFile("qxp-local", ".qxcf")
        server = ProcessBuilder(tool, out.path, POW_BITS.toString())
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()
        val ready = server.inputReader().readLine()
        assertEquals("qxp-local-server did not start (QXP_TEST_POSTGRES_URL set?)", "ready", ready)
        config = out.readBytes()
        out.delete()
    }

    @After
    fun stopServer() {
        stores.values.forEach(ViewModelStore::clear)
        vaults.deleteRecursively()
        scope.cancel()
        // Closing its input stops the server and drops its database.
        server.outputStream.close()
        assertTrue("qxp-local-server did not stop", server.waitFor(60, TimeUnit.SECONDS))
    }

    /** Starts the app [key], stopping it first if it runs: same vault directory, new core. */
    private fun app(key: String, explicitOff: Boolean = true): AppModel<*> {
        stores.remove(key)?.clear()
        val store = ViewModelStore().also { stores[key] = it }
        val vault = FileVault(File(vaults, key), guards = null)
        val torSwitch = torSwitch(key)
        // Most server tests exercise direct transport as an existing install
        // that explicitly turned Tor off. The migration case opts out below.
        if (explicitOff) assertTrue(torSwitch.write(false))
        // No Tor network in tests: Offline stands in for it, so a switched
        // core makes no connection at all.
        val network = { tor: Boolean -> if (tor) Network.Offline else Network.Direct }
        val factory = viewModelFactory {
            // Its own scope: clearing a model cancels the scope it was given.
            val own = CoroutineScope(SupervisorJob(scope.coroutineContext[Job]) + Dispatchers.Default.limitedParallelism(1))
            initializer {
                AppModel(
                    vault, { it.openCore(config, network(torSwitch.read()), network) }, own, useTor = torSwitch.read(), saveUseTor = torSwitch::write,
                    notify = { n -> notified.computeIfAbsent(key) { java.util.Collections.synchronizedList(mutableListOf()) } += n },
                )
            }
        }
        return ViewModelProvider.create(store, factory)[key, AppModel::class]
    }

    private fun torSwitch(key: String) = TorSwitchFile(File(vaults, "$key.tor"))

    private suspend inline fun <reified P : Phase> AppModel<*>.await(crossinline until: (P) -> Boolean = { true }): P =
        withTimeout(STEP) { state.first { it is P && until(it) } as P }

    private suspend fun AppModel<*>.createAccount(login: String, name: String): List<Phase> {
        val create = await<Phase.CreateVault>()
        assertEquals(listOf(UnlockMethod.Passphrase), create.methods)
        createVault(Secret.of(vaultPassphrase(login)), Secret.of(vaultPassphrase(login)))
        await<Phase.Onboarding>()
        val seen = mutableListOf<Phase>()
        val watch = scope.launch { state.collect { seen += it } }
        register(login, Secret.of("passphrase of $login"), name)
        val setup = await<Phase.RecoverySetup>()
        watch.cancel()
        val words = setup.words.words()
        assertEquals(24, words.size)
        wordsWritten()
        confirmWords(setup.confirm.map { Secret.words(words[it]) })
        await<Phase.Chats>()
        assertTrue("the words are zeroed once confirmed", setup.words.closed)
        return seen
    }

    private fun vaultPassphrase(login: String) = "vault of $login, 2026"

    @Test
    fun repliesOpenAndReloadTheirThread() = runBlocking<Unit> {
        val alice = app("alice")
        val bob = app("bob")
        alice.createAccount("alice", "Alice")
        bob.createAccount("bob", "Bob")
        alice.openInvite()
        alice.createInviteCode()
        val code = alice.await<Phase.Chats> { it.invite?.code != null }.invite!!.code!!
        bob.openInvite()
        bob.joinWithCode(code.code)
        bob.await<Phase.Chats> { it.open != null && it.invite == null }
        val bobInAlice = alice.await<Phase.Chats> { it.contacts.size == 1 }.contacts.single()
        alice.openConversation(bobInAlice.id)
        alice.send("root")
        val root = bob.await<Phase.Chats> { s -> s.open?.messages?.any { it.text == "root" } == true }.open!!.messages.single { it.text == "root" }

        bob.reply("first", root.id)
        bob.await<Phase.Chats> { s -> s.open?.messages?.single { it.id == root.id }?.threadReplies == 1 }
        bob.openThread(root.id)
        bob.await<Phase.Chats> { s -> s.open?.thread?.messages?.map { it.text } == listOf("root", "first") }
        bob.reply("second", root.id)
        bob.await<Phase.Chats> { s ->
            s.open?.messages?.single { it.id == root.id }?.threadReplies == 2 && s.open.thread?.messages?.map { it.text } == listOf("root", "first", "second")
        }
        bob.closeThread()
        bob.await<Phase.Chats> { it.open?.thread == null }
    }

    /** The undo bar closes with the screen: by then no chat, or another one, is open. */
    @Test
    fun aMessageDeletedForMeStaysDeletedWhenItsChatClosesFirst() = runBlocking<Unit> {
        val alice = app("alice")
        alice.createAccount("alice", "Alice")
        alice.createGroup("Climbing")
        val club = alice.await<Phase.Chats> { it.open?.contact?.group != null }.open!!.contact.id
        alice.send("keep me")
        alice.await<Phase.Chats> { s -> s.open?.let { !it.sending && it.messages.any { m -> m.text == "keep me" && canDeleteLocal(m) } } == true }
        alice.send("drop me")
        val gone = alice.await<Phase.Chats> { s -> s.open?.let { !it.sending && it.messages.any { m -> m.text == "drop me" && canDeleteLocal(m) } } == true }
            .open!!.messages.single { it.text == "drop me" }.id
        alice.closeConversation()
        alice.deleteForMe(club, gone)
        alice.openConversation(club)
        alice.await<Phase.Chats> { s -> s.open?.messages?.mapNotNull { it.text }?.filter { it == "keep me" || it == "drop me" } == listOf("keep me") }
    }

    @Test
    fun droppedFilesGoToTheChatTheyWereDroppedIn() = runBlocking<Unit> {
        val alice = app("alice")
        val bob = app("bob")
        alice.createAccount("alice", "Alice")
        bob.createAccount("bob", "Bob")
        alice.openInvite()
        alice.createInviteCode()
        bob.openInvite()
        bob.joinWithCode(alice.await<Phase.Chats> { it.invite?.code != null }.invite!!.code!!.code)
        val friend = alice.await<Phase.Chats> { it.contacts.size == 1 }.contacts.single().id
        alice.closeInvite()
        alice.createGroup("Climbing")
        val club = alice.await<Phase.Chats> { it.open?.contact?.displayName == "Climbing" }.open!!.contact.id
        fun files(s: Phase.Chats) = s.open?.messages?.count { it.kind is com.getqxchat.ui.core.MessageKind.Attachment }
        alice.openConversation(friend)
        alice.await<Phase.Chats> { it.open?.contact?.id == friend }
        val read = kotlinx.coroutines.CompletableDeferred<Unit>()
        alice.sendFiles { read.await(); listOf(com.getqxchat.ui.screens.PickedFile("notes.txt", "text/plain", "hi".encodeToByteArray())) }
        alice.openConversation(club)
        alice.await<Phase.Chats> { it.open?.contact?.id == club }
        read.complete(Unit)
        kotlinx.coroutines.delay(1_000)
        assertEquals("the chat open meanwhile", 0, files(alice.await<Phase.Chats>()))
        alice.openConversation(friend)
        alice.await<Phase.Chats> { it.open?.contact?.id == friend && files(it) == 1 }
    }

    @Test
    fun registerJoinByCodeVerifyAndMessage() = runBlocking<Unit> {
        val alice = app("alice")
        val bob = app("bob")

        val aliceSaw = alice.createAccount("alice", "Alice")
        val pow = aliceSaw.filterIsInstance<Phase.Onboarding>().map { it.work }.filterIsInstance<Work.ProvingWork>()
        assertTrue("no proof-of-work progress shown: $aliceSaw", pow.isNotEmpty())
        assertTrue(pow.all { it.fraction in 0f..0.99f })
        bob.createAccount("bob", "Bob")
        assertTrue(alice.await<Phase.Chats>().contacts.isEmpty())

        alice.openInvite()
        alice.createInviteCode()
        val code = alice.await<Phase.Chats> { it.invite?.code != null }.invite!!.code!!
        assertTrue(code.code, Regex("[0-9A-Z]{4}-[0-9A-Z]{4}").matches(code.code))
        bob.openInvite()
        bob.joinWithCode(code.code.lowercase())
        val bobView = bob.await<Phase.Chats> { it.open != null && it.invite == null }.open!!
        assertEquals("Alice", bobView.contact.displayName)
        assertTrue("a new contact starts unverified", !bobView.contact.verified)

        val bobInAlice = alice.await<Phase.Chats> { it.contacts.size == 1 }.contacts.single()
        assertEquals("Bob", bobInAlice.displayName)
        alice.closeInvite()
        alice.openConversation(bobInAlice.id)

        bob.send("bonjour Alice")
        alice.await<Phase.Chats> { s -> s.open?.messages?.any { !it.fromMe && it.text == "bonjour Alice" } == true }
        alice.send("salut Bob")
        bob.await<Phase.Chats> { s -> s.open?.messages?.any { !it.fromMe && it.text == "salut Bob" } == true }
        // The own message ends proven: included under a verified checkpoint.
        alice.await<Phase.Chats> { s -> s.open?.messages?.any { it.fromMe && it.delivery == Delivery.Confirmed } == true }

        bob.showSafetyNumber()
        val bobDigits = bob.await<Phase.Chats> { it.safety != null }.safety!!.digits
        alice.showSafetyNumber()
        val aliceDigits = alice.await<Phase.Chats> { it.safety != null }.safety!!.digits
        assertEquals(60, bobDigits.length)
        assertEquals(aliceDigits, bobDigits)
        bob.markVerified()
        bob.await<Phase.Chats> { it.safety == null && it.open?.contact?.verified == true && it.contacts.single().verified }

        // Alice scans the code Bob's screen shows: a match verifies him on her side.
        val aliceSheet = alice.await<Phase.Chats> { it.safety != null }.safety!!
        assertTrue(aliceSheet.qr!!.size >= 21)
        assertEquals(aliceSheet.qr.size * aliceSheet.qr.size, aliceSheet.qr.dark.size)
        bob.showSafetyNumber()
        alice.verifyScanned(bob.await<Phase.Chats> { it.safety != null }.safety!!.code!!)
        alice.await<Phase.Chats> { it.safety == null && it.contacts.single().verified }
        bob.closeSafetyNumber()

        // A reply and a reaction from Bob reach Alice as the core reports them.
        val hers = bob.await<Phase.Chats>().open!!.messages.single { it.text == "salut Bob" }
        bob.react(hers.id, "👍")
        bob.reply("bien reçu", hers.id)
        val withBoth = alice.await<Phase.Chats> { s ->
            val m = s.open?.messages.orEmpty()
            m.any { it.text == "bien reçu" } && m.single { it.text == "salut Bob" }.reactions.isNotEmpty()
        }.open!!.messages
        // The quote names the original on this device, which is what a tap on it jumps to.
        assertEquals(Quote.Text(fromMe = true, "salut Bob", truncated = false, target = withBoth.single { it.text == "salut Bob" }.id), withBoth.single { it.text == "bien reçu" }.replyTo)
        assertEquals(listOf(Reaction("👍", 1, mine = false)), withBoth.single { it.text == "salut Bob" }.reactions)
        bob.await<Phase.Chats> { s -> s.open?.messages?.single { it.text == "salut Bob" }?.reactions == listOf(Reaction("👍", 1, mine = true)) }
        bob.react(hers.id, "👍")
        alice.await<Phase.Chats> { s -> s.open?.messages?.single { it.text == "salut Bob" }?.reactions?.isEmpty() == true }

        // Bob lets Alice's chat show her name and the start of the
        // text; the core fills the notification with exactly that.
        val aliceInBob = bob.await<Phase.Chats>().contacts.single().id
        bob.closeConversation()
        bob.openSettings()
        val bobSettings = bob.await<Phase.Chats> { it.settings != null }.settings!!
        bob.changeSettings(bobSettings.copy(device = bobSettings.device.copy(notificationsEnabled = true)))
        bob.closeSettings()
        bob.openProfile(aliceInBob)
        val aliceCard = bob.await<Phase.Chats> { it.profile != null }.profile!!
        assertEquals(NotifyDetail.Hidden, aliceCard.notifyDetail)
        assertFalse(aliceCard.notifyLocked)
        bob.setNotifyDetail(aliceInBob, NotifyDetail.SenderAndText)
        bob.await<Phase.Chats> { it.profile?.notifyDetail == NotifyDetail.SenderAndText }
        bob.closeProfile()
        alice.send("seen on the lock screen")
        withTimeout(STEP) {
            while (notified["bob"].orEmpty().none { it.content == NotificationContent.SenderAndText("Alice", "seen on the lock screen") }) delay(200)
        }
        // Lock now closes the core; the passphrase opens the same chats.
        bob.lock()
        bob.await<Phase.Locked>()
        bob.unlock(Secret.of(vaultPassphrase("bob")))
        assertEquals("Alice", bob.await<Phase.Chats>().contacts.single().displayName)

        // Settings come from the core and are kept in the vault.
        assertTrue("the test configuration names no channel", !alice.await<Phase.Chats>().hasChannel)
        alice.openSettings()
        val shown = alice.await<Phase.Chats> { it.settings != null }.settings!!
        assertEquals("alice", shown.login)
        assertTrue(shown.identityKey, Regex("[0-9]{30}").matches(shown.identityKey))
        assertEquals(1L, shown.configNumber)
        assertEquals(PrivacyProfile.Standard, shown.account.profile)
        alice.choosePrivacyProfile(PrivacyProfile.Maximum)
        val maximum = alice.await<Phase.Chats> { it.settings?.account?.profile == PrivacyProfile.Maximum }.settings!!
        assertEquals(NotifyContent.Off, maximum.account.notify)
        assertEquals(ExpiryTimer.Day1, maximum.account.defaultTimer)
        alice.changeSettings(maximum.copy(account = maximum.account.copy(readReceipts = true)))
        // Rows the core has no field for, and this chat's own values, are kept in the vault too;
        // the Tor switch is kept beside it, on the device only.
        assertEquals(0, alice.await<Phase.Chats> { it.settings?.account?.readReceipts == true }.settings!!.tree["NW02"])
        alice.changeSettings(alice.await<Phase.Chats>().settings!!.let {
            it.copy(tree = it.tree + ("AP06" to 1) + ("NW02" to 1), callTransport = com.getqxchat.ui.state.CallTransport.Tor)
        })
        assertEquals(1, alice.await<Phase.Chats> { it.settings?.tree?.get("NW02") == 1 }.settings!!.tree["NW02"])
        assertTrue(alice.useTor.value)
        assertTrue(torSwitch("alice").read())
        alice.closeSettings()
        val bobId = alice.await<Phase.Chats>().contacts.single().id
        alice.renameContact(bobId, "Bobby")
        alice.setNote(bobId, "met at the station")
        val look = com.getqxchat.ui.core.ChatTheme(seed = 0xFF7A3E9D.toInt(), wallpaper = com.getqxchat.ui.core.ChatWallpaper(com.getqxchat.ui.core.WallpaperPattern.Dots))
        alice.setChatTheme(bobId, look)
        alice.await<Phase.Chats> { it.contacts.single().displayName == "Bobby" }

        // A used code is refused with its own problem.
        val carol = app("carol")
        carol.createAccount("carol", "Carol")
        carol.openInvite()
        carol.joinWithCode(code.code)
        val refused = carol.await<Phase.Chats> { it.invite?.problem != null }
        assertEquals(com.getqxchat.ui.state.Problem.CodeNotFound, refused.invite!!.problem)

        // Alice's app starts again: locked, then back in the chats with
        // the conversation and its messages, from the vault alone. Without
        // the device file Tor migrates to on; the vault never held the switch.
        assertTrue(File(vaults, "alice.tor").delete())
        val again = app("alice", explicitOff = false)
        assertTrue(again.useTor.value)
        again.setTor(false)
        assertFalse(again.useTor.value)
        val locked = again.await<Phase.Locked>()
        assertEquals(UnlockMethod.Passphrase, locked.method)
        again.unlock(Secret.of("not the passphrase"))
        again.await<Phase.Locked> { it.problem == com.getqxchat.ui.state.Problem.WrongPassphrase }
        again.unlock(Secret.of(vaultPassphrase("alice")))
        val chats = again.await<Phase.Chats>()
        assertEquals("Bobby", chats.contacts.single().displayName)
        assertEquals(look, again.chatThemes.value[chats.contacts.single().id])
        // Read before the restart: nothing counts as unread after it.
        assertEquals(0, chats.previews[chats.contacts.single().id]?.unread ?: 0)
        again.openConversation(chats.contacts.single().id)
        again.await<Phase.Chats> { s -> s.open?.messages?.map { it.text } == listOf("bonjour Alice", "salut Bob", "bien reçu", "seen on the lock screen") }
        again.openSettings()
        val keptSettings = again.await<Phase.Chats> { it.settings != null }.settings!!
        val kept = keptSettings.account
        assertEquals(PrivacyProfile.Maximum, kept.profile)
        assertTrue(kept.readReceipts)
        assertEquals(1, keptSettings.tree["AP06"])
        assertEquals(0, keptSettings.tree["NW02"])
        assertEquals(com.getqxchat.ui.state.CallTransport.Tor, keptSettings.callTransport)
        again.closeSettings()
        again.openProfile(chats.contacts.single().id)
        val profile = again.await<Phase.Chats> { it.profile != null }.profile!!
        assertEquals("Bobby", profile.localName)
        assertEquals("met at the station", profile.note)
    }

    /**
     * A group's image through both apps: a file that is no picture is refused before anything is sent; a JPEG
     * with GPS goes out as WebP without metadata; the member's chat list row and its open info sheet follow
     * each change without being opened again.
     */
    @Test
    fun aGroupImageShowsInTheChatListAndTheOpenInfoFollowsItsChanges() = runBlocking<Unit> {
        val alice = app("alice")
        val bob = app("bob")
        alice.createAccount("alice", "Alice")
        bob.createAccount("bob", "Bob")
        alice.createGroup("Climbing")
        alice.await<Phase.Chats> { it.open?.contact?.group != null }
        alice.openGroupInfo()
        alice.createGroupLink(approval = false)
        val link = alice.await<Phase.Chats> { it.group?.link != null }.group!!.link!!
        bob.joinGroup(link)
        val group = bob.await<Phase.Chats> { s -> s.contacts.any { it.group != null } }.contacts.single { it.group != null }
        assertTrue("no image yet", group.group!!.image == null)
        bob.openConversation(group.id)
        bob.openGroupInfo()
        bob.await<Phase.Chats> { it.group?.about != null && it.group.about.hasImage == false }

        val refused = try { alice.setGroupImage("not a picture".encodeToByteArray()); null } catch (f: CoreFailure) { f }
        assertEquals(CoreFailure.Invalid, refused)
        val jpeg = requireNotNull(javaClass.getResource("/gps-orient6.jpg")).readBytes()
        alice.setGroupImage(jpeg)
        val shown = bob.await<Phase.Chats> { s -> s.contacts.single { it.id == group.id }.group?.image != null && s.group?.about?.image != null }
        val image = shown.contacts.single { it.id == group.id }.group!!.image!!
        assertTrue(isWebp(image))
        assertFalse("no GPS left", image.decodeToString(throwOnInvalidSequence = false).contains("GPS"))
        assertTrue("the open chat's header gets it too", shown.open?.contact?.group?.image != null)

        alice.setGroupImage(null)
        bob.await<Phase.Chats> { s -> s.contacts.single { it.id == group.id }.group?.image == null && s.group?.about?.hasImage == false }
    }
}
