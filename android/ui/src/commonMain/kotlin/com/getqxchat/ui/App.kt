package com.getqxchat.ui

import androidx.compose.ui.draw.clipToBounds
import com.getqxchat.ui.state.Conversation
import com.getqxchat.ui.screens.VERIFIED_GREEN
import com.getqxchat.ui.screens.MiniPlayer
import com.getqxchat.ui.screens.LocalVoicePlayback
import com.getqxchat.ui.screens.VoicePlayback
import com.getqxchat.ui.screens.Round
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import com.getqxchat.ui.theme.Sheet
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.screens.MatchedPage
import com.getqxchat.ui.screens.SafetyContent
import com.getqxchat.ui.screens.matchedSheet
import com.getqxchat.ui.screens.verifySheet
import androidx.compose.runtime.key
import com.getqxchat.ui.screens.VerifyFaces
import com.getqxchat.ui.theme.chatSheet
import com.getqxchat.ui.screens.onTop
import com.getqxchat.ui.screens.UnderCall
import com.getqxchat.ui.screens.CallLook
import com.getqxchat.ui.screens.ChannelsPane
import com.getqxchat.ui.screens.DeleteAccountActions
import com.getqxchat.ui.screens.DeleteAccountBottomSheet
import com.getqxchat.ui.screens.GroupActions
import com.getqxchat.ui.screens.GroupPage
import com.getqxchat.ui.screens.PairingActions
import com.getqxchat.ui.screens.PairingSheetHost
import com.getqxchat.ui.screens.LocalEmojiPrefs
import com.getqxchat.ui.screens.LocalSheetShift
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.screens.NewGroupActions
import com.getqxchat.ui.screens.NewGroupPage
import com.getqxchat.ui.screens.newGroupSheet
import com.getqxchat.ui.screens.search.Found
import com.getqxchat.ui.screens.search.SearchActions
import com.getqxchat.ui.screens.search.SearchChats
import com.getqxchat.ui.screens.search.SearchModel
import com.getqxchat.ui.screens.search.SearchPage
import com.getqxchat.ui.screens.search.SearchScope
import com.getqxchat.ui.screens.saved.KeptChat
import com.getqxchat.ui.screens.saved.KeptPage
import com.getqxchat.ui.state.NewGroupMode
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import com.getqxchat.ui.screens.AdaptiveHome
import com.getqxchat.ui.screens.AsideActions
import com.getqxchat.ui.screens.EraseFailedScreen
import com.getqxchat.ui.screens.ProfileActions
import com.getqxchat.ui.screens.ProfilePane
import com.getqxchat.ui.screens.ProfileSheet
import com.getqxchat.ui.screens.widthClass
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import com.getqxchat.ui.screens.ChatList
import com.getqxchat.ui.screens.Destination
import com.getqxchat.ui.screens.PeopleActions
import com.getqxchat.ui.screens.chatOrder
import com.getqxchat.ui.screens.PeoplePane
import com.getqxchat.ui.screens.SettingsAround
import com.getqxchat.ui.screens.PersonPage
import com.getqxchat.ui.screens.peopleOf
import com.getqxchat.ui.screens.callhist.CallHistoryActions
import com.getqxchat.ui.screens.callhist.CallHistoryPane
import com.getqxchat.ui.screens.callhist.CallPeople
import com.getqxchat.ui.screens.callhist.CallPersonPage
import com.getqxchat.ui.screens.callhist.callSheet
import com.getqxchat.ui.screens.callhist.chosenCall
import com.getqxchat.ui.screens.callhist.shownCalls
import com.getqxchat.ui.screens.SettingsList
import com.getqxchat.ui.screens.SettingsSection
import com.getqxchat.ui.screens.SettingsSectionScreen
import com.getqxchat.ui.screens.WidthClass
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.graphics.Color
import com.getqxchat.ui.screens.Me
import com.getqxchat.ui.screens.pileGround
import com.getqxchat.ui.screens.unreadTotal
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.getqxchat.ui.core.AlarmKind
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.screens.CallActions
import com.getqxchat.ui.screens.CallScreen
import com.getqxchat.ui.screens.LocalPlatform
import com.getqxchat.ui.screens.ChannelActions
import com.getqxchat.ui.screens.ChannelScreen
import com.getqxchat.ui.screens.SettingsActions
import com.getqxchat.ui.screens.ChatsActions
import com.getqxchat.ui.screens.ConversationActions
import com.getqxchat.ui.screens.ConversationScreen
import com.getqxchat.ui.state.Connection
import com.getqxchat.ui.screens.pageSheet
import com.getqxchat.ui.screens.ChatThemeSheet
import com.getqxchat.ui.screens.CreateVaultScreen
import com.getqxchat.ui.screens.InvitePage
import com.getqxchat.ui.screens.KeyQuestionSheet
import com.getqxchat.ui.screens.LocalLockScope
import com.getqxchat.ui.screens.LockedScreen
import com.getqxchat.ui.screens.OnboardingActions
import com.getqxchat.ui.screens.OnboardingScreen
import com.getqxchat.ui.screens.OpenLine
import com.getqxchat.ui.screens.RecoveryActions
import com.getqxchat.ui.screens.RecoveryScreen
import com.getqxchat.ui.screens.SafetyActions
import com.getqxchat.ui.screens.SharedMediaActions
import com.getqxchat.ui.screens.SharedMediaBottomSheet
import com.getqxchat.ui.screens.StartingScreen
import com.getqxchat.ui.screens.StateCorruptedScreen
import com.getqxchat.ui.screens.UnreadableActions
import com.getqxchat.ui.screens.UnavailableScreen
import com.getqxchat.ui.screens.UnsignedReleaseBanner
import com.getqxchat.ui.screens.ProtectionSheet
import com.getqxchat.ui.screens.VaultActions
import com.getqxchat.ui.screens.CubeHost
import com.getqxchat.ui.screens.LocalPageShown
import com.getqxchat.ui.state.AppModel
import com.getqxchat.ui.state.Phase
import com.getqxchat.ui.state.showsSecrets
import com.getqxchat.ui.theme.LocalCalmMotion
import com.getqxchat.ui.theme.MotionTokens
import com.getqxchat.ui.theme.QxTheme
import com.getqxchat.ui.theme.isDark
import com.getqxchat.ui.theme.systemContrast
import com.getqxchat.ui.theme.decodeWallpaper
import androidx.compose.ui.graphics.ImageBitmap
import com.getqxchat.ui.theme.SpaceTokens

