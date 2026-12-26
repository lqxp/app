package com.getqxchat.ui.core

import kotlin.jvm.JvmInline
import kotlinx.coroutines.flow.StateFlow

@JvmInline
value class ContactId(val raw: String)

@JvmInline
value class MessageId(val raw: String)

/** A one-to-one contact, or a group when [group] is set (its [id] is the group's conversation). */
/** One relay of the consensus Arti holds; [country] is empty when unknown. */
data class TorRelay(
    val nickname: String,
    val fingerprint: String,
    val country: String,
    val bandwidthKbs: Int,
    val guard: Boolean = false,
    val exit: Boolean = false,
    val badExit: Boolean = false,
    val fast: Boolean = false,
    val stable: Boolean = false,
)

data class Contact(
    val id: ContactId,
    val displayName: String,
    val verified: Boolean,
    val blocked: Boolean = false,
    val group: Group? = null,
    /** The contact's key changed since the user last compared it. */
    val keyChanged: Boolean = false,
    /** [keyChanged] because the numbers did not match, not because the key changed. */
    val checkFailed: Boolean = false,
) {
    /**
     * Null while nothing is known beyond "not verified by you".
     */
    val verification: Verification?
        get() = when {
            checkFailed -> Verification.CheckFailed
            keyChanged -> Verification.KeyChanged
            verified -> Verification.Verified
            else -> null
        }
}

/**
 * The verification states, shown everywhere in the same words and
 * shapes: compared by the user, checked by key transparency, or a key that
 * changed since the last check, or numbers that did not match.
 */
enum class Verification { Verified, Automatic, KeyChanged, CheckFailed }

/** Where a message stands, as the core proved it. */
enum class Delivery {
    /** Encrypted, deposit not yet acknowledged. */
    Sending,
    /** Acknowledged by the server: a promise, not yet a proof. */
    Sent,
    /** Seen in the signed, verified feed. */
    Confirmed,
    /** From the contact. */
    Received,
}

/** The message a reply answers, as this device has it: only its id travels with the reply. */
sealed interface Quote {
    /** The original's first line; [truncated] when the original is longer. */
    data class Text(val fromMe: Boolean, val snippet: String, val truncated: Boolean, val target: MessageId? = null) : Quote

    /** An original of a type this version cannot show. */
    data class Unsupported(val fromMe: Boolean, val target: MessageId? = null) : Quote

    /** This device never had the original, or no longer has it. */
    data object Unavailable : Quote
}

/** One emoji under a message: how many people chose it, this account among them or not. */
data class Reaction(val emoji: String, val count: Int, val mine: Boolean)

/** What a message is beyond its text. */
sealed interface MessageKind {
    data object Text : MessageKind
    /** The tally comes from [Core.poll]. */
    data class Poll(val question: String) : MessageKind
    /** [waveform]: a voice memo's 1 to 64 amplitudes (0-255), sent with it. */
    data class Attachment(val file: FileKind, val size: Long, val name: String?, val durationMs: Long?, val waveform: ByteArray? = null) : MessageKind
    /** Deleted for everyone by its author or a moderator. */
    data object Deleted : MessageKind
    /** A change to the disappearing-message timer, not user content. */
    data object ExpiryChange : MessageKind
    data object Unsupported : MessageKind
}

enum class FileKind { File, Image, Video, Audio, Voice, Avatar }

/** What an attachment message can show now. */
sealed interface AttachmentShown {
    data class Sending(val done: Int, val total: Int) : AttachmentShown
    /** Not fetched yet: a tap fetches it. */
    data object Remote : AttachmentShown
    data class Fetching(val done: Int, val total: Int) : AttachmentShown
    /** An image the core checked, as plaintext bytes to decode. */
    class Image(val bytes: ByteArray) : AttachmentShown
    /** A voice memo the core checked: its Opus frames for the platform's player. */
    class Voice(val frames: List<ByteArray>, val durationMs: Int) : AttachmentShown
    /** Kept on this device, not shown inline. */
    data object Saved : AttachmentShown
    /** The server erased it, or it failed its checks. */
    data object Gone : AttachmentShown
}

/** [text] is null for a message of a type this version cannot show; a text shows its last edit. */
data class Message(
    val id: MessageId,
    val fromMe: Boolean,
    val text: String?,
    val sentAtMs: Long,
    val delivery: Delivery,
    val replyTo: Quote? = null,
    val reactions: List<Reaction> = emptyList(),
    val edited: Boolean = false,
    val kind: MessageKind = MessageKind.Text,
    /** The author's member id in a group; null for our own messages. */
    val sender: MemberId? = null,
    // the sender marked it forwarded (never from whom or where); pinned in its chat.
    val forwarded: Boolean = false,
    val pinned: Boolean = false,
    /** Starred on this device; the "Saved messages" list has it, nobody else sees it. */
    val saved: Boolean = false,
    /** Set on the entries of the "Saved messages" list: the chat the message belongs to. */
    val chat: ContactId? = null,
    /** The group author's display name, resolved for Saved even outside the open chat. */
    val senderName: String? = null,
    /** The tick of one of our messages as the core reports it; null where it is not known (then [delivery] tells). */
    val tick: Tick? = null,
    /** One of ours in a group while our read receipts are on: who read it. */
    val seenBy: List<MemberId>? = null,
    /** [text] is written in the Markdown subset and is drawn by the Markdown renderer. */
    val markdown: Boolean = false,
    /** Replies kept in this message's thread, including those outside the shown page. */
    val threadReplies: Int = 0,
    /** What of it the other person will never read. */
    val lost: Lost? = null,
) {
    /** Only a file is kept whole on this device once it is lost. */
    val canSendAgain: Boolean get() = (lost == Lost.Message || lost == Lost.MaybeMessage) && kind is MessageKind.Attachment
}

