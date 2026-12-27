package com.getqxchat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.inputText
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.getqxchat.ui.i18n.LocalStrings
import com.getqxchat.ui.theme.QxIcons
import com.getqxchat.ui.theme.SpaceTokens

/** Test tags of the elements the UI tests find. */
object Tags {
    const val KeyVerify = "key-verify"
    const val KeyContinue = "key-continue"
    const val Lost = "message-lost"
    const val RestoreAccount = "restore-account"
    const val ExportReadable = "export-readable"
    const val EraseAccount = "erase-account"
    const val SetAside = "set-aside"
    const val AsideOpen = "aside-open"
    const val AsideErase = "aside-erase"
    const val LeaveErase = "leave-erase"
    const val EraseConfirm = "erase-confirm"
    const val RepairsBanner = "banner-repairs"
    const val NewGroup = "new-group"
    const val GroupField = "field-group"
    const val GroupInfo = "group-info"
    const val GroupLock = "group-lock"
    const val GroupInvite = "group-invite"
    const val GroupLink = "group-link"
    const val AdminLog = "admin-log"
    const val LeaveGroup = "leave-group"
    const val MemberMenu = "member-menu"
    const val MuteMember = "mute-member"
    const val PollComposer = "poll-composer"
    const val PollQuestion = "poll-question"
    const val PollCard = "poll-card"
    const val EditMessage = "edit-message"
    const val EditHistory = "edit-history"
    const val DeleteAccount = "delete-account"
    const val DeleteAccountRow = "delete-account-row"
    const val DeleteMessage = "delete-message"
    const val EditAction = "edit-action"
    const val TrayPhoto = "tray-photo"
    const val Waveform = "waveform"
    const val VoiceSpeed = "voice-speed"
    const val PauseVoice = "pause-voice"
    const val StopVoice = "stop-voice"
    const val MiniPlayer = "mini-player"
    const val MentionPicker = "mention-picker"
    const val SearchMessages = "search-messages"
    const val SavedMessages = "saved-messages"
    fun pollBar(i: Int) = "poll-bar-$i"
    fun mention(name: String) = "mention-$name"
    const val Pairing = "pairing"
    const val PairCode = "pair-code"
    const val PairConfirm = "pair-confirm"
    const val LinkDevice = "link-device"
    const val JoinDevice = "join-device"
    const val Recording = "recording"
    const val HoldHint = "hold-hint"
    const val CancelRecording = "cancel-recording"
    const val PlayVoice = "play-voice"
    const val TrayCamera = "tray-camera"
    const val TrayFile = "tray-file"
    const val AttachmentImage = "attachment-image"
    const val FetchAttachment = "fetch-attachment"
    const val EditField = "field-edit"
    const val BlockContact = "block-contact"
    const val NotifyDetail = "notify-detail"
    const val BackupNow = "backup-now"
    const val Restore = "restore-backup"
    fun member(id: String) = "member-$id"
    const val GroupAboutLine = "group-subject-Group"
    fun groupSubject(k: GroupSubject) = "group-subject-${k.name}"
    fun inviteLink(id: String) = "invite-link-$id"
    const val InvitePage = "invite-page"
    const val GroupAboutEdit = "group-about-edit"
    const val GroupAboutSheet = "group-about-sheet"
    const val GroupAboutField = "group-about-field"
    const val GroupAboutSave = "group-about-save"
    const val GroupAboutImage = "group-about-image"
    const val GroupAboutRemove = "group-about-remove"
    fun pollOption(i: Int) = "poll-option-$i"
    const val OwnProfileStatus = "own-profile-status"
    const val PollAdd = "poll-add"
    const val PollMulti = "poll-multi"
    const val PollClose = "poll-close"
    const val MemberList = "member-list"
    fun pick(id: String) = "pick-$id"
    const val ModeGroup = "mode-group"
    const val CreateAccount = "create-account"
    const val HaveAccount = "have-account"
    const val NetworkRow = "arrival-network"
    const val Forgot = "forgot-password"
    const val PasswordAgain = "field-password-again"
    const val PageBack = "page-back"
    const val PageStatus = "page-status"
    const val SaveWords = "save-words"
    const val WordsNoted = "words-noted"
    const val ChoosePhoto = "choose-photo"
    const val Working = "working"
    const val Later = "later"
    const val AtName = "field-at-name"
    const val Invitation = "field-invitation"
    const val NoInvitation = "no-invitation"
    const val Mine = "taken-is-mine"
    const val Login = "field-login"
    const val Password = "field-password"
    const val DisplayName = "field-display-name"
    const val Words = "field-words"
    const val Submit = "submit"
    const val PowProgress = "pow-progress"
    const val Problem = "problem"
    const val RecoveryWord = "recovery-word"
    const val ConfirmWord = "confirm-word"
    const val ContactRow = "contact-row"
    const val ChatRows = "chat-rows"
    const val Offline = "offline"
    /** A sheet of the page without anybody: + its name. */
    const val PileSheet = "pile-"
    const val PileLink = "pile-link-text"
    const val CopyLink = "copy-link"
    const val LinkField = "field-link"
    const val NewCode = "new-code"
    const val EmptyChats = "empty-chats"
    const val NewContact = "new-contact"
    const val MessageField = "message-field"
    const val SendButton = "send"
    const val CancelEdit = "cancel-edit"
    const val DeleteAsk = "delete-ask"
    const val MessageMenu = "message-menu"
    const val HistoryAction = "history-action"
    const val InfoAction = "info-action"
    const val DeleteAction = "delete-action"
    const val Unblock = "unblock"
    const val SearchHere = "search-here"
    const val PhotoSheet = "photo-sheet"
    const val VerifyAgain = "verify-again"
    /** Send without a notification sound on the receiver. */
    const val SendSilentlyButton = "send-silently"
    const val Bubble = "bubble"
    const val Delivery = "delivery"
    const val UnverifiedBanner = "banner-unverified"
    const val WithheldBanner = "banner-withheld"
    const val SplitViewBanner = "banner-split-view"
    const val AlarmBanner = "banner-alarm"
    const val InviteCode = "invite-code"
    const val CodeField = "field-code"
    const val SafetyDigits = "safety-digits"
    const val UnavailableReason = "unavailable-reason"
    const val Passphrase = "field-passphrase"
    const val PassphraseAgain = "field-passphrase-again"
    const val MethodGroup = "method-group"
    const val PinPad = "pin-pad"
    const val PinDots = "pin-dots"
    const val PinDelete = "pin-delete"
    const val PinDone = "pin-done"
    const val NewPin = "new-pin"
    const val PinWait = "pin-wait"
    const val UnlockAsk = "unlock-ask"
    const val EraseAfter = "erase-after"
    const val EraseSheet = "erase-sheet"
    const val EraseYes = "erase-yes"
    fun pinKey(digit: Int) = "pin-key-$digit"
    /** Another way to unlock, on the lock screen. */
    fun useMethod(method: com.getqxchat.ui.core.UnlockMethod) = "use-${method.name}"
    fun unlockRow(method: com.getqxchat.ui.core.UnlockMethod) = "unlock-row-${method.name}"
    const val EmojiButton = "emoji-button"
    const val EmojiPicker = "emoji-picker"
    const val EmojiSearch = "emoji-search"
    const val EmojiCell = "emoji-cell"
    const val EmojiTab = "emoji-tab"
    const val EmojiTone = "emoji-tone"
    const val ShortcodeSuggestions = "shortcode-suggestions"
    const val ShortcodeOption = "shortcode-option"
    const val Reaction = "reaction"
    const val ReplyQuote = "reply-quote"
    const val QuickReactions = "quick-reactions"
    const val ReplyAction = "reply-action"
    const val ReplyBar = "reply-bar"
    const val Unsent = "unsent"
    const val CallKeyChanged = "call-key-changed"
    const val KeyChangedAgain = "key-changed-again"
    const val ShowNewNumber = "show-new-number"
    const val SendAgain = "send-again"
    const val ThreadReplies = "thread-replies"
    const val ThreadPanel = "thread-panel"
    const val ThreadMessageField = "thread-message-field"
    const val ThreadSend = "thread-send"
    const val DaySeparator = "day-separator"
    const val SettingsButton = "settings-button"
    const val Announcements = "announcements"
    const val VoiceCall = "voice-call"
    const val VideoCall = "video-call"
    const val SafetyButton = "safety-button"
    const val Settings = "settings"
    const val ProfileGroup = "profile-group"
    const val TransportGroup = "transport-group"
    const val CallScreen = "call-screen"
    const val CallNow = "call-now"
    const val OpenSettings = "open-settings"
    const val Accept = "call-accept"
    const val Decline = "call-decline"
    const val HangUp = "hang-up"
    const val MicToggle = "mic-toggle"
    const val CameraToggle = "camera-toggle"
    const val IpNotice = "ip-notice"
    const val SafetyMatch = "safety-match"
    const val ScanCode = "scan-code"
    const val SafetyQr = "safety-qr"
    const val SafetyMismatch = "safety-mismatch"
    const val Channel = "channel"
    const val ChannelPost = "channel-post"
    const val ChannelReadAgain = "channel-read-again"
    const val ThemeGroup = "theme-group"
    const val ThemePreview = "theme-preview"
    const val SettingsSearch = "settings-search"
    const val SettingsSearchOpen = "settings-search-open"
    /** One subject of a settings page, open or waiting. */
    fun subject(key: String) = "subject-$key"
    const val More = "more"
    const val NotifyGroup = "notify-group"
    const val VoiceGroup = "voice-group"
    const val TimerGroup = "timer-group"
    const val DownloadGroup = "download-group"
    const val MaximumSheet = "maximum-sheet"
    const val MaximumYes = "maximum-yes"
    const val PaintSheet = "paint-sheet"
    const val PasteTheme = "paste-theme"
    const val ShareCode = "share-code"
    const val SettingsResult = "settings-result"
    fun setting(id: String) = "setting-$id"
    const val LogOut = "log-out"
    const val LogOutSheet = "log-out-sheet"
    const val LogOutYes = "log-out-yes"
    const val Checkup = "checkup"
    const val AdminTabs = "admin-tabs"
    const val AdminUrl = "admin-url"
    const val AdminKey = "admin-key"
    const val AdminConnect = "admin-connect"
    const val AccountBadges = "account-badges"
    const val AccountBadgesSheet = "account-badges-sheet"
    const val AdminLogin = "admin-login"
    const val AdminLookUp = "admin-look-up"
    const val AdminGrant = "admin-grant"
    const val AdminError = "admin-error"
    const val TorMap = "tor-map"
    const val TorCircuit = "tor-circuit"
    const val TorExitCountry = "tor-exit-country"
    const val TorExclude = "tor-exclude"
    const val TorPinned = "tor-pinned"
    const val TorCost = "tor-cost"
    const val TorRelays = "tor-relays"
    const val TorRelaySearch = "tor-relay-search"
    fun torSheet(sheet: TorSheet) = "tor-sheet-${sheet.name.lowercase()}"
    fun torRelay(fingerprint: String) = "tor-relay-$fingerprint"
    fun adminRevoke(badge: String) = "admin-revoke-$badge"
    fun adminBadge(badge: String) = "admin-badge-$badge"
    const val ChatFilters = "chat-filters"
    const val ChatRowMenu = "chat-row-menu"
    const val ChatRowAction = "chat-row-action-"
    const val ChatRowConfirm = "chat-row-confirm"
    const val ChatRowConfirmYes = "chat-row-confirm-yes"
    const val ChatRowPinned = "chat-row-pinned"
    const val ChatRowUnreadMark = "chat-row-unread-mark"
    const val ArchivedChats = "archived-chats"
    const val Profile = "profile"
    const val ProfileSheet = "profile-sheet"
    const val OwnProfile = "own-profile"
    const val ProfileBanner = "profile-banner"
    const val OwnProfileName = "own-profile-name"
    const val OwnProfilePronouns = "own-profile-pronouns"
    const val OwnProfileBio = "own-profile-bio"
    const val OwnProfileAddLink = "own-profile-add-link"
    const val OwnProfileBanner = "own-profile-banner"
    const val OwnProfileMessage = "own-profile-message"
    const val OwnProfileSave = "own-profile-save"
    fun ownProfileAccent(rgb: Int) = "own-profile-accent-$rgb"
    fun ownProfileLink(i: Int) = "own-profile-link-$i"
    const val ProfileMenu = "profile-menu"
    const val ProfileMessage = "profile-message"
    const val ProfileBadge = "profile-badge"
    const val ProfileNote = "profile-note"
    const val RenameContact = "rename-contact"
    const val RenameSheet = "rename-sheet"
    const val RenameField = "rename-field"
    const val SameNameWarning = "same-name-warning"
    const val OpenProfile = "open-profile"
    const val ChatThemeButton = "chat-theme-button"
    const val ChatThemeSheet = "chat-theme-sheet"
    const val ContrastCorrected = "contrast-corrected"
    const val AnyColour = "any-colour"
    const val SeedPicker = "seed-picker"
    const val LayoutGroup = "layout-group"
    const val WallpaperGroup = "wallpaper-group"
    const val MotionGroup = "motion-group"
    const val CopyTheme = "copy-theme"
    const val ImportTheme = "import-theme"
    const val UnsignedRelease = "banner-unsigned-release"
    const val ShareScreen = "share-screen"
    const val NavBar = "nav-bar"
    const val NavRail = "nav-rail"
    const val Search = "search"
    const val ComposerTray = "composer-tray"
    const val MessageActions = "message-actions"
    const val CallPip = "call-pip"
    const val MessageInfo = "message-info"
    const val SettingsSection = "settings-section"
    const val AccentGroup = "accent-group"
    const val ContrastGroup = "contrast-group"
    const val BadgeCard = "badge-card"
    const val SafetyWords = "safety-words"
    const val ShowNumbers = "show-numbers"
    const val CallToolbar = "call-toolbar"
    const val PeoplePanel = "people-panel"
    const val LayoutMenu = "layout-menu"