/**
 * The whole app for one [AppModel]; the caller wraps it in `QxTheme`.
 * [secureWindow] is told whether the screen shows a secret, so the
 * platform can keep it out of screenshots and the recent-apps preview.
 */
@Composable
fun QxChatApp(model: AppModel<*>, secureWindow: (Boolean) -> Unit = {}) {
    val phase by model.state.collectAsStateWithLifecycle()
    QxChatWindow(phase, model, secureWindow)
}

/** The chat wallpaper picture of [model], decoded once per change; null when there is none or it does not decode. */
@Composable
fun rememberWallpaper(model: AppModel<*>): ImageBitmap? {
    val bytes by model.wallpaper.collectAsState()
    return remember(bytes) { bytes?.let(::decodeWallpaper) }
}

@Composable
internal fun QxChatWindow(phase: Phase, model: AppModel<*>, secureWindow: (Boolean) -> Unit) {
    // A screen with a secret still fades out after the phase moved on, so
    // the window stays protected until that screen has left composition.
    var secretsOnScreen by remember { mutableIntStateOf(0) }
    val secure = phase.showsSecrets() || secretsOnScreen > 0
    // Before the frame is drawn, not after it, so no frame with a secret
    // is ever drawn into an unprotected window.
    SideEffect { secureWindow(secure) }
    QxChatContent(phase, model) { shown -> secretsOnScreen += if (shown) 1 else -1 }
}

@Composable
fun QxChatContent(phase: Phase, model: AppModel<*>, secretShown: (Boolean) -> Unit = {}) {
    // Not the lifecycle-aware collector: this content is also drawn without a lifecycle (tests, previews).
    val unsigned by model.unsignedRelease.collectAsState()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize()) {
            if (unsigned) UnsignedReleaseBanner()
            val calm = LocalCalmMotion.current
            // Clipped: a page's header goes on 120 dp above itself, behind the clock, and must stop under a banner.
            Box(Modifier.weight(1f).clipToBounds()) { CubeHost { AnimatedContent(
                targetState = phase,
                modifier = Modifier.fillMaxSize().then(if (unsigned) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                contentKey = { it::class },
                transitionSpec = {
                    // Unlocked: the panel goes down into the foot, and what was behind it fades over the chats.
                    val opens = !calm && initialState is Phase.Locked && targetState is Phase.Chats
                    if (opens) {
                        (EnterTransition.None togetherWith fadeOut(tween(200, delayMillis = 90))).apply { targetContentZIndex = -1f }
                    } else {
                        fadeIn(MotionTokens.DefaultEffects.spec()) togetherWith fadeOut(MotionTokens.FastEffects.spec())
                    }
                },
            ) { p -> CompositionLocalProvider(LocalPageShown provides (transition.targetState == EnterExitState.Visible), LocalLockScope provides this) {
                if (p.showsSecrets()) {
                    DisposableEffect(Unit) {
                        secretShown(true)
                        onDispose { secretShown(false) }
                    }
                }
                when (p) {
                    Phase.Starting -> StartingScreen()
                    is Phase.Unavailable -> UnavailableScreen(p.failure, model::startAgain)
                    is Phase.CreateVault -> CreateVaultScreen(p, vaultActions(model, asideActions(model)), onboardingActions(model))
                    is Phase.Locked -> LockedScreen(p, vaultActions(model, null))
                    is Phase.StateCorrupted -> StateCorruptedScreen(p, UnreadableActions(model::tryAgain, model::readableMessages, model::restore, model::erase))
                    is Phase.EraseFailed -> EraseFailedScreen(p, model::erase, model::leaveErase)
                    is Phase.Onboarding -> OnboardingScreen(p, onboardingActions(model))
                    is Phase.RecoverySetup -> RecoveryScreen(
                        p, RecoveryActions(model::wordsWritten, model::backToWords, model::confirmWords, model::wordsSaved, model::confirmSaved),
                    )
                    is Phase.Chats -> Chats(p, model)
                }
            } } } }
        }
    }
}

