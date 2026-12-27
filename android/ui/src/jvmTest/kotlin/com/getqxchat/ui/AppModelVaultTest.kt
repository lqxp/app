package com.getqxchat.ui

import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.getqxchat.core.Network
import com.getqxchat.core.QxpClient
import com.getqxchat.core.VaultKey
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.BubbleStyle
import com.getqxchat.ui.core.ChatWallpaper
import com.getqxchat.ui.core.ColorRole
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.FileVault
import com.getqxchat.ui.core.KeyGuard
import com.getqxchat.ui.core.KeyGuards
import com.getqxchat.ui.core.MessageLayout
import com.getqxchat.ui.core.MotionLevel
import com.getqxchat.ui.core.Safety
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.SetAside
import com.getqxchat.ui.core.ThemeChoice
import com.getqxchat.ui.core.ThemeFile
import com.getqxchat.ui.core.TorSwitchFile
import com.getqxchat.ui.core.UiDensity
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.core.WallpaperPattern
import com.getqxchat.ui.i18n.English
import com.getqxchat.ui.screens.Tags
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.OnboardingMode
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.Problem
import com.getqxchat.ui.state.RecoveryStep
import com.getqxchat.ui.state.SafetySheet
import com.getqxchat.ui.state.Work
import com.getqxchat.ui.state.showsSecrets
import com.getqxchat.ui.theme.Contrast
import com.getqxchat.ui.theme.QxTheme
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PASSPHRASE = "a passphrase of 2026 for tests"

/**
 * The state holder's way through the vault, offline, with the real core
 * and the real file vault: first start, lock screen, wrong passphrase,
 * damaged state and the start over, and a release build's refusal of a
 * test configuration.
 */
class AppModelVaultTest {
    private val dir = Files.createTempDirectory("qxp-model-vault").toFile()
    private val config = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()
    private val scopes = mutableListOf<CoroutineScope>()
    /** What stopped a coroutine of the model: this test's own failure, never the next one's. */
    private val stopped = CopyOnWriteArrayList<Throwable>()

    @After
    fun cleanUp() {
        scopes.forEach { it.cancel() }
        // The vaults set aside or being erased are beside it.
        dir.parentFile.listFiles { f -> f.name.startsWith(dir.name) }!!.forEach { it.deleteRecursively() }
        stopped.firstOrNull()?.let { throw AssertionError("the model stopped on ${it::class.simpleName}", it) }
    }

