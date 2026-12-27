package com.getqxchat.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.getqxchat.ui.theme.Picture
import org.jetbrains.compose.resources.decodeToImageBitmap
import com.getqxchat.ui.screens.forward.ForwardSheet
import com.getqxchat.ui.screens.markdown.parseMarkdown
import com.getqxchat.ui.screens.markdown.usesMarkdown
import com.getqxchat.ui.core.BannerHeightPx
import com.getqxchat.ui.core.BannerWidthPx
import com.getqxchat.ui.core.SquareImagePx
import com.getqxchat.ui.core.encodeProfileImage
import com.getqxchat.ui.core.invitationIn
import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.AppValues
import com.getqxchat.ui.core.ChatFlags
import com.getqxchat.ui.core.VoiceBitrate
import com.getqxchat.ui.core.CallEvent
import com.getqxchat.ui.core.SelfView
import com.getqxchat.ui.core.CallPhase
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageKind
import com.getqxchat.ui.core.SharedKind
import com.getqxchat.ui.core.Notification
import com.getqxchat.ui.core.ChannelHealth
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.StoreRepairs
import com.getqxchat.ui.core.StoredText
import com.getqxchat.ui.core.Appearance
import com.getqxchat.ui.core.ChatTheme
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.Vault
import com.getqxchat.ui.core.VaultFailure
import com.getqxchat.ui.core.pinAcceptable
import com.getqxchat.ui.core.VaultId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** Feed silence one sync waits for; user calls queue behind it in the core. */
private const val SYNC_IDLE_MS = 300L

/** How long a screen may go unread again while the core reports no change. */
private const val REST_MS = 2_000L
private const val RETRY_MIN_MS = 1_000L
private const val RETRY_MAX_MS = 30_000L
/** How long the server keeps an invitation. */
private const val INVITE_LIFE_MS = 168 * 3_600_000L
/** Longest wait at lock for what is still being sent, read or deleted. */
private const val LOCK_WAIT_MS = 2_000L
/** How often the proof-of-work progress is read while registering. */
private const val POW_POLL_MS = 100L
/** Most alarms kept for display; older ones are dropped first. */
private const val MAX_ALARMS = 32
private const val MAX_LOCAL_NAME = 64

/** A typed name as the core takes it: trimmed, at most 64 bytes, null when blank. */
internal fun nickname(typed: String): String? {
    var name = typed.trim().take(MAX_LOCAL_NAME)
    while (name.encodeToByteArray().size > MAX_LOCAL_NAME) name = name.dropLast(1).trimEnd()
    return name.ifEmpty { null }
}
private const val MAX_NOTE = 2_000
/** Posts of the public channel shown: the newest page the core gives. */
private const val CHANNEL_POSTS = 200
/** App-values row of the call transport (a device choice the core has no field for). */
private const val TRANSPORT_ROW = "call.transport"

/** Set once a way for calls was chosen, on the page before a call or in the settings: that page is not shown again. */
private const val ROUTE_CHOSEN_ROW = "call.chosen"

/** A group call's waiting room, as its host last set it: the core fixes it when a call starts. */
private const val WAITING_ROW = "call.waiting"
/** Settings-tree row of the Tor switch; its value lives in a device file, never in the vault. */
private const val TOR_ROW = "NW02"
private const val GROUP_LINK_DAYS = 7
/** The core issues it to accounts a week old; it is never in the login's badge list. */
private const val SENIORITY_BADGE = "seniority"
private const val PAIR_POLL_MS = 1_000L
private const val PAIR_TIMEOUT_MS = 600_000L
/** Call connection silence one call sync waits for. */
private const val CALL_IDLE_MS = 200L

/**
 * The members named in a group text: "@everyone" (or "@all") mentions them
 * all, "@Name" a member of that name. Our own name is never a mention.
 */
internal fun mentionsIn(text: String, members: List<com.getqxchat.ui.core.GroupMember>): Pair<List<MemberId>, Boolean> {
    val words = Regex("@([\\p{L}\\p{N}_.-]+)").findAll(text).map { it.groupValues[1].lowercase() }.toSet()
    val everyone = "everyone" in words || "all" in words
    val named = members.filter { !it.me && it.name?.lowercase()?.replace(' ', '_') in words }.map { it.id }
    return named to everyone
}

/** Adds group author names to Saved entries, whether or not their chat is open. */
internal fun savedWithAuthors(messages: List<Message>, members: Map<ContactId, List<GroupMember>>): List<Message> = messages.map { message ->
    val name = message.chat?.let { chat -> members[chat]?.firstOrNull { it.id == message.sender }?.name }
    message.copy(senderName = name)
}

private val CallTransport.row: Int get() = when (this) {
    CallTransport.Direct -> 0
    CallTransport.Tor -> 1
}

/**
 * State holder of the whole app. Runs [configCheck] (release builds refuse
 * a test configuration there), then creates or unlocks the [vault], opens
 * the core from it with [openCore], and closes the core when cleared.
 * [scope] is the view model scope: on Android the activity's dispatcher,
 * a test scope in JVM tests. [theme] is this device's choice as last saved,
 * [saveTheme] keeps a new one. [signedRelease] tells whether this copy is a
 * signed, published release; when it is not, [unsignedRelease] turns true
 * and every screen says so.
 */