/** What waited too long for a contact's new key to be confirmed: the message, our last edit of it or our delete for everyone. [MaybeMessage] left without an answer; [Unknown] is of a newer version. */
enum class Lost { Message, Edit, Delete, MaybeMessage, Unknown }

@JvmInline
value class MemberId(val raw: String)

enum class GroupRole { Owner, Admin, Moderator }

data class Group(
    val members: Int,
    val ownRole: GroupRole?,
    /** We were removed: the history stays, nothing more can be sent. */
    val removed: Boolean,
    /** Only admins write. */
    val locked: Boolean,
    val slowModeSeconds: Int,
    /** The group's image (WebP) once fetched; the app reads it again when the group changes. */
    val image: ByteArray? = null,
)

data class GroupMember(
    val id: MemberId, val name: String?, val role: GroupRole?, val me: Boolean, val mutedUntilMs: Long?,
    /** This device verified the member in this group. */
    val verified: Boolean = false,
    /** Badges the member proved in this group (names). */
    val badges: List<String> = emptyList(),
    /** MLS leaves of this member's devices; a call peer's verified leaf maps to this member. */
    val leaves: List<Int> = emptyList(),
)

/** What two members of a group compare: 60 digits and the same value as 8 words. */
data class MemberSafety(val member: MemberId, val digits: String, val words: List<String>)

data class JoinRequest(val request: String, val name: String)

/** One of our open invite links: [uses] 0 is unlimited; valid through [expiresDay] (days since 1970-01-01 UTC). */
data class InviteLink(val invite: String, val uses: Int, val used: Int, val approval: Boolean, val expiresDay: Long)

/** A group's description and image; [image] is the decrypted WebP once fetched ([hasImage] while it is still on its way). */
class GroupAbout(val description: String?, val image: ByteArray?, val hasImage: Boolean, val mayEdit: Boolean)

/** The member-list fingerprint of a group: 6 words over every device of every member, and the epoch read. */
data class MemberListFingerprint(val words: List<String>, val epoch: Long)

sealed interface AdminAction {
    data class Added(val member: MemberId) : AdminAction
    data class Removed(val member: MemberId) : AdminAction
    data class Banned(val member: MemberId) : AdminAction
    data class Unbanned(val member: MemberId) : AdminAction
    data class RoleChanged(val member: MemberId, val role: GroupRole?) : AdminAction
    data object SettingsChanged : AdminAction
    data class Muted(val member: MemberId, val untilMs: Long) : AdminAction
    data class Unmuted(val member: MemberId) : AdminAction
    data class MessagesDeleted(val count: Int) : AdminAction
}

data class GroupLogEntry(val atMs: Long, val actor: MemberId, val action: AdminAction)

/** Votes are not anonymous: each option names who chose it. */
data class Poll(
    val question: String,
    val options: List<PollOption>,
    val multi: Boolean,
    val closed: Boolean,
    val voters: Int,
    /** Bit set of our choices. */
    val ownChoices: Int,
    val canClose: Boolean,
)

data class PollOption(val text: String, val voters: List<MemberId>)

/** Ticks under our own messages. There is no failed tick: a deposit waits until it leaves. */
enum class Tick { Sending, Sent, Delivered, Read }

/** What [Core.forwardMessage] needs: a file goes to one-to-one chats only. */
data class ForwardNeeds(val file: Boolean, val thumbnail: Boolean)

data class ForwardedMessage(val source: MessageId, val contact: ContactId, val message: MessageId)

/** Where one recipient is with one of our messages; times are this device's clock when the receipt arrived. */
data class RecipientInfo(val member: MemberId?, val delivered: Boolean, val deliveredAtMs: Long?, val read: Boolean, val readAtMs: Long?)

data class MessageInfo(val message: MessageId, val tick: Tick, val sentAtMs: Long, val recipients: List<RecipientInfo>)

/** How sure the app is that a restored backup is the newest one. */
enum class BackupFreshness { Verified, Logged, Unverifiable }

/** One of the account's devices; [addedDay] counts days since 1970-01-01 UTC. */
data class LinkedDevice(val name: String, val addedDay: Int, val thisDevice: Boolean, val id: String)

/** The messages of a chat copied from another of the account's devices when this one was linked: [count] still kept, the newest sent at [untilMs]. */
data class ImportedHistory(val source: String, val count: Int, val untilMs: Long)

data class RestoredBackup(val version: Long, val contacts: Int, val freshness: BackupFreshness)

/** A chat's place in the list, kept by the core and shared with the user's other devices only. */
/** Recently used emoji, most recent first (at most 24), and the skin tone: 0 default, 1 to 5 U+1F3FB to U+1F3FF. */
data class EmojiPrefs(val recent: List<String> = emptyList(), val tone: Int = 0)

data class ChatFlags(
    val pinned: Boolean = false,
    val archived: Boolean = false,
    /** Shown as unread although every message was seen. */
    val markedUnread: Boolean = false,
    /** The name the user gave the contact; null shows the contact's own. */
    val nickname: String? = null,
)

/** What the app keeps per conversation, sealed in the vault beside the core state. */
data class ChatValues(
    /** The name the user gave the contact; null shows the contact's own. */
    val localName: String? = null,
    val note: String? = null,
    val theme: ChatTheme? = null,
    /** Messages received up to this time were read on this account. */
    val readUpToMs: Long? = null,
    /** The conversation's own settings rows, by catalogue id. */
    val rows: Map<String, Int> = emptyMap(),
) {
    val empty: Boolean get() = this == ChatValues()
}

/** A contact's safety number as 60 [digits], 8 [words] and the text of a QR [code], and the [key] they are of. */
data class Safety(val key: String, val digits: String, val words: List<String>?, val code: String)