private fun groupActions(model: AppModel<*>, searchChat: () -> Unit, theme: () -> Unit) = GroupActions(
    searchChat = searchChat, theme = theme,
    invite = model::inviteToGroup, link = model::createGroupLink, decide = model::decideJoinRequest,
    setRole = model::setRole, mute = model::muteMember, remove = model::removeMember, ban = model::banMember,
    leave = model::leaveGroup, close = model::closeGroupInfo,
    lock = model::lockGroup, slowMode = model::setSlowMode, timer = model::setGroupTimer,
    media = model::openSharedMedia, revokeLink = model::revokeInviteLink,
    setDescription = model::setGroupDescription, setImage = model::setGroupImage,
    verify = model::showMemberSafety, markVerified = model::setMemberVerified,
    qr = model.pileActions.qr, calls = model::setGroupCalls, callsAdminsOnly = model::setGroupCallsAdminsOnly, badge = model::setGroupBadge,
)

private fun vaultActions(model: AppModel<*>, aside: AsideActions?) = VaultActions(
    model::selectVaultMethod, model::createVault, model::unlock, aside, model::createPin, model::selectUnlockMethod, model::pinWaitMs, model::begin,
)

@Composable
private fun onboardingActions(model: AppModel<*>): OnboardingActions {
    val useTor by model.useTor.collectAsState()
    val invitation by model.invited.collectAsState()
    return OnboardingActions(model::selectMode, model::register, model::signIn, model::recover, useTor, model::setTor, asideActions(model), model::choosePhoto, invitation != null, model::invite)
}

