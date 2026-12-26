package com.getqxchat.ui

import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.RecoveryWords
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.invitationIn
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.Work
import com.getqxchat.core.Network
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VAULT = "a passphrase of 2026 for tests"
private const val PASSWORD = "correct horse battery"
private const val TOKEN = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
private const val LINK = "https://host.example/app/signup#$TOKEN"

private fun Secret.token() = withBytes { java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

/** The server's side of an account, over the real core offline: what it was asked, and what it answers. */
private class Account(private val core: Core) : Core by core {
    var made = false
    var missing = true
    var generated = 0
    var failNext: CoreFailure? = null
    /** Runs while the server is asked to keep the words, before its answer. */
    var beforeAnswer: () -> Unit = {}
    val confirmed = CopyOnWriteArrayList<String>()
    val passwords = CopyOnWriteArrayList<Secret>()
    val avatars = CopyOnWriteArrayList<ByteArray>()
    /** What each sign-up brought. */
    val invitations = CopyOnWriteArrayList<String?>()

    private fun fail() = failNext?.let { failNext = null; throw it }

    override suspend fun register(login: String, password: Secret, displayName: String, invitation: Secret?) {
        invitations += invitation?.token()
        fail()
        passwords += password
        made = true
    }
    override suspend fun login(login: String, password: Secret) {
        fail()
        passwords += password
        made = true
    }
    override suspend fun signedIn() = made
    override suspend fun loginName() = if (made) "alice" else null
    override suspend fun displayName() = "Alice"
    override suspend fun recoveryRequired() = made && missing
    override suspend fun recoveryGenerate(): RecoveryWords {
        generated++
        return RecoveryWords(Secret.words((1..24).joinToString(" ") { "set${generated}word$it" }), listOf(2, 11, 20))
    }
    override suspend fun recoveryConfirm(password: Secret, answers: Secret) {
        assertEquals(PASSWORD, password.withBytes { it.decodeToString() })
        beforeAnswer()
        fail()
        confirmed += answers.withBytes { it.decodeToString() }
        missing = false
    }
    override suspend fun setAvatar(image: ByteArray?) {
        fail()
        avatars += image!!
    }
}

/** The end of the arrival: the words, the password they are registered with, the account left half way. */
class ArrivalModelTest {
    private val dir = Files.createTempDirectory("qxp-arrival").toFile()
    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()
    private val scopes = mutableListOf<CoroutineScope>()
    private lateinit var account: Account

    @After
    fun cleanUp() {
        scopes.forEach { it.cancel() }
        dir.parentFile.listFiles { f -> f.name.startsWith(dir.name) }!!.forEach { it.deleteRecursively() }
    }

    private fun model(prepare: Account.() -> Unit = {}): AppModel<FileVault.Opened> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1)).also { scopes += it }
        return AppModel(FileVault(dir, null), { opened -> Account(opened.openCore(config, Network.Offline)).also { it.prepare(); account = it } }, scope)
    }

    private suspend inline fun <reified P : Phase> AppModel<*>.await(crossinline until: (P) -> Boolean = { true }): P =
        withTimeoutOrNull(60.seconds) { state.first { it is P && until(it) } as P } ?: throw AssertionError("no ${P::class.simpleName} as asked, but ${state.value::class.simpleName}")

    private suspend fun newVault(prepare: Account.() -> Unit = {}) = model(prepare).also {
        it.await<Phase.CreateVault>()
        it.createVault(Secret.of(VAULT), Secret.of(VAULT))
        it.await<Phase.Onboarding>()
    }

    @Test
    fun theWordsAreRegisteredOnlyOnceTheirFileIsSaved() = runBlocking<Unit> {
        val model = newVault()
        model.register("alice", Secret.of(PASSWORD), "Alice")
        val setup = model.await<Phase.RecoverySetup>()
        assertFalse("nothing to warn of: no other words were shown", setup.again)
        model.confirmSaved()
        assertEquals("no file, nothing asked of the server", setup, model.state.value)
        model.wordsSaved()
        assertTrue(model.await<Phase.RecoverySetup> { it.saved }.words === setup.words)
        assertEquals("a saved file alone registers nothing", emptyList<String>(), account.confirmed)
        model.confirmSaved()
        assertEquals("the last tap leads to the list, with nothing over it", null, model.await<Phase.Chats>().invite)
        assertEquals(listOf("set1word3 set1word12 set1word21"), account.confirmed)
        assertTrue("the password and the words are zeroed", account.passwords.single().closed && setup.words.closed)
    }

    @Test
    fun aFailureKeepsTheSameWordsAndThePassword() = runBlocking<Unit> {
        val model = newVault()
        model.register("alice", Secret.of(PASSWORD), "Alice")
        val setup = model.await<Phase.RecoverySetup>()
        model.wordsSaved()
        account.failNext = CoreFailure.Network
        model.confirmSaved()
        val failed = model.await<Phase.RecoverySetup> { it.problem != null && it.work == Work.Idle }
        assertEquals(Problem.Network, failed.problem)
        assertTrue(failed.words === setup.words && !setup.words.closed && failed.saved)
        assertFalse("still needed for another try", account.passwords.single().closed)
        assertEquals(1, account.generated)
        model.confirmSaved()
        model.await<Phase.Chats>()
        assertEquals(1, account.confirmed.size)
    }

    @Test
    fun theListNeverShowsBeforeTheWordsAreKept() = runBlocking<Unit> {
        val model = newVault()
        model.register("alice", Secret.of(PASSWORD), "Alice")
        val setup = model.await<Phase.RecoverySetup>()
        model.wordsSaved()
        val meanwhile = CopyOnWriteArrayList<Phase>()
        account.beforeAnswer = { meanwhile += model.state.value }
        account.failNext = CoreFailure.AuthFailed
        model.confirmSaved()
        val refused = model.await<Phase.RecoverySetup> { it.problem != null && it.work == Work.Idle }
        assertTrue("refused: the same words, still readable", refused.words === setup.words && !setup.words.closed)
        assertEquals(emptyList<String>(), account.confirmed)
        model.confirmSaved()
        model.await<Phase.Chats>()
        assertEquals("waiting on the words page, both times", listOf(Work.Running, Work.Running), meanwhile.map { (it as? Phase.RecoverySetup)?.work })
    }

    @Test
    fun lockedHalfWayTheAccountAsksItsPasswordAndSaysOldWordsAreVoid() = runBlocking<Unit> {
        val model = newVault()
        model.register("alice", Secret.of(PASSWORD), "Alice")
        val setup = model.await<Phase.RecoverySetup>()
        val password = account.passwords.single()
        model.wordsSaved()
        model.lock()
        model.await<Phase.Locked>()
        assertTrue("the password leaves with the page", password.closed && setup.words.closed)
        val again = model { made = true }
        again.await<Phase.Locked>()
        again.unlock(Secret.of(VAULT))
        val left = again.await<Phase.Onboarding>()
        assertEquals("alice", left.unfinished)
        again.signIn(left.unfinished!!, Secret.of(PASSWORD))
        val other = again.await<Phase.RecoverySetup>()
        assertTrue("an older file is said to be void", other.again)
        assertFalse("what was saved is not these words", other.saved)
        again.wordsSaved()
        again.confirmSaved()
        again.await<Phase.Chats>()
    }

    @Test
    fun anInvitationWaitsForTheSignUpAndOutlivesOneThatDoesNotEnd() = runBlocking<Unit> {
        val model = model()
        model.await<Phase.CreateVault>()
        assertFalse("a cut link brings nothing", model.invite(LINK.dropLast(1)))
        assertTrue("opened before anything is set up", model.invite(LINK))
        val kept = model.invited.value!!
        model.createVault(Secret.of(VAULT), Secret.of(VAULT))
        model.await<Phase.Onboarding>()
        for ((failure, problem) in listOf(CoreFailure.Network to Problem.Network, CoreFailure.LoginTaken to Problem.LoginTaken, CoreFailure.Unsupported to Problem.SignUpClosed)) {
            account.failNext = failure
            model.register("alice", Secret.of(PASSWORD), "Alice")
            model.await<Phase.Onboarding> { it.problem == problem && it.work == Work.Idle }
            assertTrue("$failure does not lose it", model.invited.value === kept && !kept.closed)
        }
        model.register("alice", Secret.of(PASSWORD), "Alice")
        model.await<Phase.RecoverySetup>()
        assertEquals(List(4) { TOKEN }, account.invitations.toList())
        assertTrue("used: gone from memory", model.invited.value == null && kept.closed)
    }

    @Test
    fun aRefusedInvitationLeavesAndAMissingOneIsAskedFor() = runBlocking<Unit> {
        val model = newVault()
        account.failNext = CoreFailure.AuthFailed
        model.register("alice", Secret.of(PASSWORD), "Alice")
        model.await<Phase.Onboarding> { it.problem == Problem.InvitationNeeded }
        model.invite(TOKEN)
        val refused = model.invited.value!!
        account.failNext = CoreFailure.AuthFailed
        model.register("alice", Secret.of(PASSWORD), "Alice")
        model.await<Phase.Onboarding> { it.problem == Problem.InvitationRefused }
        assertTrue(model.invited.value == null && refused.closed)
        // A server open to all needs none.
        model.register("alice", Secret.of(PASSWORD), "Alice")
        model.await<Phase.RecoverySetup>()
        assertEquals(listOf(null, TOKEN, null), account.invitations.toList())
    }

    @Test
    fun anInvitationOpenedWhereAnAccountIsStaysUnused() = runBlocking<Unit> {
        val model = newVault()
        model.register("alice", Secret.of(PASSWORD), "Alice")
        model.await<Phase.RecoverySetup>()
        model.wordsSaved()
        model.confirmSaved()
        model.await<Phase.Chats>()
        model.invite(LINK)
        assertEquals(Problem.InvitationKept, model.await<Phase.Chats> { it.problem != null }.problem)
        assertEquals(null, model.invited.value)
        model.lock()
        val locked = model.await<Phase.Locked>()
        model.invite(LINK)
        assertEquals("a locked app says nothing", locked, model.state.value)
        assertEquals(1, account.invitations.size)
    }

    @Test
    fun onlyAWholeInvitationIsRead() {
        fun read(text: String) = invitationIn(text)?.token()
        for (good in listOf(TOKEN, LINK, "  $TOKEN\n", "Join me: $LINK. See you", "$LINK\nLéa")) assertEquals(good, TOKEN, read(good))
        val contact = "https://host.example/app/#/join?invite=$TOKEN"
        for (bad in listOf("", "hello", LINK.dropLast(1), LINK + "A", TOKEN.dropLast(1) + "B", TOKEN.dropLast(1), contact)) assertEquals(bad, null, read(bad))
    }

    @Test
    fun aPictureIsSentAsTheCoreTakesItAndNeverCostsTheAccount() = runBlocking<Unit> {
        val picture = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(900, 700, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val model = newVault()
        assertEquals(null, model.choosePhoto(byteArrayOf(1, 2, 3)))
        val ready = model.choosePhoto(picture)!!
        assertEquals("RIFF", ready.copyOf(4).decodeToString())
        account.failNext = CoreFailure.LoginTaken
        model.register("alice", Secret.of(PASSWORD), "Alice")
        assertEquals(Problem.LoginTaken, model.await<Phase.Onboarding> { it.problem != null }.problem)
        assertEquals(0, account.avatars.size)
        model.register("alice2", Secret.of(PASSWORD), "Alice")
        model.await<Phase.RecoverySetup>()
        assertArrayEquals("kept for the login chosen instead", ready, account.avatars.single())
    }
}