/** The app's own values: settings rows the core has no field for, by id, and each chat's [ChatValues]. */
data class AppValues(val rows: Map<String, Int> = emptyMap(), val chats: Map<ContactId, ChatValues> = emptyMap()) {
    fun chat(id: ContactId): ChatValues = chats[id] ?: ChatValues()

    fun withChat(id: ContactId, change: (ChatValues) -> ChatValues): AppValues {
        val next = change(chat(id))
        return copy(chats = if (next.empty) chats - id else chats + (id to next))
    }
}

data class InviteCode(val code: String, val expiresAtMs: Long)

/** A QR code, [size] rows of [size] modules row by row; true is dark. */
class QrMatrix(val size: Int, val dark: List<Boolean>)

enum class ChannelHealth {
    Ok,
    /** The server showed the channel differently to different readers: nothing is read until the user reads it again. */
    SplitView,
    /** Posts under a signed head are missing, or not cosigned by the witnesses yet: later posts wait. */
    Withheld,
    /** No cosigned head for over an hour: the posts shown may be out of date. */
    Stale,
}

enum class ChannelRemoval { Moderator, Owner }

/** A post of the public channel, covered by a witnessed head; [text] is empty once [removed]. */
data class ChannelPost(
    val index: Long,
    val author: String,
    /** Days since 1970-01-01 UTC. */
    val day: Int,
    val replyTo: Long?,
    val text: String,
    val removed: ChannelRemoval?,
)

data class ChannelStatus(val name: String?, val health: ChannelHealth)

/** 24 words and the 0-based positions the user types back. */
class RecoveryWords(val words: Secret, val confirm: List<Int>)

/** Evaluations of a running proof of work against the `2^bits` expected. */
data class PowProgress(val tried: Long, val expected: Long) {
    /** Never reaches 1 before the solve ends: the search has no fixed end. */
    val fraction: Float get() = (tried.toDouble() / expected).coerceIn(0.0, MAX_SHOWN).toFloat()

    private companion object {
        const val MAX_SHOWN = 0.99
    }
}

/** The alarms of qxp-core; the adapter maps every one of them. */
enum class AlarmKind {
    TransparencyLogRollback, TransparencyLogFork, TransparencyLogSplitView, TransparencyLogProofRefused, TransparencyLogStale,
    TokenKeyDuplicate, TokenKeyGeneration, TokenKeyRotated, BadgeKeyDuplicate, DepositOmitted, InviteReused,
    InviteBadWelcome, InviteDuplicateContact, RemovedFromConversation, ConversationForeignMember,
    FeedSplitView, FeedProofRefused, FeedEquivocation, FeedBadSignature, FeedEpochGap, RetryOverflow, ConfigInvalid,
    ConfigRollback, ConfigKeyChanged, ConfigExpired, ConfigSplitView, ConfigNotLogged,
    ReleaseNotLogged, ReleaseBelowMinimum, ReleaseSplitView, AppReleaseSplitView, BackupRollback, BackupLogMismatch,
    MessageWithheld, AttachmentCorrupt, ChannelSplitView, ChannelWithheld, ChannelEntryRejected, ChannelNotWitnessed,
    ChannelRevocationWithheld, ContactKeyMismatch, ContactKeyConflict, KtMapSplitView, ContactKeyWithheld,
    ContactKeyChanged, DeviceCertUnknown, ContactKeyRevoked, PeerDeviceUnlogged, Unknown,
}

data class Alarm(val kind: AlarmKind, val contact: ContactId?)

/** What a notification may show, as the conversation's setting allows: the core fills only that. */
sealed interface NotificationContent {
    data object NewMessage : NotificationContent
    data class Sender(val name: String) : NotificationContent
    data class SenderAndText(val name: String, val text: String) : NotificationContent
}

/** A message to notify, already filtered by mute, blocks and do-not-disturb in the core. */
data class Notification(val contact: ContactId, val message: MessageId, val unread: Int, val content: NotificationContent, val silent: Boolean = false)

@JvmInline
value class CallId(val raw: String)

/** Where a call stands, as the core reports it. */
enum class CallPhase { Ringing, Calling, Connecting, Active, Ended }

sealed interface CallEvent {
    data class Incoming(val call: CallId, val contact: ContactId, val video: Boolean) : CallEvent
    data class Phase(val call: CallId, val phase: CallPhase) : CallEvent
    /** A member's microphone, camera and screen; [peer] is its number in the call. */
    data class PeerMedia(val call: CallId, val microphone: Boolean, val camera: Boolean, val peer: Int = 0, val screen: Boolean = false) : CallEvent
    /** An invitation that could no longer ring: a new entry in the call history. */
    data class Missed(val contact: ContactId) : CallEvent
    /** The other side's call keys: bound to its MLS leaf ([verified]), or refused (its media must not play). */
    data class PeerTrust(val call: CallId, val verified: Boolean, val peer: Int = 0) : CallEvent
    /** A member came into the call or left it: read [Core.callPeers] again. */
    data class Roster(val call: CallId) : CallEvent
    /** The relay took our screen ([admitted]), or had no room for it. */
    data class ScreenAdmitted(val call: CallId, val admitted: Boolean) : CallEvent
    /** A host control of a group call took effect; re-read [callHostInfo]. */
    data class Host(val call: CallId, val event: CallHostEvent) : CallEvent
}

/** What a group-call host control changed. */
sealed interface CallHostEvent {
    data object WaitingChanged : CallHostEvent
    data object Admitted : CallHostEvent
    data object Denied : CallHostEvent
    data object Removed : CallHostEvent
    data class MuteRequested(val by: MemberId) : CallHostEvent
    data object Moved : CallHostEvent
    data object KeyStalled : CallHostEvent
}