class AppModel<O>(
    private val vault: Vault<O>,
    private val openCore: suspend (O) -> Core,
    scope: CoroutineScope,
    private val configCheck: suspend () -> Unit = {},
    theme: Appearance = Appearance(),
    private val saveTheme: (Appearance) -> Unit = {},
    signedRelease: suspend () -> Boolean = { true },
    private val profiles: ProfileSource = ProfileSource.FromContacts,
    wallpaper: ByteArray? = null,
    private val saveWallpaper: (ByteArray) -> Boolean = { false },
    /** Shows a system notification; the core already left out what the chat's setting hides. */
    private val notify: (Notification) -> Unit = {},
    /** How this device names itself to the account's other devices. */
    private val deviceName: String = "QxChat",
    /** This device's Tor switch as last saved; the core was opened with it. */
    useTor: Boolean = true,
    /** Keeps a new Tor switch on the device; false when it could not. */
    private val saveUseTor: (Boolean) -> Boolean = { true },
    /** Opens the platform's microphone and speaker for a call; null when there are none (no call sound then). */
    private val openCallAudio: (suspend () -> com.getqxchat.ui.core.CallAudioDevice?)? = null,
    /** Asks for the microphone before a call is placed or answered; false when the system refuses it. */
    private val askCallMic: suspend () -> Boolean = { true },
) : ViewModel(scope) {
    private lateinit var core: Core
    // read once per run; another account opened in the same run shows the first one's
    // recents until restart. Reset on account switch if multi-account lands in the app.
    /** The emoji picker's recents and skin tone; the core keeps them in its sealed state. */
    val emoji = com.getqxchat.ui.screens.EmojiPrefsStore(
        viewModelScope,
        read = { core.emojiPrefs() },
        use = { core.noteEmojiUsed(it).also { save() } },
        tone = { core.setEmojiTone(it).also { save() } },
    )
    private val _state = MutableStateFlow<Phase>(Phase.Starting)
    val state: StateFlow<Phase> = _state.asStateFlow()
    private val _theme = MutableStateFlow(theme)
    val theme: StateFlow<Appearance> = _theme.asStateFlow()
    private val _wallpaper = MutableStateFlow(wallpaper)
    /** The picture chosen as chat wallpaper, as saved on this device. */
    val wallpaper: StateFlow<ByteArray?> = _wallpaper.asStateFlow()
    private val _chatThemes = MutableStateFlow<Map<ContactId, ChatTheme>>(emptyMap())
    /** Each chat's own look, kept in the vault (the theme file beside it must not name contacts). */
    val chatThemes: StateFlow<Map<ContactId, ChatTheme>> = _chatThemes.asStateFlow()
    private val _unsignedRelease = MutableStateFlow(false)
    val unsignedRelease: StateFlow<Boolean> = _unsignedRelease.asStateFlow()
    private val _useTor = MutableStateFlow(useTor)
    /** On by default; turning it off lets the server see this device's IP address. */
    val useTor: StateFlow<Boolean> = _useTor.asStateFlow()
    private val _screenPrivacy = MutableStateFlow(ScreenPrivacy())
    /** The screen privacy switches as the vault holds them; all on before it is open. */
    val screenPrivacy: StateFlow<ScreenPrivacy> = _screenPrivacy.asStateFlow()

    // The recovery words are registered under a fresh login with the
    // password, so it is kept from registration or sign-in until they are
    // confirmed, and zeroed then.
    private var password: Secret? = null
    private var syncJob: Job? = null
    private var callJob: Job? = null
    private var pairJob: Job? = null
    private var channelJob: Job? = null
    private var callTransport = CallTransport.Direct
    /** Settings rows without a core field and each chat's own values, as the vault holds them. */
    private var values = AppValues()

    /**
     * Turns Tor on or off at once: the core closes its connections and opens
     * the next ones the new way. The switch moves only once it is saved on
     * the device, so the next start goes the same way.
     */
    fun setTor(on: Boolean) {
        if (on == _useTor.value || !saveUseTor(on)) return
        _useTor.value = on
        chats { s -> s.copy(settings = s.settings?.let { it.copy(tree = it.tree + (TOR_ROW to if (on) 1 else 0)) }) }
        if (::core.isInitialized) viewModelScope.launch { attempt { core.setTor(on) } }
    }

    /** What the Tor page reads from Arti; failures go back to it. */
    val torReader = com.getqxchat.ui.screens.TorReader(relays = { core.torRelays() }, circuit = { core.torCircuit() })

    fun chooseWallpaper(bytes: ByteArray): Boolean {
        if (!saveWallpaper(bytes)) return false
        _wallpaper.value = bytes
        return true
    }

    /** [theme] null: the chat follows the app theme again. */
    fun setChatTheme(contact: ContactId, theme: ChatTheme?) {
        _chatThemes.value = if (theme == null) _chatThemes.value - contact else _chatThemes.value + (contact to theme)
        keep(values.withChat(contact) { it.copy(theme = theme) })
    }

    /** Hands changed app values to the core, which seals them into the vault. */
    private fun keep(next: AppValues) {
        if (next == values) return
        values = next
        _screenPrivacy.value = screenPrivacyOf(next.rows)
        viewModelScope.launch {
            attempt {
                core.setAppValues(next)
                save()
            }
        }
    }

    private val works = mutableMapOf<ContactId, ChatWork>()

    /** What is under way in chat [id]; it waits there while another chat is open. */
    fun workOf(id: ContactId): ChatWork = works.getOrPut(id) { ChatWork { deleteForMe(id, it) } }

    private val unfinished = MutableStateFlow<Set<Job>>(emptySet())

    /** Runs [block] to its end whatever chat opens meanwhile; a lock waits for it, [LOCK_WAIT_MS] at most. */
    fun finish(block: suspend () -> Unit) {
        val job = viewModelScope.launch { block() }
        unfinished.update { it + job }
        job.invokeOnCompletion { unfinished.update { it - job } }
    }

    /** Ends what is left and forgets every draft: the core closes next. */
    private fun dropWork() {
        unfinished.value.forEach { it.cancel() }
        works.values.forEach(ChatWork::wipe)
        works.clear()
        lastOpen = null
    }

    private var hiddenAt: Long? = null
    private var lockJob: Job? = null

    /**
     * Locks now (or the automatic lock): what changed is sealed, the
     * core is closed with its keys, and the vault asks again. A failed save
     * does not keep the app open; each change was already saved when made.
     * The chats leave the screen at once; what they were still sending or
     * deleting ends first, for a short time at most.
     */
    fun lock() {
        viewModelScope.launch { if (closeCore()) _state.value = lockScreen() }
    }

    /** Saves what changed, the deletions still open to an undo included, with the core left open; what went wrong, or null. */
    private suspend fun saveAll(): Problem? {
        works.values.toList().forEach { it.undo.flush() }
        withTimeoutOrNull(LOCK_WAIT_MS) { unfinished.first { it.isEmpty() } }
        return try {
            core.persist()
            null
        } catch (f: VaultFailure) {
            vaultProblem(f)
        } catch (f: CoreFailure) {
            problemOf(f)
        }
    }

    /** Saves what changed and closes the core with its keys; false when none is open. */
    private suspend fun closeCore(): Boolean {
        val phase = _state.value
        if (phase !is Phase.Onboarding && phase !is Phase.RecoverySetup && phase !is Phase.Chats) return false
        if (phase is Phase.Chats) {
            works.values.toList().forEach { it.undo.flush() }
        }
        // Before anything waits: a second press finds nothing to close.
        _state.value = Phase.Starting
        if (phase is Phase.Chats) {
            withTimeoutOrNull(LOCK_WAIT_MS) { unfinished.first { it.isEmpty() } }
            dropWork()
        }
        try {
            core.persist()
        } catch (_: VaultFailure) {
        } catch (_: CoreFailure) {
        }
        syncJob?.cancel()
        channelJob?.cancel()
        callJob?.cancel()
        pairJob?.cancel()
        lockJob?.cancel()
        adminBadges = null
        keepPassword(null)
        photo = null
        (phase as? Phase.RecoverySetup)?.words?.close()
        values = AppValues()
        _chatThemes.value = emptyMap()
        core.close()
        return true
    }

    /**
     * Puts an older account back in its place; the one open now is set aside
     * in turn, signed in or not: a session the server ended says nothing of
     * the messages and keys here. Stops when what changed there cannot be
     * saved, and while the account is being deleted.
     */
    fun openAside(id: String) {
        viewModelScope.launch {
            val phase = _state.value
            if (phase is Phase.CreateVault && phase.work != Work.Idle || phase is Phase.RecoverySetup) return@launch
            // Its progress is shown again: it may have been swiped away.
            if (deleting) return@launch openDeleteAccount()
            if (phase is Phase.Onboarding || phase is Phase.Chats) {
                val unsaved = saveAll()
                if (unsaved != null) return@launch _setAside.update { it.copy(problem = unsaved) }
            }
            if (!closeCore() && phase !is Phase.CreateVault) return@launch
            _state.value = Phase.Starting
            recoverNext = false
            val problem = try {
                vault.bringBack(id)
                null
            } catch (f: VaultFailure) {
                vaultProblem(f)
            }
            _state.value = lockScreen().let { if (problem != null && it is Phase.Locked) it.copy(problem = problem) else it }
            _setAside.update { it.copy(problem = problem) }
        }
    }

    /** Erases an older account the user chose; the open one is not touched. */
    fun eraseAside(id: String) {
        viewModelScope.launch {
            val problem = try {
                vault.eraseAside(id)
                null
            } catch (f: VaultFailure) {
                vaultProblem(f)
            }
            _setAside.value = SetAsideVaults(vault.setAside(), problem)
        }
    }

    /** The app left the screen at [atMs] (a clock that keeps running in sleep): the SE32 delay starts. */
    fun appHidden(atMs: Long) {
        hiddenAt = atMs
        lockJob?.cancel()
        val after = autoLockAfterMs(values.rows) ?: return
        // Best effort while the process runs; appShown checks the time anyway.
        lockJob = viewModelScope.launch {
            delay(after)
            lock()
        }
    }

    /** The app is on screen again at [atMs]: it locks first when it was away for the SE32 delay. */
    fun appShown(atMs: Long) {
        lockJob?.cancel()
        lockJob = null
        val since = hiddenAt ?: return
        hiddenAt = null
        val after = autoLockAfterMs(values.rows) ?: return
        if (atMs - since >= after) lock()
    }

    private fun markRead(id: ContactId, upToMs: Long) {
        if ((values.chat(id).readUpToMs ?: Long.MIN_VALUE) < upToMs) keep(values.withChat(id) { it.copy(readUpToMs = upToMs) })
    }

    /** How the vault opens, for the settings. */
    val protection = Protection(vault, viewModelScope)

    /** Set by [restore]: the new vault leads to account recovery. */
    private var recoverNext = false

    /** The key store was asked again for the key it did not give. */
    private var keyRetried = false

    /** The vault that opened and whose state the core refused, for [readableMessages] only: what an erasure is about is in its screen's phase. */
    private var refused: O? = null

    /** The vault last opened: the one a deletion or a log-out is about, whatever is in place when it ends. */
    private var current: VaultId? = null

    /** The server is asked to delete the account, or this device erases it. */
    private var deleting = false

    private val _setAside = MutableStateFlow(SetAsideVaults())
    /** The older accounts still on this device, not open. */
    val setAside: StateFlow<SetAsideVaults> = _setAside.asStateFlow()

    init {
        viewModelScope.launch { _unsignedRelease.value = !signedRelease() }
        begin()
    }

    private fun begin() {
        viewModelScope.launch {
            _state.value = try {
                configCheck()
                vault.finishErase()
                lockScreen()
            } catch (f: CoreFailure) {
                Phase.Unavailable(f)
            } catch (_: VaultFailure) {
                Phase.EraseFailed(Work.Idle, whole = false)
            }
        }
    }

    /** How long the PIN on the lock screen still waits. */
    fun pinWaitMs(): Long = ((_state.value as? Phase.Locked)?.pinOpensAtMs ?: 0) - vault.elapsedMs()

    /** Starts again after [Phase.Unavailable]. */
    fun startAgain() {
        if (_state.value !is Phase.Unavailable) return
        _state.value = Phase.Starting
        begin()
    }

    private suspend fun lockScreen(): Phase {
        protection.cancel()
        _setAside.value = SetAsideVaults(vault.setAside())
        return try {
            val opens = vault.opens()
            if (opens.isEmpty()) Phase.CreateVault(vault.methods, vault.methods.first(), Work.Idle, null, welcome = true) else lockedPhase(opens, vault.limits())
        } catch (_: VaultFailure) {
            Phase.Unavailable(CoreFailure.Storage)
        }
    }

    /** What the welcome page of a first start was left for; the vault is made in between, so that no login or password waits without one. */
    private var chosen: OnboardingMode? = null

    /** Leaves the welcome page for the new vault, and then the pages of [mode]; null goes back to it. */
    fun begin(mode: OnboardingMode?) = creating {
        chosen = mode
        it.copy(welcome = mode == null, begun = mode != null, problem = null)
    }

    fun selectVaultMethod(method: UnlockMethod) = creating { it.copy(method = method, problem = null) }

    /**
     * Creates the vault with the passphrase, and the other method picked.
     * [passphrase] and [again] must match; both are closed here. A PIN is
     * chosen next ([createPin]).
     */
    fun createVault(passphrase: Secret?, again: Secret?) {
        val phase = _state.value as? Phase.CreateVault ?: return passphrase.closeAll(again)
        val problem = when {
            passphrase == null || again == null || passphrase.isEmpty() -> Problem.MissingFields
            !passphrase.contentEquals(again) -> Problem.PassphrasesDiffer
            else -> null
        }
        again?.close()
        if (problem != null) {
            passphrase?.close()
            creating { it.copy(problem = problem) }
            return
        }
        checkNotNull(passphrase)
        when {
            phase.method != UnlockMethod.Pin -> create(passphrase, if (phase.method == UnlockMethod.Passphrase) null else unlockBy(phase.method, null))
            vault.acceptable(passphrase) -> creating { it.copy(passphrase = passphrase, problem = null) }
            else -> {
                passphrase.close()
                creating { it.copy(problem = Problem.WeakPassphrase) }
            }
        }
    }

    /** The PIN of the new vault, typed twice; both are closed here. Null goes back to the passphrase. */
    fun createPin(pin: Secret?, again: Secret?) {
        val passphrase = (_state.value as? Phase.CreateVault)?.takeIf { it.work == Work.Idle }?.passphrase ?: return pin.closeAll(again)
        if (pin == null || again == null) {
            pin.closeAll(again)
            passphrase.close()
            creating { it.copy(passphrase = null, problem = null) }
            return
        }
        val problem = if (!pin.contentEquals(again)) Problem.PinsDiffer else if (!pin.withBytes(::pinAcceptable)) Problem.WeakPin else null
        again.close()
        if (problem == null) return create(passphrase, Unlock.WithPin(pin))
        pin.close()
        creating { it.copy(problem = problem) }
    }

    private fun create(passphrase: Secret, also: Unlock?) {
        val unlock = Unlock.WithPassphrase(passphrase)
        creating { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                start(if (also == null) vault.create(unlock) else vault.create(unlock, also))
            } catch (f: VaultFailure) {
                creating { it.copy(work = Work.Idle, problem = vaultProblem(f), passphrase = null) }
            } finally {
                also?.close()
            }
        }
    }

    /** Another way to unlock, picked on the lock screen. */
    fun selectUnlockMethod(method: UnlockMethod) = locked { if (method in it.methods) it.copy(method = method, problem = null) else it }

    /** Unlocks the vault by the method on screen; [secret] (a passphrase or a PIN) is closed here. */
    fun unlock(secret: Secret?) {
        val phase = _state.value as? Phase.Locked ?: return secret.closeAll(null)
        val unlock = unlockBy(phase.method, secret) ?: return locked { it.copy(problem = Problem.MissingFields) }
        locked { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            var asked: VaultId? = null
            try {
                asked = vault.inPlace()
                start(vault.unlock(unlock), phase.method)
            } catch (f: VaultFailure) {
                // Not reached by the vault, which closes it, when the slot does not read.
                secret?.close()
                _state.value = when (f) {
                    VaultFailure.Newer -> Phase.StateCorrupted(Work.Idle, newer = true, vault = asked)
                    VaultFailure.Erased -> lockScreen().let { if (it is Phase.CreateVault) it.copy(problem = Problem.Erased, welcome = false) else it }
                    VaultFailure.EraseNotBegun -> Phase.EraseFailed(Work.Idle, whole = true, vault = asked)
                    VaultFailure.EraseNotEnded -> Phase.EraseFailed(Work.Idle, whole = false)
                    else -> phase.after(f, vault.limits())
                        ?: if (f == VaultFailure.KeyLost) Phase.StateCorrupted(Work.Idle, keyMissing = true, retried = keyRetried, vault = asked) else Phase.StateCorrupted(Work.Idle, vault = asked)
                }
            }
        }
    }

    /** Unreadable data: back to the lock screen, to open it again. */
    fun tryAgain() {
        val phase = _state.value as? Phase.StateCorrupted ?: return
        keyRetried = phase.keyMissing
        viewModelScope.launch { _state.value = lockScreen() }
    }

    /** Every text the unreadable vault still gives. */
    suspend fun readableMessages(): List<StoredText> = refused?.let { vault.readable(it) }.orEmpty()

    /** Unreadable data: a new vault leads to recovery with the words. The old one stays, set aside once the new one exists. */
    fun restore() {
        if (_state.value !is Phase.StateCorrupted) return
        recoverNext = true
        _state.value = Phase.CreateVault(vault.methods, vault.methods.first(), Work.Idle, null)
    }

    /** Unreadable data the user asked to erase, or an erasure to end: of the vault the screen is about, no other. */
    fun erase() {
        val about = when (val phase = _state.value) {
            is Phase.StateCorrupted -> phase.vault.also { _state.value = phase.copy(work = Work.Running) }
            // Only a part of it is left: nothing more is to be marked.
            is Phase.EraseFailed -> phase.vault.takeIf { phase.whole }.also { _state.value = phase.copy(work = Work.Running) }
            else -> return
        }
        viewModelScope.launch { _state.value = eraseVault(about) }
    }

    /** Erases the vault [about], as the user asked, or without it only ends what was begun; or tells how far it went. */
    private suspend fun eraseVault(about: VaultId?): Phase = try {
        if (about == null) vault.finishErase() else vault.destroy(about)
        refused = null
        lockScreen()
    } catch (f: VaultFailure) {
        Phase.EraseFailed(Work.Idle, whole = f == VaultFailure.EraseNotBegun, vault = about)
    }

    /** After an erasure that did not end: what is left waits for the next start. */
    fun leaveErase() {
        if (_state.value is Phase.EraseFailed) viewModelScope.launch { _state.value = lockScreen() }
    }

    /** [by]: the method that opened it, null for a new vault. */
    private suspend fun start(opened: O, by: UnlockMethod? = null) {
        current = vault.idOf(opened)
        refused = null
        keyRetried = false
        _setAside.value = SetAsideVaults(vault.setAside())
        var open = false
        try {
            core = openCore(opened)
            open = true
            protection.opened(vault.idOf(opened), by)
            adminBadges = null
            when {
                recoverNext -> _state.value = Phase.Onboarding(OnboardingMode.Recover, Work.Idle, null)
                // Signed in with the words still unconfirmed: signing in again
                // gives back the password they are registered with.
                core.signedIn() && !core.recoveryRequired() -> enterChats()
                else -> _state.value = (if (core.signedIn()) core.loginName() else null).let { Phase.Onboarding(chosen.takeIf { _ -> it == null } ?: OnboardingMode.SignIn, Work.Idle, null, unfinished = it, chosen = chosen != null) }
            }
            recoverNext = false
            chosen = null
        } catch (f: CoreFailure) {
            // Another try opens it anew.
            if (open) core.close()
            _state.value = when (f) {
                CoreFailure.StateCorrupted, CoreFailure.Unsupported -> {
                    refused = opened
                    Phase.StateCorrupted(Work.Idle, newer = f == CoreFailure.Unsupported, readable = true, vault = vault.idOf(opened))
                }
                else -> Phase.Unavailable(f)
            }
        }
    }

    fun selectMode(mode: OnboardingMode) = onboarding { it.copy(mode = mode, problem = null) }

    /** [password] is closed here once it is no longer needed. */
    fun register(login: String, password: Secret, displayName: String) {
        if (login.isBlank() || password.isEmpty() || displayName.isBlank()) {
            password.close()
            onboarding { it.copy(problem = Problem.MissingFields) }
            return
        }
        onboarding { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            val progress = launch {
                while (isActive) {
                    core.powProgress()?.let { p -> onboarding { it.copy(work = Work.ProvingWork(p.fraction)) } }
                    delay(POW_POLL_MS)
                }
            }
            try {
                core.register(login.trim(), password, displayName.trim(), _invited.value)
                keepInvitation(null)
                keepPassword(password)
                photo?.let {
                    try {
                        core.setAvatar(it)
                    } catch (_: CoreFailure) {
                        // The account is made: it is worth more than its picture.
                    }
                }
                photo = null
                afterSignIn(made = true)
            } catch (f: CoreFailure) {
                password.close()
                val problem = when (f) {
                    // The login is new, so only the invitation can be refused.
                    CoreFailure.AuthFailed -> if (_invited.value == null) Problem.InvitationNeeded else Problem.InvitationRefused
                    CoreFailure.Unsupported -> Problem.SignUpClosed
                    else -> problemOf(f)
                }
                if (problem == Problem.InvitationRefused) keepInvitation(null)
                onboarding { it.copy(work = Work.Idle, problem = problem) }
            } finally {
                progress.cancel()
            }
        }
    }

    private val _invited = MutableStateFlow<Secret?>(null)
    /**
     * The personal invitation for the account to be made, in memory only: closed once it is used, refused or
     * not needed, never saved nor logged. A sign-up that does not end keeps it, as the server does.
     */
    val invited: StateFlow<Secret?> = _invited.asStateFlow()

    private fun keepInvitation(secret: Secret?) {
        val old = _invited.value
        _invited.value = secret
        if (old !== secret) old?.close()
    }

    /** An invitation link was opened, or one was pasted. False when [text] holds no whole one. */
    fun invite(text: CharSequence): Boolean {
        // The one being sent stays as it is until its answer.
        if ((_state.value as? Phase.Onboarding)?.work.let { it != null && it != Work.Idle }) return false
        keepInvitation(invitationIn(text) ?: return false)
        if (_state.value is Phase.Chats) declineInvitation()
        return true
    }

    /** There is an account here already: the invitation stays good for somebody else. */
    private fun declineInvitation() {
        if (_invited.value == null) return
        keepInvitation(null)
        chats { it.copy(problem = Problem.InvitationKept) }
    }

    /** The picture for the account being made, ready to send. */
    private var photo: ByteArray? = null

    /** Keeps [picked] for [register] as the core takes it, and returns it so; null when it cannot be read. */
    suspend fun choosePhoto(picked: ByteArray): ByteArray? =
        withContext(Dispatchers.Default) { encodeProfileImage(picked, SquareImagePx, SquareImagePx) }?.also { photo = it }

    /** [password] is closed here once it is no longer needed. */
    fun signIn(login: String, password: Secret) {
        if (login.isBlank() || password.isEmpty()) {
            password.close()
            onboarding { it.copy(problem = Problem.MissingFields) }
            return
        }
        onboarding { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                core.login(login.trim(), password)
                keepPassword(password)
                afterSignIn()
            } catch (f: CoreFailure) {
                password.close()
                onboarding { it.copy(work = Work.Idle, problem = problemOf(f)) }
            }
        }
    }

    /** [words] (see [Secret.words]) and [newPassword] are closed here once used. */
    fun recover(login: String, words: Secret, newPassword: Secret) {
        if (login.isBlank() || words.isEmpty() || newPassword.isEmpty()) {
            words.closeAll(newPassword)
            onboarding { it.copy(problem = Problem.MissingFields) }
            return
        }
        onboarding { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                try {
                    core.recover(login.trim(), words, newPassword)
                } finally {
                    words.close()
                }
                keepPassword(newPassword)
                afterSignIn()
            } catch (f: CoreFailure) {
                newPassword.close()
                val problem = when (f) {
                    CoreFailure.AuthFailed, CoreFailure.Invalid -> Problem.WrongWords
                    else -> problemOf(f)
                }
                onboarding { it.copy(work = Work.Idle, problem = problem) }
            }
        }
    }

    fun wordsWritten() = recovery { it.copy(step = RecoveryStep.Confirm, problem = null) }

    fun backToWords() = recovery { it.copy(step = RecoveryStep.Write, problem = null) }

    /** The platform wrote the file with the words to its end. */
    fun wordsSaved() = recovery { it.copy(saved = true, problem = null) }

    /** Registers the words saved in a file: the file answers for the words asked. Nothing before [wordsSaved]. */
    fun confirmSaved() {
        val setup = _state.value as? Phase.RecoverySetup ?: return
        if (!setup.saved || setup.work != Work.Idle) return
        val words = setup.words.words()
        confirmWords(setup.confirm.map { Secret.words(words[it]) })
    }

    /** [answers] (see [Secret.words]) are closed here. */
    fun confirmWords(answers: List<Secret>) {
        val setup = _state.value as? Phase.RecoverySetup
        val pw = password
        if (setup == null || pw == null) return answers.forEach(Secret::close)
        if (answers.size != setup.confirm.size || answers.any { it.isEmpty() }) {
            answers.forEach(Secret::close)
            recovery { it.copy(problem = Problem.MissingFields) }
            return
        }
        val joined = Secret.join(answers)
        recovery { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                core.recoveryConfirm(pw, joined)
                keepPassword(null)
                setup.words.close()
                save()
                enterChats()
            } catch (f: CoreFailure) {
                save() // the core noted what it sent before the answer was lost
                val problem = if (f == CoreFailure.Invalid) Problem.WrongWords else problemOf(f)
                recovery { it.copy(work = Work.Idle, problem = problem) }
                // What the core learnt from the refusal is part of its state.
                save()
            } finally {
                joined.close()
            }
        }
    }

    fun openConversation(id: ContactId) {
        val chats = _state.value as? Phase.Chats ?: return
        val contact = chats.contacts.firstOrNull { it.id == id } ?: return
        markRead(id, kotlin.time.Clock.System.now().toEpochMilliseconds())
        if (flagsOf(id).markedUnread) setChatFlags(id) { it.copy(markedUnread = false) }
        // The group info and the shared media are those of the chat being left.
        if (chats.open?.contact?.id != id) chats { it.copy(group = null, sharedMedia = null) }
        chats { it.copy(invite = null, open = Conversation(contact, emptyList(), withheld(it, id), sending = false, unreadAtOpen = it.previews[id]?.unread ?: 0, loading = true), previews = it.previews[id]?.let { p -> it.previews + (id to p.copy(unread = 0)) } ?: it.previews) }
        viewModelScope.launch { attempt { reloadOpen() } }
    }

    fun closeConversation() = chats { it.copy(open = null, group = null) }

    // A chat never read on this account counts only what arrived since the app started.
    private val startedAt = kotlin.time.Clock.System.now().toEpochMilliseconds()

    /** Contacts and groups, as the chat list shows them. */
    private suspend fun conversations(): List<Contact> {
        val contacts = core.contacts() + core.groups()
        flags = core.chatFlags()
        // Names given before the core kept them move there once.
        for (c in contacts) {
            val old = values.chat(c.id).localName ?: continue
            if (c.group == null && flags[c.id]?.nickname == null) {
                try {
                    core.setChatFlags(c.id, flagsOf(c.id).copy(nickname = old))
                } catch (_: CoreFailure) {
                    continue
                }
            }
            keep(values.withChat(c.id) { it.copy(localName = null) })
            flags = core.chatFlags()
        }
        return named(contacts)
    }

    /** The chat list's flags as the core last gave them. */
    private var flags: Map<ContactId, ChatFlags> = emptyMap()

    private fun flagsOf(id: ContactId) = flags[id] ?: ChatFlags()

    private fun named(contacts: List<Contact>) = contacts.map { c -> flags[c.id]?.nickname?.let { c.copy(displayName = it) } ?: c }

    /** Pin, archive or the unread mark of a chat, kept by the core. */
    fun setChatFlags(id: ContactId, change: (ChatFlags) -> ChatFlags) = onChatList { core.setChatFlags(id, change(flagsOf(id))) }

    /** Read from the list: nothing counts as new, and no read receipt is sent. */
    fun markChatRead(id: ContactId) {
        markRead(id, kotlin.time.Clock.System.now().toEpochMilliseconds())
        onChatList { core.markChatRead(id) }
    }

    /** Erases the chat's messages on this device; the chat stays. */
    fun clearHistory(id: ContactId) = onChatList { core.clearHistory(id) }

    /** Leaves a group from the chat list. */
    fun leaveGroup(id: ContactId) {
        groupSheet(id) { it?.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                core.leaveGroup(id)
                // Only once the core let us go: a refusal leaves the chat open and says why.
                chats { if (it.open?.contact?.id == id) it.copy(group = null, open = null) else it }
                save()
                refresh()
            } catch (f: CoreFailure) {
                chats { s ->
                    val sheet = s.group.takeIf { s.open?.contact?.id == id }
                    if (sheet != null) s.copy(group = sheet.copy(work = Work.Idle, problem = problemOf(f))) else s.copy(problem = problemOf(f))
                }
            }
        }
    }

    private fun onChatList(block: suspend () -> Unit) {
        viewModelScope.launch {
            attempt {
                block()
                save()
                refresh()
            }
        }
    }

    fun openProfile(id: ContactId) {
        val chats = _state.value as? Phase.Chats ?: return
        val contact = chats.contacts.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            var p = profiles.profile(contact, chats.contacts)
            // Groups have no profile; a contact's card shows what it shared.
            if (contact.group == null) try { p = p.with(core.contactProfile(id)) } catch (_: CoreFailure) {}
            if (contact.group == null) try {
                p = p.copy(notifyDetail = core.notifyDetail(id), notifyLocked = core.settings().profile == PrivacyProfile.Maximum)
            } catch (_: CoreFailure) {}
            val own = values.chat(id)
            chats { it.copy(profile = p.copy(localName = flagsOf(id).nickname, note = own.note.orEmpty())) }
        }
    }

    /** What this chat's notifications show; the sheet shows what the core kept. */
    fun setNotifyDetail(id: ContactId, detail: com.getqxchat.ui.core.NotifyDetail) {
        viewModelScope.launch {
            attempt {
                core.setNotifyDetail(id, detail)
                save()
                val kept = core.notifyDetail(id)
                chats { s -> s.copy(profile = s.profile?.takeIf { it.contact.id == id }?.copy(notifyDetail = kept) ?: s.profile) }
            }
        }
    }

    fun closeProfile() = chats { it.copy(profile = null) }

    /** [name] blank: the contact's own name again. */
    fun renameContact(id: ContactId, name: String) {
        val localName = nickname(name)
        chats { s -> s.copy(profile = s.profile?.takeIf { it.contact.id == id }?.copy(localName = localName) ?: s.profile) }
        setChatFlags(id) { it.copy(nickname = localName) }
    }

    fun setNote(id: ContactId, note: String) {
        keep(values.withChat(id) { it.copy(note = note.take(MAX_NOTE).takeIf { n -> n.isNotBlank() }) })
        val kept = values.chat(id).note.orEmpty()
        chats { s -> s.copy(profile = s.profile?.takeIf { it.contact.id == id }?.copy(note = kept) ?: s.profile) }
    }

    fun send(text: String) = send(text, null, inThread = false)

    /** Send a text marked silent; receivers notify without sound. */
    fun sendSilently(text: String) {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        if (text.isBlank()) return
        val work = workOf(open.contact.id)
        sendText(open.contact.id, { work.giveBack(text, null) }) { core.sendSilently(open.contact.id, text.trim()) }
    }

    private val noQuestion = MutableStateFlow<com.getqxchat.ui.core.KeyQuestion?>(null)

    /** The core's question about a contact's new key (KeyQuestionSheet). */
    val keyQuestion: StateFlow<com.getqxchat.ui.core.KeyQuestion?> get() = if (::core.isInitialized) core.keyQuestion else noQuestion

    fun reply(text: String, to: MessageId) = send(text, to, inThread = false)

    fun replyInThread(text: String, root: MessageId) = send(text, root, inThread = true)

    /** Runs [send]; a refused text goes back to the chat it was typed in with [giveBack]. */
    private fun sendText(id: ContactId, giveBack: () -> Unit, send: suspend () -> Unit) {
        fun sending(on: Boolean) = chats { s -> s.copy(open = s.open?.takeIf { it.contact.id == id }?.copy(sending = on) ?: s.open) }
        sending(true)
        finish {
            attempt {
                orGiveBack(giveBack, send)
                save()
                reloadOpen()
            }
            sending(false)
        }
    }

    private fun send(text: String, replyTo: MessageId?, inThread: Boolean) {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        if (text.isBlank()) return
        val work = workOf(open.contact.id)
        fun back() {
            if (inThread && replyTo != null) {
                work.threads[replyTo] = listOf(text, work.threads[replyTo].orEmpty()).filter(String::isNotBlank).joinToString("\n")
            } else {
                work.giveBack(text, open.messages.firstOrNull { it.id == replyTo })
            }
        }
        sendText(open.contact.id, ::back) {
            val body = text.trim()
            val markdown = usesMarkdown(parseMarkdown(body))
            if (open.contact.group != null) {
                val (mentions, everyone) = mentionsIn(body, open.members)
                if (markdown) core.sendMarkdown(open.contact.id, body, replyTo, mentions, everyone) else core.sendMention(open.contact.id, body, replyTo, mentions, everyone)
            } else if (markdown) {
                core.sendMarkdown(open.contact.id, body, replyTo, emptyList(), false)
            } else if (replyTo == null) {
                core.sendText(open.contact.id, body)
            } else {
                core.sendReply(open.contact.id, body, replyTo)
            }
        }
    }

    /** A new text for one of our own texts. */
    fun edit(message: MessageId, text: String) {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        val edited = open.messages.firstOrNull { it.id == message }
        val work = workOf(open.contact.id)
        change {
            orGiveBack({ work.giveBackEdit(text, edited) }) { core.edit(open.contact.id, message, text.trim()) }
        }
    }

    /** Our own message, deleted for everyone; in a group a moderator deletes others' too. */
    fun deleteForEveryone(message: MessageId) = onOpen { open ->
        val mine = open.messages.firstOrNull { it.id == message }?.fromMe ?: return@onOpen
        if (mine) core.deleteForEveryone(open.contact.id, listOf(message)) else core.moderatorDelete(open.contact.id, listOf(message))
    }

    fun showEditHistory(message: MessageId) = onOpen { open ->
        val texts = core.editHistory(open.contact.id, message)
        chats { s -> s.copy(open = s.open?.takeIf { it.contact.id == open.contact.id }?.copy(history = texts) ?: s.open) }
    }

    fun closeEditHistory() = chats { s -> s.copy(open = s.open?.copy(history = null)) }

    fun openThread(root: MessageId) {
        chats { s -> s.copy(open = s.open?.copy(thread = ThreadView(root, emptyList()))) }
        viewModelScope.launch { attempt { reloadOpen() } }
    }

    fun closeThread() = chats { s -> s.copy(open = s.open?.copy(thread = null)) }

    // forward, pin, message info, "try now" and delete for me.
    fun openForward(message: MessageId) {
        val targets = ((_state.value as? Phase.Chats)?.contacts ?: return).filter { !it.blocked && it.group?.removed != true }
        chats { it.copy(open = it.open?.copy(forward = ForwardSheet(message, targets))) }
        viewModelScope.launch {
            val sheet = try {
                ForwardSheet(message, targets, core.forwardInfo(message))
            } catch (f: CoreFailure) {
                // Not forwardable (view-once, expired, deleted, a chat we left): say why instead of hiding.
                ForwardSheet(message, targets, refused = true)
            }
            chats { s -> s.copy(open = s.open?.takeIf { it.forward?.message == message }?.copy(forward = sheet) ?: s.open) }
        }
    }

    fun closeForward() = chats { it.copy(open = it.open?.copy(forward = null)) }

    fun forward(message: MessageId, targets: List<ContactId>) {
        if (targets.isEmpty()) return
        viewModelScope.launch {
            try {
                core.forwardMessage(message, targets)
                save()
                closeForward()
                reloadOpen()
            } catch (f: CoreFailure) {
                chats { s -> s.copy(open = s.open?.copy(forward = s.open.forward?.copy(problem = problemOf(f)))) }
            }
        }
    }

    /** Pin or unpin for everyone in the chat; the core refuses a role without the right and the problem shows. */
    fun pin(message: MessageId, on: Boolean) = onOpen { if (on) core.pinMessage(it.contact.id, message) else core.unpinMessage(it.contact.id, message) }
    /** A file lost while a new key waited to be confirmed goes again, in its place: to its own chat, the core does not take it for a forward. */
    fun sendLostAgain(message: MessageId) = onOpen { core.forwardMessage(message, listOf(it.contact.id)) }
    /** Stars or unstars on this device only; the core raises MessageChanged. */
    fun save(message: MessageId, on: Boolean) = onOpen { core.setSaved(it.contact.id, message, on) }
    /** Every starred message of every chat, with group authors resolved outside the open chat. */
    suspend fun savedMessages(): List<Message> {
        val messages = core.savedMessages()
        val groups = core.groups().map { it.id }.toSet()
        val members = messages.mapNotNull { it.chat }.distinct().filter { it in groups }.associateWith { core.groupMembers(it) }
        return savedWithAuthors(messages, members)
    }

    /** Delete for me: this device only; the screen calls it once its undo snackbar closed, maybe after [contact]'s chat did. */
    fun deleteForMe(contact: ContactId, message: MessageId) = change { core.deleteLocal(contact, listOf(message)) }

    fun openMessageInfo(message: MessageId) {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        viewModelScope.launch {
            attempt {
                val info = core.messageInfo(open.contact.id, message)
                chats { s -> s.copy(open = s.open?.takeIf { it.contact.id == open.contact.id }?.copy(info = info) ?: s.open) }
            }
        }
    }

    fun closeMessageInfo() = chats { it.copy(open = it.open?.copy(info = null)) }

    /** "Try now": the core's background work runs at once (deposits waiting in the queue go out). */
    fun retryNow() {
        viewModelScope.launch {
            attempt {
                core.sync(0)
                save()
                reloadOpen()
            }
        }
    }

    /** Sends a picture to [to], open or not; its metadata is stripped before it leaves the core's bindings. */
    fun sendImage(to: ContactId, bytes: ByteArray) = finish { sendPart(to, image(to, bytes)) }

    private fun image(to: ContactId, bytes: ByteArray) = Unsent(UnsentKind.Image, null) { core.sendImage(to, bytes) }

    private fun document(to: ContactId, f: com.getqxchat.ui.screens.PickedFile) = Unsent(UnsentKind.File, f.name) { core.sendFile(to, f.name, f.mime, f.bytes) }

    /** Sends [item]; refused, it waits in its own chat to be sent again. */
    private suspend fun sendPart(to: ContactId, item: Unsent) = attempt {
        val work = workOf(to)
        orGiveBack({ work.unsent += item }) { item.send() }
        save()
        reloadOpen()
    }

    fun sendAgain(to: ContactId, item: Unsent) {
        // Gone already: pressed twice.
        if (workOf(to).unsent.remove(item)) finish { sendPart(to, item) }
    }

    /** Runs [send]; what it was sending comes back with [giveBack] when the core refuses it. */
    private suspend fun orGiveBack(giveBack: () -> Unit, send: suspend () -> Unit) = try {
        send()
    } catch (f: CoreFailure) {
        giveBack()
        throw f
    }

    /** Sends a recording made at the account's voice bitrate. */
    fun sendVoice(to: ContactId, voice: com.getqxchat.ui.core.RecordedVoice) {
        val kbps = voiceKbps
        finish { sendPart(to, Unsent(UnsentKind.Voice, null) { core.sendVoice(to, voice, kbps) }) }
    }

    /** The account's voice bitrate, read when settings are read; recordings use it. */
    var voiceKbps: Int = VoiceBitrate.Kbps16.kbits
        private set

    fun sendFile(to: ContactId, file: com.getqxchat.ui.screens.PickedFile) = finish { sendPart(to, document(to, file)) }

    /** Sends what [read] returns to the chat open now, even if another one opens while the files are read. */
    fun sendFiles(read: suspend () -> List<com.getqxchat.ui.screens.PickedFile>) {
        val to = (_state.value as? Phase.Chats)?.open?.contact?.id ?: return
        finish {
            // One attempt per file: a refused one does not hold back the next.
            for (f in read()) sendPart(to, if (f.mime.startsWith("image/")) image(to, f.bytes) else document(to, f))
        }
    }

    /** Fetches a received attachment on the next syncs. */
    fun fetchAttachment(message: MessageId) = onOpen { core.fetchAttachment(message) }

    fun createPoll(question: String, options: List<String>, multi: Boolean) {
        val cleaned = options.map(String::trim).filter(String::isNotEmpty)
        if (question.isBlank() || cleaned.size < 2) return
        val to = (_state.value as? Phase.Chats)?.open?.contact?.id ?: return
        val work = workOf(to)
        change {
            orGiveBack({ if (work.poll == null) work.poll = PollDraft(question, cleaned, multi) }) { core.createPoll(to, question.trim(), cleaned, multi) }
        }
    }

    /** [choices]: bit set of option indices, replacing our earlier vote. */
    fun vote(poll: MessageId, choices: Int) = onOpen { core.vote(it.contact.id, poll, choices) }

    fun closePoll(poll: MessageId) = onOpen { core.closePoll(it.contact.id, poll) }

    private fun onOpen(block: suspend (Conversation) -> Unit) {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        change { block(open) }
    }

    private fun change(block: suspend () -> Unit) = finish {
        attempt {
            block()
            save()
            reloadOpen()
        }
    }

    fun openNewGroup(mode: NewGroupMode) = chats { it.copy(newGroup = NewGroupSheet(mode)) }

    fun closeNewGroup() = chats { it.copy(newGroup = null) }

    fun createGroup(name: String) {
        if (name.isBlank()) return newGroup { it.copy(problem = Problem.MissingFields) }
        newGroup { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                val id = core.createGroup(name.trim())
                save()
                refresh()
                chats { it.copy(newGroup = null) }
                openConversation(id)
            } catch (f: CoreFailure) {
                newGroup { it.copy(work = Work.Idle, problem = problemOf(f)) }
            }
        }
    }

    private var previewed = ""

    /** Shows the group of a pasted link before joining; each link is read once (a read of its card). */
    fun previewGroupLink(link: String) {
        val trimmed = link.trim()
        if (trimmed == previewed) return
        previewed = trimmed
        newGroup { it.copy(preview = null, problem = null) }
        if (!trimmed.contains("group=")) return
        viewModelScope.launch {
            try {
                val p = core.previewGroupLink(trimmed)
                if (previewed == trimmed) newGroup { it.copy(preview = p) }
            } catch (f: CoreFailure) {
                if (previewed == trimmed) newGroup { it.copy(problem = problemOf(f)) }
            }
        }
    }

    /** Asks to join under this account's name; the group shows once an admin lets us in. */
    fun joinGroup(link: String) {
        if (link.isBlank()) return newGroup { it.copy(problem = Problem.MissingFields) }
        newGroup { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                val title = core.joinGroupByLink(link.trim(), (_state.value as? Phase.Chats)?.me.orEmpty())
                save()
                newGroup { it.copy(work = Work.Idle, joined = title) }
            } catch (f: CoreFailure) {
                newGroup { it.copy(work = Work.Idle, problem = problemOf(f)) }
            }
        }
    }

    fun openGroupInfo() {
        val open = (_state.value as? Phase.Chats)?.open?.takeIf { it.contact.group != null } ?: return
        viewModelScope.launch { attempt { loadGroupSheet(open.contact.id, null) } }
    }

    fun closeGroupInfo() = chats { it.copy(group = null) }

    /** The shared media of the open chat, on its first tab; the info it was opened from makes way. */
    fun openSharedMedia() {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        chats { it.copy(sharedMedia = SharedMediaSheet(open.contact.id), group = null, profile = null) }
        loadSharedMedia(older = false)
    }

    fun showSharedMedia(kind: SharedKind) {
        chats { s -> s.sharedMedia?.let { s.copy(sharedMedia = SharedMediaSheet(it.contact, kind)) } ?: s }
        loadSharedMedia(older = false)
    }

    fun olderSharedMedia() = loadSharedMedia(older = true)

    fun closeSharedMedia() = chats { it.copy(sharedMedia = null) }

    /** Downloads a file listed in the shared media, as a tap on it in the chat does. */
    fun fetchShared(message: MessageId) {
        viewModelScope.launch {
            attempt {
                core.fetchAttachment(message)
                save()
            }
            loadSharedMedia(older = false)
        }
    }

    /** Closes the shared media and scrolls the chat to [message] when its page is loaded. */
    fun showInChat(message: MessageId) = chats { it.copy(sharedMedia = null, open = it.open?.copy(jumpTo = message)) }

    /** Reads a page of the open tab; an answer for a tab or chat left meanwhile is dropped. */
    private fun loadSharedMedia(older: Boolean) {
        val asked = (_state.value as? Phase.Chats)?.sharedMedia ?: return
        if (older && asked.next == null) return
        viewModelScope.launch {
            attempt {
                val page = try {
                    core.sharedMedia(asked.contact, asked.kind, asked.next.takeIf { older })
                } catch (_: CoreFailure.NotFound) {
                    // The page's first message left the chat meanwhile: from the newest again.
                    core.sharedMedia(asked.contact, asked.kind, null)
                }
                // A shown image is opened once; the others are asked again, they move.
                val shown = page.items.filter { it.message.kind is MessageKind.Attachment }.associate { i ->
                    i.message.id to (asked.shown[i.message.id]?.takeIf { it is com.getqxchat.ui.core.AttachmentShown.Image || it is com.getqxchat.ui.core.AttachmentShown.Voice } ?: core.attachment(i.message.id))
                }
                chats { s ->
                    val now = s.sharedMedia?.takeIf { it.contact == asked.contact && it.kind == asked.kind } ?: return@chats s
                    val keep = if (older && now.next == asked.next) now.items else emptyList()
                    s.copy(sharedMedia = now.copy(items = keep + page.items, next = page.next, loaded = true, shown = now.shown + shown))
                }
            }
        }
    }

    /** Changes the group info while [id] is still the open chat. */
    private inline fun groupSheet(id: ContactId, change: (GroupSheet?) -> GroupSheet?) =
        chats { s -> if (s.open?.contact?.id == id) s.copy(group = change(s.group)) else s }

    private suspend fun loadGroupSheet(id: ContactId, link: String?) {
        val open = (_state.value as? Phase.Chats)?.open?.takeIf { it.contact.id == id } ?: return
        val admin = open.contact.group?.ownRole.let { it == GroupRole.Owner || it == GroupRole.Admin }
        val members = core.groupMembers(id)
        // Who joined is no longer waited for: removed later, they can be invited again.
        val names = members.mapNotNull { it.name }.toSet()
        val invited = workOf(id).invited
        (_state.value as? Phase.Chats)?.contacts.orEmpty().filter { it.displayName in names }.forEach { invited -= it.id }
        val sheet = GroupSheet(
            members = members,
            invited = invited.toSet(),
            requests = if (admin) core.joinRequests(id) else emptyList(),
            log = core.adminLog(id),
            link = link ?: (_state.value as? Phase.Chats)?.group?.link,
            policy = core.groupPolicy(id).let { (locked, slow, timer) -> GroupPolicy(locked, slow, timer, core.groupCallsEnabled(id), core.groupCallsAdminsOnly(id)) },
            links = if (admin) core.inviteLinks(id) else emptyList(),
            about = core.groupAbout(id),
            fingerprint = core.groupMemberListFingerprint(id),
            logNames = core.groupLogNames(id),
            ownBadges = (core.ownBadges() + SENIORITY_BADGE).distinct(),
            shownBadges = core.shownGroupBadges(id),
        )
        groupSheet(id) { sheet }
    }

    private fun onGroup(block: suspend (ContactId) -> Unit) {
        val open = (_state.value as? Phase.Chats)?.open?.takeIf { it.contact.group != null } ?: return
        chats { s -> s.copy(group = s.group?.copy(work = Work.Running, problem = null)) }
        viewModelScope.launch {
            try {
                block(open.contact.id)
                save()
                loadGroupSheet(open.contact.id, null)
                refresh()
            } catch (f: CoreFailure) {
                groupSheet(open.contact.id) { it?.copy(work = Work.Idle, problem = problemOf(f)) }
            }
        }
    }

    fun inviteToGroup(contacts: List<ContactId>) = onGroup { group ->
        // Marked before it is sent: a second tap while the first is on its way sends nothing.
        val invited = workOf(group).invited
        val fresh = contacts.filter(invited::add)
        if (fresh.isEmpty()) return@onGroup
        try {
            core.inviteToGroup(group, fresh)
        } catch (f: CoreFailure) {
            invited -= fresh.toSet()
            throw f
        }
    }

    /** A link valid a week; with [approval] an admin lets each person in. */
    fun createGroupLink(approval: Boolean) {
        val open = (_state.value as? Phase.Chats)?.open?.takeIf { it.contact.group != null } ?: return
        viewModelScope.launch {
            attempt {
                val link = core.createGroupLink(open.contact.id, approval, GROUP_LINK_DAYS)
                save()
                loadGroupSheet(open.contact.id, link)
            }
        }
    }

    /** The group's description and image: failures go back to the editor that asked. */
    private suspend fun aboutChange(change: suspend (ContactId) -> Unit) {
        val id = (_state.value as? Phase.Chats)?.open?.contact?.takeIf { it.group != null }?.id ?: return
        // Named before [change], which may take time to encode a picture.
        change(id)
        save()
        loadGroupSheet(id, null)
    }

    suspend fun setGroupDescription(text: String) = aboutChange { core.setGroupDescription(it, text) }

    /** The picked picture re-encoded first ([encodeProfileImage]); one the platform cannot read is refused as [CoreFailure.Invalid]. */
    suspend fun setGroupImage(image: ByteArray?) {
        aboutChange { id ->
            val webp = image?.let { encodeProfileImage(it, SquareImagePx, SquareImagePx) ?: throw CoreFailure.Invalid }
            core.setGroupImage(id, webp)
        }
    }

    fun revokeInviteLink(invite: String) = onGroup { core.revokeInviteLink(it, invite) }

    fun lockGroup(locked: Boolean) = onGroup { core.setGroupPolicy(it, locked, null) }

    fun setSlowMode(seconds: Int) = onGroup { core.setGroupPolicy(it, null, seconds) }

    fun setGroupCalls(on: Boolean) = onGroup { core.setGroupCalls(it, on) }

    fun setGroupCallsAdminsOnly(on: Boolean) = onGroup { core.setGroupCallsAdminsOnly(it, on) }

    fun setGroupBadge(badge: String, show: Boolean) = onGroup { core.setGroupBadge(it, badge, show) }

    fun setGroupTimer(timer: com.getqxchat.ui.core.ExpiryTimer) = onGroup { core.setGroupTimer(it, timer) }

    fun decideJoinRequest(request: String, accept: Boolean) = onGroup { core.decideJoinRequest(it, request, accept) }

    fun setRole(member: MemberId, role: GroupRole?) = onGroup { core.setRole(it, member, role) }

    /** [untilMs] null unmutes. */
    fun muteMember(member: MemberId, untilMs: Long?) = onGroup { core.mute(it, member, untilMs) }

    fun removeMember(member: MemberId) = onGroup { core.removeMember(it, member) }

    fun banMember(member: MemberId) = onGroup { core.ban(it, member) }

    /** Opens the words to compare with [member]; null closes them. */
    fun showMemberSafety(member: MemberId?) {
        val open = (_state.value as? Phase.Chats)?.open?.takeIf { it.contact.group != null } ?: return
        if (member == null) return chats { s -> s.copy(group = s.group?.copy(safety = null)) }
        viewModelScope.launch {
            try {
                val safety = core.memberSafety(open.contact.id, member)
                groupSheet(open.contact.id) { it?.copy(safety = safety, problem = null) }
            } catch (f: CoreFailure) {
                groupSheet(open.contact.id) { it?.copy(problem = problemOf(f)) }
            }
        }
    }

    fun setMemberVerified(member: MemberId, verified: Boolean) = onGroup { core.setMemberVerified(it, member, verified) }

    fun leaveGroup() {
        (_state.value as? Phase.Chats)?.open?.takeIf { it.contact.group != null }?.let { leaveGroup(it.contact.id) }
    }

    /** Nothing from a blocked contact is shown or notified. */
    fun setBlocked(id: ContactId, blocked: Boolean) {
        viewModelScope.launch {
            attempt {
                if (blocked) core.block(id) else core.unblock(id)
                save()
                refresh()
                chats { s -> s.copy(settings = s.settings?.copy(blocked = s.contacts.filter { it.blocked })) }
            }
        }
    }

    /** Removes the contact and the conversation from this account. */
    fun removeContact(id: ContactId) {
        viewModelScope.launch {
            attempt {
                core.removeContact(id)
                keep(values.copy(chats = values.chats - id))
                save()
                chats { it.copy(profile = null, open = it.open?.takeIf { o -> o.contact.id != id }) }
                refresh()
            }
        }
    }

    fun backupNow() = backup {
        val version = core.backupNow()
        save()
        it.copy(lastVersion = version)
    }

    /** [words] (see [Secret.words]) are closed here. */
    fun restoreBackup(words: Secret) = backup {
        try {
            val restored = core.restoreBackup(words)
            save()
            refresh()
            it.copy(restored = restored)
        } finally {
            words.close()
        }
    }

    private fun backup(block: suspend (BackupState) -> BackupState) {
        val current = (_state.value as? Phase.Chats)?.settings?.backup ?: return
        chats { s -> s.copy(settings = s.settings?.copy(backup = current.copy(work = Work.Running, problem = null))) }
        viewModelScope.launch {
            val next = try {
                block(current).copy(work = Work.Idle)
            } catch (f: CoreFailure) {
                current.copy(work = Work.Idle, problem = problemOf(f))
            }
            chats { s -> s.copy(settings = s.settings?.copy(backup = next)) }
        }
    }

    /** This device holds the account: shows a code for the new device, then waits for its answer. */
    fun offerPairing() {
        chats { it.copy(pairing = PairingSheet.Offer(null, null)) }
        pairJob?.cancel()
        pairJob = viewModelScope.launch {
            pairing {
                val code = core.pairStart(deviceName)
                pairSheet { (it as? PairingSheet.Offer)?.copy(code = code, qr = core.qrMatrix(code)) ?: it }
                val codes = poll { core.pairCodes() }
                pairSheet { (it as? PairingSheet.Offer)?.copy(codes = codes) ?: it }
            }
        }
    }

    /** The user picked the short code the new device shows. */
    fun choosePairCode(index: Int) {
        pairJob?.cancel()
        pairJob = viewModelScope.launch {
            pairing {
                core.pairChoose(index)
                pairSheet { (it as? PairingSheet.Offer)?.copy(chosen = true) ?: it }
                poll { core.pairFinish(deviceName).takeIf { r -> r } }
                save()
                pairSheet { (it as? PairingSheet.Offer)?.copy(linked = true) ?: it }
                refreshDevices()
            }
        }
    }

    /** This device is the new one: [code] read from the other device. */
    fun joinPairing(code: String) {
        if (code.isBlank()) return pairSheet { (it as? PairingSheet.Join)?.copy(problem = Problem.MissingFields) ?: it }
        pairSheet { (it as? PairingSheet.Join)?.copy(started = true, problem = null) ?: it }
        pairJob?.cancel()
        pairJob = viewModelScope.launch {
            pairing {
                core.pairScan(code.trim(), deviceName)
                val short = poll { core.pairCode() }
                pairSheet { (it as? PairingSheet.Join)?.copy(shortCode = short) ?: it }
            }
        }
    }

    /** The new device shows the same short code as the other one. */
    fun confirmPairing() {
        pairJob?.cancel()
        pairJob = viewModelScope.launch {
            pairing {
                core.pairConfirm()
                pairSheet { (it as? PairingSheet.Join)?.copy(confirmed = true) ?: it }
                poll { core.pairJoined(deviceName).takeIf { j -> j } }
                save()
                refreshDevices()
                pairSheet { (it as? PairingSheet.Join)?.copy(joined = true) ?: it }
            }
        }
    }

    fun openJoinPairing() = chats { it.copy(pairing = PairingSheet.Join(null)) }

    /** Revokes one of the account's devices (asked first by the screen). */
    fun revokeDevice(id: String) {
        viewModelScope.launch {
            attempt {
                core.revokeDevice(id)
                save()
                refreshDevices()
            }
        }
    }

    private suspend fun refreshDevices() {
        val devices = core.linkedDevices()
        chats { s -> s.settings?.let { s.copy(settings = it.copy(devices = devices)) } ?: s }
    }

    fun closePairing() {
        pairJob?.cancel()
        chats { it.copy(pairing = null) }
    }

    private suspend fun pairing(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            pairSheet {
                when (it) {
                    is PairingSheet.Offer -> it.copy(problem = Problem.CodeNotFound)
                    is PairingSheet.Join -> it.copy(problem = Problem.CodeNotFound)
                }
            }
        } catch (f: CoreFailure) {
            pairSheet {
                when (it) {
                    is PairingSheet.Offer -> it.copy(problem = problemOf(f))
                    is PairingSheet.Join -> it.copy(problem = problemOf(f))
                }
            }
        }
    }

    // The other device answers through the Poste within the pairing's ten
    // minutes; past them the pairing has expired anyway.
    private suspend fun <T : Any> poll(read: suspend () -> T?): T = withTimeout(PAIR_TIMEOUT_MS) {
        var value = read()
        while (value == null) {
            delay(PAIR_POLL_MS)
            value = read()
        }
        value
    }

    private inline fun pairSheet(change: (PairingSheet) -> PairingSheet) = chats { s -> s.pairing?.let { s.copy(pairing = change(it)) } ?: s }

    fun openDeleteAccount() = chats { it.copy(deleteAccount = DeleteAccountSheet(if (deleting) Work.Running else Work.Idle)) }

    fun closeDeleteAccount() = chats { it.copy(deleteAccount = null) }

    /**
     * Deletes the account on the server after a fresh login with
     * [password] (closed here), then this device's vault: the app starts
     * as on a new device and nothing brings the account back.
     */
    fun deleteAccount(password: Secret) {
        if (deleting) return password.close()
        if (password.isEmpty()) {
            password.close()
            return chats { s -> s.copy(deleteAccount = s.deleteAccount?.copy(problem = Problem.MissingFields)) }
        }
        chats { s -> s.copy(deleteAccount = s.deleteAccount?.copy(work = Work.Running, problem = null)) }
        deleting = true
        val about = current
        viewModelScope.launch {
            try {
                core.deleteAccount(password)
                dropWork()
                // The app may have locked meanwhile, even begun a new account: what is open is saved first.
                closeCore()
                val after = eraseVault(about)
                // One opened while the files went must not stay open behind the lock screen.
                val closed = closeCore()
                _state.value = if (closed && after !is Phase.EraseFailed) lockScreen() else after
            } catch (f: CoreFailure) {
                chats { s -> s.copy(deleteAccount = s.deleteAccount?.copy(work = Work.Idle, problem = problemOf(f))) }
            } finally {
                password.close()
                deleting = false
            }
        }
    }

    fun openInvite() = chats { it.copy(invite = InviteSheet(null, Work.Idle, null)) }

    fun closeInvite() = chats { it.copy(invite = null) }

    fun createInviteCode() {
        invite { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                val code = core.createInviteCode()
                invite { it.copy(code = code, work = Work.Idle) }
            } catch (f: CoreFailure) {
                invite { it.copy(work = Work.Idle, problem = problemOf(f)) }
            }
        }
    }

    fun joinWithCode(code: String) {
        if (code.isBlank()) {
            invite { it.copy(problem = Problem.MissingFields) }
            return
        }
        invite { it.copy(work = Work.Running, problem = null) }
        viewModelScope.launch {
            try {
                added(core.acceptInviteCode(code.trim()))
            } catch (f: CoreFailure) {
                invite { it.copy(work = Work.Idle, problem = problemOf(f)) }
            }
        }
    }

    fun showSafetyNumber() {
        showSafetyNumber((_state.value as? Phase.Chats)?.open?.contact?.id ?: return)
    }

    fun showSafetyNumber(id: ContactId) {
        viewModelScope.launch { attempt { readSafety(id, changedAgain = false) } }
    }

    private suspend fun readSafety(id: ContactId, changedAgain: Boolean) {
        val shown = core.safety(id)
        chats { s ->
            val name = s.contacts.firstOrNull { it.id == id }?.displayName.orEmpty()
            s.copy(safety = SafetySheet(id, name, shown.digits, shown.code, core.qrMatrix(shown.code), words = shown.words, key = shown.key, changedAgain = changedAgain))
        }
    }

    /** The user read that the key changed while comparing, and asks for the new number. */
    fun compareAgain() = chats { s -> s.copy(safety = s.safety?.copy(changedAgain = false)) }

    fun closeSafetyNumber() = chats { it.copy(safety = null) }

    /** The user compared the safety number with the contact and it matched. */
    fun markVerified() = compared { core.setVerified(it.contact, it.key); trustChanged { null } }

    /** The user compared the safety number with the contact and it did not match. */
    fun markNoMatch() = compared { core.checkFailed(it.contact, it.key); trustChanged { s -> s?.copy(mismatch = true) } }

    private fun compared(answer: suspend (SafetySheet) -> Unit) {
        val safety = (_state.value as? Phase.Chats)?.safety ?: return
        viewModelScope.launch {
            attempt {
                try {
                    answer(safety)
                } catch (_: CoreFailure.Conflict) {
                    readSafety(safety.contact, changedAgain = true)
                    refresh()
                }
            }
        }
    }

    /** The platform's scanner read [scanned] from the contact's screen; a match verifies the contact. */
    fun verifyScanned(scanned: String) {
        val safety = (_state.value as? Phase.Chats)?.safety ?: return
        viewModelScope.launch {
            attempt {
                val matches = core.verifyQr(safety.contact, scanned)
                trustChanged { if (matches) null else it?.copy(mismatch = true) }
            }
        }
    }

    private suspend fun trustChanged(sheet: (SafetySheet?) -> SafetySheet?) {
        save()
        val contacts = conversations()
        chats { s ->
            val open = s.open?.let { o -> o.copy(contact = contacts.firstOrNull { it.id == o.contact.id } ?: o.contact) }
            s.copy(contacts = contacts, open = open, safety = sheet(s.safety), call = s.call?.following(contacts))
        }
    }

    /** Follow the feed again after a split view, from a new signed anchor. */
    fun resumeAfterSplitView() {
        viewModelScope.launch {
            attempt {
                core.acknowledgeFeedSplitView()
                save()
                chats { s -> s.copy(splitView = false, alarms = s.alarms.filter { it.kind != AlarmKind.FeedSplitView }) }
            }
        }
    }

    fun dismissRepairs() = chats { it.copy(repairs = null) }

    fun dismissAlarm(kind: AlarmKind, contact: ContactId?) = chats { s ->
        val alarms = s.alarms.filterNot { it.kind == kind && it.contact == contact }
        s.copy(alarms = alarms, open = s.open?.let { o -> o.copy(withheld = alarms.any { it.withholds(o.contact.id) }) })
    }

    /** Adds or removes this account's [emoji] on [message]. */
    fun react(message: MessageId, emoji: String) {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        viewModelScope.launch {
            attempt {
                core.toggleReaction(open.contact.id, message, emoji)
                save()
                reloadOpen()
            }
        }
    }

    fun openSettings() {
        viewModelScope.launch {
            attempt {
                val settings = SettingsState(
                    login = core.loginName().orEmpty(),
                    identityKey = core.fingerprint(),
                    configNumber = core.configSeq(),
                    account = core.settings().also { voiceKbps = it.voiceBitrate.kbits },
                    device = core.deviceSettings(),
                    callTransport = callTransport,
                    appearance = _theme.value,
                    tree = validSettingRows(values.rows) + (TOR_ROW to if (_useTor.value) 1 else 0),
                    adminBadges = adminBadges,
                    backup = BackupState(enabled = core.backupEnabled()),
                    blocked = core.contacts().filter { it.blocked },
                    devices = core.linkedDevices(),
                    checkup = buildSet {
                        if (!core.recoveryRequired()) add(CheckupStep.RecoveryWords)
                        // The vault locks this device's data behind the passphrase or the key store.
                        add(CheckupStep.AppLock)
                        if (core.contacts().any { it.verified }) add(CheckupStep.VerifyContact)
                        if (core.backupEnabled()) add(CheckupStep.Backup)
                    },
                )
                chats { it.copy(settings = settings) }
            }
        }
    }

    fun changeSettings(next: SettingsState) {
        val old = (_state.value as? Phase.Chats)?.settings ?: return
        callTransport = next.callTransport
        val chosen = if (next.callTransport != old.callTransport || values.rows[ROUTE_CHOSEN_ROW] == 1) mapOf(ROUTE_CHOSEN_ROW to 1) else emptyMap()
        keep(values.copy(rows = validSettingRows(next.tree - TOR_ROW) + values.rows.filterKeys { it == WAITING_ROW } + (TRANSPORT_ROW to next.callTransport.row) + chosen))
        if (next.appearance != _theme.value) {
            _theme.value = next.appearance
            saveTheme(next.appearance)
        }
        chats { it.copy(settings = next.copy(tree = next.tree + (TOR_ROW to if (_useTor.value) 1 else 0))) }
        next.tree[TOR_ROW]?.let { setTor(it == 1) }
        viewModelScope.launch {
            attempt {
                if (next.account != old.account) core.setSettings(next.account)
                if (next.device != old.device) core.setDeviceSettings(next.device)
                save()
            }
        }
    }

    /** Resets the account's switches to the profile's values. */
    fun choosePrivacyProfile(profile: PrivacyProfile) {
        viewModelScope.launch {
            attempt {
                val account = core.applyPrivacyProfile(profile)
                save()
                chats { s -> s.copy(settings = s.settings?.copy(account = account)) }
            }
        }
    }

    fun closeSettings() = chats { it.copy(settings = null) }

    /**
     * The catalogue's grantable badges while connected to an admin listener.
     * The operator key stays in the core's memory; both go on log out.
     */
    private var adminBadges: List<String>? = null

    /** The editor of our own profile; failures go back to it. */
    val ownProfileActions = com.getqxchat.ui.screens.OwnProfileActions(
        load = { core.ownProfile() },
        save = { core.setProfile(it); readMe() },
        banner = { core.ownBanner() },
        setBanner = { core.setBanner(it?.let { b -> encodeProfileImage(b, BannerWidthPx, BannerHeightPx) ?: throw CoreFailure.Invalid }) },
    )

    /** Server-admin calls of the settings' admin section; failures go back to it. */
    val adminActions = com.getqxchat.ui.screens.AdminActions(
        connect = { url, key ->
            val badges = try {
                core.adminConnect(url, key)
            } finally {
                key.close()
            }
            adminBadges = badges
            chats { s -> s.copy(settings = s.settings?.copy(adminBadges = badges)) }
        },
        accountBadges = { core.adminAccountBadges(it) },
        grant = { login, badge -> core.adminGrant(login, badge) },
        revoke = { login, badge -> core.adminRevoke(login, badge) },
    )

    /**
     * Removes the account from this device: the core is closed and the vault
     * destroyed, then the app starts as on a new device. The account itself
     * stays on the server; the login and password or the 24 words bring it back.
     */
    fun logOut(eraseOlder: Boolean = false) {
        if (_state.value !is Phase.Chats) return
        // At once: nothing else can be asked of an account that leaves.
        _state.value = Phase.Starting
        val about = current
        syncJob?.cancel()
        channelJob?.cancel()
        adminBadges = null
        viewModelScope.launch {
            dropWork()
            core.close()
            var problem: Problem? = null
            if (eraseOlder) for (older in vault.setAside()) try {
                vault.eraseAside(older.id)
            } catch (f: VaultFailure) {
                problem = vaultProblem(f)
            }
            _state.value = eraseVault(about)
            if (problem != null) _setAside.update { it.copy(problem = problem) }
        }
    }

    /** The user's call transport; Tor only while the Tor switch is on. */
    private fun offeredTransport() = if (_useTor.value) callTransport else CallTransport.Direct

    /** Calls the open conversation's contact; the first time, the page before the call asks how. */
    fun startCall(kind: CallKind) {
        openCallPage(kind)
        if (values.rows[ROUTE_CHOSEN_ROW] == 1) placeCall()
    }

    private fun openCallPage(kind: CallKind) = chats { s ->
        val o = s.open ?: return@chats s
        s.copy(call = CallState(o.contact.id, o.contact.displayName, kind, CallStage.PreJoin, offeredTransport(), torAvailable = _useTor.value, contactVerified = o.contact.verified, contactKeyChanged = o.contact.keyChanged, contactCheckFailed = o.contact.checkFailed, groupCall = o.contact.group != null, ownRole = o.contact.group?.ownRole, waitingRoom = values.rows[WAITING_ROW] == 1))
    }.also { loadSelfView() }

    /** The self view as the user left it on this device. */
    private fun loadSelfView() {
        viewModelScope.launch { attempt { val v = core.callSelfView(); call { it.copy(selfViewHidden = v.hidden, selfCorner = v.corner) } } }
    }

    /** The waiting-room choice of the pre-join screen; a plain member's core refuses it. */
    fun setWaitingRoom(enabled: Boolean) {
        keep(values.copy(rows = values.rows + (WAITING_ROW to if (enabled) 1 else 0)))
        call { it.copy(waitingRoom = enabled) }
    }

    private var askingMic = false

    /** Places the call through the core and joins its Studio connection while it rings. */
    fun placeCall() {
        val c = (_state.value as? Phase.Chats)?.call?.takeIf { it.stage == CallStage.PreJoin && it.id == null } ?: return
        if (askingMic) return
        askingMic = true
        viewModelScope.launch {
            // Before anything rings: without the microphone the call would be silent both ways.
            val mic = try { askCallMic() } finally { askingMic = false }
            call { it.copy(micRefused = !mic) }
            // Left the page while the system's question was up: nothing to place.
            val now = (_state.value as? Phase.Chats)?.call
            if (!mic || now?.stage != CallStage.PreJoin || now.contact != c.contact) return@launch
            chooseRoute(now)
            call { it.copy(stage = CallStage.Outgoing) }
            attempt {
                val id = try {
                    if (c.waitingRoom && c.groupCall) {
                        core.startCallWithWaitingRoom(c.contact, c.kind == CallKind.Video)
                    } else {
                        core.startCall(c.contact, c.kind == CallKind.Video)
                    }
                } catch (f: CoreFailure.KeyUnconfirmed) {
                    closeCall()
                    throw f
                }
                call { it.copy(id = id) }
                save()
                followCall(id)
            }
        }
    }

    /** With Tor switched off only one way is offered: what was chosen for when it is on stays. */
    private fun chooseRoute(c: CallState) {
        if (c.torAvailable) callTransport = c.transport
        keep(values.copy(rows = values.rows + (ROUTE_CHOSEN_ROW to 1) + (if (c.torAvailable) mapOf(TRANSPORT_ROW to c.transport.row) else emptyMap())))
    }

    fun acceptCall() {
        val id = (_state.value as? Phase.Chats)?.call?.takeIf { it.stage == CallStage.Incoming }?.id ?: return
        if (askingMic) return
        askingMic = true
        viewModelScope.launch {
            val mic = try { askCallMic() } finally { askingMic = false }
            call { it.copy(micRefused = !mic) }
            val now = (_state.value as? Phase.Chats)?.call
            if (!mic || now?.stage != CallStage.Incoming || now.id != id) return@launch
            call { it.copy(stage = CallStage.Active) }
            attempt {
                try {
                    core.acceptCall(id)
                } catch (f: CoreFailure.KeyUnconfirmed) {
                    call { if (it.id == id) it.copy(stage = CallStage.Incoming) else it }
                    throw f
                }
                val host = core.callHostInfo(id)
                call { it.copy(host = host, stage = if (host != null && !host.canJoin) CallStage.Waiting else CallStage.Active) }
                when {
                    host == null || host.canJoin -> followCall(id)
                    host.mustAsk -> core.sendJoinRequest(id)
                }
                save()
            }
        }
    }

    fun hangUp() {
        val c = (_state.value as? Phase.Chats)?.call ?: return
        if (c.sharing) stopSharing(null)
        call { it.hangUp() }
        callJob?.cancel()
        callJob = null
        val id = c.id ?: return
        viewModelScope.launch {
            attempt {
                if (c.stage == CallStage.Incoming) core.declineCall(id) else core.hangUp(id)
                save()
            }
        }
    }

    fun toggleMic() {
        call { it.toggleMic() }
        sendCallMedia()
    }

    /** Host controls: the core checks the role and roster again; the view is read again after each. */
    private fun hostCall(action: suspend (com.getqxchat.ui.core.CallId) -> Unit) {
        val id = (_state.value as? Phase.Chats)?.call?.id ?: return
        viewModelScope.launch {
            attempt {
                action(id)
                val current = (_state.value as? Phase.Chats)?.call
                val host = core.callHostInfo(id)
                val members = if (current?.groupCall == true) core.groupMembers(current.contact) else emptyList()
                call { if (it.id == id) it.copy(host = host, members = members) else it }
            }
        }
    }

    fun admitToCall(member: com.getqxchat.ui.core.MemberId) = hostCall { core.admitToCall(it, member) }

    fun denyFromCall(member: com.getqxchat.ui.core.MemberId) = hostCall { core.denyFromCall(it, member) }

    fun removeFromCall(member: com.getqxchat.ui.core.MemberId) = hostCall { core.removeFromCall(it, member) }

    fun muteAllInCall() = hostCall { core.muteAllInCall(it) }

    fun toggleCamera() {
        call { it.toggleCamera() }
        sendCallMedia()
    }

    private fun sendCallMedia() {
        val c = (_state.value as? Phase.Chats)?.call?.takeIf { it.stage == CallStage.Active && callJob != null } ?: return
        viewModelScope.launch { attempt { core.setCallMedia(c.micOn, c.cameraOn) } }
    }

    // One Studio connection at a time: joined once the call is placed or
    // accepted, synced until the call ends. A refused join is retried
    // during the feed's next syncs (the first call token comes with a refill).
    private fun followCall(id: com.getqxchat.ui.core.CallId) {
        callJob?.cancel()
        callJob = viewModelScope.launch {
            var retry = RETRY_MIN_MS
            while (currentCoroutineContext().isActive) {
                val joined = try {
                    core.connectCall(id)
                    true
                } catch (_: CoreFailure) {
                    false
                }
                if (joined) break
                delay(retry)
                retry = (retry * 2).coerceAtMost(RETRY_MAX_MS)
            }
            val sound = launch { callSound() }
            while (currentCoroutineContext().isActive) {
                val running = try {
                    core.syncCall(CALL_IDLE_MS)
                } catch (_: CoreFailure) {
                    false
                }
                val alarms = deliver(core.takeEvents())
                if (alarms.isNotEmpty()) chats { s -> s.copy(alarms = (s.alarms + alarms).distinct().takeLast(MAX_ALARMS)) }
                // the members are read again after every sync; a roster event only would read less.
                if ((_state.value as? Phase.Chats)?.call?.group == true) {
                    val peers = try { core.callPeers(id) } catch (_: CoreFailure) { null }
                    if (peers != null) call { if (it.id == id) it.copy(others = membersOf(peers, it.refusedPeers)) else it }
                }
                if (!running) {
                    call { if (it.id == id) it.hangUp() else it }
                    sound.cancel()
                    break
                }
            }
        }
    }

    /**
     * The call's sound while the call connection runs: the microphone
     * out while it is on (a muted one sends no audio, as the web), the
     * members' voices to the speaker. The core decrypts and verifies every
     * frame; a refused member's never come out of it.
     */
    private suspend fun callSound() {
        val open = openCallAudio ?: return
        val c = (_state.value as? Phase.Chats)?.call ?: return
        val sound = try {
            core.startCallSound(c.transport == CallTransport.Tor, c.others.size)
        } catch (_: CoreFailure) {
            return
        }
        val device = open()
        if (device == null) {
            sound.end()
            return
        }
        try {
            coroutineScope {
                launch(Dispatchers.IO) {
                    val pcm = ShortArray(com.getqxchat.ui.core.CALL_SOUND_SAMPLES)
                    while (isActive && device.read(pcm)) {
                        val micOn = (_state.value as? Phase.Chats)?.call?.micOn == true
                        if (micOn && !sound.send(pcm)) break
                    }
                }
                launch(Dispatchers.IO) {
                    while (isActive) device.play((sound.receive() ?: break).second)
                }
            }
        } finally {
            sound.end()
            device.close()
        }
    }

    /** Notifies, follows calls and the device list; returns the alarms for the caller to show. */
    private suspend fun deliver(events: com.getqxchat.ui.core.CoreEvents): List<com.getqxchat.ui.core.Alarm> {
        // The open chat is on screen: nothing to notify about it.
        groupsChanged += events.groupsChanged
        return deliverEvents(events, (_state.value as? Phase.Chats)?.open?.contact?.id, notify, ::onCallEvent, ::refreshDevices)
    }

    private fun onCallEvent(e: CallEvent) {
        if (e is CallEvent.Missed || (e is CallEvent.Phase && e.phase == CallPhase.Ended)) loadCallLog()
        when (e) {
            is CallEvent.Missed -> Unit
            is CallEvent.Incoming -> chats { s ->
                if (s.call != null) return@chats s
                val contact = s.contacts.firstOrNull { it.id == e.contact } ?: return@chats s
                val kind = if (e.video) CallKind.Video else CallKind.Voice
                s.copy(call = CallState(contact.id, contact.displayName, kind, CallStage.Incoming, offeredTransport(), id = e.call, torAvailable = _useTor.value, contactVerified = contact.verified, contactKeyChanged = contact.keyChanged, contactCheckFailed = contact.checkFailed, groupCall = contact.group != null))
            }.also { loadSelfView() }
            is CallEvent.Phase -> call { c ->
                if (c.id != e.call) return@call c
                when (e.phase) {
                    CallPhase.Active -> c.copy(stage = CallStage.Active)
                    CallPhase.Ended -> c.hangUp()
                    CallPhase.Ringing, CallPhase.Calling, CallPhase.Connecting -> c
                }
            }
            // A group's members are read whole from the core after the sync (followCall).
            is CallEvent.PeerMedia -> call { c -> if (c.id == e.call && !c.group) c.copy(peerMuted = !e.microphone) else c }
            // A refusal stays: a later announcement does not clear it.
            is CallEvent.PeerTrust -> call { c ->
                when {
                    c.id != e.call -> c
                    c.group -> if (e.verified) c else c.copy(refusedPeers = c.refusedPeers + e.peer, others = c.others.map { m -> if (m.peer == e.peer) m.copy(verified = false, keyChanged = true, micOn = false, cameraOn = false, sharing = false) else m })
                    else -> c.copy(peerAnnounced = c.peerAnnounced || e.verified, peerRefused = c.peerRefused || !e.verified)
                }
            }
            is CallEvent.Roster -> Unit
            is CallEvent.ScreenAdmitted -> if (!e.admitted) stopSharing(ShareProblem.Refused)
            is CallEvent.Host -> viewModelScope.launch {
                attempt {
                    val current = (_state.value as? Phase.Chats)?.call
                    val host = core.callHostInfo(e.call)
                    val members = if (current?.groupCall == true) core.groupMembers(current.contact) else emptyList()
                    call { if (it.id == e.call) it.copy(host = host, members = members) else it }
                    when (e.event) {
                        com.getqxchat.ui.core.CallHostEvent.Admitted -> {
                            call { if (it.id == e.call) it.copy(stage = CallStage.Active) else it }
                            followCall(e.call)
                        }
                        is com.getqxchat.ui.core.CallHostEvent.MuteRequested -> {
                            call { if (it.id == e.call && it.micOn) it.toggleMic() else it }
                            sendCallMedia()
                        }
                        com.getqxchat.ui.core.CallHostEvent.Denied, com.getqxchat.ui.core.CallHostEvent.KeyStalled -> hangUp()
                        com.getqxchat.ui.core.CallHostEvent.Moved -> followCall(e.call)
                        com.getqxchat.ui.core.CallHostEvent.WaitingChanged, com.getqxchat.ui.core.CallHostEvent.Removed -> Unit
                    }
                }
            }
        }
    }

    private val _callLog = MutableStateFlow<List<com.getqxchat.ui.core.CallLogEntry>>(emptyList())

    /** This device's call history, newest first; read again when a call ends. */
    val callLog: StateFlow<List<com.getqxchat.ui.core.CallLogEntry>> = _callLog

    fun loadCallLog() {
        viewModelScope.launch { attempt { _callLog.value = core.callLog() } }
    }

    fun deleteCallLogEntry(id: com.getqxchat.ui.core.CallId) = editCallLog { core.deleteCallLogEntry(id) }

    fun clearCallLog() = editCallLog { core.clearCallLog() }

    private fun editCallLog(change: suspend () -> Unit) {
        viewModelScope.launch {
            attempt {
                change()
                save()
                _callLog.value = core.callLog()
            }
        }
    }

    /** Call back from the history: the chat opens, then [startCall]; [atOnce] places it even before a way was ever chosen. */
    fun callBack(contact: ContactId, kind: CallKind, atOnce: Boolean = false) {
        openConversation(contact)
        startCall(kind)
        if (atOnce) placeCall()
    }

    private var capture: com.getqxchat.ui.core.ScreenCapture? = null

    /** The share button: opens the share sheet, or stops a running share. */
    fun toggleSharing() {
        val c = (_state.value as? Phase.Chats)?.call ?: return
        if (c.sharing) stopSharing(null) else call { it.copy(shareSheet = true, shareProblem = null) }
    }

    /**
     * Starts the platform's capture at [preset] (its consent dialog first).
     * The app has no call media path yet: the capture feeds our own tile
     * only, and the other members are told nothing.
     */
    fun startSharing(preset: ScreenPreset, platform: com.getqxchat.ui.core.ScreenCapture?) {
        val c = (_state.value as? Phase.Chats)?.call?.takeIf { it.stage == CallStage.Active && !it.sharing && !it.shareAsking } ?: return
        call { it.copy(screenPreset = preset, shareAsking = true, shareProblem = null) }
        viewModelScope.launch {
            val result = platform?.start(preset.height, preset.fps) ?: com.getqxchat.ui.core.ScreenCaptureResult.Failed
            val problem = when (result) {
                com.getqxchat.ui.core.ScreenCaptureResult.Started -> null
                com.getqxchat.ui.core.ScreenCaptureResult.Denied -> ShareProblem.Denied
                com.getqxchat.ui.core.ScreenCaptureResult.Failed -> ShareProblem.Failed
            }
            // The call ended while the system asked.
            if (problem == null && (_state.value as? Phase.Chats)?.call?.id != c.id) {
                platform?.stop()
                return@launch
            }
            if (problem == null) {
                capture = platform
                platform?.onLost = { stopSharing(ShareProblem.Lost) }
            }
            call { it.copy(shareAsking = false, sharing = problem == null, shareSheet = problem != null, shareProblem = problem) }
        }
    }

    /** Ends our share; [problem] says why when it was not the user. */
    fun stopSharing(problem: ShareProblem?) {
        capture?.let { it.onLost = null; it.stop() }
        capture = null
        call { it.copy(sharing = false, shareAsking = false, shareSheet = problem != null, shareProblem = problem) }
    }

    fun setCallTransport(t: CallTransport) = call { it.withTransport(t) }

    fun closeCall() = chats { it.copy(call = null) }

    fun dockCall(docked: Boolean) = call { it.copy(docked = docked) }

    /** Changes what the call screen shows (layout, panel, self view); nothing is sent. The self view is kept for this device. */
    fun updateCall(change: (CallState) -> CallState) {
        val before = (_state.value as? Phase.Chats)?.call ?: return
        call(change)
        val after = (_state.value as? Phase.Chats)?.call ?: return
        if (before.selfViewHidden != after.selfViewHidden || before.selfCorner != after.selfCorner) {
            val view = SelfView(after.selfViewHidden, after.selfCorner)
            viewModelScope.launch { attempt { core.setCallSelfView(view); save() } }
        }
    }

    /** Shows the public channel and follows it while it stays open. */
    fun openChannel() {
        val chats = _state.value as? Phase.Chats ?: return
        if (!chats.hasChannel) return
        chats { it.copy(channel = ChannelView(null, ChannelHealth.Ok, emptyList(), Connection.Connecting)) }
        followChannel()
    }

    fun closeChannel() {
        channelJob?.cancel()
        channelJob = null
        chats { it.copy(channel = null) }
        viewModelScope.launch { attempt { core.closeChannel() } }
    }

    /** After a split view: reads the channel again from its first post. */
    fun readChannelAgain() {
        viewModelScope.launch {
            attempt {
                core.acknowledgeChannelSplitView()
                save()
                followChannel()
            }
        }
    }

    private fun followChannel() {
        channelJob?.cancel()
        channelJob = viewModelScope.launch { channelLoop() }
    }

    // One subscription token per opening: a closed connection is opened
    // again only after a delay that grows while it keeps failing.
    private suspend fun channelLoop() {
        var retry = RETRY_MIN_MS
        var connected = false
        showChannel(Connection.Connecting)
        while (currentCoroutineContext().isActive) {
            val online = try {
                if (!connected) {
                    core.openChannel()
                    connected = true
                }
                connected = core.syncChannel(SYNC_IDLE_MS)
                connected
            } catch (_: CoreFailure) {
                connected = false
                false
            }
            save()
            // A split view stops the reading until the user reads the channel again.
            if (showChannel(if (online) Connection.Online else Connection.Offline) == ChannelHealth.SplitView) return
            if (online) {
                retry = RETRY_MIN_MS
            } else {
                delay(retry)
                retry = (retry * 2).coerceAtMost(RETRY_MAX_MS)
            }
        }
    }

    private suspend fun showChannel(connection: Connection): ChannelHealth? = try {
        core.channelStatus()?.also { status ->
            val posts = core.channelPosts(CHANNEL_POSTS)
            chats { s -> s.copy(channel = s.channel?.copy(name = status.name, health = status.health, posts = posts, connection = connection)) }
        }?.health
    } catch (f: CoreFailure) {
        chats { it.copy(problem = problemOf(f)) }
        null
    }

    private inline fun call(change: (CallState) -> CallState) = chats { s -> s.copy(call = s.call?.let(change)) }

    fun dismissProblem() {
        when (_state.value) {
            is Phase.Onboarding -> onboarding { it.copy(problem = null) }
            is Phase.RecoverySetup -> recovery { it.copy(problem = null) }
            is Phase.Chats -> chats { it.copy(problem = null) }
            is Phase.CreateVault -> creating { it.copy(problem = null) }
            is Phase.Locked -> locked { it.copy(problem = null) }
            Phase.Starting, is Phase.Unavailable, is Phase.StateCorrupted, is Phase.EraseFailed -> Unit
        }
    }

    // Changes since the last save are lost when the model is cleared while
    // the sync loop has not saved them yet (it saves after every sync).
    override fun onCleared() = close()

    /** Stops the loops and the core; for a model kept outside a ViewModelStore (see [ModelHolder]). */
    fun close() {
        syncJob?.cancel()
        callJob?.cancel()
        pairJob?.cancel()
        channelJob?.cancel()
        keepPassword(null)
        keepInvitation(null)
        (_state.value as? Phase.RecoverySetup)?.words?.close()
        if (::core.isInitialized) core.close()
    }

    private fun keepPassword(secret: Secret?) {
        if (password !== secret) password?.close()
        password = secret
    }

    /** Writes what changed to the vault; a failure is shown and retried later. */
    private suspend fun save() {
        try {
            core.persist()
        } catch (_: VaultFailure) {
            when (_state.value) {
                is Phase.Chats -> chats { it.copy(problem = Problem.SaveFailed) }
                is Phase.Onboarding -> onboarding { it.copy(problem = Problem.SaveFailed) }
                is Phase.RecoverySetup -> recovery { it.copy(problem = Problem.SaveFailed) }
                else -> Unit
            }
        }
    }

    /** [made]: the account was made just now, so no other words were ever shown for it. */
    private suspend fun afterSignIn(made: Boolean = false) {
        save()
        if (core.recoveryRequired()) {
            val words = core.recoveryGenerate()
            _state.value = Phase.RecoverySetup(words.words, words.confirm, RecoveryStep.Write, Work.Idle, null, again = !made)
        } else {
            keepPassword(null)
            enterChats()
        }
    }

    private suspend fun enterChats() {
        values = core.appValues()
        _screenPrivacy.value = screenPrivacyOf(values.rows)
        voiceKbps = core.settings().voiceBitrate.kbits
        callTransport = CallTransport.entries.firstOrNull { it.row == values.rows[TRANSPORT_ROW] } ?: CallTransport.Direct
        _chatThemes.value = values.chats.mapNotNull { (id, v) -> v.theme?.let { id to it } }.toMap()
        _state.value = Phase.Chats(
            me = core.displayName(),
            contacts = conversations(),
            connection = Connection.Connecting,
            splitView = core.feedSplitView(),
            hasChannel = core.channelStatus() != null,
            alarms = emptyList(),
            open = null,
            invite = null,
            safety = null,
            problem = null,
            repairs = core.storeRepairs().takeIf { it != StoreRepairs(0, 0, 0, false) },
        )
        declineInvitation()
        decoded.clear()
        inviteLink = null
        readMe()
        syncJob?.cancel()
        syncJob = viewModelScope.launch { syncLoop() }
    }

    private suspend fun syncLoop() {
        var retry = RETRY_MIN_MS
        while (viewModelScope.isActive) {
            val online = try {
                core.sync(SYNC_IDLE_MS)
                save()
                refreshIfMoved()
                true
            } catch (_: CoreFailure) {
                // A refused feed or a refill not yet possible clears on a
                // later sync; the user sees "offline" meanwhile.
                false
            }
            chats { it.copy(connection = if (online) Connection.Online else Connection.Offline) }
            if (online) {
                retry = RETRY_MIN_MS
            } else {
                delay(retry)
                retry = (retry * 2).coerceAtMost(RETRY_MAX_MS)
            }
        }
    }

    /** Each group's image as last read; dropped when the group changes, read again at the next refresh. */
    private val groupImages = mutableMapOf<ContactId, ByteArray?>()
    private val groupsChanged = mutableSetOf<ContactId>()

    private suspend fun withImages(contacts: List<Contact>): List<Contact> = contacts.map { c ->
        val group = c.group ?: return@map c
        val image = groupImages.getOrPut(c.id) { runCatching { core.groupAbout(c.id)?.image }.getOrNull() }
        c.copy(group = group.copy(image = image))
    }

    private class Shown(val id: Any, val picture: Picture)

    /** Pictures as last decoded, by what they were decoded from. */
    private val decoded = mutableMapOf<ContactId, Shown>()

    /** Reads what changed only; a picture that does not decode is left out. */
    private suspend fun picturesOf(contacts: List<Contact>): Map<ContactId, Picture> {
        decoded.keys.retainAll(contacts.mapTo(mutableSetOf()) { it.id })
        for (c in contacts) {
            val before = decoded[c.id]
            val found: Pair<Any, ByteArray?>? = if (c.group != null) {
                c.group.image?.let { it to it }
            } else {
                try { core.contactPicture(c.id, before?.id as? String)?.let { it.id to it.image } } catch (_: CoreFailure) { continue }
            }
            when {
                found == null -> decoded.remove(c.id)
                found.first == before?.id -> Unit
                // On its way: the one shown stays.
                else -> found.second?.let { bytes -> pictureOf(bytes)?.let { decoded[c.id] = Shown(found.first, it) } ?: decoded.remove(c.id) }
            }
        }
        return decoded.mapValues { it.value.picture }
    }

    private suspend fun pictureOf(bytes: ByteArray): Picture? =
        withContext(Dispatchers.Default) { runCatching { Picture(bytes.decodeToImageBitmap()) }.getOrNull() }

    /** Our own picture and status, for the title row and the rail. */
    private suspend fun readMe() {
        try {
            val picture = core.ownAvatar()?.let { pictureOf(it) }
            val status = core.ownProfile().status?.takeIf { s -> s.expiresAtMs.let { it == null || it > nowMs() } }
            chats { it.copy(myPicture = picture, myStatus = status?.kind) }
        } catch (_: CoreFailure) {
            // The initials stay.
        }
    }

    /** The chat opened last, which the settings draw a picture of: here so that a screen built again keeps it. */
    var lastOpen: com.getqxchat.ui.state.Conversation? = null

    // kept for this run only; `current_invite()` in the core would give the same link after a restart.
    private var inviteLink: String? = null
    private var inviteMadeAt = 0L
    private var inviteMadeWith = 0

    /** What the empty chat list asks for; failures go back to it. What adds somebody ends even if the list leaves the screen. */
    val pileActions = com.getqxchat.ui.screens.PileActions(
        link = {
            if (!::core.isInitialized) throw CoreFailure.Network
            inviteLink?.takeIf { nowMs() - inviteMadeAt < INVITE_LIFE_MS } ?: kept {
                core.createInvite().also { inviteLink = it; inviteMadeAt = nowMs(); inviteMadeWith = (_state.value as? Phase.Chats)?.contacts?.size ?: 0; save() }
            }
        },
        qr = { core.qrMatrix(it) },
        newCode = { kept { core.createInviteCode().also { save() } } },
        useCode = { code -> kept { added(core.acceptInviteCode(code)) } },
        useLink = { link ->
            // A group's link is asked for in its own sheet: its answer can take days.
            if ("group=" in link) { closeInvite(); openNewGroup(NewGroupMode.Join); joinGroup(link) } else kept { added(core.acceptInvite(link)) }
        },
    )

    /** Runs to its end in the model, whoever waits for it. */
    private suspend fun <T> kept(work: suspend () -> T): T = viewModelScope.async { runCatching { work() } }.await().getOrThrow()

    private fun nowMs() = kotlin.time.Clock.System.now().toEpochMilliseconds()

    private suspend fun added(contact: ContactId) {
        save()
        val contacts = conversations()
        chats { it.copy(contacts = contacts, invite = null) }
        openConversation(contact)
    }

    /** [Core.changes] at the last refresh, and when that was. */
    private var seen = -1
    private var seenAt = kotlin.time.TimeSource.Monotonic.markNow()

    /** After a sync that brought nothing there is nothing to read again; every [REST_MS] everything is, whatever the count says. */
    private suspend fun refreshIfMoved() {
        val events = core.takeEvents()
        val moving = (_state.value as? Phase.Chats)?.open?.attachments?.values.orEmpty().any { it is com.getqxchat.ui.core.AttachmentShown.Sending || it is com.getqxchat.ui.core.AttachmentShown.Fetching }
        val still = core.changes == seen && seen >= 0 && events == com.getqxchat.ui.core.CoreEvents() && !moving
        if (!still || seenAt.elapsedNow().inWholeMilliseconds >= REST_MS) refresh(events)
    }

    private suspend fun refresh(events: com.getqxchat.ui.core.CoreEvents? = null) {
        seen = core.changes
        seenAt = kotlin.time.TimeSource.Monotonic.markNow()
        val alarms = deliver(events ?: core.takeEvents())
        val changed = groupsChanged.toSet().also { groupsChanged.clear() }
        changed.forEach(groupImages::remove)
        val contacts = withImages(conversations())
        // An invitation is used once: somebody new may be who used it, so the next page makes another.
        if (contacts.size > inviteMadeWith) inviteLink = null
        val pictures = picturesOf(contacts)
        memberNames.clear()
        // reads every chat's messages at each sync; a core summary
        // call (TODO(qxp-ffi) `QxpClient::chat_summaries`) replaces this.
        val previews = contacts.mapNotNull { c ->
            val messages = core.messages(c.id)
            val since = values.chat(c.id).readUpToMs ?: startedAt
            messages.lastOrNull()?.let { last ->
                // In a group the row names who wrote last.
                val sender = if (c.group != null && !last.fromMe) senderName(c.id, last.sender) else null
                c.id to last.preview(messages.count { m -> !m.fromMe && m.sentAtMs > since }, group = c.group != null, sender = sender)
            }
        }.toMap()
        val splitView = core.feedSplitView()
        chats { s ->
            val all = (s.alarms + alarms).distinct().takeLast(MAX_ALARMS)
            val open = s.open?.let { o ->
                o.copy(contact = contacts.firstOrNull { it.id == o.contact.id } ?: o.contact, withheld = all.any { it.withholds(o.contact.id) })
            }
            s.copy(contacts = contacts, call = s.call?.following(contacts), alarms = all, splitView = splitView, open = open, previews = previews, flags = flags, pictures = pictures)
        }
        reloadOpen()
        // An open info sheet follows the changes of its group.
        val sheet = (_state.value as? Phase.Chats)?.takeIf { it.group != null }?.open?.contact?.id
        if (sheet != null && sheet in changed) loadGroupSheet(sheet, null)
    }

    /** Member names per group, read once per refresh of the chat list. */
    private val memberNames = mutableMapOf<ContactId, Map<MemberId, String>>()

    private suspend fun senderName(group: ContactId, sender: MemberId?): String? {
        sender ?: return null
        val names = memberNames.getOrPut(group) { core.groupMembers(group).mapNotNull { m -> m.name?.let { m.id to it } }.toMap() }
        return names[sender]
    }

    private suspend fun reloadOpen() {
        val open = (_state.value as? Phase.Chats)?.open ?: return
        val messages = core.messages(open.contact.id)
        // What the open chat shows is read.
        messages.lastOrNull { !it.fromMe }?.let { markRead(open.contact.id, it.sentAtMs) }
        val group = open.contact.group != null && !open.contact.group.removed
        val polls = if (group) {
            messages.filter { it.kind is MessageKind.Poll }.associate { it.id to core.poll(open.contact.id, it.id) }
        } else {
            emptyMap()
        }
        val members = if (group) core.groupMembers(open.contact.id) else emptyList()
        // A shown image is opened once; the others are asked again, they move.
        val shown = open.attachments
        val attachments = messages.filter { it.kind is MessageKind.Attachment }.associate { m ->
            m.id to (shown[m.id]?.takeIf { it is com.getqxchat.ui.core.AttachmentShown.Image || it is com.getqxchat.ui.core.AttachmentShown.Voice } ?: core.attachment(m.id))
        }
        val pins = try { core.pinnedMessages(open.contact.id) } catch (f: CoreFailure) { emptyList() }
        val canPin = try { core.canPinMessages(open.contact.id) } catch (f: CoreFailure) { false }
        val imported = if (open.contact.group != null) null else try { core.importedHistory(open.contact.id) } catch (f: CoreFailure) { null }
        chats { s ->
            if (s.open?.contact?.id == open.contact.id) {
                s.copy(open = s.open.copy(loading = false, messages = messages, polls = polls, members = members, attachments = attachments, pins = pins, canPin = canPin, imported = imported))
            } else {
                s
            }
        }
        val thread = open.thread
        if (thread != null) {
            val replies = core.threadMessages(open.contact.id, thread.root)
            chats { s ->
                val current = s.open?.takeIf { it.contact.id == open.contact.id && it.thread?.root == thread.root }
                if (current == null) s else s.copy(open = current.copy(thread = current.thread?.copy(messages = replies)))
            }
        }
        // The shared media follow the chat: a deleted photo leaves, a download ends.
        if (messages != open.messages || attachments != open.attachments) loadSharedMedia(older = false)
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (f: CoreFailure) {
            chats { it.copy(problem = problemOf(f)) }
        }
    }

    private fun withheld(s: Phase.Chats, id: ContactId) = s.alarms.any { it.withholds(id) }

    private inline fun creating(change: (Phase.CreateVault) -> Phase.CreateVault) =
        _state.update { (it as? Phase.CreateVault)?.let(change) ?: it }

    private inline fun locked(change: (Phase.Locked) -> Phase.Locked) =
        _state.update { (it as? Phase.Locked)?.let(change) ?: it }

    private inline fun onboarding(change: (Phase.Onboarding) -> Phase.Onboarding) =
        _state.update { (it as? Phase.Onboarding)?.let(change) ?: it }

    private inline fun recovery(change: (Phase.RecoverySetup) -> Phase.RecoverySetup) =
        _state.update { (it as? Phase.RecoverySetup)?.let(change) ?: it }

    private inline fun chats(change: (Phase.Chats) -> Phase.Chats) =
        _state.update { (it as? Phase.Chats)?.let(change) ?: it }

    private inline fun newGroup(change: (NewGroupSheet) -> NewGroupSheet) =
        chats { s -> s.newGroup?.let { s.copy(newGroup = change(it)) } ?: s }

    private inline fun invite(change: (InviteSheet) -> InviteSheet) =
        chats { s -> s.invite?.let { s.copy(invite = change(it)) } ?: s }

    private val _searchAsked = MutableStateFlow(false)

    /** A key asked for the search over every message; the screen opens it and answers with [searchShown]. */
    val searchAsked: StateFlow<Boolean> = _searchAsked.asStateFlow()

    fun requestSearch() { _searchAsked.value = true }

    fun searchShown() { _searchAsked.value = false }

    /** The core's local message search; [contact] limits it to one conversation. */
    suspend fun search(text: String, contact: ContactId?, limit: Int, offset: Int): List<com.getqxchat.ui.core.SearchHit> =
        core.search(text, contact, limit, offset)

    /** Opens [contact] if it is not the open conversation and scrolls to [message] once it is shown. */
    fun openSearchHit(contact: ContactId, message: MessageId) {
        val chats = _state.value as? Phase.Chats ?: return
        if (chats.open?.contact?.id != contact) openConversation(contact)
        chats { s -> s.copy(open = s.open?.takeIf { it.contact.id == contact }?.copy(jumpTo = message) ?: s.open) }
    }

    /** The screen has scrolled to the message [openSearchHit] asked for. */
    fun jumpDone() = chats { s -> s.copy(open = s.open?.copy(jumpTo = null)) }
}

