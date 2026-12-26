package com.getqxchat.desktop

import com.getqxchat.ui.core.AccountSettings
import com.getqxchat.ui.core.AppValues
import com.getqxchat.ui.core.SelfView
import com.getqxchat.ui.core.BackupFreshness
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.CoreEvents
import com.getqxchat.ui.core.GroupMember
import com.getqxchat.ui.core.GroupRole
import com.getqxchat.ui.core.JoinRequest
import com.getqxchat.ui.core.MemberId
import com.getqxchat.ui.core.Poll
import com.getqxchat.ui.core.RestoredBackup
import com.getqxchat.ui.core.AutoDownload
import com.getqxchat.ui.core.ChannelPost
import com.getqxchat.ui.core.ChannelStatus
import com.getqxchat.ui.core.Contact
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.Core
import com.getqxchat.ui.core.Delivery
import com.getqxchat.ui.core.DeviceSettings
import com.getqxchat.ui.core.ExpiryTimer
import com.getqxchat.ui.core.InviteCode
import com.getqxchat.ui.core.Message
import com.getqxchat.ui.core.MessageId
import com.getqxchat.ui.core.NotifyContent
import com.getqxchat.ui.core.PowProgress
import com.getqxchat.ui.core.PrivacyProfile
import com.getqxchat.ui.core.OwnProfile
import com.getqxchat.ui.core.SharedProfile
import com.getqxchat.ui.core.QrMatrix
import com.getqxchat.ui.core.Quote
import com.getqxchat.ui.core.RecoveryWords
import com.getqxchat.ui.core.CoreFailure
import com.getqxchat.ui.core.Secret
import com.getqxchat.ui.core.Safety
import com.getqxchat.ui.core.Unlock
import com.getqxchat.ui.core.UnlockMethod
import com.getqxchat.ui.core.Vault
import com.getqxchat.ui.core.VoiceBitrate
import kotlinx.coroutines.delay
import com.getqxchat.ui.screens.BadgeKind
import com.getqxchat.ui.state.AdminChannel
import com.getqxchat.ui.state.AdminLogEntry
import com.getqxchat.ui.state.AdminReport
import com.getqxchat.ui.state.AdminState
import com.getqxchat.ui.state.ChatPreview
import com.getqxchat.ui.state.ContactProfile
import com.getqxchat.ui.state.RegistrationMode
import com.getqxchat.ui.state.ReportState

val alice = Contact(ContactId("alice"), "Alice", verified = true)
val bob = Contact(ContactId("bob"), "Bob", verified = false)
val frank = Contact(ContactId("frank"), "Frank", verified = false)

// Sunday 8 Nov 2026, 11:06 UTC.
const val NOW = 1_794_136_000_000L

val ana = Contact(ContactId("ana"), "Ana Morel", verified = true)
val leo = Contact(ContactId("leo"), "Léo Martin", verified = false)
val sofia = Contact(ContactId("sofia"), "Sofia Kowalska", verified = false)
val ivan = Contact(ContactId("ivan"), "Ivan Petrov", verified = true)
val otherAlice = Contact(ContactId("alice-2"), "Alice", verified = false)

/** The chat list of the approved design: last messages, times, counts, a draft. */
val sampleChats = listOf(ana, alice, leo, sofia, bob, ivan, frank)