/** Group-call admission and host rights as the core saw them. */
data class CallHostInfo(
    val waitingRoom: Boolean,
    val host: Boolean,
    val canJoin: Boolean,
    val mustAsk: Boolean,
    val waitingSelf: Boolean,
    /** Members waiting for admission, oldest first. */
    val waiting: List<MemberId>,
    /** Members a host removed. */
    val removed: List<MemberId>,
)

/**
 * Another member of a call as the core sees it. [verified]: its
 * announcement bound its call keys to its MLS leaf; until then, and after
 * a refusal, none of its media plays. [name] is the one it gave itself.
 */
data class CallPeer(
    val peer: Int,
    val name: String?,
    val verified: Boolean,
    val microphone: Boolean = false,
    val camera: Boolean = false,
    val screen: Boolean = false,
    /** Its verified MLS leaf in the group, used to map host controls to a member. */
    val leaf: Int? = null,
)

/** Corner of the call stage that holds our own picture. */
enum class SelfCorner { TopStart, TopEnd, BottomStart, BottomEnd }

/** How this device shows our own picture in calls; kept with the device's state, never sent. */
data class SelfView(val hidden: Boolean = false, val corner: SelfCorner = SelfCorner.BottomEnd)

/** Why a call of the history ended, as the row says it. */
enum class CallOutcome { Talked, Missed, Declined, Cancelled, NoAnswer, Elsewhere, Failed }

/** One call of this device's history; never on the server or the other devices. */
data class CallLogEntry(
    val id: CallId,
    val contact: ContactId,
    val outgoing: Boolean,
    val video: Boolean,
    val outcome: CallOutcome,
    val startedMs: Long,
    val durationMs: Long,
    val missed: Boolean,
    /** Erased then, with the chat's disappearing timer. */
    val expiresMs: Long? = null,
)

/** What happened since the last [Core.takeEvents]. */
data class CoreEvents(
    val alarms: List<Alarm> = emptyList(),
    val notifications: List<Notification> = emptyList(),
    val calls: List<CallEvent> = emptyList(),
    /** Groups whose members, roles, description or image changed. */
    val groupsChanged: List<ContactId> = emptyList(),
    /** Another device was added or revoked, or this one was: read the device list again. */
    val devicesChanged: Boolean = false,
)

/** What an alarm is about, which picks the words the user reads. */
enum class AlarmGroup { KeyLog, Feed, Config, Release, Backup, Invite, Removed, Channel, Attachment, Other }

val AlarmKind.group: AlarmGroup
    get() = when (this) {
        AlarmKind.TransparencyLogRollback, AlarmKind.TransparencyLogFork, AlarmKind.TransparencyLogSplitView,
        AlarmKind.TransparencyLogProofRefused, AlarmKind.TransparencyLogStale, AlarmKind.ContactKeyMismatch, AlarmKind.ContactKeyConflict,
        AlarmKind.KtMapSplitView, AlarmKind.ContactKeyWithheld, AlarmKind.ContactKeyChanged, AlarmKind.DeviceCertUnknown,
        AlarmKind.ContactKeyRevoked, AlarmKind.PeerDeviceUnlogged -> AlarmGroup.KeyLog
        AlarmKind.FeedSplitView, AlarmKind.FeedProofRefused, AlarmKind.FeedEquivocation, AlarmKind.FeedBadSignature,
        AlarmKind.DepositOmitted, AlarmKind.FeedEpochGap -> AlarmGroup.Feed
        AlarmKind.ConfigInvalid, AlarmKind.ConfigRollback, AlarmKind.ConfigKeyChanged, AlarmKind.ConfigExpired,
        AlarmKind.ConfigSplitView, AlarmKind.ConfigNotLogged -> AlarmGroup.Config
        AlarmKind.ReleaseNotLogged, AlarmKind.ReleaseBelowMinimum, AlarmKind.ReleaseSplitView,
        AlarmKind.AppReleaseSplitView -> AlarmGroup.Release
        AlarmKind.BackupRollback, AlarmKind.BackupLogMismatch -> AlarmGroup.Backup
        AlarmKind.InviteReused, AlarmKind.InviteBadWelcome, AlarmKind.InviteDuplicateContact -> AlarmGroup.Invite
        AlarmKind.RemovedFromConversation, AlarmKind.ConversationForeignMember -> AlarmGroup.Removed
        AlarmKind.ChannelSplitView, AlarmKind.ChannelWithheld, AlarmKind.ChannelEntryRejected, AlarmKind.ChannelNotWitnessed,
        AlarmKind.ChannelRevocationWithheld -> AlarmGroup.Channel
        AlarmKind.AttachmentCorrupt -> AlarmGroup.Attachment
        AlarmKind.TokenKeyDuplicate, AlarmKind.TokenKeyGeneration, AlarmKind.TokenKeyRotated, AlarmKind.BadgeKeyDuplicate,
        AlarmKind.RetryOverflow, AlarmKind.MessageWithheld,
        AlarmKind.Unknown -> AlarmGroup.Other
    }

/** Why a signed server configuration was refused. */
enum class ConfigFault { Invalid, Rollback, KeyChanged, Expired, SplitView, NotLogged }