@Composable
private fun asideActions(model: AppModel<*>): AsideActions {
    val vaults by model.setAside.collectAsState()
    return AsideActions(vaults, model::openAside, model::eraseAside)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Chats(state: Phase.Chats, model: AppModel<*>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // Where the content pane's centre lies, so sheets sit over it.
    var contentCentre by remember { mutableStateOf<Dp?>(null) }
    val centre = contentCentre
    val shift = if (widthClass(maxWidth) == WidthClass.Compact || centre == null) 0.dp else centre - maxWidth / 2
    CompositionLocalProvider(LocalSheetShift provides shift, LocalEmojiPrefs provides model.emoji) { ChatsIn(state, model) { contentCentre = it } }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BoxWithConstraintsScope.ChatsIn(state: Phase.Chats, model: AppModel<*>, contentCentre: (Dp) -> Unit) {
    var destination by rememberSaveable { mutableStateOf(Destination.Chats) }
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    // The subject of that page to open first, when the search led there.
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf<SearchScope?>(null) }
    var again by remember { mutableIntStateOf(0) }
    var savedOpen by remember { mutableStateOf(false) }
    var themeFor by remember { mutableStateOf<com.getqxchat.ui.core.ContactId?>(null) }
    val searchAsked by model.searchAsked.collectAsState()
    // What is searched is kept in memory only: which hit is open, and the words when the chat is let go.
    var hit by remember { mutableStateOf<Int?>(null) }
    val searching = rememberCoroutineScope()
    val carried = remember { arrayOf("") }
    val searchModel = remember(search) { search?.let { SearchModel(searching, it.contact, run = model::search).also { m -> if (carried[0].isNotEmpty()) m.setQuery(carried[0]); carried[0] = "" } } }
    // The call of the history whose person is shown, and that person.
    var called by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = when {
        state.settings != null -> Destination.Settings
        state.channel != null -> Destination.Channels
        else -> destination
    }
    // Read when pressed: a button may keep an earlier `navigate`, since two references to a local
    // function are equal whatever they captured, and Compose then skips the button.
    val here by rememberUpdatedState(shown)
    val channelOpen by rememberUpdatedState(state.channel != null)
    fun navigate(to: Destination) {
        if (state.invite != null) model.closeInvite()
        // The place already open: back to its top, or its first page.
        if (to == here) {
            if (to == Destination.Settings) section = null
            called = null
            again++
            return
        }
        if (here == Destination.Settings) model.closeSettings()
        if (here == Destination.Channels && channelOpen) model.closeChannel()
        destination = to
        section = null
        called = null
        if (to == Destination.Settings) model.openSettings()
    }
    fun find(within: com.getqxchat.ui.core.ContactId?) {
        if (here != Destination.Chats) navigate(Destination.Chats)
        hit = null
        search = SearchScope(within)
    }
    fun endSearch() {
        searchModel?.stop()
        search = null
        hit = null
    }
    LaunchedEffect(searchAsked) { if (searchAsked) { find(null); model.searchShown() } }
    // Another place, or the chats touched again: the search is over.
    LaunchedEffect(shown, again) { if (shown != Destination.Chats) endSearch() }
    val chats = ChatsActions(
        model::openConversation, model::openInvite, model::resumeAfterSplitView, model::dismissAlarm,
        openSettings = { navigate(Destination.Settings) },
        dismissRepairs = model::dismissRepairs,
        openAnnouncements = model::openChannel,
        search = { find(null) },
        saved = { savedOpen = true },
        setFlags = model::setChatFlags, markRead = model::markChatRead, clearHistory = model::clearHistory,
        delete = model::removeContact, leave = model::leaveGroup, pile = model.pileActions,
    )
    val open = state.open
    // The settings show the last chat opened, as it was; nothing is read for them.
    if (open != null) model.lastOpen = open
    fun conversationActions(back: (() -> Unit)?) = ConversationActions(
        back = back,
        send = model::send,
        sendSilently = model::sendSilently,
        verify = model::showSafetyNumber,
        dismissWithheld = { open?.let { model.dismissAlarm(AlarmKind.MessageWithheld, it.contact.id) } },
        react = model::react,
        reply = model::reply, replyInThread = model::replyInThread,
        call = model::startCall,
        edit = model::edit,
        delete = model::deleteForEveryone,
        history = model::showEditHistory,
        openForward = model::openForward, closeForward = model::closeForward, forward = model::forward,
        pin = model::pin, openInfo = model::openMessageInfo, closeInfo = model::closeMessageInfo,
        save = model::save,
        retryNow = model::retryNow, sendLostAgain = model::sendLostAgain,
        closeHistory = model::closeEditHistory,
        createPoll = model::createPoll,
        vote = model::vote,
        closePoll = model::closePoll,
        voiceKbps = model.voiceKbps,
        fetch = model::fetchAttachment,
        search = { find(open?.contact?.id) }, jumpDone = model::jumpDone,
        openThread = model::openThread, closeThread = model::closeThread,
    )
    val settingsActions = SettingsActions(
        model::changeSettings, model::choosePrivacyProfile, model::closeSettings, invite = model::openInvite, wallpaperImage = model::chooseWallpaper,
        logOut = model::logOut,
        backupNow = model::backupNow,
        restoreBackup = model::restoreBackup,
        deleteAccount = model::openDeleteAccount,
        unblock = { model.setBlocked(it, false) },
        linkDevice = model::offerPairing,
        joinDevice = model::openJoinPairing,
        revokeDevice = model::revokeDevice,
        open = { subject = null; section = it },
        admin = model.adminActions,
        tor = model.torReader,
        ownProfile = model.ownProfileActions,
        lockNow = model::lock,
        protection = model.protection,
        aside = asideActions(model),
    )
    val unsigned by model.unsignedRelease.collectAsState()
    val me = Me(state.me, state.myPicture, state.myStatus)
    val around = SettingsAround(
        // A chat left or removed meanwhile is not shown any more.
        me, model.lastOpen?.takeIf { l -> state.contacts.any { it.id == l.contact.id } }, state.contacts, state.pictures, verify = { model.showSafetyNumber(it) }, unsigned = unsigned,
    )
    val line = remember { OpenLine() }
    ProtectionSheet(model.protection)
    val chatThemes by model.chatThemes.collectAsState()
    val appearance by model.theme.collectAsState()
    BackHandler(enabled = shown == Destination.Chats && open != null) { model.closeConversation() }
    BackHandler(enabled = shown == Destination.Settings && section != null) { section = null }
    BackHandler(enabled = state.channel != null) { model.closeChannel() }
    val channel = state.channel
    val profile = state.profile
    val profileActions = profile?.let { p ->
        ProfileActions(
            message = { model.closeProfile(); model.openConversation(p.contact.id) },
            call = { kind -> model.closeProfile(); model.openConversation(p.contact.id); model.startCall(kind) },
            verify = { model.openConversation(p.contact.id); model.showSafetyNumber() },
            rename = { model.renameContact(p.contact.id, it) },
            note = { model.setNote(p.contact.id, it) },
            close = model::closeProfile,
            block = { model.setBlocked(p.contact.id, !p.contact.blocked) },
            remove = { model.removeContact(p.contact.id) },
            media = { model.openConversation(p.contact.id); model.openSharedMedia() },
            notifyDetail = { model.setNotifyDetail(p.contact.id, it) },
            search = { model.closeProfile(); find(p.contact.id) },
            theme = { model.closeProfile(); themeFor = p.contact.id },
        )
    }
    val window = widthClass(maxWidth)
    val compactWindow = window == WidthClass.Compact
    val onePane = compactWindow || window == WidthClass.Medium
    val callLog by model.callLog.collectAsState()
    val callsOpen = shown == Destination.Calls
    LaunchedEffect(callsOpen) { if (callsOpen) model.loadCallLog() }
    val callsAt = remember(callLog, callsOpen) { kotlin.time.Clock.System.now().toEpochMilliseconds() }
    val calls = remember(callLog, callsAt) { shownCalls(callLog, callsAt) }
    val callShown = if (callsOpen) called?.let { (id, with) -> chosenCall(calls, id, with) } ?: calls.firstOrNull().takeIf { !onePane } else null
    BackHandler(enabled = onePane && callShown != null) { called = null }
    val callActions = CallHistoryActions(
        callBack = { c, video ->
            if (shown != Destination.Chats) navigate(Destination.Chats)
            model.callBack(c.id, if (video) com.getqxchat.ui.state.CallKind.Video else com.getqxchat.ui.state.CallKind.Voice)
        },
        delete = model::deleteCallLogEntry,
        clear = model::clearCallLog,
        startFromChats = { navigate(Destination.Chats) },
        message = { navigate(Destination.Chats); model.openConversation(it.id) },
    )
    val colours = remember(chatThemes) { chatThemes.mapNotNull { (id, t) -> t.seed?.let { id to it } }.toMap() }
    val callPeople = remember(state.contacts, state.pictures, colours) { CallPeople(state.contacts, state.pictures, colours) }
    val finding = searchModel?.takeIf { shown == Destination.Chats }
    val found by remember(finding) { finding?.state ?: kotlinx.coroutines.flow.MutableStateFlow(com.getqxchat.ui.screens.search.SearchUi()) }.collectAsState()
    fun openHit(i: Int) {
        val h = found.hits.getOrNull(i) ?: return
        hit = i
        // Near the end of what came, the next page is asked for.
        if (i >= found.hits.size - 2) searchModel?.more()
        model.openSearchHit(h.contact, h.message.id)
    }
    val searchChats = remember(state.contacts, state.previews, state.pictures, colours, state.me, state.myPicture) {
        SearchChats(chatOrder(state.contacts, pinned = { false }, atMs = { state.previews[it.id]?.atMs }), state.pictures, colours, state.me, state.myPicture)
    }
    val words = LocalStrings.current
    val searchPage: @Composable (Modifier) -> Unit = { modifier ->
        if (finding != null) SearchPage(
            finding, search?.contact?.let(searchChats::of), searchChats,
            whoOf = { h -> if (h.message.fromMe) words.chat.you else h.message.senderName ?: state.contacts.firstOrNull { it.id == h.contact && it.group == null }?.displayName ?: open?.takeIf { it.contact.id == h.contact }?.members?.firstOrNull { it.id == h.message.sender }?.name.orEmpty() },
            SearchActions(
                within = { id -> val typed = found.query; hit = null; carried[0] = typed; search = SearchScope(id) },
                openChat = { endSearch(); model.openConversation(it.id) }, open = ::openHit, close = ::endSearch,
            ),
            modifier, compact = onePane, at = hit,
        )
    }
    val newGroup = state.newGroup
    // On a phone the page covers the chat until a hit is opened; back from the hit it is there again.
    val searchCovers = finding != null && onePane && hit == null
    BackHandler(enabled = finding != null) { if (onePane && hit != null) hit = null else endSearch() }
    // The group's page is a page, not a sheet: over the chat on a phone, in its place on a computer.
    val groupPage: (@Composable (Modifier) -> Unit)? = state.group?.takeIf { open != null && shown == Destination.Chats }?.let { g ->
        { modifier ->
            val c = checkNotNull(open).contact
            GroupPage(
                c, g, state.contacts, groupActions(model, { model.closeGroupInfo(); find(c.id) }, { model.closeGroupInfo(); themeFor = c.id }), modifier,
                compact = maxWidth < 900.dp, picture = state.pictures[c.id], colour = colours[c.id], pictures = state.pictures,
            )
        }
    }
    // One read each time the page opens, over every chat.
    var kept by remember { mutableStateOf<List<Message>?>(null) }
    var keptFailed by remember { mutableStateOf(false) }
    var keptOpen by remember { mutableStateOf<com.getqxchat.ui.core.MessageId?>(null) }
    var keptAgain by remember { mutableStateOf(0) }
    LaunchedEffect(savedOpen, keptAgain) {
        if (!savedOpen) return@LaunchedEffect
        kept = null
        keptFailed = false
        keptOpen = null
        kept = try { model.savedMessages() } catch (f: CoreFailure) { keptFailed = true; null }
    }
    val you = LocalStrings.current.chat.you
    val keptPage: (@Composable (Modifier) -> Unit)? = if (!savedOpen || shown != Destination.Chats) null else ({ modifier ->
        val keptIn = kept.orEmpty().mapNotNull { it.chat }.distinct().associateWith { id ->
            val c = state.contacts.firstOrNull { it.id == id }
            KeptChat(c, state.pictures[id], if (c != null) pageSheet(c, state.pictures[id], colours[id]) else null)
        }
        KeptPage(
            kept, keptFailed,
            chatOf = { id -> keptIn[id] ?: KeptChat(null) },
            whoOf = { m -> if (m.fromMe) you else m.senderName.orEmpty() },
            onOpen = { m -> m.chat?.let { chat -> if (onePane) savedOpen = false else keptOpen = m.id; model.openSearchHit(chat, m.id) } },
            onClose = { savedOpen = false }, modifier, compact = onePane, open = keptOpen.takeIf { open != null }, again = { keptAgain++ },
        )
    })
    // Verifying somebody, in the chat's place; then, once, that this answer has made them verified.
    var matched by remember { mutableStateOf<ContactId?>(null) }
    val safety = state.safety
    val verified = matched?.takeIf { safety == null }?.let { id -> state.contacts.firstOrNull { it.id == id && it.verified } }
    fun facesOf(id: ContactId, sheet: Sheet?) = VerifyFaces(sheet, state.pictures[id], state.me, state.myPicture)
    val verifyOn = safety?.let { v -> verifySheet(v, state.contacts.firstOrNull { it.id == v.contact }?.let { pageSheet(it, state.pictures[it.id], colours[it.id]) }) }
    val verifyPage: (@Composable (Modifier) -> Unit)? = when {
        safety != null -> { modifier ->
            // Another person, another comparison: nothing typed or opened is carried over.
            key(safety.contact) {
                SafetyContent(
                    safety,
                    SafetyActions(
                        match = { matched = safety.contact; model.markVerified() }, close = { matched = null; model.closeSafetyNumber() }, compareAgain = model::compareAgain,
                        noMatch = { matched = null; model.markNoMatch() }, block = { model.setBlocked(safety.contact, true); model.closeSafetyNumber() },
                    ),
                    facesOf(safety.contact, verifyOn), modifier,
                )
            }
        }
        verified != null -> { modifier -> MatchedPage(verified.displayName, facesOf(verified.id, null), { matched = null }, modifier) }
        else -> null
    }
    val people = remember(state.contacts) { peopleOf(state.contacts) }
    val friend = if (shown == Destination.People) people.firstOrNull { it.id.raw == person } ?: people.firstOrNull().takeIf { !onePane } else null
    BackHandler(enabled = onePane && friend != null) { person = null }
    val peopleActions = PeopleActions(callActions.message, callActions.callBack, model::openInvite)
    // "New chat" and "add a contact" (U8): on a phone the page, on a computer the whole window beside the rail, as when nobody is there yet.
    BackHandler(enabled = state.invite != null) { model.closeInvite() }
    val inviting: (@Composable (Modifier) -> Unit)? = state.invite?.let {
        { modifier ->
            InvitePage(
                state, model.pileActions, model::closeInvite,
                newGroup = { model.closeInvite(); model.openNewGroup(NewGroupMode.Create) },
                joinGroup = { model.closeInvite(); model.openNewGroup(NewGroupMode.Join) },
                compact = compactWindow, modifier = modifier,
            )
        }
    }
    val detail: (@Composable (Modifier, WidthClass) -> Unit)? = when {
        verifyPage != null -> { modifier, _ -> verifyPage(modifier) }
        // In the chat's place: it becomes the group's.
        newGroup != null -> { modifier, _ -> NewGroupPage(newGroup, NewGroupActions(model::createGroup, model::joinGroup, model::closeNewGroup, model::previewGroupLink), modifier) }
        inviting != null -> if (onePane) ({ modifier, _ -> inviting(modifier) }) else null
        searchCovers -> { modifier, _ -> searchPage(modifier) }
        keptPage != null && onePane -> { modifier, _ -> keptPage(modifier) }
        groupPage != null -> if (onePane) ({ modifier, _ -> groupPage(modifier) }) else null
        profile != null && profileActions != null && !compactWindow -> { modifier, _ -> ProfilePane(profile, profileActions, modifier, state.pictures[profile.contact.id], colours[profile.contact.id]) }
        shown == Destination.Chats && open != null -> { modifier, width ->
            val back = if (width == WidthClass.Compact || width == WidthClass.Medium) model::closeConversation else null
            val id = open.contact.id
            val chatTheme = chatThemes[id]
            val actions = conversationActions(back).copy(
                // Named by chat: these may end after another one opened.
                work = model.workOf(id), finish = model::finish,
                sendImage = { model.sendImage(id, it) }, sendFile = { model.sendFile(id, it) }, sendVoice = { model.sendVoice(id, it) }, sendAgain = { model.sendAgain(id, it) },
                theme = chatTheme, setTheme = { model.setChatTheme(open.contact.id, it) },
                picture = state.pictures[id], myName = state.me, myPicture = state.myPicture, pictures = state.pictures, offline = state.connection == Connection.Offline, unblock = { model.setBlocked(id, false) },
                marked = hit?.takeIf { finding != null }?.let { found.hits.getOrNull(it) }?.let { it.message.id to found.searched },
                found = hit?.takeIf { finding != null && onePane }?.let { i ->
                    Found(found.searched, i, found.hits.size, found.more, older = if (i < found.hits.lastIndex) ({ openHit(i + 1) }) else null, newer = if (i > 0) ({ openHit(i - 1) }) else null, close = ::endSearch)
                },
                profile = if (open.contact.group != null) model::openGroupInfo else ({ model.openProfile(open.contact.id) }),
            )
            if (chatTheme == null) {
                ConversationScreen(open, actions, modifier)
            } else {
                QxTheme(appearance, appearance.theme.isDark(), appearance.contrast ?: systemContrast(), chat = chatTheme) { ConversationScreen(open, actions, modifier) }
            }
        }
        shown == Destination.Channels && channel != null -> { modifier, _ ->
            ChannelScreen(channel, ChannelActions(model::readChannelAgain, model::closeChannel), modifier)
        }
        // In one pane the list of the settings is the place itself, with the bar under it.
        shown == Destination.Settings && (section != null || !onePane) -> { modifier, width ->
            val compact = width == WidthClass.Compact || width == WidthClass.Medium
            // Once the settings are read the list fills in one frame, the page beside it in the next: both in one froze a slow computer.
            val read = state.settings != null
            var listShown by remember { mutableStateOf(onePane) }
            LaunchedEffect(read) { if (read) { withFrameNanos { }; listShown = true } }
            if (listShown || !read) SettingsSectionScreen(
                section ?: SettingsSection.Appearance, state.settings, settingsActions, back = if (compact) ({ section = null }) else null, modifier = modifier,
                around = around, subject = subject, wide = !compact, line = line,
            )
        }
        callShown != null -> { modifier, _ -> CallPersonPage(callShown, calls, callPeople, callActions, modifier, back = if (onePane) ({ called = null }) else null, now = callsAt) }
        friend != null -> { modifier, _ -> PersonPage(friend, state.pictures[friend.id], colours[friend.id], peopleActions, modifier, back = if (onePane) ({ person = null }) else null) }
        else -> null
    }
    val nobody = shown == Destination.Chats && state.contacts.isEmpty()
    // A full-screen call covers the app: what lies under it is not read out, nor checked for contrast.
    val callOnTop = state.call?.onTop(maxWidth >= 840.dp) == true
    val callCovers = state.call != null && !callOnTop
    val dark = MaterialTheme.isDark
    val callWith = state.call?.let { c -> state.contacts.firstOrNull { it.id == c.contact } }
    val callLook = state.call?.let { c ->
        CallLook(callWith?.let { pageSheet(it, state.pictures[it.id], colours[it.id]) } ?: chatSheet(c.name, null, null, dark), callWith?.let { state.pictures[it.id] }, state.myPicture)
    }
    val platform = LocalPlatform.current
    val callScreen: (@Composable () -> Unit)? = state.call?.let { call ->
        {
            CallScreen(
                call, state.me,
                CallActions(
                    toggleMic = model::toggleMic, toggleCamera = model::toggleCamera, setTransport = model::setCallTransport,
                    place = model::placeCall, accept = model::acceptCall, hangUp = model::hangUp, close = model::closeCall,
                    openChat = { model.dockCall(true) },
                    undock = { model.dockCall(false) },
                    toggleSharing = model::toggleSharing,
                    startSharing = { preset -> model.startSharing(preset, platform.screenCapture) },
                    update = model::updateCall,
                    setWaitingRoom = model::setWaitingRoom,
                    admit = model::admitToCall,
                    deny = model::denyFromCall,
                    remove = model::removeFromCall,
                    muteAll = model::muteAllInCall,
                    // The page takes the chat’s place, under the call.
                    verify = { model.dockCall(true); model.showSafetyNumber(call.contact) },
                ),
                callLook,
            )
        }
    }
    // A voice memo goes on outside its chat; a call silences it, and it ends with the unlocked app.
    val voiceScope = rememberCoroutineScope()
    val playback = remember { VoicePlayback(voiceScope) }
    LaunchedEffect(state.call != null) { if (state.call != null) playback.pause() }
    val heard = playback.from?.takeIf { playback.held != null && it.chat != playback.here }
    val heardIn = heard?.let { h -> state.contacts.firstOrNull { it.id == h.chat } }
    val voiceSheet = heardIn?.let { pageSheet(it, state.pictures[it.id], colours[it.id]) }
    val voiceLayer: (@Composable (Modifier) -> Unit)? = if (heardIn == null || voiceSheet == null) null else ({ modifier ->
        MiniPlayer(playback, modifier, state.pictures[heardIn.id].takeIf { heardIn.group == null && playback.from?.name == heardIn.displayName }, voiceSheet) {
            val memo = playback.held
            if (shown != Destination.Chats) navigate(Destination.Chats)
            if (memo != null) model.openSearchHit(heardIn.id, memo)
        }
    })
    val above: (@Composable () -> Unit)? = callScreen.takeIf { callOnTop } ?: voiceLayer?.takeIf { onePane && !callCovers }?.let { layer -> { Box(Modifier.background(checkNotNull(voiceSheet).colour).statusBarsPadding()) { layer(Modifier) } } }
    CompositionLocalProvider(LocalVoicePlayback provides playback) { UnderCall(above, (if (callOnTop) callLook?.sheet else voiceSheet)?.colour ?: Color.Unspecified) { AdaptiveHome(
        destination = shown,
        navigate = ::navigate,
        newChat = model::openInvite,
        list = { place, width -> Column(place) {
            val modifier = Modifier.weight(1f)
            val compact = width == WidthClass.Compact
            if (inviting != null && !onePane) inviting(modifier) else when (shown) {
                Destination.Chats -> if (groupPage != null && newGroup == null && verifyPage == null && !onePane) groupPage(modifier) else if (finding != null && !onePane) searchPage(modifier) else if (keptPage != null && !onePane) keptPage(modifier) else ChatList(state, chats, modifier, compact, again, if (verified != null) colours + (verified.id to VERIFIED_GREEN) else colours, beside = !onePane)
                Destination.Channels -> ChannelsPane(state.hasChannel, model::openChannel, modifier)
                Destination.Calls -> CallHistoryPane(calls, callPeople, callActions, modifier, callsAt, compact, callShown) { called = it.id.raw to it.contact.raw }
                Destination.People -> PeoplePane(people, state.pictures, colours, peopleActions, modifier, compact, friend) { person = it.id.raw }
                Destination.Settings -> {
                    SettingsList(
                        state.me, state.settings?.login.orEmpty(), section ?: SettingsSection.Appearance.takeIf { !onePane }, { subject = null; section = it }, settingsActions, modifier,
                        checkup = state.settings?.checkup, admin = state.settings?.admin != null || state.settings?.tree?.get("AB10") == 1, state = state.settings,
                        around = around, openAt = { to, at -> subject = at; section = to }, wide = !onePane, line = line,
                    )
                }
            }
            if (!onePane && voiceLayer != null) voiceLayer(Modifier.padding(start = 8.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(Round)))
        } },
        detail = detail,
        contentCentre = contentCentre,
        me = me,
        openMe = { navigate(Destination.Settings) },
        unread = remember(state.previews) { unreadTotal(state) },
        ground = if (nobody) pileGround(state.hasChannel) else Color.Unspecified,
        page = if (verifyPage != null) (if (onePane && safety != null && !safety.mismatch && !safety.changedAgain) Color.Unspecified else (verifyOn ?: matchedSheet()).colour) else if (newGroup != null) newGroupSheet(newGroup.problem != null).colour else if (inviting != null) pileGround(false) else if ((groupPage != null || keptPage != null && onePane) && !searchCovers) Color.Unspecified else if (searchCovers) search?.contact?.let(searchChats::of)?.let { pageSheet(it, state.pictures[it.id], colours[it.id]).colour } ?: Color.Unspecified else if (shown == Destination.Chats && open != null && profile == null) pageSheet(open.contact, state.pictures[open.contact.id], colours[open.contact.id]).colour else if (callShown != null && profile == null) callSheet(callShown, callPeople).colour else if (friend != null && profile == null) pageSheet(friend, state.pictures[friend.id], colours[friend.id]).colour else Color.Unspecified,
        whole = (groupPage != null && newGroup == null || nobody || callsOpen && calls.isEmpty() || shown == Destination.People && people.isEmpty() || shown == Destination.Channels && !state.hasChannel || inviting != null && !onePane) && detail == null,
        bare = shown == Destination.Settings && profile == null,
        modifier = if (callCovers) Modifier.clearAndSetSemantics {} else Modifier,
    ) } }
    val problem = state.problem
    val snackbar = remember { SnackbarHostState() }
    val s = LocalStrings.current
    LaunchedEffect(problem) {
        if (problem != null) {
            snackbar.showSnackbar(s.problem(problem), actionLabel = s.dismiss, duration = SnackbarDuration.Long)
            model.dismissProblem()
        }
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(SpaceTokens.Large))
    state.sharedMedia?.takeIf { it.contact == open?.contact?.id }?.let { sheet ->
        val members = open?.members.orEmpty()
        SharedMediaBottomSheet(
            sheet,
            names = { item -> if (item.message.fromMe) s.chat.you else members.firstOrNull { it.id == item.message.sender }?.name ?: open?.contact?.displayName.orEmpty() },
            SharedMediaActions(model::showSharedMedia, model::olderSharedMedia, model::fetchShared, model::showInChat, model::closeSharedMedia),
        )
    }
    state.pairing?.let {
        PairingSheetHost(it, PairingActions(model::offerPairing, model::choosePairCode, model::joinPairing, model::confirmPairing, model::closePairing))
    }
    state.deleteAccount?.let { DeleteAccountBottomSheet(it, DeleteAccountActions(model::deleteAccount, model::closeDeleteAccount)) }
    if (profile != null && profileActions != null && compactWindow && verifyPage == null) ProfileSheet(profile, profileActions, state.pictures[profile.contact.id], colours[profile.contact.id])
    BackHandler(enabled = profile != null && verifyPage == null) { model.closeProfile() }
    val keyQuestion by model.keyQuestion.collectAsState()
    keyQuestion?.let { q ->
        val asked = state.contacts.firstOrNull { it.id == q.contact }
        KeyQuestionSheet(asked?.displayName.orEmpty(), q::answer, asked?.checkFailed == true) {
            q.answer(false)
            model.showSafetyNumber(q.contact)
        }
    }
    themeFor?.let { id -> ChatThemeSheet(chatThemes[id], { model.setChatTheme(id, it) }, onDismiss = { themeFor = null }) }
    if (!callOnTop) callScreen?.invoke()
}