val samplePreviews = mapOf(
    ana.id to ChatPreview("Sending the slides tonight", fromMe = true, atMs = NOW - 600_000),
    alice.id to ChatPreview("@Grace can you check the colours?", fromMe = false, atMs = NOW - 1_500_000, unread = 3, mention = true),
    leo.id to ChatPreview("Voice message · 0:42", fromMe = false, atMs = NOW - 2_700_000, unread = 2),
    sofia.id to ChatPreview(null, fromMe = false, atMs = NOW - 86_400_000, draft = "I'll send the contract tomorrow"),
    bob.id to ChatPreview("Great, see you there", fromMe = true, atMs = NOW - 60_000 - 86_400_000),
    ivan.id to ChatPreview("Thanks, it works now", fromMe = false, atMs = NOW - 3 * 86_400_000, unread = 1, muted = true),
    ContactId("climbing") to ChatPreview(
        null, fromMe = false, atMs = NOW - 100_000, unread = 2, group = true, sender = "Léo Martin",
        kind = com.getqxchat.ui.core.MessageKind.Attachment(com.getqxchat.ui.core.FileKind.File, 2_400_000, "topo-saturday.pdf", null),
    ),
)

val anaProfile = ContactProfile(
    ana, username = "ana.morel", pronouns = "she/her", status = "Heads down · until 17:00",
    about = "Product designer: calls, prototypes, too much coffee. Ask me about the new call screens, I have opinions.",
    badges = listOf(BadgeKind.Staff, BadgeKind.Artist), memberSince = 2026,
    groupsInCommon = listOf("Design team", "Family", "Road trips"), links = listOf("https://ana-morel.design"),
    accent = 0xFFE0558F.toInt(), mediaCount = 128, fileCount = 14,
    note = "Met at the Rennes meetup. Owes me a coffee.",
)

/** Two contacts named Alice: the card shows the key letters and the warning. */
val aliceProfile = ContactProfile(
    otherAlice, username = "alice.art", pronouns = "they/them", status = "Out walking · 1 h left",
    about = "Illustrator and sometimes front-end.", badges = listOf(BadgeKind.EarlyUser), memberSince = 2026,
    groupsInCommon = listOf("Design team", "Road trips"), accent = 0xFF3FA372.toInt(), sameName = true,
)

val sampleAdmin = AdminState(
    operatorKey = "3f2a", updatedAt = "11:00", accounts = 1_284, registration = RegistrationMode.InviteOnly,
    liveFeed = 412, liveRequests = 37, liveCalls = 6, depositsPerMinute = 96, depositsRefused = 2,
    dbBytes = 3_400_000_000, objects = 18_220,
    hourly = listOf(40, 32, 25, 18, 14, 12, 15, 30, 62, 88, 96, 104, 99, 92, 101, 110, 118, 121, 109, 97, 85, 74, 61, 50),
    checkpointsOk = true, witnessesCosigned = 3, witnesses = 3, authRefusals = 0, version = "qxp 0.9.0 · up 12 days",
    limits = listOf("Free deposits per day" to "10 000", "Burst guard" to "300 / min", "Feed retention" to "7 days", "Attachments" to "48 h"),
    channels = listOf(AdminChannel("QxChat news", 214, 2, 0)),
    reports = listOf(
        AdminReport("r1", "Spam", "Win a free phone, click here", "10:00", ReportState.Open),
        AdminReport("r2", "Harassment", "(forwarded message, 312 bytes)", "08:00", ReportState.Assigned),
        AdminReport("r3", "Other", "Broken link in the channel post", "Yesterday 17:00", ReportState.Resolved),
    ),
    badges = listOf(BadgeKind.Staff, BadgeKind.Moderator, BadgeKind.EarlyUser, BadgeKind.BugHunter, BadgeKind.Artist),
    maintenance = false,
    log = listOf(AdminLogEntry("10:00", "Registration set to invite only", "3f2a"), AdminLogEntry("09:00", "20 invites created", "3f2a")),
)

const val SAFETY_DIGITS = "037091241860546353920716938181671579799593942561037527958581"

val sampleThread = listOf(
    Message(MessageId("1"), false, "Are we still on for Saturday?", NOW - 3_600_000, Delivery.Received),
    Message(MessageId("2"), true, "Yes, 10 at the station", NOW - 3_000_000, Delivery.Confirmed),
    Message(MessageId("3"), false, "Bringing the tickets", NOW - 120_000, Delivery.Received),
    Message(MessageId("4"), true, "Great, see you there", NOW - 60_000, Delivery.Sent),
)