/** Typed failures of core calls. */
sealed class CoreFailure : Exception() {
    data class ConfigRefused(val fault: ConfigFault) : CoreFailure()
    /** Wrong login, password or recovery words. */
    data object AuthFailed : CoreFailure()
    /** Unknown, used or expired. */
    data object NotFound : CoreFailure()
    /** The login is taken. */
    data object LoginTaken : CoreFailure()
    /** Already done: a badge already granted, or a built-in one. */
    data object Conflict : CoreFailure()
    /** Malformed input or a wrong confirmation word. */
    data object Invalid : CoreFailure()
    data object Quota : CoreFailure()
    /** The [key] of [contact] changed since the user verified it: nothing was sent until they confirm it ([KeyQuestions]). */
    data class KeyUnconfirmed(val contact: ContactId, val key: String) : CoreFailure()
    data object Network : CoreFailure()
    data object Busy : CoreFailure()
    /** The saved state does not open or the core refuses it. */
    data object StateCorrupted : CoreFailure()
    /** Saved by a newer version of the app. */
    data object Unsupported : CoreFailure()
    /** The disk refused a read: it says nothing of the data. */
    data object Storage : CoreFailure()
    /** A release build with a configuration other than the production one. */
    data object NotProduction : CoreFailure()
    /** Anything else; the detail goes to diagnostics, not to the user. */
    data class Other(val detail: String) : CoreFailure()
}

/**
 * The calls the state holders make on qxp-core. Implemented over the
 * UniFFI bindings in `src/coreMain`; every call may throw [CoreFailure].
 */
// Busy and Away, set on another device, are kept but neither offered nor named yet.
enum class StatusKind { Online, Idle, DoNotDisturb, Invisible, Busy, Away }

data class ProfileStatus(val kind: StatusKind, val text: String? = null, val expiresAtMs: Long? = null)

/** Our profile as edited; the core enforces every bound ([CoreFailure.Invalid] and friends). [accent] is 0xRRGGBB. */
data class OwnProfile(
    val displayName: String,
    val bio: String? = null,
    val pronouns: String? = null,
    val accent: Int? = null,
    val status: ProfileStatus? = null,
    val links: List<String> = emptyList(),
)

/** What a contact shared; [banner] is the decrypted WebP once fetched. */
data class SharedProfile(
    val displayName: String,
    val bio: String? = null,
    val pronouns: String? = null,
    val accent: Int? = null,
    val status: ProfileStatus? = null,
    val links: List<String> = emptyList(),
    val banner: ByteArray? = null,
)

/** A contact's picture as they last sent it: [id] names it, [image] is null while it is on its way or already known. */
class ContactPicture(val id: String, val image: ByteArray?)