    fun nav(d: Destination) = "nav-${d.name.lowercase()}"

    fun section(s: SettingsSection) = "section-${s.name.lowercase()}"
}

/**
 * What the platform offers that the shared screens adapt to. [enterSends]:
 * Enter in the composer sends and Shift+Enter starts a new line (the
 * desktop, or a hardware keyboard; a touch keyboard's Enter adds a line).
 * [screenShare]: calls offer to share the screen. [wallpaperColors]: the
 * platform offers the wallpaper's colours as an accent (Android 12 and later).
 */
data class PlatformFeatures(
    val enterSends: Boolean = false,
    val screenShare: Boolean = false,
    val wallpaperColors: Boolean = false,
    /** Asks the user for a picture file and returns its bytes; null where the platform cannot. */
    val pickImage: (suspend () -> ByteArray?)? = null,
    /** Asks the user for a file to send ([images]: pictures only); null result when they back out or it is too large. */
    val pickFile: (suspend (images: Boolean) -> PickedFile?)? = null,
    /** Saves a file where the user chooses: null when they back out, false when it could not be written. */
    val saveFile: (suspend (name: String, bytes: ByteArray) -> Boolean?)? = null,
    /** Takes a photo with the camera app; its bytes, still with their metadata, which sending strips. */
    val takePhoto: (suspend () -> ByteArray?)? = null,
    /** Records voice memos; null where the platform has no constant-bitrate Opus encoder. */
    val voiceRecorder: com.getqxchat.ui.core.VoiceRecorder? = null,
    /** Plays voice memos; null where the platform cannot decode Opus. */
    val voicePlayer: com.getqxchat.ui.core.VoicePlayer? = null,
    /** The window can be kept out of screenshots and the keyboard asked not to learn (Android). */
    val screenPrivacy: Boolean = false,
    /** Biometrics are a fingerprint here, never a face. */
    val onlyFingerprint: Boolean = false,
    /** Captures the screen for a call's share; null where the platform cannot. */
    val screenCapture: com.getqxchat.ui.core.ScreenCapture? = null,
    /** Offers a text to the other apps; null where the platform cannot. */
    val shareText: ((String) -> Unit)? = null,
    /** Whether the system lets the app use the microphone. */
    val micAllowed: () -> Boolean = { true },
    /** Opens the system's settings page of this app; null where there is none. */
    val openAppSettings: (() -> Unit)? = null,
)