    private fun model(
        guards: KeyGuards? = null,
        configCheck: suspend () -> Unit = {},
        theme: Appearance = Appearance(),
        signedRelease: suspend () -> Boolean = { true },
        torSwitch: TorSwitchFile? = null,
        saveUseTor: (Boolean) -> Boolean = { torSwitch?.write(it) ?: true },
        at: File = dir,
        around: (Core) -> Core = { it },
    ): AppModel<FileVault.Opened> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1) + CoroutineExceptionHandler { _, e -> stopped += e }).also { scopes += it }
        return AppModel(
            FileVault(at, guards), { around(it.openCore(config, Network.Offline)) }, scope, configCheck, theme, signedRelease = signedRelease,
            useTor = torSwitch?.read() ?: true, saveUseTor = saveUseTor,
        )
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun anUnsignedReleaseSaysSoAboveEveryScreen() = runComposeUiTest {
        var shown by mutableStateOf(model(signedRelease = { false }))
        setContent {
            val phase by shown.state.collectAsState()
            QxTheme { QxChatContent(phase, shown) }
        }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.UnsignedRelease).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(English.unsignedTitle).assertIsDisplayed()
        // A first start: the welcome page.
        onNodeWithTag(Tags.CreateAccount).assertExists()
        shown = model()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(Tags.CreateAccount).fetchSemanticsNodes().isNotEmpty() && onAllNodesWithTag(Tags.UnsignedRelease).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag(Tags.UnsignedRelease).assertDoesNotExist()
    }

    @Test
    fun appearanceIsKeptBesideTheVault() {
        val file = dir.resolve("theme")
        assertEquals(Appearance(), ThemeFile(file).read())
        val chosen = Appearance(
            ThemeChoice.Dark, accent = null, contrast = Contrast.High, motion = MotionLevel.Reduced, textScale = 130,
            seed = 0xFF7A3E9D.toInt(), overrides = mapOf(ColorRole.Primary to 0xFF123456.toInt()), amoled = true,
            wallpaper = ChatWallpaper(WallpaperPattern.Waves, dim = 30, blur = 8), bubbles = BubbleStyle(MessageLayout.Lines, 12, own = 0xFF00AA55.toInt()),
            density = UiDensity.Compact, shapeScale = 75,
        )
        ThemeFile(file).write(chosen)
        assertEquals(chosen, ThemeFile(file).read())
        assertEquals(chosen, model(theme = ThemeFile(file).read()).theme.value)
        // A file written before the other choices existed keeps its theme.
        file.writeText("Dark")
        assertEquals(Appearance(ThemeChoice.Dark), ThemeFile(file).read())
        file.writeText("Purple")
        assertEquals(Appearance(), ThemeFile(file).read())
        file.writeText("Light Blue Standard motion 3")
        assertEquals(Appearance(ThemeChoice.Light, contrast = Contrast.Standard), ThemeFile(file).read())
    }

    @Test
    fun torIsOnByDefaultAndAnExplicitOffChoiceSurvivesRestart() = runBlocking<Unit> {
        val file = TorSwitchFile(dir.resolve("tor-switch"))
        assertTrue(file.read())
        dir.resolve("tor-switch").writeText("unrecognised")
        assertTrue("an ambiguous legacy value migrates to on", file.read())
        dir.resolve("tor-switch").delete()
        val first = model(torSwitch = file)
        assertTrue(first.useTor.value)
        first.await<Phase.CreateVault>()
        first.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        first.await<Phase.Onboarding>()
        // An installation that explicitly turned Tor off keeps that choice.
        first.setTor(false)
        assertFalse(first.useTor.value)
        assertFalse(file.read())
        assertFalse(model(torSwitch = file).useTor.value)
        first.setTor(true)
        assertTrue(file.read())
        assertTrue(model(torSwitch = file).useTor.value)
        // A switch that cannot be saved does not move.
        dir.resolve("plain").writeText("")
        assertFalse(TorSwitchFile(dir.resolve("plain/tor-switch")).write(false))
        val unsaved = model(saveUseTor = { false })
        unsaved.setTor(false)
        assertTrue(unsaved.useTor.value)
    }

    private suspend inline fun <reified P : Phase> AppModel<*>.await(crossinline until: (P) -> Boolean = { true }): P =
        withTimeoutOrNull(60.seconds) { state.first { it is P && until(it) } as P }
            ?: throw AssertionError("no ${P::class.simpleName} as asked: the app shows ${state.value.let { if (it.showsSecrets()) it::class.simpleName else it }}, stopped by ${stopped.firstOrNull()}")

    private suspend fun AppModel<*>.aside(until: (List<SetAside>) -> Boolean): List<SetAside> =
        withTimeoutOrNull(10.seconds) { setAside.first { until(it.vaults) }.vaults }
            ?: throw AssertionError("the vaults set aside are ${setAside.value.vaults.size}, not as asked")

    @Test
    fun firstStartCreatesTheVaultThenTheLockScreenOpensIt() = runBlocking<Unit> {
        val first = model()
        val create = first.await<Phase.CreateVault>()
        assertEquals(UnlockMethod.Passphrase, create.method)
        first.createVault(Secret.of(PASSPHRASE), Secret.of("$PASSPHRASE!"))
        first.await<Phase.CreateVault> { it.problem == Problem.PassphrasesDiffer }
        first.createVault(Secret.of("too short"), Secret.of("too short"))
        first.await<Phase.CreateVault> { it.problem == Problem.WeakPassphrase && it.work == Work.Idle }
        val typed = Secret.of(PASSPHRASE)
        val again = Secret.of(PASSPHRASE)
        first.createVault(typed, again)
        assertEquals(OnboardingMode.SignIn, first.await<Phase.Onboarding>().mode)
        assertTrue("both passphrases are zeroed", typed.closed && again.closed)

        val second = model()
        assertEquals(UnlockMethod.Passphrase, second.await<Phase.Locked>().method)
        second.unlock(Secret.of("not the passphrase at all"))
        second.await<Phase.Locked> { it.problem == Problem.WrongPassphrase && it.work == Work.Idle }
        second.unlock(Secret.of(PASSPHRASE))
        second.await<Phase.Onboarding>()
    }

    @Test
    fun anOldScreenLockVaultWhoseKeyIsGoneLeadsToRecovery() = runBlocking<Unit> {
        val user = MemoryGuard()
        val key = VaultKey.create()
        File(dir, "slot").writeBytes(byteArrayOf(1, 3) + key.id() + user.wrap(key.exportKey()))
        val second = model(KeyGuards(MemoryGuard(), user))
        assertEquals(UnlockMethod.DeviceCredential, second.await<Phase.Locked>().method)
        user.dismissed = true
        second.unlock(null)
        second.await<Phase.Locked> { it.problem == Problem.UnlockCancelled }
        user.dismissed = false
        user.keys.clear()
        second.unlock(null)
        // The key is gone for good and there was never a passphrase: the only way on is recovery.
        second.await<Phase.StateCorrupted>()
    }

    @Test
    fun aVaultWithAPinSurvivesALostKeyAndErasesOnlyWhenAsked() = runBlocking<Unit> {
        val pinKey = MemoryPinKey()
        val finger = MemoryGuard()
        val guards = KeyGuards(MemoryGuard(), null, biometric = finger, pin = pinKey, counter = MemoryGuard())
        val first = model(guards)
        assertEquals(listOf(UnlockMethod.Biometric, UnlockMethod.Pin, UnlockMethod.Passphrase), first.await<Phase.CreateVault>().methods)
        first.selectVaultMethod(UnlockMethod.Pin)
        first.createVault(Secret.of("short"), Secret.of("short"))
        first.await<Phase.CreateVault> { it.problem == Problem.WeakPassphrase }
        first.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        first.await<Phase.CreateVault> { it.passphrase != null }
        first.createPin(Secret.of("123456"), Secret.of("123456"))
        first.await<Phase.CreateVault> { it.problem == Problem.WeakPin }
        first.createPin(Secret.of("481592"), Secret.of("481592"))
        first.await<Phase.Onboarding>()
        withTimeout(30.seconds) { first.protection.state.first { it.on.isNotEmpty() } }
        first.protection.change(UnlockMethod.Biometric)
        first.protection.confirm(Secret.of(PASSPHRASE))
        withTimeout(30.seconds) { first.protection.state.first { UnlockMethod.Biometric in it.on } }

        // A finger is added to the phone: that way is gone, the others are offered.
        finger.keys.clear()
        val second = model(guards)
        assertEquals(UnlockMethod.Biometric, second.await<Phase.Locked>().method)
        second.unlock(null)
        val left = second.await<Phase.Locked> { it.problem == Problem.MethodLost }
        assertEquals(UnlockMethod.Passphrase, left.method)
        assertEquals(listOf(UnlockMethod.Pin, UnlockMethod.Passphrase), left.methods)
        second.selectUnlockMethod(UnlockMethod.Pin)
        repeat(4) {
            second.unlock(Secret.of("481593"))
            second.await<Phase.Locked> { it.work == Work.Idle && it.problem == Problem.WrongPin }
        }
        second.unlock(Secret.of("481592"))
        second.await<Phase.Onboarding>()

        // Erasing is asked for; the fifth wrong try in a row erases, and says so.
        second.protection.setEraseAfter(5)
        withTimeout(30.seconds) { second.protection.state.first { it.eraseAfter == 5 } }
        val third = model(guards)
        third.await<Phase.Locked>()
        third.selectUnlockMethod(UnlockMethod.Pin)
        repeat(5) {
            third.await<Phase.Locked> { it.work == Work.Idle }
            third.unlock(Secret.of("481593"))
        }
        third.await<Phase.CreateVault> { it.problem == Problem.Erased }
        assertFalse(dir.resolve("slot").exists())
        assertEquals(0, pinKey.keys.size)
    }

    @Test
    fun damagedStateLeadsToRecoveryWithTheWords() = runBlocking<Unit> {
        val first = model()
        first.await<Phase.CreateVault>()
        first.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        first.await<Phase.Onboarding>()
        // A device state written through the same vault, then damaged.
        val opened = FileVault(dir, null).unlock(com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)))
        QxpClient.fromVault(config, opened.key, null, emptyList(), Network.Offline).use { client ->
            client.ensureDevice()
            opened.write(client.takeSealedChanges())
        }
        val state = File(dir, "state")
        state.writeBytes(state.readBytes().also { it[40] = (it[40].toInt() xor 1).toByte() })

        val second = model()
        second.await<Phase.Locked>()
        second.unlock(Secret.of(PASSPHRASE))
        second.await<Phase.StateCorrupted>()
        val damaged = state.readBytes()
        second.tryAgain()
        second.await<Phase.Locked>()
        second.unlock(Secret.of(PASSPHRASE))
        assertTrue(second.await<Phase.StateCorrupted> { it.work == Work.Idle }.readable)
        assertEquals(emptyList<com.getqxchat.ui.core.StoredText>(), second.readableMessages())
        second.restore()
        second.await<Phase.CreateVault>()
        assertTrue("nothing is deleted before the user asks", state.readBytes().contentEquals(damaged))
        second.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        assertEquals(OnboardingMode.Recover, second.await<Phase.Onboarding>().mode)
        val aside = dir.parentFile.listFiles { f -> f.name.startsWith("${dir.name}.aside-") }!!.single()
        assertTrue("the damaged vault is kept", File(aside, "state").readBytes().contentEquals(damaged))
        // It is listed, and opens again; the new vault is set aside in turn, never erased.
        val listed = second.aside { it.isNotEmpty() }.single()
        second.openAside(listed.id)
        second.await<Phase.Locked>()
        assertTrue(state.readBytes().contentEquals(damaged))
        assertFalse(aside.exists())
        assertEquals(1, second.setAside.value.vaults.size)
        // Recovery was for the other vault: this one starts as any does.
        state.delete()
        second.unlock(Secret.of(PASSPHRASE))
        assertEquals(OnboardingMode.SignIn, second.await<Phase.Onboarding>().mode)
    }

    @Test
    fun anErasureLeavesTheOtherAccountAndSaysHowFarItWent() = runBlocking<Unit> {
        val vault = FileVault(dir, null)
        val opened = { com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)) }
        vault.create(opened())
        vault.create(opened())
        File(dir, "state").writeBytes(byteArrayOf(9))
        // Something in it the disk refuses to delete.
        val stuck = File(dir, "media").apply { mkdir() }
        File(stuck, "x").writeText("x")
        assertTrue(stuck.setWritable(false))
        val model = model()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.StateCorrupted>()
        model.erase()
        assertFalse("its slot is gone: part of it only is left", model.await<Phase.EraseFailed>().whole)
        // The next start tries first, and tells again.
        val next = model()
        assertFalse(next.await<Phase.EraseFailed>().whole)
        dir.parentFile.listFiles { f -> f.name.startsWith("${dir.name}.erase-") }!!.single().let { File(it, "media").setWritable(true) }
        next.erase()
        next.await<Phase.CreateVault>()
        assertEquals("the older account is still there", 1, next.setAside.value.vaults.size)
        next.eraseAside(next.setAside.value.vaults.single().id)
        next.aside { it.isEmpty() }
        assertTrue(dir.parentFile.listFiles { f -> f.name.startsWith(dir.name) }!!.isEmpty())
    }

    private fun files(dir: File) = dir.walk().filter { it.isFile }.associate { it.relativeTo(dir).path to it.readBytes().toList() }

    @Test
    fun endingAnOldErasureLeavesTheAccountInPlaceAlone() = runBlocking<Unit> {
        val vault = FileVault(dir, null)
        vault.create(com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)))
        File(dir, "state").writeBytes(byteArrayOf(9))
        val before = files(dir)
        // An older account was being erased; the disk refuses to delete the rest of it.
        val stuck = File(dir.parentFile, "${dir.name}.erase-1/media").apply { mkdirs() }
        File(stuck, "x").writeText("x")
        assertTrue(stuck.setWritable(false))
        val model = model()
        assertFalse(model.await<Phase.EraseFailed>().whole)
        repeat(2) {
            model.erase()
            assertFalse(model.await<Phase.EraseFailed> { it.work == Work.Idle }.whole)
            assertEquals("the account in place", before, files(dir))
        }
        stuck.setWritable(true)
        model.erase()
        model.await<Phase.Locked>()
        assertEquals("the account in place", before, files(dir))
        assertFalse(stuck.parentFile.exists())
    }

    /** `signedIn` is false once a server answered that the session is over: the messages and keys are still here. */
    @Test
    fun openingAnOlderAccountNeverErasesTheOneInPlace() = runBlocking<Unit> {
        val vault = FileVault(dir, null)
        val unlock = { com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)) }
        vault.create(unlock())
        val opened = vault.create(unlock())
        QxpClient.fromVault(config, opened.key, null, emptyList(), Network.Offline).use { client ->
            client.ensureDevice()
            opened.write(client.takeSealedChanges())
        }
        val slot = File(dir, "slot").readBytes().toList()
        val model = model()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        model.openAside(model.setAside.value.vaults.single().id)
        model.await<Phase.Locked>()
        val left = dir.parentFile.listFiles { f -> f.name.startsWith("${dir.name}.aside-") }!!.singleOrNull()
            ?: throw AssertionError("the account that was in place is gone")
        assertEquals(slot, File(left, "slot").readBytes().toList())
        assertTrue(File(left, "state").exists())
        assertEquals(listOf(left.name), model.setAside.value.vaults.map { it.id })
    }

    @Test
    fun aSecondPressOpensNothingElse() = runBlocking<Unit> {
        val vault = FileVault(dir, null)
        val slots = List(3) {
            vault.create(com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)))
            File(dir, "slot").readBytes().toList()
        }
        val model = model()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        val (newer, oldest) = model.setAside.value.vaults.map { it.id }
        model.openAside(newer)
        model.openAside(oldest)
        model.await<Phase.Locked>()
        // Whatever the second press started has ended once a third account action answers.
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        assertEquals("the one asked for first", slots[1], File(dir, "slot").readBytes().toList())
        assertEquals("none is lost", 2, vault.setAside().size)
    }

    /**
     * The real core of a signed-in account, whose server answers a deletion
     * when the test says so. As in the core's own queue, a save asked
     * meanwhile waits behind it, unless the disk refuses an earlier one again.
     */
    private class Deleting(core: Core, private val answer: CompletableDeferred<Unit>, private val asked: CompletableDeferred<Unit>, private val open: MutableSet<Core>, private val full: () -> Boolean) : Core by core {
        private val real = core
        init {
            open += core
        }
        override fun close() {
            real.close()
            open -= real
        }
        private var busy = false
        override suspend fun signedIn() = true
        override suspend fun recoveryRequired() = false
        override suspend fun deleteAccount(password: Secret) {
            busy = true
            asked.complete(Unit)
            answer.await()
        }
        override suspend fun persist() = when {
            full() -> throw VaultFailure.WriteFailed
            busy -> answer.await()
            else -> real.persist()
        }
    }

    /** One verified contact, with the core's rule for a check that fails. */
    private class Trusting(core: Core) : Core by core {
        private var bob = Contact(ContactId("b"), "Bob", verified = true)
        override suspend fun signedIn() = true
        override suspend fun recoveryRequired() = false
        override suspend fun contacts() = listOf(bob)
        override suspend fun safety(contact: ContactId) = Safety("k", "1".repeat(60), emptyList(), "QXSN:k")
        override suspend fun checkFailed(contact: ContactId, key: String) {
            if (key == "k") bob = bob.copy(verified = false, keyChanged = true)
        }
        override suspend fun verifyQr(contact: ContactId, scanned: String) = (scanned == "QXSN:k").also {
            bob = bob.copy(verified = it, keyChanged = !it)
        }
    }

    /** Nobody yet; counts the links made. */
    private class Alone(core: Core) : Core by core {
        var links = 0
        private var bob: Contact? = null
        override suspend fun signedIn() = true
        override suspend fun recoveryRequired() = false
        override suspend fun contacts() = listOfNotNull(bob)
        override suspend fun messages(contact: ContactId) = emptyList<com.getqxchat.ui.core.Message>()
        override suspend fun createInvite() = "https://qxchat.example/#/join?invite=${++links}"
        override suspend fun acceptInvite(link: String): ContactId {
            if ("invite=" !in link) throw CoreFailure.Invalid
            return Contact(ContactId("b"), "Bob", verified = false).also { bob = it }.id
        }
    }

    @Test
    fun theEmptyListKeepsOneLinkAndAFriendsLinkOpensTheirChat() = runBlocking {
        FileVault(dir, null).create(unlock())
        var alone: Alone? = null
        val model = model(around = { core -> Alone(core).also { alone = it } })
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Chats>()
        val first = model.pileActions.link()
        assertEquals(first, model.pileActions.link())
        assertEquals(1, alone!!.links)
        assertEquals(CoreFailure.Invalid, runCatching { model.pileActions.useLink("https://example.org") }.exceptionOrNull())
        assertEquals(emptyList<Contact>(), (model.state.value as Phase.Chats).contacts)
        model.pileActions.useLink("https://qxchat.example/#/join?invite=x")
        requireNotNull(withTimeoutOrNull(10.seconds) { model.state.first { it is Phase.Chats && it.open?.contact?.id == ContactId("b") } }) { "the chat opens" }
        assertEquals(listOf("Bob"), (model.state.value as Phase.Chats).contacts.map { it.displayName })
        // With a friend the page is opened again and again (U8): it keeps its link from one read to the next.
        model.readAgain()
        val second = model.pileActions.link()
        model.readAgain()
        assertEquals(second, model.pileActions.link())
    }

    /** What a sync that brought something does. */
    private suspend fun AppModel<*>.readAgain() {
        val read = AppModel::class.java.declaredMethods.single { it.name == "refresh" }.apply { isAccessible = true }
        suspendCoroutineUninterceptedOrReturn<Unit> { read.invoke(this, null, it) }
    }

    /** Signed in, with settings to show. */
    private class WithSettings(core: Core) : Core by Alone(core) {
        override suspend fun loginName() = "alice"
        override suspend fun fingerprint() = "221543766162011716104842590948"
        override suspend fun configSeq() = 1L
        override suspend fun backupEnabled() = false
        override suspend fun linkedDevices() = emptyList<com.getqxchat.ui.core.LinkedDevice>()
        override suspend fun settings() = com.getqxchat.ui.core.AccountSettings(
            com.getqxchat.ui.core.PrivacyProfile.Standard, typing = true, readReceipts = false, com.getqxchat.ui.core.ExpiryTimer.Off,
            com.getqxchat.ui.core.AutoDownload.WifiOnly, com.getqxchat.ui.core.NotifyContent.NewMessageOnly, com.getqxchat.ui.core.VoiceBitrate.Kbps16,
        )
        override suspend fun deviceSettings() = com.getqxchat.ui.core.DeviceSettings(notificationsEnabled = false, mediaCacheMb = 500)
    }

    /** Found on the emulator: from the settings no place of the bar opened. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theBarLeavesTheSettingsAndComesBack() {
        val model = runBlocking { FileVault(dir, null).create(unlock()); model(around = ::WithSettings) }
        runBlocking {
            model.await<Phase.Locked>()
            model.unlock(Secret.of(PASSPHRASE))
            model.await<Phase.Chats>()
        }
        fun settings() = (model.state.value as Phase.Chats).settings
        runDesktopComposeUiTest(390, 844) {
            setContent {
                val phase by model.state.collectAsState()
                QxTheme { QxChatContent(phase, model) }
            }
            fun go(place: com.getqxchat.ui.screens.Destination, inSettings: Boolean) {
                onNodeWithTag(Tags.nav(place)).performClick()
                waitUntil("$place", 10_000) { (settings() != null) == inSettings }
                waitForIdle()
                onNodeWithTag(Tags.nav(place)).assertIsSelected()
            }
            repeat(2) {
                go(com.getqxchat.ui.screens.Destination.Settings, true)
                go(com.getqxchat.ui.screens.Destination.Chats, false)
                go(com.getqxchat.ui.screens.Destination.Settings, true)
                go(com.getqxchat.ui.screens.Destination.Calls, false)
            }
        }
    }

    @Test
    fun aFailedCheckShowsAtOnceAndAClosedOneChangesNothing() = runBlocking {
        FileVault(dir, null).create(unlock())
        val model = model(around = ::Trusting)
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Chats>()
        suspend fun until(what: String, met: (Phase.Chats) -> Boolean) =
            requireNotNull(withTimeoutOrNull(10.seconds) { model.state.first { it is Phase.Chats && met(it) } }) { what }
        fun failed(s: Phase.Chats) = s.safety?.mismatch == true && s.contacts.single().run { keyChanged && !verified }
        suspend fun compare() {
            model.showSafetyNumber(ContactId("b"))
            until("shown") { it.safety != null }
        }
        until("listed") { it.contacts.singleOrNull()?.verified == true }
        compare()
        model.closeSafetyNumber()
        assertTrue((model.state.value as Phase.Chats).contacts.single().verified)
        compare()
        model.markNoMatch()
        until("said not to match", ::failed)
        model.verifyScanned("QXSN:k")
        until("checked again") { it.safety == null && it.contacts.single().verified }
        compare()
        model.verifyScanned("QXSN:other")
        until("another code", ::failed)
        Unit
    }

    private val answer = CompletableDeferred<Unit>()
    private val asked = CompletableDeferred<Unit>()
    @Volatile private var full = false
    private val openCores = java.util.concurrent.ConcurrentHashMap.newKeySet<Core>()

    private fun unlock() = Unlock.WithPassphrase(Secret.of(PASSPHRASE))

    /** An older account set aside, whose slot is returned, and one in place, open. */
    private suspend fun twoAccounts(guards: KeyGuards? = null): Pair<AppModel<FileVault.Opened>, List<Byte>> {
        val vault = FileVault(dir, guards)
        vault.create(unlock())
        val older = File(dir, "slot").readBytes().toList()
        vault.create(unlock())
        val model = model(guards, around = { Deleting(it, answer, asked, openCores) { full } })
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Chats>()
        return model to older
    }

    /** The slots of the vaults not being erased. */
    private fun slots() = dir.parentFile.listFiles { f -> f.name.startsWith(dir.name) && ".erase-" !in f.name }!!.mapNotNull { f -> File(f, "slot").takeIf { it.exists() }?.readBytes()?.toList() }

    /** Gives an account brought back time to take the place; it must not. */
    private suspend fun AppModel<*>.mayLock() = withTimeoutOrNull(2.seconds) { state.first { it is Phase.Locked } }

    @Test
    fun aDeletionUnderWayErasesItsOwnAccountOnly() = runBlocking<Unit> {
        val (model, older) = twoAccounts()
        model.openDeleteAccount()
        model.deleteAccount(Secret.of("the password"))
        asked.await()
        full = true
        model.closeDeleteAccount()
        model.openAside(model.setAside.value.vaults.single().id)
        model.mayLock()
        answer.complete(Unit)
        model.await<Phase> { slots().size == 1 }
        assertEquals("the older account is there, the deleted one is not", listOf(older), slots())
    }

    @Test
    fun aDeletionThatCannotEndHereNeverTurnsToTheOlderAccount() = runBlocking<Unit> {
        val forgetting = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        val memory = MemoryGuard()
        val device = object : KeyGuard by memory {
            override fun forVault(vault: String) = this
            override suspend fun forget(wrapped: ByteArray) {
                forgetting.complete(Unit)
                go.await()
            }
        }
        val (model, older) = twoAccounts(KeyGuards(device, null))
        val stuck = File(dir, "media").apply { mkdirs() }
        File(stuck, "x").writeText("x")
        assertTrue(stuck.setWritable(false))
        model.deleteAccount(Secret.of("the password"))
        asked.await()
        model.openAside(model.setAside.value.vaults.single().id)
        answer.complete(Unit)
        // The deleted account has left its place, and its erasure is not over.
        forgetting.await()
        model.mayLock()
        go.complete(Unit)
        model.await<Phase.EraseFailed>()
        model.erase()
        model.await<Phase.EraseFailed> { it.work == Work.Idle }
        dir.parentFile.listFiles { f -> f.name.startsWith("${dir.name}.erase-") }!!.forEach { File(it, "media").setWritable(true) }
        assertEquals("the older account", listOf(older), slots())
    }

    /** Locked while the server is asked, then replaced: the account made since is not the one to delete. */
    @Test
    fun aDeletionThatOutlivesItsScreenSparesTheNewAccount() = runBlocking<Unit> {
        val (model, older) = twoAccounts()
        val deleted = File(dir, "slot").readBytes().toList()
        model.deleteAccount(Secret.of("the password"))
        asked.await()
        full = true
        model.lock()
        model.await<Phase.Locked>()
        full = false
        File(dir, "state").writeBytes(byteArrayOf(9))
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.StateCorrupted>()
        model.restore()
        model.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        val made = File(dir, "slot").readBytes().toList()
        answer.complete(Unit)
        model.await<Phase> { slots().size == 2 }
        assertEquals(setOf(older, made), slots().toSet())
        assertFalse(deleted in slots())
    }

    /** B is refused and left for A, which does not unlock: the erasure confirmed there is A's. */
    @Test
    fun anErasureIsAboutTheAccountOnTheScreen() = runBlocking<Unit> {
        val vault = FileVault(dir, null)
        vault.create(unlock())
        vault.create(unlock())
        val refused = File(dir, "slot").readBytes().toList()
        File(dir, "state").writeBytes(byteArrayOf(9))
        val model = model()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.StateCorrupted> { it.readable }
        model.restore()
        val older = model.setAside.value.vaults.single().id
        File(dir.parentFile, "$older/slot").let { slot -> slot.writeBytes(slot.readBytes().also { it[50] = 0 }) }
        model.openAside(older)
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.StateCorrupted> { !it.readable }
        model.erase()
        model.await<Phase> { it !is Phase.StateCorrupted }
        assertEquals("the account that was left is there, the one on the screen is not", listOf(refused), slots())
        val left = File(dir.parentFile, model.setAside.value.vaults.single().id)
        assertEquals(listOf<Byte>(9), File(left, "state").readBytes().toList())
    }

    @Test
    fun aLogOutWhoseSlotIsGoneOrChangedSaysSo() = runBlocking<Unit> {
        val (model, older) = twoAccounts()
        val slot = File(dir, "slot")
        val bytes = slot.readBytes()
        assertTrue(slot.delete())
        model.logOut()
        assertTrue("its data is still there", model.await<Phase.EraseFailed>().whole)
        slot.writeBytes(bytes.copyOf().also { it[5] = (it[5].toInt() xor 1).toByte() })
        model.erase()
        assertTrue(model.await<Phase.EraseFailed> { it.work == Work.Idle }.whole)
        slot.writeBytes(bytes)
        model.erase()
        model.await<Phase.CreateVault>()
        assertEquals(listOf(older), slots())
        assertFalse(dir.exists())
    }

    @Test
    fun aLogOutMayEraseTheOlderAccountsToo() = runBlocking<Unit> {
        val (model, _) = twoAccounts()
        model.logOut(eraseOlder = true)
        model.await<Phase.CreateVault>()
        assertEquals(emptyList<String>(), slots())
        assertEquals(emptyList<Any>(), model.setAside.value.vaults)
    }

    /** An account made while the files of a deleted one go: the lock screen that follows has nothing open behind it. */
    @Test
    fun noAccountStaysOpenBehindTheLockScreen() = runBlocking<Unit> {
        val forgetting = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        val memory = MemoryGuard()
        val device = object : KeyGuard by memory {
            override fun forVault(vault: String) = this
            override suspend fun forget(wrapped: ByteArray) {
                forgetting.complete(Unit)
                go.await()
            }
        }
        val (model, _) = twoAccounts(KeyGuards(device, null))
        model.deleteAccount(Secret.of("the password"))
        asked.await()
        full = true
        model.lock()
        model.await<Phase.Locked>()
        full = false
        File(dir, "state").writeBytes(byteArrayOf(9))
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.StateCorrupted>()
        model.restore()
        answer.complete(Unit)
        forgetting.await()
        model.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        assertEquals(1, openCores.size)
        go.complete(Unit)
        model.await<Phase.Locked>()
        assertEquals(0, openCores.size)
    }

    /** Welcome, then the vault, then what was chosen: nothing is typed before there is a vault to keep it. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aFirstStartWelcomesThenMakesTheVaultThenGoesOn() {
        for ((way, page) in listOf(Tags.CreateAccount to Tags.Invitation, Tags.HaveAccount to Tags.Login)) runDesktopComposeUiTest(390, 844) {
            val at = File(dir, "first-$page").apply { mkdirs() }
            val model = model(at = at)
            fun shows(tag: String) = waitUntil(timeoutMillis = 30_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            setContent {
                val phase by model.state.collectAsState()
                QxTheme { QxChatContent(phase, model) }
            }
            shows(Tags.CreateAccount)
            onNodeWithTag(Tags.Passphrase).assertDoesNotExist()
            onNodeWithTag(way).performClick()
            shows(Tags.Passphrase)
            // System back.
            model.begin(null)
            shows(way)
            onNodeWithTag(way).performClick()
            shows(Tags.Passphrase)
            assertFalse(File(at, "slot").exists())
            onNodeWithTag(Tags.Passphrase).performTextInput(PASSPHRASE)
            onNodeWithTag(Tags.PassphraseAgain).performTextInput(PASSPHRASE)
            onNodeWithTag(Tags.Submit).performClick()
            shows(page)
            assertTrue(File(at, "slot").exists())
        }
    }

    private class Named(core: Core, private val name: String) : Core by core {
        override suspend fun signedIn() = true
        override suspend fun recoveryRequired() = false
        override suspend fun displayName() = name
        override suspend fun loginName() = name.lowercase()
    }

    /** The lock seen by whoever holds the phone: neither whose it is, nor how long the PIN is. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theLockOfTwoAccountsIsTheSamePicture() {
        fun pictures(name: String, pin: String): List<IntArray> {
            val guards = KeyGuards(MemoryGuard(), null, pin = MemoryPinKey(), counter = MemoryGuard())
            val model = model(guards, at = File(dir, "account-${pin.length}")) { Named(it, name) }
            runBlocking {
                model.await<Phase.CreateVault>()
                model.selectVaultMethod(UnlockMethod.Pin)
                model.createVault(Secret.of("$PASSPHRASE $name"), Secret.of("$PASSPHRASE $name"))
                model.await<Phase.CreateVault> { it.passphrase != null }
                model.createPin(Secret.of(pin), Secret.of(pin))
                assertEquals(name, model.await<Phase.Chats>().me)
                model.lock()
                assertEquals(UnlockMethod.Pin, model.await<Phase.Locked>().method)
            }
            val seen = mutableListOf<IntArray>()
            fun look(typed: String = "") = runDesktopComposeUiTest(390, 844) {
                setContent {
                    val phase by model.state.collectAsState()
                    QxTheme { QxChatContent(phase, model) }
                }
                for (digit in typed) onNodeWithTag(Tags.pinKey(digit - '0')).performClick()
                mainClock.advanceTimeBy(5_000)
                val picture = onRoot().captureToImage()
                seen += IntArray(picture.width * picture.height).also { picture.readPixels(it) }
            }
            look()
            // The same digits typed: nothing says that one of the two is whole.
            look("481592")
            model.unlock(Secret.of("135790"))
            runBlocking { model.await<Phase.Locked> { it.work == Work.Idle && it.problem == Problem.WrongPin } }
            look()
            model.selectUnlockMethod(UnlockMethod.Passphrase)
            look()
            return seen
        }
        val one = pictures("Ana", "481592")
        val other = pictures("Maksymilian Długi", "30481592764")
        for (i in one.indices) assertTrue("picture $i", one[i].contentEquals(other[i]))
        assertEquals("four different pictures", 4, one.map { it.contentHashCode() }.toSet().size)
    }

    @Test
    fun aLogOutThatCannotTellItsVaultSaysSo() = runBlocking<Unit> {
        val (model, _) = twoAccounts()
        val both = slots().toSet()
        val slot = File(dir, "slot")
        assertTrue(slot.setReadable(false))
        model.logOut()
        assertTrue("nothing is erased yet", model.await<Phase.EraseFailed>().whole)
        assertTrue(slot.setReadable(true))
        assertEquals(both, slots().toSet())
        model.erase()
        model.await<Phase.CreateVault>()
        assertEquals(1, slots().size)
    }

    @Test
    fun anAccountThatCannotBeSavedIsNotLeft() = runBlocking<Unit> {
        val (model, older) = twoAccounts()
        full = true
        val id = model.setAside.value.vaults.single().id
        model.openAside(id)
        assertEquals(Problem.SaveFailed, withTimeoutOrNull(10.seconds) { model.setAside.first { it.problem != null || it.vaults.single().id != id } }?.problem)
        assertTrue("still open", model.state.value is Phase.Chats)
        assertFalse(File(dir, "slot").readBytes().toList() == older)
        // Once there is room again.
        full = false
        model.openAside(id)
        model.await<Phase.Locked>()
        assertEquals(older, File(dir, "slot").readBytes().toList())
        assertEquals(null, model.setAside.value.problem)
    }

    @Test
    fun aDeadPassphraseAsksForANewOneOnceOpenWithThePin() = runBlocking<Unit> {
        val device = MemoryGuard()
        val guards = KeyGuards(device, null, pin = MemoryPinKey(), counter = MemoryGuard())
        val first = model(guards)
        first.await<Phase.CreateVault>()
        first.selectVaultMethod(UnlockMethod.Pin)
        first.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        first.await<Phase.CreateVault> { it.passphrase != null }
        first.createPin(Secret.of("481592"), Secret.of("481592"))
        first.await<Phase.Onboarding>()
        device.keys.clear()

        val second = model(guards)
        second.await<Phase.Locked>()
        second.selectUnlockMethod(UnlockMethod.Pin)
        second.unlock(Secret.of("481592"))
        second.await<Phase.Onboarding>()
        withTimeout(30.seconds) { second.protection.state.first { it.ask?.lost == true } }
        second.protection.choose(Secret.of("a new passphrase of 2027"), Secret.of("a new passphrase of 2027"))
        second.protection.confirm(Secret.of("481592"))
        withTimeout(30.seconds) { second.protection.state.first { it.ask == null } }

        val third = model(guards)
        third.await<Phase.Locked>()
        third.selectUnlockMethod(UnlockMethod.Passphrase)
        third.unlock(Secret.of("a new passphrase of 2027"))
        third.await<Phase.Onboarding>()
    }

    @Test
    fun aKeyNotGivenBackIsAskedForAgainFirst() = runBlocking<Unit> {
        // A vault from before this change, which only the screen lock opens.
        val user = MemoryGuard()
        val vaultKey = VaultKey.create()
        File(dir, "slot").writeBytes(byteArrayOf(1, 3) + vaultKey.id() + user.wrap(vaultKey.exportKey()))
        val model = model(KeyGuards(MemoryGuard(), user))
        model.await<Phase.Locked>()
        model.unlock(null)
        model.await<Phase.Onboarding>()
        model.lock()
        model.await<Phase.Locked>()
        val keys = user.keys.toMap()
        user.keys.clear()
        model.unlock(null)
        assertFalse(model.await<Phase.StateCorrupted> { it.keyMissing }.retried)
        model.tryAgain()
        model.await<Phase.Locked>()
        model.unlock(null)
        assertTrue(model.await<Phase.StateCorrupted> { it.keyMissing }.retried)
        // It was passing trouble.
        user.keys += keys
        model.tryAgain()
        model.await<Phase.Locked>()
        model.unlock(null)
        model.await<Phase.Onboarding>()
    }

    /** The same of a vault made today: alone, the passphrase is asked for again first; beside a PIN, it stays on the lock screen. */
    @Test
    fun aPassphraseKeyNotGivenBackIsAskedForAgainFirst() = runBlocking<Unit> {
        val device = MemoryGuard()
        val model = model(KeyGuards(device, null, pin = MemoryPinKey(), counter = MemoryGuard()))
        model.await<Phase.CreateVault>()
        model.selectVaultMethod(UnlockMethod.Passphrase)
        model.createVault(Secret.of(PASSPHRASE), Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        model.lock()
        model.await<Phase.Locked>()
        device.silent = true
        model.unlock(Secret.of(PASSPHRASE))
        assertFalse(model.await<Phase.StateCorrupted> { it.keyMissing }.retried)
        model.tryAgain()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        assertTrue(model.await<Phase.StateCorrupted> { it.keyMissing }.retried)
        // It was passing trouble.
        device.silent = false
        model.tryAgain()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()

        model.protection.change(UnlockMethod.Pin)
        model.protection.choose(Secret.of("481592"), Secret.of("481592"))
        model.protection.confirm(Secret.of(PASSPHRASE))
        withTimeout(30.seconds) { model.protection.state.first { UnlockMethod.Pin in it.on } }
        model.lock()
        model.await<Phase.Locked>()
        model.selectUnlockMethod(UnlockMethod.Passphrase)
        device.silent = true
        repeat(2) {
            model.unlock(Secret.of(PASSPHRASE))
            val still = model.await<Phase.Locked> { it.work == Work.Idle && it.problem == Problem.KeyNotGiven }
            assertEquals(UnlockMethod.Passphrase to listOf(UnlockMethod.Pin, UnlockMethod.Passphrase), still.method to still.methods)
        }
        device.silent = false
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
    }

    @Test
    fun anErasureThatDoesNotEndIsNotShownAsALock() = runBlocking<Unit> {
        val vault = FileVault(dir, null)
        vault.create(unlock())
        vault.setEraseAfter(3)
        File(dir, "media").apply { mkdir(); File(this, "x").writeBytes(byteArrayOf(1)); assertTrue(setWritable(false)) }
        val model = model()
        repeat(3) {
            model.await<Phase.Locked> { it.work == Work.Idle }
            model.unlock(Secret.of("not the passphrase at all"))
            if (it < 2) assertEquals(2 - it, model.await<Phase.Locked> { p -> p.problem == Problem.WrongPassphrase }.triesLeft)
        }
        assertFalse(model.await<Phase.EraseFailed>().whole)
        dir.parentFile.listFiles { f -> f.name.startsWith(dir.name) }!!.forEach { d -> d.walk().filter { it.isDirectory }.forEach { it.setWritable(true) } }
        // The next start ends it.
        model().await<Phase.CreateVault>()
        assertEquals(emptyList<String>(), dir.parentFile.list { _, name -> name.startsWith(dir.name) }!!.toList())
    }

    /** A right passphrase whose try could not be counted opens, and the settings say it. */
    @Test
    fun aTryThatCouldNotBeCountedIsTold() = runBlocking<Unit> {
        FileVault(dir, null).run { create(unlock()); setEraseAfter(5) }
        File(dir, "tries.tmp/x").mkdirs()
        val model = model()
        model.await<Phase.Locked>()
        model.unlock(Secret.of("not the passphrase at all"))
        model.await<Phase.Locked> { it.problem == Problem.NotCounted }
        model.unlock(Secret.of(PASSPHRASE))
        model.await<Phase.Onboarding>()
        withTimeout(30.seconds) { model.protection.state.first { it.problem == Problem.CountStuck } }
    }

    @Test
    fun aDiskThatDoesNotReadIsTriedAgain() = runBlocking<Unit> {
        FileVault(dir, null).create(com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)))
        val slot = File(dir, "slot")
        assertTrue(slot.setReadable(false))
        val model = model()
        assertEquals(CoreFailure.Storage, model.await<Phase.Unavailable>().failure)
        assertTrue(slot.setReadable(true))
        model.startAgain()
        model.await<Phase.Locked>()
    }

    @Test
    fun aNewerStateStaysUntilTheUserErasesIt() = runBlocking<Unit> {
        val opened = FileVault(dir, null).create(com.getqxchat.ui.core.Unlock.WithPassphrase(Secret.of(PASSPHRASE)))
        QxpClient.fromVault(config, opened.key, null, emptyList(), Network.Offline).use { client ->
            client.ensureDevice()
            opened.write(client.takeSealedChanges())
        }
        val state = File(dir, "state")
        state.writeBytes(state.readBytes().also { it[0] = 2 })
        val model = model()
        model.await<Phase.Locked>()
        model.unlock(Secret.of(PASSPHRASE))
        assertTrue(model.await<Phase.StateCorrupted>().newer)
        assertTrue(state.exists())
        model.erase()
        model.await<Phase.CreateVault>()
        assertFalse(state.exists())
    }

    @Test
    fun releaseCheckStopsBeforeTheVault() = runBlocking<Unit> {
        val refused = model(configCheck = { throw CoreFailure.NotProduction })
        assertEquals(CoreFailure.NotProduction, refused.await<Phase.Unavailable>().failure)
        assertFalse(dir.resolve("slot").exists())
    }

    @Test
    fun screensWithSecretsAreMarked() {
        val words = Secret.words("abandon ability")
        val secret = listOf(
            Phase.Onboarding(OnboardingMode.SignIn, Work.Idle, null),
            Phase.RecoverySetup(words, listOf(0), RecoveryStep.Write, Work.Idle, null),
            Phase.CreateVault(listOf(UnlockMethod.Passphrase), UnlockMethod.Passphrase, Work.Idle, null),
            Phase.Locked(UnlockMethod.Passphrase, Work.Idle, null),
            chats(safety = SafetySheet(ContactId("b"), "Bob", "0".repeat(60))),
        )
        val plain = listOf(Phase.Starting, Phase.Unavailable(CoreFailure.NotProduction), Phase.StateCorrupted(Work.Idle), chats(safety = null))
        assertTrue(secret.all { it.showsSecrets() })
        assertTrue(plain.none { it.showsSecrets() })
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun windowStaysSecureWhileTheWordsFadeOut() = runComposeUiTest {
        val model = model()
        var phase by mutableStateOf<Phase>(Phase.RecoverySetup(Secret.words("abandon ability"), listOf(0), RecoveryStep.Write, Work.Idle, null))
        val secure = mutableListOf<Boolean>()
        setContent { QxTheme { QxChatWindow(phase, model) { secure += it } } }
        waitForIdle()
        assertEquals(true, secure.last())
        mainClock.autoAdvance = false
        phase = chats(safety = null)
        mainClock.advanceTimeByFrame()
        onNodeWithTag("${Tags.RecoveryWord}-0").assertExists()
        assertEquals("the words are still drawn", true, secure.last())
        mainClock.advanceTimeBy(5_000)
        onNodeWithTag("${Tags.RecoveryWord}-0").assertDoesNotExist()
        assertEquals(false, secure.last())
    }

    private fun chats(safety: SafetySheet?) =
        Phase.Chats("Alice", emptyList(), com.getqxchat.ui.state.Connection.Online, false, emptyList(), null, null, safety, null)
}