interface Core {
    suspend fun ownProfile(): OwnProfile
    /** Sent to each contact at its own random time; the core refuses a fifth link, a link that is not plain https, an oversized text. */
    suspend fun setProfile(profile: OwnProfile)
    suspend fun ownBanner(): ByteArray?
    /** A WebP of at most 1 024 x 512 pixels in one object, or null to remove; the core refuses anything else. */
    suspend fun setBanner(image: ByteArray?)
    /** A WebP of at most 512 x 512 pixels in one object, or null to remove; the core refuses anything else. */
    suspend fun setAvatar(image: ByteArray?)
    suspend fun contactProfile(contact: ContactId): SharedProfile
    /** Our picture as sent, if any. */
    suspend fun ownAvatar(): ByteArray? = null
    /** The contact's picture, null when they have none; its bytes are not read again when it is the one [known]. */
    suspend fun contactPicture(contact: ContactId, known: String? = null): ContactPicture? = null
    /**
     * [invitation] (see [invitationIn]) stays the caller's. [CoreFailure.AuthFailed]: it is missing, used,
     * expired or wrong; [CoreFailure.Unsupported]: this server takes no new accounts.
     */
    suspend fun register(login: String, password: Secret, displayName: String, invitation: Secret? = null)
    /** Answers at once, also while [register] is solving its proof of work. */
    fun powProgress(): PowProgress?
    suspend fun login(login: String, password: Secret)
    suspend fun recover(login: String, words: Secret, newPassword: Secret)
    /** True once an account is set up in the saved state. */
    suspend fun signedIn(): Boolean
    /** What opening the account mended and could not read. */
    suspend fun storeRepairs(): StoreRepairs
    suspend fun displayName(): String
    suspend fun recoveryRequired(): Boolean
    suspend fun recoveryGenerate(): RecoveryWords
    /** [answers]: the asked words, in order, separated by spaces. */
    suspend fun recoveryConfirm(password: Secret, answers: Secret)
    /** A link that adds us once; every call makes another one. */
    suspend fun createInvite(): String = throw CoreFailure.Unsupported
    /** Adds whoever made [link]; [CoreFailure.Invalid] when it is not an invitation. */
    suspend fun acceptInvite(link: String): ContactId = throw CoreFailure.Unsupported
    suspend fun createInviteCode(): InviteCode
    suspend fun acceptInviteCode(code: String): ContactId
    suspend fun sendText(contact: ContactId, text: String): MessageId
    /** A text marked silent; receivers notify without sound. */
    suspend fun sendSilently(contact: ContactId, text: String): MessageId
    suspend fun sendReply(contact: ContactId, text: String, to: MessageId): MessageId
    /** A text in a group naming [mentions], or every member with [everyone]. */
    suspend fun sendMention(contact: ContactId, text: String, replyTo: MessageId?, mentions: List<MemberId>, everyone: Boolean): MessageId
    /** A new text for one of our own texts (within 24 hours, at most 10 times). */
    suspend fun edit(contact: ContactId, message: MessageId, text: String)
    /** Our own messages, for everyone. */
    suspend fun deleteForEveryone(contact: ContactId, messages: List<MessageId>)
    /** The texts of a message, oldest first: the original, then each edit. */
    suspend fun editHistory(contact: ContactId, message: MessageId): List<String>
    /** Sends a picture; the core's bindings strip its metadata first ([CoreFailure.Invalid] when they cannot). */
    suspend fun sendImage(contact: ContactId, bytes: ByteArray): MessageId
    /** Sends a recording made at [kbps] (16 or 24) as a voice memo. */
    suspend fun sendVoice(contact: ContactId, voice: RecordedVoice, kbps: Int): MessageId
    /** Sends any file under [name] (no directories, at most 128 bytes). */
    suspend fun sendFile(contact: ContactId, name: String, mime: String, bytes: ByteArray): MessageId
    /** Where an attachment stands; a received image the core has not checked yet is checked here. */
    suspend fun attachment(message: MessageId): AttachmentShown
    suspend fun fetchAttachment(message: MessageId)
    /** One page of a chat's shared media, newest first, from this device's messages only; older than [before] when set. */
    suspend fun sharedMedia(contact: ContactId, kind: SharedKind, before: MessageId?): SharedPage
    suspend fun groups(): List<Contact>
    suspend fun createGroup(name: String): ContactId
    suspend fun groupMembers(group: ContactId): List<GroupMember>
    suspend fun inviteToGroup(group: ContactId, contacts: List<ContactId>)
    /** A link for [days] (1 to 7); [approval]: each request waits for an admin. */
    suspend fun createGroupLink(group: ContactId, approval: Boolean, days: Int): String
    /** Asks to join under [name]; returns the group's title. */
    suspend fun joinGroupByLink(link: String, name: String): String
    suspend fun joinRequests(group: ContactId): List<JoinRequest>
    /** Our open links (not revoked, expired or used up), oldest first. */
    suspend fun inviteLinks(group: ContactId): List<InviteLink> = emptyList()
    suspend fun revokeInviteLink(group: ContactId, invite: String) {}
    suspend fun groupAbout(group: ContactId): GroupAbout? = null
    /** Empty clears it; at most 512 bytes, admins only (the core refuses otherwise). */
    suspend fun setGroupDescription(group: ContactId, description: String) {}
    /** A WebP of at most 512 x 512 pixels in one object, or null to remove; the core refuses anything else. */
    suspend fun setGroupImage(group: ContactId, image: ByteArray?) {}
    suspend fun decideJoinRequest(group: ContactId, request: String, accept: Boolean)
    /** Locked, slow mode in seconds, and the disappearing timer of the group's current epoch. */
    suspend fun groupPolicy(group: ContactId): Triple<Boolean, Int, ExpiryTimer>
    /** One commit with the fields given (null keeps a field), effective once the feed orders it. */
    suspend fun setGroupPolicy(group: ContactId, locked: Boolean?, slowModeSeconds: Int?)
    suspend fun setGroupTimer(group: ContactId, timer: ExpiryTimer)
    /** Group calls on; off, nobody rings the group or joins its voice room. */
    suspend fun groupCallsEnabled(group: ContactId): Boolean = true
    suspend fun setGroupCalls(group: ContactId, on: Boolean): Unit = throw CoreFailure.Unsupported
    /** Only the owner and the admins start a call or open the voice room. */
    suspend fun groupCallsAdminsOnly(group: ContactId): Boolean = false
    suspend fun setGroupCallsAdminsOnly(group: ContactId, on: Boolean): Unit = throw CoreFailure.Unsupported
    /** Words members compare out of band: the same words, the same devices of the same members. */
    suspend fun groupMemberListFingerprint(group: ContactId): MemberListFingerprint? = null
    /** The group of an invite link, before asking to join: one read of the link's card, no use spent. */
    suspend fun previewGroupLink(link: String): GroupLinkPreview = throw CoreFailure.Unsupported
    /** The account's badges from the last login (seniority is offered on top). */
    suspend fun ownBadges(): List<String> = emptyList()
    /** Badges this account shows in the group. */
    suspend fun shownGroupBadges(group: ContactId): List<String> = emptyList()
    /** At most 2 per group; the core refuses a third and a badge the account does not hold. */
    suspend fun setGroupBadge(group: ContactId, badge: String, show: Boolean): Unit = throw CoreFailure.Unsupported
    suspend fun leaveGroup(group: ContactId)
    suspend fun removeMember(group: ContactId, member: MemberId)
    /** [role] null takes the role back. */
    suspend fun setRole(group: ContactId, member: MemberId, role: GroupRole?)
    suspend fun ban(group: ContactId, member: MemberId)
    /** [untilMs] null unmutes. */
    suspend fun mute(group: ContactId, member: MemberId, untilMs: Long?)
    /** Others' messages, for everyone, as a moderator. */
    suspend fun moderatorDelete(group: ContactId, messages: List<MessageId>)
    suspend fun adminLog(group: ContactId): List<GroupLogEntry>
    /** Names of the members and of former members the admin log names. */
    suspend fun groupLogNames(group: ContactId): Map<MemberId, String> = emptyMap()
    /** [CoreFailure.NotFound] for a non-member, [CoreFailure.Invalid] for ourselves. */
    suspend fun memberSafety(group: ContactId, member: MemberId): MemberSafety = throw CoreFailure.Unsupported
    /** A mark on this device only. */
    suspend fun setMemberVerified(group: ContactId, member: MemberId, verified: Boolean): Unit = throw CoreFailure.Unsupported
    suspend fun createPoll(group: ContactId, question: String, options: List<String>, multi: Boolean): MessageId
    /** [choices]: bit set of option indices; replaces our vote. */
    suspend fun vote(group: ContactId, poll: MessageId, choices: Int)
    suspend fun closePoll(group: ContactId, poll: MessageId)
    suspend fun poll(group: ContactId, poll: MessageId): Poll
    suspend fun block(contact: ContactId)
    suspend fun unblock(contact: ContactId)
    /** What this chat's notifications show (the core enforces it, and Maximum shows only "New message"). */
    suspend fun notifyDetail(contact: ContactId): NotifyDetail
    suspend fun setNotifyDetail(contact: ContactId, detail: NotifyDetail)
    suspend fun removeContact(contact: ContactId)
    /** The chats whose flags differ from the defaults. */
    suspend fun chatFlags(): Map<ContactId, ChatFlags>
    /** [CoreFailure.Invalid] for a nickname over 64 bytes or on a group. */
    suspend fun setChatFlags(contact: ContactId, flags: ChatFlags)
    /** Read from the chat list: the unread mark goes and no read receipt is sent. */
    suspend fun markChatRead(contact: ContactId)
    /** Erases the chat's messages on this device; the chat stays. */
    suspend fun clearHistory(contact: ContactId)
    /** True once the recovery words are set on this device: backups run by themselves then. */
    suspend fun linkedDevices(): List<LinkedDevice>
    /** The chat's messages copied from another of the account's devices when this one was linked, or null. */
    suspend fun importedHistory(contact: ContactId): ImportedHistory? = null
    /** Device of the account: starts linking a new device; the code it scans or types. */
    suspend fun pairStart(name: String): String
    /** Device of the account: the three short codes once the new device answered, else null. */
    suspend fun pairCodes(): List<String>?
    /** Device of the account: the code the user picked; a wrong one ends the pairing ([CoreFailure.AuthFailed]). */
    suspend fun pairChoose(index: Int)
    /** Device of the account: true once the new device was added to the devices' group; [name] names this device. */
    suspend fun pairFinish(name: String): Boolean
    /** New device: the code read from the other screen. */
    suspend fun pairScan(code: String, name: String)
    /** New device: the short code to compare once the other device answered, else null. */
    suspend fun pairCode(): String?
    suspend fun pairConfirm()
    /** New device: true once it joined the account's devices; [name] names this device. */
    suspend fun pairJoined(name: String): Boolean
    /** Device of the account: revokes device [id]; [CoreFailure.Invalid] for this device. */
    suspend fun revokeDevice(id: String)
    suspend fun backupEnabled(): Boolean
    /** Writes a backup now; returns its version. */
    suspend fun backupNow(): Long
    suspend fun restoreBackup(words: Secret): RestoredBackup
    /** Deletes the account on the server, its backup with it; [password] is closed by the caller. */
    suspend fun deleteAccount(password: Secret)
    /** Adds this account's [emoji] on [message], or removes it; true when it is ours now. */
    suspend fun toggleReaction(contact: ContactId, message: MessageId, emoji: String): Boolean
    /** The emoji picker's recents and skin tone, kept in the core's sealed state. */
    suspend fun emojiPrefs(): EmojiPrefs = EmojiPrefs()
    /** Puts [emoji] first in the recents; [CoreFailure.Invalid] unless it is one RGI emoji. */
    suspend fun noteEmojiUsed(emoji: String): EmojiPrefs = EmojiPrefs(listOf(emoji))
    /** [CoreFailure.Invalid] outside 0 to 5. */
    suspend fun setEmojiTone(tone: Int): EmojiPrefs = EmojiPrefs(tone = tone)
    /** Receives for up to [idleMs] of feed silence, then runs background work. */
    suspend fun sync(idleMs: Long)
    suspend fun contacts(): List<Contact>
    suspend fun messages(contact: ContactId): List<Message>
    /** The root, when kept, then every reply of its thread, oldest first. */
    suspend fun threadMessages(contact: ContactId, root: MessageId): List<Message>
    /** What the user compares with a contact, read at once with the key it is of. */
    suspend fun safety(contact: ContactId): Safety
    /** [key]: the one [safety] gave with what was compared, null to take the mark away. [CoreFailure.Conflict] when the contact's key changed since. */
    suspend fun setVerified(contact: ContactId, key: String?)
    /** The number of [key] was compared and does not match: a verified contact loses its mark and is held like one whose key changed. Fails like [setVerified]. */
    suspend fun checkFailed(contact: ContactId, key: String): Unit = throw CoreFailure.Unsupported
    /** Asked when a call is refused for a contact's new key; the call waits for the answer. */
    val keyQuestion: StateFlow<KeyQuestion?>
    fun qrMatrix(text: String): QrMatrix
    /** True when the [scanned] code matches; the contact is then verified; a code that does not is a failed check. */
    suspend fun verifyQr(contact: ContactId, scanned: String): Boolean
    suspend fun settings(): AccountSettings
    suspend fun setSettings(settings: AccountSettings)
    /** Resets every switch to the profile's values and returns them. */
    suspend fun applyPrivacyProfile(profile: PrivacyProfile): AccountSettings
    suspend fun deviceSettings(): DeviceSettings
    suspend fun setDeviceSettings(settings: DeviceSettings)
    suspend fun loginName(): String?
    /** Fingerprint of the identity key: 30 digits. */
    suspend fun fingerprint(): String
    suspend fun configSeq(): Long?
    /** Null when the configuration names no channel. */
    suspend fun channelStatus(): ChannelStatus?
    /** Up to [limit] of the newest posts, oldest first. */
    suspend fun channelPosts(limit: Int): List<ChannelPost>
    suspend fun openChannel()
    /** Processes the channel until it is silent for [idleMs]; false when it must be opened again. */
    suspend fun syncChannel(idleMs: Long): Boolean
    suspend fun closeChannel()
    suspend fun acknowledgeChannelSplitView()
    suspend fun feedSplitView(): Boolean
    suspend fun acknowledgeFeedSplitView()
    suspend fun takeEvents(): CoreEvents
    /** Places a call; join it with [connectCall] while it rings. */
    suspend fun startCall(contact: ContactId, video: Boolean): CallId
    suspend fun acceptCall(call: CallId)
    suspend fun declineCall(call: CallId)
    /** Leaves, cancels or declines, and closes the call connection. */
    suspend fun hangUp(call: CallId)
    suspend fun connectCall(call: CallId)
    /** Starts a group call whose non-hosts wait for admission; only a host may. */
    suspend fun startCallWithWaitingRoom(contact: ContactId, video: Boolean): CallId = throw CoreFailure.Unsupported
    /** Group-call admission and host rights; null for unknown or one-to-one calls. */
    suspend fun callHostInfo(call: CallId): CallHostInfo? = null
    /** Asks a host for admission when `callHostInfo.mustAsk`. */
    suspend fun sendJoinRequest(call: CallId): Unit = throw CoreFailure.Unsupported
    /** Host controls; the core checks the member role and current roster again. */
    suspend fun admitToCall(call: CallId, member: MemberId): Unit = throw CoreFailure.Unsupported
    suspend fun denyFromCall(call: CallId, member: MemberId): Unit = throw CoreFailure.Unsupported
    suspend fun muteAllInCall(call: CallId): Unit = throw CoreFailure.Unsupported
    suspend fun removeFromCall(call: CallId, member: MemberId): Unit = throw CoreFailure.Unsupported
    /** Processes the call connection for up to [idleMs]; false once the call ended. */
    suspend fun syncCall(idleMs: Long): Boolean
    /**
     * Opens the connected call's media for its sound, over Tor or
     * directly to the relay; [others]: the members expected now.
     */
    suspend fun startCallSound(tor: Boolean, others: Int): CallSound = throw CoreFailure.Unsupported
    /** Our microphone and camera, for the other side. */
    suspend fun setCallMedia(microphone: Boolean, camera: Boolean)
    /** The other members of [call], as the Studio named them. */
    suspend fun callPeers(call: CallId): List<CallPeer>
    suspend fun callSelfView(): SelfView
    /** Kept in the vault by the next [persist]. */
    suspend fun setCallSelfView(view: SelfView)
    /** Direct connections or Tor from now on; open connections are closed and made again the new way. */
    suspend fun setTor(on: Boolean)
    /** The usable relays of Arti's consensus; [CoreFailure.Unsupported] while Tor is off. */
    suspend fun torRelays(): List<TorRelay>
    /** The relays of the message feed's circuit, entry first; null until it connects. */
    suspend fun torCircuit(): List<TorRelay>?
    suspend fun appValues(): AppValues
    /** Kept in the vault by the next [persist]. */
    suspend fun setAppValues(values: AppValues)
    /**
     * Writes to the vault what changed since the last call: nothing when
     * nothing did. A failed write is kept and retried by the next call.
     */
    suspend fun persist()

