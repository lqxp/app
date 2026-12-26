package com.getqxchat.ui.state

import com.getqxchat.ui.theme.Picture
import com.getqxchat.ui.core.GroupLogEntry
import com.getqxchat.ui.core.Alarm
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.RestoredBackup
import com.getqxchat.ui.core.ChannelHealth
import com.getqxchat.ui.core.ChannelPost
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.UnlockMethod

enum class OnboardingMode { SignIn, Create, Recover }

/** What the user is shown when a call failed; the screen picks the words. */
enum class Problem {
    WrongCredentials, LoginTaken, WrongWords, CodeNotFound, Network, Quota, Busy, KeyUnconfirmed, MissingFields, Unexpected,
    /** This version cannot do it; a newer one can. */
    UpdateNeeded,
    WrongPassphrase, WeakPassphrase, PassphrasesDiffer, UnlockCancelled, SaveFailed, ReadFailed,
    WrongPin, WeakPin, PinsDiffer, OnlyPassphrase, LastTry, NotCounted, CountStuck, KeyNotGiven, Erased, MethodLost, PassphraseLost, NoSecureHardware,
    /** No invitation was given, and this server asks for one. */
    InvitationNeeded,
    /** Used, expired or wrong: the server does not say which. */
    InvitationRefused,
    /** This server takes no new accounts. */
    SignUpClosed,
    /** An invitation was opened where an account already is: it was not used. */
    InvitationKept,
}

sealed interface Work {
    data object Idle : Work
    data object Running : Work
    /** A proof of work is being solved; [fraction] is below 1 until it ends. */
    data class ProvingWork(val fraction: Float) : Work
}

enum class Connection { Connecting, Online, Offline }

sealed interface Phase {
    /** The core is being opened (configuration checked, state loaded). */
    data object Starting : Phase

    /** The core refused to start, for example a configuration that fails its checks. */
    data class Unavailable(val failure: CoreFailure) : Phase

    /** First start: the user picks how the data saved on this device is unlocked. */
    data class CreateVault(
        val methods: List<UnlockMethod>,
        /** What opens the vault day to day; the passphrase always does too. */
        val method: UnlockMethod,
        val work: Work,
        val problem: Problem?,
        /** Chosen, while the PIN is being chosen; closed by the model. */
        val passphrase: Secret? = null,
        /** A first start: the welcome page is on screen, and nothing secret is asked before the vault that will keep it. */
        val welcome: Boolean = false,
        /** The welcome page was left for this vault. */
        val begun: Boolean = false,
    ) : Phase

    data class Locked(
        /** The way to unlock on screen, one of [methods]. */
        val method: UnlockMethod,
        val work: Work,
        val problem: Problem?,
        val methods: List<UnlockMethod> = listOf(method),
        /** The PIN waits until the vault's clock says this (see [AppModel.pinWaitMs]). */
        val pinOpensAtMs: Long = 0,
        /** Before the wrong tries erase; null: said by nothing yet (see [UnlockLimits.triesLeft]). */
        val triesLeft: Int? = null,
    ) : Phase

    /**
     * The saved data cannot be used (damaged, [keyMissing]: the key store
     * did not give its key, or [newer]: written by a later version). Nothing
     * was deleted; the user chooses. [readable]: the vault opened, so its
     * messages may still be exported. [retried]: the key was already asked
     * for again, so more than trying again is offered. [vault]: the one this
     * is about, and the only one its erasure touches.
     */
    data class StateCorrupted(
        val work: Work, val newer: Boolean = false, val readable: Boolean = false,
        val keyMissing: Boolean = false, val retried: Boolean = false,
        val vault: com.getqxchat.ui.core.VaultId? = null,
    ) : Phase

    /**
     * An erasure the user asked for did not end. [whole]: it had not begun
     * and [vault], the one asked about, is all there; otherwise the next start ends it.
     */
    data class EraseFailed(val work: Work, val whole: Boolean, val vault: com.getqxchat.ui.core.VaultId? = null) : Phase

    /** [unfinished]: the login of the account here whose words were never confirmed; only its password is asked for. [chosen]: [mode] was picked on the welcome page already. */
    data class Onboarding(val mode: OnboardingMode, val work: Work, val problem: Problem?, val unfinished: String? = null, val chosen: Boolean = false) : Phase