/** A file the user chose, read whole. */
class PickedFile(val name: String, val mime: String, val bytes: ByteArray) {
    companion object {
        /** The core refuses a file over 100 MB. */
        const val MAX_BYTES = 100_000_000
    }
}

val LocalPlatform = compositionLocalOf { PlatformFeatures() }

/** The microphone is refused: a plain sentence, and the way to the setting. */
@Composable
internal fun MicDenied(modifier: Modifier = Modifier) {
    val s = LocalStrings.current.account
    Column(modifier) {
        Text(s.micDenied, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        LocalPlatform.current.openAppSettings?.let { open ->
            TextButton(onClick = open, modifier = Modifier.testTag(Tags.OpenSettings)) { Text(s.openSettings) }
        }
    }
}

enum class Severity { Info, Warning, Alarm }

/**
 * A security state: icon and words carry the meaning, colour only the
 * severity; always one action.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecurityBanner(
    severity: Severity,
    icon: ImageVector,
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (severity) {
        Severity.Info -> scheme.secondaryContainer to scheme.onSecondaryContainer
        Severity.Warning -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        Severity.Alarm -> scheme.errorContainer to scheme.onErrorContainer
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.padding(start = SpaceTokens.Large, top = SpaceTokens.Large, end = SpaceTokens.Small)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium)) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(end = SpaceTokens.Small), verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
                    title?.let { Text(it, style = MaterialTheme.typography.titleSmallEmphasized) }
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            TextButton(onClick = onAction, modifier = Modifier.align(Alignment.End)) {
                Text(action, color = content)
            }
        }
    }
}

/**
 * Above every screen of a copy that is not a signed release, as the web
 * client shows it. It has no action: nothing makes such a copy safe.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UnsignedReleaseBanner(modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth().testTag(Tags.UnsignedRelease).semantics { liveRegion = LiveRegionMode.Polite },
        color = scheme.tertiaryContainer,
        contentColor = scheme.onTertiaryContainer,
    ) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = SpaceTokens.Large, vertical = SpaceTokens.Small),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpaceTokens.Medium),
        ) {
            Icon(QxIcons.Warning, contentDescription = null, modifier = Modifier.size(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(SpaceTokens.XSmall)) {
                Text(s.unsignedTitle, style = MaterialTheme.typography.titleSmallEmphasized)
                Text(s.unsignedBody, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** A failed call, in words, with a way to clear it. */
@Composable
fun ProblemText(text: String, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    Text(
        text,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = textAlign,
        modifier = modifier.testTag(Tags.Problem),
    )
}

/**
 * What a service that reads the screen gets of a secret field: a dot for each letter. The field itself would also give
 * what is typed under its dots, and its last letter while that one shows. Goes on every secret field, before it is shown.
 */
internal fun Modifier.onlyDots(state: TextFieldState): Modifier = semantics {
    val dots = AnnotatedString("•".repeat(state.text.length))
    editableText = dots
    inputText = dots
}