private fun com.getqxchat.ui.core.Alarm.withholds(id: ContactId) = kind == AlarmKind.MessageWithheld && contact == id

private fun Secret?.closeAll(other: Secret?) {
    this?.close()
    other?.close()
}

internal fun problemOf(f: CoreFailure): Problem = when (f) {
    CoreFailure.AuthFailed -> Problem.WrongCredentials
    CoreFailure.LoginTaken -> Problem.LoginTaken
    CoreFailure.NotFound -> Problem.CodeNotFound
    CoreFailure.Network -> Problem.Network
    CoreFailure.Quota -> Problem.Quota
    CoreFailure.Busy -> Problem.Busy
    is CoreFailure.KeyUnconfirmed -> Problem.KeyUnconfirmed
    CoreFailure.Storage -> Problem.ReadFailed
    CoreFailure.Invalid, CoreFailure.Conflict, is CoreFailure.ConfigRefused, is CoreFailure.Other, CoreFailure.StateCorrupted,
    CoreFailure.NotProduction -> Problem.Unexpected
    // What this core does not know, a newer one does.
    CoreFailure.Unsupported -> Problem.UpdateNeeded
}

internal fun vaultProblem(f: VaultFailure): Problem = when (f) {
    VaultFailure.WrongPassphrase -> Problem.WrongPassphrase
    VaultFailure.WeakPassphrase -> Problem.WeakPassphrase
    VaultFailure.Cancelled -> Problem.UnlockCancelled
    VaultFailure.WriteFailed, VaultFailure.EraseNotBegun, VaultFailure.EraseNotEnded -> Problem.SaveFailed
    VaultFailure.NotCounted -> Problem.NotCounted
    VaultFailure.ReadFailed -> Problem.ReadFailed
    VaultFailure.WrongPin -> Problem.WrongPin
    VaultFailure.WeakPin -> Problem.WeakPin
    VaultFailure.OnlyPassphrase -> Problem.OnlyPassphrase
    VaultFailure.LastTry -> Problem.LastTry
    VaultFailure.Erased -> Problem.Erased
    VaultFailure.NoSecureHardware -> Problem.NoSecureHardware
    VaultFailure.KeyLost -> Problem.MethodLost
    VaultFailure.PassphraseOpens -> Problem.KeyNotGiven
    VaultFailure.NoPassphrase -> Problem.PassphraseLost
    is VaultFailure.Wait, VaultFailure.Unreadable, VaultFailure.Newer -> Problem.Unexpected
}