val sampleAccountSettings = AccountSettings(
    PrivacyProfile.Standard, typing = true, readReceipts = false, ExpiryTimer.Off, AutoDownload.WifiOnly,
    NotifyContent.NewMessageOnly, VoiceBitrate.Kbps16,
)

val sampleDeviceSettings = DeviceSettings(notificationsEnabled = true, mediaCacheMb = 500)

val climbing = Contact(
    ContactId("climbing"), "Climbing club", verified = false,
    group = com.getqxchat.ui.core.Group(4, GroupRole.Owner, removed = false, locked = false, slowModeSeconds = 0),
)

val sampleMembers = listOf(
    GroupMember(MemberId("me"), "Grace", GroupRole.Owner, me = true, mutedUntilMs = null),
    GroupMember(MemberId("ana"), "Ana Morel", GroupRole.Moderator, me = false, mutedUntilMs = null),
    GroupMember(MemberId("leo"), "Léo Martin", null, me = false, mutedUntilMs = null),
    GroupMember(MemberId("ben"), "Ben Dubois", null, me = false, mutedUntilMs = NOW + 3_600_000),
)

val samplePoll = Poll(
    "Saturday at the crag or the gym?",
    listOf(
        com.getqxchat.ui.core.PollOption("The crag, if it stays dry", listOf(MemberId("ana"), MemberId("leo"))),
        com.getqxchat.ui.core.PollOption("The gym", listOf(MemberId("ben"))),
    ),
    multi = false, closed = false, voters = 3, ownChoices = 1, canClose = true,
)

val sampleGroupThread = listOf(
    Message(MessageId("g1"), false, "Who is in for Saturday?", NOW - 7_200_000, Delivery.Received, sender = MemberId("ana")),
    Message(MessageId("g2"), true, "@everyone vote below", NOW - 7_000_000, Delivery.Confirmed),
    Message(MessageId("g3"), true, null, NOW - 6_900_000, Delivery.Confirmed, kind = com.getqxchat.ui.core.MessageKind.Poll(samplePoll.question)),
    Message(MessageId("g4"), false, "Count me in", NOW - 600_000, Delivery.Received, sender = MemberId("leo"), edited = true),
    Message(MessageId("g5"), false, null, NOW - 300_000, Delivery.Received, sender = MemberId("ben"), kind = com.getqxchat.ui.core.MessageKind.Deleted),
    Message(
        MessageId("g6"), false, null, NOW - 200_000, Delivery.Received, sender = MemberId("ana"),
        kind = com.getqxchat.ui.core.MessageKind.Attachment(
            com.getqxchat.ui.core.FileKind.Voice, 21_000, null, 7_000,
            waveform = ByteArray(48) { i -> (40 + (i * 37 % 200)).toByte() },
        ),
    ),
    Message(
        MessageId("g7"), false, null, NOW - 100_000, Delivery.Received, sender = MemberId("leo"),
        kind = com.getqxchat.ui.core.MessageKind.Attachment(com.getqxchat.ui.core.FileKind.File, 2_400_000, "topo-saturday.pdf", null),
    ),
)

val sampleAttachments = mapOf(
    MessageId("g6") to com.getqxchat.ui.core.AttachmentShown.Voice(List(350) { ByteArray(40) }, 7_000),
    MessageId("g7") to com.getqxchat.ui.core.AttachmentShown.Remote,
)

val sampleGroupLog = listOf(
    com.getqxchat.ui.core.GroupLogEntry(NOW - 86_400_000, MemberId("me"), com.getqxchat.ui.core.AdminAction.Added(MemberId("ana"))),
    com.getqxchat.ui.core.GroupLogEntry(NOW - 80_000_000, MemberId("me"), com.getqxchat.ui.core.AdminAction.RoleChanged(MemberId("ana"), GroupRole.Moderator)),
    com.getqxchat.ui.core.GroupLogEntry(NOW - 3_600_000, MemberId("ana"), com.getqxchat.ui.core.AdminAction.Muted(MemberId("ben"), NOW + 3_600_000)),
)