    /** Grows each time [persist] had something to write; -1: not counted, so anything may have changed. */
    val changes: Int get() = -1
    /**
     * Server admin: connects to the admin listener at [url] (plain
     * http on loopback, through SSH port forwarding) with the operator key,
     * the base64 of `admin.key`, which stays in memory only until [close];
     * returns the badges of the catalogue that can be granted. Every admin
     * call is signed with that key; the server checks each one
     * ([CoreFailure.AuthFailed] for a wrong key).
     */
    suspend fun adminConnect(url: String, key: Secret): List<String>
    /** [CoreFailure.NotFound] for an unknown account. */
    suspend fun adminAccountBadges(login: String): List<String>
    /** [CoreFailure.Conflict] when already held, [CoreFailure.NotFound] outside the catalogue. */
    suspend fun adminGrant(login: String, badge: String)
    suspend fun adminRevoke(login: String, badge: String)
    /** What forwarding [message] needs; [CoreFailure.Invalid] or [CoreFailure.NotFound] when it cannot be forwarded. */
    suspend fun forwardInfo(message: MessageId): ForwardNeeds
    /** Forwards one message to 1 to 8 chats; for a file the bytes are read from the cache here. */
    suspend fun forwardMessage(message: MessageId, targets: List<ContactId>): List<ForwardedMessage>
    suspend fun pinMessage(contact: ContactId, message: MessageId)
    suspend fun unpinMessage(contact: ContactId, message: MessageId)
    /** The last pinned first, at most 10. */
    suspend fun pinnedMessages(contact: ContactId): List<Message>
    suspend fun canPinMessages(contact: ContactId): Boolean
    /** Stars or unstars on this device only: nothing is sent, no group role is needed. */
    suspend fun setSaved(contact: ContactId, message: MessageId, saved: Boolean)
    /** Every starred message of every chat, the newest first; [Message.chat] names the chat. */
    suspend fun savedMessages(): List<Message>
    /** Newest first, without expired entries. */
    suspend fun callLog(): List<CallLogEntry>
    /** [CoreFailure.NotFound] when it is not there. */
    suspend fun deleteCallLogEntry(id: CallId)
    suspend fun clearCallLog()
    /** This device only; cannot be undone. Returns how many were removed. */
    suspend fun deleteLocal(contact: ContactId, messages: List<MessageId>): Int
    suspend fun messageInfo(contact: ContactId, message: MessageId): MessageInfo
    fun close()

    /** [text] as the Markdown subset; a mention is by [mentions] or [everyone], as in [sendMention]. */
    suspend fun sendMarkdown(contact: ContactId, text: String, replyTo: MessageId?, mentions: List<MemberId>, everyone: Boolean): MessageId
    /**
     * Searches the stored messages, newest first, in every conversation or only in [contact]
     * ([limit] 1 to 200, [offset] at most 10 000). Deleted and expired messages are never found.
     */
    suspend fun search(text: String, contact: ContactId?, limit: Int, offset: Int): List<SearchHit>
}

/** A message found by [Core.search]: open [contact], then jump to [message]. */
data class SearchHit(val contact: ContactId, val message: Message)

/** What an invite link's group is, before joining. [expiresDay]: last UTC day, in days since 1970-01-01. */
data class GroupLinkPreview(val title: String, val community: Boolean, val approval: Boolean, val uses: Int, val expiresDay: Long)