    /** New accounts save the 24 words in a file, or write them down and type back three of them. */
    data class RecoverySetup(
        /** Zeroed by the model when the phase ends. */
        val words: Secret,
        val confirm: List<Int>,
        val step: RecoveryStep,
        val work: Work,
        val problem: Problem?,
        /** The file with these words was written: they need no typing back. */
        val saved: Boolean = false,
        /** Other words may have been saved before; they are worth nothing now. */
        val again: Boolean = false,
    ) : Phase

    data class Chats(
        val me: String,
        val contacts: List<Contact>,
        val connection: Connection,
        /** The server showed two different feeds: new messages are paused. */
        val splitView: Boolean,
        val alarms: List<Alarm>,
        val open: Conversation?,
        val invite: InviteSheet?,
        val safety: SafetySheet?,
        val problem: Problem?,
        /** Open while the settings screen shows. */
        val settings: SettingsState? = null,
        val call: CallState? = null,
        /** The configuration names a public channel. */
        val hasChannel: Boolean = false,
        /** Open while the public channel shows. */
        val channel: ChannelView? = null,
        /** Last message and new-message count of each chat. */
        val previews: Map<ContactId, ChatPreview> = emptyMap(),
        /** Pinned, archived, marked unread or renamed chats; the others are absent. */
        val flags: Map<ContactId, com.getqxchat.ui.core.ChatFlags> = emptyMap(),
        /** Open while a profile card shows. */
        val profile: ContactProfile? = null,
        /** Open while a group's info shows. */
        val group: GroupSheet? = null,
        /** Open while a new group is named or a group link is typed. */
        val newGroup: NewGroupSheet? = null,
        /** Open while the account is being deleted. */
        val deleteAccount: DeleteAccountSheet? = null,
        /** Open while a device is being linked. */
        val pairing: PairingSheet? = null,
        /** Open while the chat's shared media show. */
        val sharedMedia: SharedMediaSheet? = null,
        /** What opening the account mended or could not read, until dismissed. */
        val repairs: com.getqxchat.ui.core.StoreRepairs? = null,
        /** The pictures of contacts and groups that have one, decoded, with their colour. */
        val pictures: Map<ContactId, Picture> = emptyMap(),
        val myPicture: Picture? = null,
        /** The status we chose; null when none is set. */
        val myStatus: com.getqxchat.ui.core.StatusKind? = null,
    ) : Phase
}

/** The vaults a newer one replaced; [problem]: the last thing asked of them failed. */
data class SetAsideVaults(val vaults: List<com.getqxchat.ui.core.SetAside> = emptyList(), val problem: Problem? = null)

enum class RecoveryStep { Write, Confirm }

/**
 * True while the screen shows a secret: recovery words, a password or
 * passphrase field, or a safety number. The platform keeps such screens
 * out of screenshots and the recent-apps preview.
 */
fun Phase.showsSecrets(): Boolean = when (this) {
    is Phase.Onboarding, is Phase.RecoverySetup, is Phase.CreateVault, is Phase.Locked -> true
    is Phase.Chats -> safety != null
    Phase.Starting, is Phase.Unavailable, is Phase.StateCorrupted, is Phase.EraseFailed -> false
}

data class ThreadView(val root: MessageId, val messages: List<Message>)

data class Conversation(
    val contact: Contact,
    val messages: List<Message>,
    /** A message of this contact was held back by the server. */
    val withheld: Boolean,
    val sending: Boolean,
    /** The tally of each poll shown. */
    val polls: Map<MessageId, Poll> = emptyMap(),
    /** A group's members, for names, mentions and moderation. */
    val members: List<GroupMember> = emptyList(),
    /** Open while a message's earlier texts show. */
    val history: List<String>? = null,
    /** What each attachment message shows now. */
    val attachments: Map<MessageId, com.getqxchat.ui.core.AttachmentShown> = emptyMap(),
    /** Messages unread when this conversation was opened: the divider goes before the first. */
    val unreadAtOpen: Int = 0,
    /** The pinned bar: the last pinned first, at most 10. */
    val pins: List<Message> = emptyList(),
    /** Show the pin action: one-to-one always, in a group only with a role the core lets pin. */
    val canPin: Boolean = false,
    val forward: com.getqxchat.ui.screens.forward.ForwardSheet? = null,
    val info: com.getqxchat.ui.core.MessageInfo? = null,
    /** A message to scroll to once it is in [messages] (from a search hit); the screen clears it. */
    val jumpTo: MessageId? = null,
    /** Messages copied from another device when this one was linked: one line goes after the newest. */
    val imported: com.getqxchat.ui.core.ImportedHistory? = null,
    /** Open thread of this conversation, reloaded with its messages. */
    val thread: ThreadView? = null,
    /** Just opened, its messages not read yet: nothing says there are none. */
    val loading: Boolean = false,
)