/**
 * A signed-in account with three contacts and no network: the shortcuts are
 * what these tests drive, the core behind them is tested in the ui module.
 */
class SampleCore : Core {
    override val keyQuestion = kotlinx.coroutines.flow.MutableStateFlow<com.getqxchat.ui.core.KeyQuestion?>(null)
    override suspend fun storeRepairs() = com.getqxchat.ui.core.StoreRepairs(0, 0, 0)
    override suspend fun register(login: String, password: Secret, displayName: String, invitation: Secret?) = password.close()
    override fun powProgress(): PowProgress? = null
    override suspend fun login(login: String, password: Secret) = password.close()
    override suspend fun recover(login: String, words: Secret, newPassword: Secret) = words.close()
    override suspend fun signedIn() = true
    override suspend fun displayName() = "Grace"
    override suspend fun ownProfile() = OwnProfile(displayName = "Grace")
    override suspend fun setProfile(profile: OwnProfile) = Unit
    override suspend fun ownBanner(): ByteArray? = null
    override suspend fun setBanner(image: ByteArray?) = Unit
    override suspend fun setAvatar(image: ByteArray?) = Unit
    override suspend fun contactProfile(contact: ContactId) = SharedProfile(contacts().firstOrNull { it.id == contact }?.displayName ?: "(no name)")
    override suspend fun sharedMedia(contact: ContactId, kind: com.getqxchat.ui.core.SharedKind, before: MessageId?) =
        com.getqxchat.ui.core.SharedPage(emptyList(), null)
    override suspend fun recoveryRequired() = false
    override suspend fun recoveryGenerate() = RecoveryWords(Secret.words((1..24).joinToString(" ") { "word$it" }), listOf(2, 11, 20))
    override suspend fun recoveryConfirm(password: Secret, answers: Secret) = answers.close()
    override suspend fun createInviteCode() = InviteCode("482 913 750", NOW + 600_000)
    override suspend fun acceptInviteCode(code: String) = bob.id
    override suspend fun sendText(contact: ContactId, text: String) = MessageId("sent")
    override suspend fun sendSilently(contact: ContactId, text: String) = MessageId("sent")
    override suspend fun sendReply(contact: ContactId, text: String, to: MessageId) = MessageId("sent")
    override suspend fun toggleReaction(contact: ContactId, message: MessageId, emoji: String) = true
    override suspend fun sync(idleMs: Long) = delay(idleMs)
    override suspend fun contacts() = listOf(alice, bob, frank)
    override suspend fun messages(contact: ContactId) = if (contact == bob.id) sampleThread else emptyList()
    override suspend fun threadMessages(contact: ContactId, root: MessageId) = messages(contact).filter { message ->
        message.id == root || when (val quote = message.replyTo) {
            is Quote.Text -> quote.target == root
            is Quote.Unsupported -> quote.target == root
            Quote.Unavailable, null -> false
        }
    }
    override suspend fun safety(contact: ContactId) = Safety("key", SAFETY_DIGITS, null, SAFETY_DIGITS)
    override suspend fun setVerified(contact: ContactId, key: String?) = Unit
    override fun qrMatrix(text: String) = QrMatrix(21, List(21 * 21) { it % 3 == 0 })
    override suspend fun verifyQr(contact: ContactId, scanned: String) = scanned == SAFETY_DIGITS
    override suspend fun settings() = sampleAccountSettings
    override suspend fun setSettings(settings: AccountSettings) = Unit
    override suspend fun applyPrivacyProfile(profile: PrivacyProfile) = sampleAccountSettings.copy(profile = profile)
    override suspend fun deviceSettings() = sampleDeviceSettings
    override suspend fun setDeviceSettings(settings: DeviceSettings) = Unit
    override suspend fun loginName() = "grace"
    override suspend fun fingerprint() = "221543766162011716104842590948"
    override suspend fun configSeq() = 1L
    override suspend fun channelStatus(): ChannelStatus? = null
    override suspend fun channelPosts(limit: Int) = emptyList<ChannelPost>()
    override suspend fun openChannel() = Unit
    override suspend fun syncChannel(idleMs: Long) = true
    override suspend fun closeChannel() = Unit
    override suspend fun acknowledgeChannelSplitView() = Unit
    override suspend fun feedSplitView() = false
    override suspend fun acknowledgeFeedSplitView() = Unit
    override suspend fun takeEvents() = CoreEvents()
    override suspend fun sendMention(contact: ContactId, text: String, replyTo: MessageId?, mentions: List<MemberId>, everyone: Boolean) = MessageId("sent")
    override suspend fun edit(contact: ContactId, message: MessageId, text: String) = Unit
    override suspend fun deleteForEveryone(contact: ContactId, messages: List<MessageId>) = Unit
    override suspend fun editHistory(contact: ContactId, message: MessageId) = emptyList<String>()
    override suspend fun sendImage(contact: ContactId, bytes: ByteArray) = MessageId("image")
    override suspend fun attachment(message: MessageId): com.getqxchat.ui.core.AttachmentShown = com.getqxchat.ui.core.AttachmentShown.Remote
    override suspend fun fetchAttachment(message: MessageId) = Unit
    override suspend fun sendVoice(contact: ContactId, voice: com.getqxchat.ui.core.RecordedVoice, kbps: Int) = MessageId("voice")
    override suspend fun sendFile(contact: ContactId, name: String, mime: String, bytes: ByteArray) = MessageId("file")
    override suspend fun groups() = emptyList<Contact>()
    override suspend fun createGroup(name: String) = ContactId("group")
    override suspend fun groupMembers(group: ContactId) = emptyList<GroupMember>()
    override suspend fun inviteToGroup(group: ContactId, contacts: List<ContactId>) = Unit
    override suspend fun createGroupLink(group: ContactId, approval: Boolean, days: Int) = "https://qxp.invalid/#group"
    override suspend fun joinGroupByLink(link: String, name: String) = "Climbing"
    override suspend fun joinRequests(group: ContactId) = emptyList<JoinRequest>()
    override suspend fun decideJoinRequest(group: ContactId, request: String, accept: Boolean) = Unit
    override suspend fun groupPolicy(group: ContactId) = Triple(false, 30, ExpiryTimer.Off)
    override suspend fun setGroupPolicy(group: ContactId, locked: Boolean?, slowModeSeconds: Int?) = Unit
    override suspend fun setGroupTimer(group: ContactId, timer: ExpiryTimer) = Unit
    override suspend fun leaveGroup(group: ContactId) = Unit
    override suspend fun removeMember(group: ContactId, member: MemberId) = Unit
    override suspend fun setRole(group: ContactId, member: MemberId, role: GroupRole?) = Unit
    override suspend fun ban(group: ContactId, member: MemberId) = Unit
    override suspend fun mute(group: ContactId, member: MemberId, untilMs: Long?) = Unit
    override suspend fun moderatorDelete(group: ContactId, messages: List<MessageId>) = Unit
    override suspend fun adminLog(group: ContactId) = emptyList<com.getqxchat.ui.core.GroupLogEntry>()
    override suspend fun createPoll(group: ContactId, question: String, options: List<String>, multi: Boolean) = MessageId("poll")
    override suspend fun vote(group: ContactId, poll: MessageId, choices: Int) = Unit
    override suspend fun closePoll(group: ContactId, poll: MessageId) = Unit
    override suspend fun poll(group: ContactId, poll: MessageId) = Poll("", emptyList(), false, false, 0, 0, false)
    override suspend fun block(contact: ContactId) = Unit
    override suspend fun unblock(contact: ContactId) = Unit
    override suspend fun removeContact(contact: ContactId) = Unit
    override suspend fun chatFlags() = emptyMap<ContactId, com.getqxchat.ui.core.ChatFlags>()
    override suspend fun setChatFlags(contact: ContactId, flags: com.getqxchat.ui.core.ChatFlags) = Unit
    override suspend fun markChatRead(contact: ContactId) = Unit
    override suspend fun clearHistory(contact: ContactId) = Unit
    override suspend fun linkedDevices() = listOf(com.getqxchat.ui.core.LinkedDevice("Laptop", 20400, thisDevice = true, id = "this"))
    override suspend fun pairStart(name: String) = "QX-7F3K-PQ2M"
    override suspend fun pairCodes() = listOf("4721", "0913", "5560")
    override suspend fun pairChoose(index: Int) = Unit
    override suspend fun pairFinish(name: String) = false
    override suspend fun pairScan(code: String, name: String) = Unit
    override suspend fun pairCode() = "0913"
    override suspend fun pairConfirm() = Unit
    override suspend fun pairJoined(name: String) = false
    override suspend fun revokeDevice(id: String) = Unit
    override suspend fun notifyDetail(contact: ContactId) = com.getqxchat.ui.core.NotifyDetail.Hidden
    override suspend fun setNotifyDetail(contact: ContactId, detail: com.getqxchat.ui.core.NotifyDetail) = Unit
    override suspend fun callLog() = emptyList<com.getqxchat.ui.core.CallLogEntry>()
    override suspend fun deleteCallLogEntry(id: CallId) = Unit
    override suspend fun clearCallLog() = Unit
    override suspend fun backupEnabled() = true
    override suspend fun backupNow() = 1L
    override suspend fun restoreBackup(words: Secret): RestoredBackup = RestoredBackup(1, 3, BackupFreshness.Verified).also { words.close() }
    override suspend fun deleteAccount(password: Secret) = Unit
    override suspend fun startCall(contact: ContactId, video: Boolean) = CallId("call")
    override suspend fun acceptCall(call: CallId) = Unit
    override suspend fun declineCall(call: CallId) = Unit
    override suspend fun hangUp(call: CallId) = Unit
    override suspend fun connectCall(call: CallId) = Unit
    override suspend fun syncCall(idleMs: Long) = delay(idleMs).let { true }
    override suspend fun setCallMedia(microphone: Boolean, camera: Boolean) = Unit
    override suspend fun callPeers(call: CallId) = emptyList<com.getqxchat.ui.core.CallPeer>()
    private var selfView = SelfView()
    override suspend fun callSelfView() = selfView
    override suspend fun setCallSelfView(view: SelfView) { selfView = view }
    override suspend fun setTor(on: Boolean) = Unit
    override suspend fun torRelays() = sampleRelays
    override suspend fun torCircuit() = sampleCircuit
    override suspend fun appValues() = AppValues()
    override suspend fun setAppValues(values: AppValues) = Unit
    override suspend fun persist() = Unit
    private val held = mutableMapOf("ana" to mutableSetOf("artist"))
    override suspend fun adminConnect(url: String, key: Secret) = listOf("artist", "translator", "vip").also { key.close() }
    override suspend fun adminAccountBadges(login: String) = held[login]?.sorted() ?: throw CoreFailure.NotFound
    override suspend fun adminGrant(login: String, badge: String) {
        if (held.getValue(login).add(badge).not()) throw CoreFailure.Conflict
    }
    override suspend fun adminRevoke(login: String, badge: String) {
        if (held.getValue(login).remove(badge).not()) throw CoreFailure.NotFound
    }
    // the sample shows no pins, no search hit and no receipt detail.
    override suspend fun forwardInfo(message: MessageId) = com.getqxchat.ui.core.ForwardNeeds(file = false, thumbnail = false)
    override suspend fun forwardMessage(message: MessageId, targets: List<ContactId>) =
        targets.map { com.getqxchat.ui.core.ForwardedMessage(message, it, MessageId("forwarded")) }
    override suspend fun pinMessage(contact: ContactId, message: MessageId) = Unit
    override suspend fun unpinMessage(contact: ContactId, message: MessageId) = Unit
    override suspend fun pinnedMessages(contact: ContactId) = emptyList<Message>()
    override suspend fun canPinMessages(contact: ContactId) = true
    // the sample keeps no star either.
    override suspend fun setSaved(contact: ContactId, message: MessageId, saved: Boolean) = Unit
    override suspend fun savedMessages() = emptyList<Message>()
    override suspend fun deleteLocal(contact: ContactId, messages: List<MessageId>) = messages.size
    override suspend fun messageInfo(contact: ContactId, message: MessageId): com.getqxchat.ui.core.MessageInfo = throw CoreFailure.NotFound
    override suspend fun sendMarkdown(contact: ContactId, text: String, replyTo: MessageId?, mentions: List<MemberId>, everyone: Boolean) = MessageId("sent")
    override suspend fun search(text: String, contact: ContactId?, limit: Int, offset: Int) = emptyList<com.getqxchat.ui.core.SearchHit>()
    override fun close() = Unit
}