/** A group's info: members, waiting requests, the admin log and the last link made. */
data class GroupSheet(
    val members: List<GroupMember>,
    val requests: List<JoinRequest>,
    val log: List<GroupLogEntry>,
    val link: String? = null,
    val work: Work = Work.Idle,
    val problem: Problem? = null,
    /** Owners and admins change it; the others see the calls, read only. */
    val policy: GroupPolicy? = null,
    /** Our open invite links (owners and admins). */
    val links: List<com.getqxchat.ui.core.InviteLink> = emptyList(),
    /** Friends invited from here who are not members yet. */
    val invited: Set<ContactId> = emptySet(),
    /** The group's description and image. */
    val about: com.getqxchat.ui.core.GroupAbout? = null,
    val fingerprint: com.getqxchat.ui.core.MemberListFingerprint? = null,
    /** Names the admin log keeps, former members included. */
    val logNames: Map<com.getqxchat.ui.core.MemberId, String> = emptyMap(),
    /** The words being compared with one member. */
    val safety: com.getqxchat.ui.core.MemberSafety? = null,
    /** The account's badges (seniority included) and those this group sees. */
    val ownBadges: List<String> = emptyList(),
    val shownBadges: List<String> = emptyList(),
)

/** What the group's admins set: only admins write ([locked]), a pause between one member's messages, the disappearing timer. */
data class GroupPolicy(val locked: Boolean, val slowModeSeconds: Int, val timer: com.getqxchat.ui.core.ExpiryTimer, val callsEnabled: Boolean = true, val callsAdminsOnly: Boolean = false)

enum class NewGroupMode { Create, Join }

data class NewGroupSheet(
    val mode: NewGroupMode,
    val work: Work = Work.Idle,
    val problem: Problem? = null,
    val joined: String? = null,
    /** The group of the link typed, read once per link. */
    val preview: com.getqxchat.ui.core.GroupLinkPreview? = null,
)

/** Linking a device to the account, on either side. */
sealed interface PairingSheet {
    val problem: Problem?

    /**
     * The device that holds the account: [code] to scan or type on the new
     * device, then the three short [codes] to pick from once it answered;
     * [chosen] once the user picked the one the new device shows.
     */
    data class Offer(
        val code: String?,
        val qr: com.getqxchat.ui.core.QrMatrix?,
        val codes: List<String>? = null,
        val chosen: Boolean = false,
        /** The new device is in the devices' group. */
        val linked: Boolean = false,
        override val problem: Problem? = null,
    ) : PairingSheet

    /** The new device: the code typed, then the [shortCode] to compare; [joined] once in. */
    data class Join(
        val shortCode: String?,
        val started: Boolean = false,
        val confirmed: Boolean = false,
        val joined: Boolean = false,
        override val problem: Problem? = null,
    ) : PairingSheet
}

data class DeleteAccountSheet(val work: Work = Work.Idle, val problem: Problem? = null)

/** What the backups section shows. */
data class BackupState(
    /** Backups run by themselves once the recovery words are set here. */
    val enabled: Boolean,
    val lastVersion: Long? = null,
    val restored: RestoredBackup? = null,
    val work: Work = Work.Idle,
    val problem: Problem? = null,
)

data class InviteSheet(val code: InviteCode?, val work: Work, val problem: Problem?)

/**
 * [code] is the text of the scannable code and [qr] its modules; [mismatch]
 * is set after a scanned code did not match.
 */
data class SafetySheet(
    val contact: ContactId,
    val name: String,
    val digits: String,
    val code: String? = null,
    val qr: QrMatrix? = null,
    val mismatch: Boolean = false,
    /**
     * The same value as [digits] as 8 words of a fixed English list, the
     * first thing compared aloud; without them the digits show instead.
     */
    val words: List<String>? = null,
    /** The contact's key all of this is of: "They match" is about it alone. */
    val key: String = "",
    /** The key changed while the user compared: said first, the new number shows once they ask. */
    val changedAgain: Boolean = false,
)

/** The public channel as shown: [name] from its verified genesis, the newest posts oldest first. */
data class ChannelView(val name: String?, val health: ChannelHealth, val posts: List<ChannelPost>, val connection: Connection)