/** A passphrase vault that is already there and opens with anything. */
class OpenVault : Vault<Unit> {
    override val methods = listOf(UnlockMethod.Passphrase)
    override fun existing(): UnlockMethod? = UnlockMethod.Passphrase
    override suspend fun create(unlock: Unlock) = Unit
    override suspend fun unlock(unlock: Unlock) {
        if (unlock is Unlock.WithPassphrase) unlock.passphrase.close()
    }
    override suspend fun readable(opened: Unit) = emptyList<com.getqxchat.ui.core.StoredText>()
    override fun setAside() = emptyList<com.getqxchat.ui.core.SetAside>()
    override suspend fun bringBack(id: String) = Unit
    override fun inPlace() = com.getqxchat.ui.core.VaultId(ByteArray(0))
    override fun idOf(opened: Unit) = inPlace()
    override suspend fun destroy(vault: com.getqxchat.ui.core.VaultId?) = Unit
    override suspend fun eraseAside(id: String) = Unit
    override suspend fun finishErase() = Unit
}

/** Made-up relays for the Tor page's screenshots: nicknames and fingerprints are not real ones. */
val sampleRelays: List<com.getqxchat.ui.core.TorRelay> = run {
    val r = { nick: String, cc: String, kbs: Int, guard: Boolean, exit: Boolean ->
        com.getqxchat.ui.core.TorRelay(
            nick, nick.uppercase().padEnd(10, '0').map { "%02X".format(it.code) }.joinToString("").take(40).padEnd(40, '0'),
            cc, kbs, guard = guard, exit = exit, fast = true, stable = guard,
        )
    }
    listOf(
        r("sampleGuardDE", "DE", 48_200, true, false), r("sampleMiddleNL", "NL", 31_700, true, false),
        r("sampleExitSE", "SE", 22_400, false, true), r("sampleExitDE", "DE", 61_000, false, true),
        r("sampleExitUS", "US", 54_900, false, true), r("sampleExitNL", "NL", 40_300, false, true),
        r("sampleExitFR", "FR", 18_800, false, true), r("sampleExitCH", "CH", 26_100, false, true),
        r("sampleExitCA", "CA", 9_400, false, true), r("sampleExitRO", "RO", 12_700, false, true),
        r("sampleExitGB", "GB", 7_300, false, true), r("sampleRelayFI", "FI", 15_000, true, false),
    )
}

val sampleCircuit = sampleRelays.take(3)
