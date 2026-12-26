package com.getqxchat.ui.core

import com.getqxchat.core.AdminException
import com.getqxchat.core.AdminSession
import com.getqxchat.core.AppData
import com.getqxchat.core.ChannelSync
import com.getqxchat.core.RowValue
import com.getqxchat.core.CoreEvent
import com.getqxchat.core.ProfileBlock
import com.getqxchat.core.ProfileLinkEntry
import com.getqxchat.core.Network
import com.getqxchat.core.MediaStatus
import com.getqxchat.core.MessageStatus
import com.getqxchat.core.MessageView
import com.getqxchat.core.OutgoingContent
import com.getqxchat.core.QrVerification
import com.getqxchat.core.QxpClient
import com.getqxchat.core.QxpException
import com.getqxchat.core.SealedChanges
import com.getqxchat.core.Settings
import com.getqxchat.core.packVoiceMemo
import com.getqxchat.core.voiceFrames
import com.getqxchat.core.GroupPolicyEdit
import com.getqxchat.core.AdminAction as FfiAdminAction
import com.getqxchat.core.ChatFlags as FfiChatFlags
import com.getqxchat.core.CallEvent as FfiCallEvent
import com.getqxchat.core.CallHostEvent as FfiCallHostEvent
import com.getqxchat.core.CallMedia as FfiCallMedia
import com.getqxchat.core.CallState as FfiCallState
import com.getqxchat.core.CallSelfView as FfiCallSelfView
import com.getqxchat.core.PeerChange as FfiPeerChange
import com.getqxchat.core.SelfViewCorner as FfiSelfViewCorner
import com.getqxchat.core.MediaFlags as FfiMediaFlags
import com.getqxchat.core.NotificationContent as FfiNotificationContent
import com.getqxchat.core.BackupFreshness as FfiBackupFreshness
import com.getqxchat.core.FileKind as FfiFileKind
import com.getqxchat.core.GroupKind as FfiGroupKind
import com.getqxchat.core.GroupRole as FfiGroupRole
import com.getqxchat.core.MessageKind as FfiMessageKind
import com.getqxchat.core.qrMatrix as ffiQrMatrix
import com.getqxchat.core.Alarm as FfiAlarm
import com.getqxchat.core.AutoDownload as FfiAutoDownload
import com.getqxchat.core.ChannelHealth as FfiChannelHealth
import com.getqxchat.core.ChatValues as FfiChatValues
import com.getqxchat.core.ChannelRemoval as FfiChannelRemoval
import com.getqxchat.core.ConfigFault as FfiConfigFault
import com.getqxchat.core.DeviceSettings as FfiDeviceSettings
import com.getqxchat.core.ExpiryTimer as FfiExpiryTimer
import com.getqxchat.core.NotifyContent as FfiNotifyContent
import com.getqxchat.core.NotifyDetail as FfiNotifyDetail
import com.getqxchat.core.PrivacyProfile as FfiPrivacyProfile
import com.getqxchat.core.Quote as FfiQuote
import com.getqxchat.core.MessageState as FfiMessageState
import com.getqxchat.core.NotSent as FfiNotSent
import com.getqxchat.core.SharedMediaKind as FfiSharedMediaKind
import com.getqxchat.core.VoiceBitrate as FfiVoiceBitrate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [Core] over the UniFFI bindings of qxp-core (same code on Android and
 * desktop), opened from a vault by [FileVault.Opened.openCore]. Secrets go
 * to Rust as bytes, copied straight into Rust memory that Rust zeroes.
 */
class UniffiCore internal constructor(
    private val client: QxpClient,
    private val vault: FileVault.Opened,
    private val networkFor: (tor: Boolean) -> Network,
) : Core {
    private val keys = KeyQuestions { contact, key -> pinned { client.confirmKey(contact.raw, key) } }
    override val keyQuestion get() = keys.open

    /** Hides the top-level one, so that every call of this class asks about a contact's new key when the core refuses it. */
    private suspend fun <T> mapped(call: suspend () -> T): T = keys.asking { com.getqxchat.ui.core.mapped { call() } }

    /** Sealed changes whose write failed, written before newer ones. */
    private var unwritten: SealedChanges? = null

    override suspend fun register(login: String, password: Secret, displayName: String, invitation: Secret?) = mapped {
        password.withBytes { typed ->
            if (invitation == null) client.register(login, typed, displayName) else invitation.withBytes { client.registerWithInvite(login, typed, displayName, it) }
        }
    }

    override fun powProgress(): PowProgress? =
        client.powProgress()?.let { PowProgress(it.tried.toLong(), it.expected.toLong()) }

    override suspend fun login(login: String, password: Secret) = mapped { password.withBytes { client.login(login, it) } }

    override suspend fun recover(login: String, words: Secret, newPassword: Secret) = mapped {
        words.withBytes { w -> newPassword.withBytes { p -> client.recover(login, w, p) } }
    }

    override suspend fun signedIn(): Boolean = mapped { client.signedIn() }

    override suspend fun storeRepairs(): StoreRepairs =
        mapped { client.storeRepairs().let { StoreRepairs(it.repaired.toInt(), it.lostMessages.toInt(), it.unreadablePages.toInt(), it.settingsReset) } }

    override suspend fun displayName(): String = mapped { client.displayName() }

    override suspend fun recoveryRequired(): Boolean = mapped { client.recoveryRequired() }

    override suspend fun recoveryGenerate(): RecoveryWords = mapped {
        val setup = client.recoveryGenerate()
        RecoveryWords(Secret.adopt(setup.words), setup.confirm.map { it.toInt() })
    }

    // The core's answer (set, or waiting 72 h) is not shown yet: first words are set at once.
    override suspend fun recoveryConfirm(password: Secret, answers: Secret) {
        mapped { password.withBytes { p -> answers.withBytes { a -> client.recoveryConfirm(p, a) } } }
    }

    override suspend fun createInvite(): String = mapped { client.createInvite() }

    override suspend fun acceptInvite(link: String): ContactId = mapped { ContactId(client.acceptInvite(link)) }

    override suspend fun createInviteCode(): InviteCode = mapped {
        val code = client.createInviteCode()
        InviteCode(code.code, code.expiresAtMs.toLong())
    }

    override suspend fun acceptInviteCode(code: String): ContactId = mapped { ContactId(client.acceptInviteCode(code)) }

    override suspend fun sendText(contact: ContactId, text: String): MessageId =
        mapped { MessageId(client.sendText(contact.raw, text)) }

    override suspend fun sendSilently(contact: ContactId, text: String): MessageId =
        mapped { MessageId(client.sendSilently(contact.raw, OutgoingContent.Text(text, null, emptyList(), false))) }

    override suspend fun sendReply(contact: ContactId, text: String, to: MessageId): MessageId =
        mapped { MessageId(client.send(contact.raw, OutgoingContent.Text(text, to.raw, emptyList(), false))) }

    override suspend fun sendMention(contact: ContactId, text: String, replyTo: MessageId?, mentions: List<MemberId>, everyone: Boolean): MessageId =
        mapped { MessageId(client.send(contact.raw, OutgoingContent.Text(text, replyTo?.raw, mentions.map { it.raw }, everyone))) }

    override suspend fun edit(contact: ContactId, message: MessageId, text: String) =
        mapped { client.send(contact.raw, OutgoingContent.Edit(message.raw, text)); Unit }

    override suspend fun deleteForEveryone(contact: ContactId, messages: List<MessageId>) =
        mapped { client.send(contact.raw, OutgoingContent.Delete(messages.map { it.raw })); Unit }

    override suspend fun editHistory(contact: ContactId, message: MessageId): List<String> =
        mapped { client.editHistory(contact.raw, message.raw).map { it.body } }

    override suspend fun sendImage(contact: ContactId, bytes: ByteArray): MessageId = mapped {
        MessageId(client.sendAttachment(contact.raw, FfiFileKind.IMAGE, imageMime(bytes), null, bytes, null))
    }

    override suspend fun sendFile(contact: ContactId, name: String, mime: String, bytes: ByteArray): MessageId = mapped {
        MessageId(client.sendAttachment(contact.raw, FfiFileKind.FILE, mime.lowercase(), fileName(name), bytes, null))
    }

    override suspend fun attachment(message: MessageId): AttachmentShown {
        val status = mapped { client.attachmentStatus(message.raw).full }
        return when (status) {
            is MediaStatus.Uploading -> AttachmentShown.Sending(status.done.toInt(), status.total.toInt())
            MediaStatus.Remote -> AttachmentShown.Remote
            MediaStatus.Scheduled -> AttachmentShown.Fetching(0, 1)
            is MediaStatus.Downloading -> AttachmentShown.Fetching(status.done.toInt(), status.total.toInt())
            is MediaStatus.Checking -> {
                val blobs = (0u until status.pieces).map { vault.mediaBlob(status.media, it) ?: throw CoreFailure.StateCorrupted }
                val all = java.io.ByteArrayOutputStream().apply { blobs.forEach(::write) }.toByteArray()
                mapped { client.checkMedia(status.media, all) }
                attachment(message)
            }
            is MediaStatus.Ready -> when {
                status.inline -> AttachmentShown.Image(readMedia(status.media, status.pieces))
                status.voice -> mapped {
                    val v = voiceFrames(readMedia(status.media, status.pieces))
                    AttachmentShown.Voice(v.frames, v.durationMs.toInt())
                }
                else -> AttachmentShown.Saved
            }
            MediaStatus.Expired, is MediaStatus.Failed -> AttachmentShown.Gone
        }
    }

    override suspend fun sharedMedia(contact: ContactId, kind: SharedKind, before: MessageId?): SharedPage = mapped {
        val ffiKind = when (kind) {
            SharedKind.Media -> FfiSharedMediaKind.MEDIA
            SharedKind.Files -> FfiSharedMediaKind.FILES
            SharedKind.Links -> FfiSharedMediaKind.LINKS
            SharedKind.Voice -> FfiSharedMediaKind.VOICE
        }
        val page = client.sharedMedia(contact.raw, ffiKind, before?.raw, SHARED_MEDIA_PAGE.toUInt())
        SharedPage(page.items.map { SharedItem(message(it.message), it.links) }, page.next?.let(::MessageId))
    }

    private suspend fun readMedia(media: String, pieces: UInt): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for (piece in 0u until pieces) out.write(mapped { client.openMediaPiece(media, piece, vault.mediaBlob(media, piece)) })
        return out.toByteArray()
    }

    override suspend fun sendVoice(contact: ContactId, voice: RecordedVoice, kbps: Int): MessageId = mapped {
        val memo = packVoiceMemo(if (kbps >= 24) FfiVoiceBitrate.KBPS24 else FfiVoiceBitrate.KBPS16, voice.frames)
        MessageId(client.sendVoice(contact.raw, memo, voice.waveform))
    }

    override suspend fun fetchAttachment(message: MessageId) = mapped { client.fetchAttachment(message.raw, false) }

    override suspend fun groups(): List<Contact> = mapped {
        client.groups().map { g ->
            Contact(
                ContactId(g.contactId), g.name, verified = false,
                group = Group(g.members.toInt(), g.ownRole?.let(::role), g.removed, g.locked, g.slowModeS.toInt()),
            )
        }
    }

    override suspend fun createGroup(name: String): ContactId = mapped { ContactId(client.createGroup(name, FfiGroupKind.CLASSIC)) }

    override suspend fun groupMembers(group: ContactId): List<GroupMember> = mapped {
        client.groupMembers(group.raw).map { GroupMember(MemberId(it.member), it.displayName, it.role?.let(::role), it.me, it.mutedUntilMs?.toLong(), it.verified, it.badges, it.leaves.map { leaf -> leaf.toInt() }) }
    }

    override suspend fun inviteToGroup(group: ContactId, contacts: List<ContactId>) =
        mapped { client.inviteContactsToGroup(group.raw, contacts.map { it.raw }) }

    override suspend fun createGroupLink(group: ContactId, approval: Boolean, days: Int): String =
        mapped { client.createGroupInvite(group.raw, 0u, approval, days.toUInt()) }

    override suspend fun joinGroupByLink(link: String, name: String): String = mapped { client.joinGroupByLink(link, name) }

    override suspend fun inviteLinks(group: ContactId): List<InviteLink> =
        mapped { client.groupInviteLinks(group.raw).map { InviteLink(it.invite, it.uses.toInt(), it.used.toInt(), it.approval, it.expiresDay.toLong()) } }

    override suspend fun revokeInviteLink(group: ContactId, invite: String) = mapped { client.revokeGroupInvite(group.raw, invite) }

    override suspend fun joinRequests(group: ContactId): List<JoinRequest> =
        mapped { client.groupJoinRequests(group.raw).map { JoinRequest(it.request, it.displayName) } }

    override suspend fun decideJoinRequest(group: ContactId, request: String, accept: Boolean) =
        mapped { client.decideJoinRequest(group.raw, request, accept) }

    override suspend fun groupPolicy(group: ContactId): Triple<Boolean, Int, ExpiryTimer> = mapped {
        val p = client.groupPolicy(group.raw)
        Triple(p.locked, p.slowModeSeconds.toInt(), timer(p.timer))
    }

    override suspend fun setGroupPolicy(group: ContactId, locked: Boolean?, slowModeSeconds: Int?) = mapped {
        client.setGroupPolicy(group.raw, GroupPolicyEdit(join = null, locked = locked, slowModeSeconds = slowModeSeconds?.toUShort(), memberCap = null, callsEnabled = null, callsAdminsOnly = null))
    }

    override suspend fun setGroupTimer(group: ContactId, timer: ExpiryTimer) = mapped { client.setGroupTimer(group.raw, ffi(timer)) }

    override suspend fun groupCallsEnabled(group: ContactId): Boolean = mapped { client.groupPolicy(group.raw).callsEnabled }

    override suspend fun setGroupCalls(group: ContactId, on: Boolean) = mapped {
        client.setGroupPolicy(group.raw, GroupPolicyEdit(join = null, locked = null, slowModeSeconds = null, memberCap = null, callsEnabled = on, callsAdminsOnly = null))
    }

    override suspend fun groupCallsAdminsOnly(group: ContactId): Boolean = mapped { client.groupPolicy(group.raw).callsAdminsOnly }

    override suspend fun setGroupCallsAdminsOnly(group: ContactId, on: Boolean) = mapped {
        client.setGroupPolicy(group.raw, GroupPolicyEdit(join = null, locked = null, slowModeSeconds = null, memberCap = null, callsEnabled = null, callsAdminsOnly = on))
    }

    override suspend fun groupMemberListFingerprint(group: ContactId): MemberListFingerprint = mapped {
        val f = client.groupMemberListFingerprint(group.raw)
        MemberListFingerprint(f.words, f.epoch.toLong())
    }

    override suspend fun previewGroupLink(link: String): GroupLinkPreview = mapped {
        val p = client.previewGroupLink(link)
        GroupLinkPreview(p.title, p.kind == FfiGroupKind.COMMUNITY, p.approval, p.uses.toInt(), p.expiresDay.toLong())
    }

    override suspend fun ownBadges(): List<String> = mapped { client.ownBadges() }

    override suspend fun shownGroupBadges(group: ContactId): List<String> = mapped { client.shownGroupBadges(group.raw) }

    override suspend fun setGroupBadge(group: ContactId, badge: String, show: Boolean) = mapped {
        if (show) client.showGroupBadge(group.raw, badge) else client.hideGroupBadge(group.raw, badge)
    }

    override suspend fun leaveGroup(group: ContactId) = mapped { client.leaveGroup(group.raw) }

    override suspend fun removeMember(group: ContactId, member: MemberId) = mapped { client.removeGroupMember(group.raw, member.raw) }

    override suspend fun setRole(group: ContactId, member: MemberId, role: GroupRole?) =
        mapped { client.setGroupRole(group.raw, member.raw, role?.let(::ffi)) }

    override suspend fun ban(group: ContactId, member: MemberId) = mapped { client.banGroupMembers(group.raw, listOf(member.raw)) }

    override suspend fun mute(group: ContactId, member: MemberId, untilMs: Long?) =
        mapped { client.muteGroupMember(group.raw, member.raw, untilMs?.toULong()) }

    override suspend fun moderatorDelete(group: ContactId, messages: List<MessageId>) =
        mapped { client.moderatorDelete(group.raw, messages.map { it.raw }) }

    override suspend fun adminLog(group: ContactId): List<GroupLogEntry> = mapped {
        client.groupAdminLog(group.raw).map { e ->
            val action = when (val a = e.action) {
                is FfiAdminAction.Added -> AdminAction.Added(MemberId(a.member))
                is FfiAdminAction.Removed -> AdminAction.Removed(MemberId(a.member))
                is FfiAdminAction.Banned -> AdminAction.Banned(MemberId(a.member))
                is FfiAdminAction.Unbanned -> AdminAction.Unbanned(MemberId(a.member))
                is FfiAdminAction.RoleChanged -> AdminAction.RoleChanged(MemberId(a.member), a.role?.let(::role))
                FfiAdminAction.SettingsChanged -> AdminAction.SettingsChanged
                is FfiAdminAction.Muted -> AdminAction.Muted(MemberId(a.member), a.untilMs.toLong())
                is FfiAdminAction.Unmuted -> AdminAction.Unmuted(MemberId(a.member))
                is FfiAdminAction.MessagesDeleted -> AdminAction.MessagesDeleted(a.count.toInt())
            }
            GroupLogEntry(e.atMs.toLong(), MemberId(e.actor), action)
        }
    }

    override suspend fun groupLogNames(group: ContactId): Map<MemberId, String> =
        mapped { client.groupLogNames(group.raw).associate { MemberId(it.member) to it.name } }

    override suspend fun memberSafety(group: ContactId, member: MemberId): MemberSafety = mapped {
        MemberSafety(member, client.groupMemberSafetyNumber(group.raw, member.raw), client.groupMemberSafetyWords(group.raw, member.raw))
    }

    override suspend fun setMemberVerified(group: ContactId, member: MemberId, verified: Boolean) =
        mapped { client.setGroupMemberVerified(group.raw, member.raw, verified) }

    override suspend fun createPoll(group: ContactId, question: String, options: List<String>, multi: Boolean): MessageId =
        mapped { MessageId(client.createPoll(group.raw, question, options, multi, null)) }

    override suspend fun vote(group: ContactId, poll: MessageId, choices: Int) = mapped { client.votePoll(group.raw, poll.raw, choices.toUShort()) }

    override suspend fun closePoll(group: ContactId, poll: MessageId) = mapped { client.closePoll(group.raw, poll.raw) }

    override suspend fun poll(group: ContactId, poll: MessageId): Poll = mapped {
        val p = client.poll(group.raw, poll.raw)
        Poll(p.question, p.options.map { o -> PollOption(o.text, o.voters.map(::MemberId)) }, p.multi, p.closed, p.voters.toInt(), p.ownChoices.toInt(), p.canClose)
    }

    override suspend fun block(contact: ContactId) = mapped { client.blockContact(contact.raw) }

    override suspend fun notifyDetail(contact: ContactId): NotifyDetail = mapped {
        when (client.conversationSettings(contact.raw).notifyDetail) {
            FfiNotifyDetail.HIDDEN -> NotifyDetail.Hidden
            FfiNotifyDetail.SENDER -> NotifyDetail.Sender
            FfiNotifyDetail.SENDER_AND_TEXT -> NotifyDetail.SenderAndText
        }
    }

    // Read then written whole: the chat's other settings (typing, mute, profile sharing) stay as they are.
    override suspend fun setNotifyDetail(contact: ContactId, detail: NotifyDetail) = mapped {
        val ffi = when (detail) {
            NotifyDetail.Hidden -> FfiNotifyDetail.HIDDEN
            NotifyDetail.Sender -> FfiNotifyDetail.SENDER
            NotifyDetail.SenderAndText -> FfiNotifyDetail.SENDER_AND_TEXT
        }
        client.setConversationSettings(contact.raw, client.conversationSettings(contact.raw).copy(notifyDetail = ffi))
    }

    override suspend fun unblock(contact: ContactId) = mapped { client.unblockContact(contact.raw) }

    override suspend fun removeContact(contact: ContactId) = mapped { client.removeContact(contact.raw) }

    override suspend fun chatFlags(): Map<ContactId, ChatFlags> = mapped {
        client.chatFlags().associate { ContactId(it.contactId) to ChatFlags(it.flags.pinned, it.flags.archived, it.flags.markedUnread, it.flags.nickname) }
    }

    override suspend fun setChatFlags(contact: ContactId, flags: ChatFlags) =
        mapped { client.setChatFlags(contact.raw, FfiChatFlags(flags.pinned, flags.archived, flags.markedUnread, flags.nickname)) }

    override suspend fun markChatRead(contact: ContactId) = mapped { client.markChatRead(contact.raw) }

    override suspend fun clearHistory(contact: ContactId) = mapped { client.clearHistory(contact.raw) }

    override suspend fun linkedDevices(): List<LinkedDevice> =
        mapped { client.linkedDevices().map { LinkedDevice(it.name, it.addedDay.toInt(), it.thisDevice, it.id) } }

    override suspend fun importedHistory(contact: ContactId): ImportedHistory? =
        mapped { client.importedHistory(contact.raw)?.let { ImportedHistory(it.source, it.count.toInt(), it.untilMs.toLong()) } }

    override suspend fun pairStart(name: String): String = mapped { client.householdPairStart(name) }

    override suspend fun pairCodes(): List<String>? = mapped { client.householdPairCodes() }

    override suspend fun pairChoose(index: Int) = mapped { client.householdPairChoose(index.toUInt()) }

    override suspend fun pairFinish(name: String): Boolean = mapped { client.householdLinkFinish(name) }

    override suspend fun pairScan(code: String, name: String) = mapped { client.householdPairScan(code, name) }

    override suspend fun pairCode(): String? = mapped { client.householdPairCode() }

    override suspend fun pairConfirm() = mapped { client.householdPairConfirm() }

    override suspend fun pairJoined(name: String): Boolean = mapped { client.householdLinkJoined(name) }

    override suspend fun revokeDevice(id: String) = mapped { client.householdRevoke(id) }

    override suspend fun backupEnabled(): Boolean = mapped { client.backupEnabled() }

    override suspend fun backupNow(): Long = mapped { client.backupNow().toLong() }

    override suspend fun restoreBackup(words: Secret): RestoredBackup = mapped {
        val r = words.withBytes { client.restoreBackup(it) }
        val freshness = when (r.freshness) {
            FfiBackupFreshness.VERIFIED -> BackupFreshness.Verified
            FfiBackupFreshness.LOGGED -> BackupFreshness.Logged
            FfiBackupFreshness.UNVERIFIABLE -> BackupFreshness.Unverifiable
        }
        RestoredBackup(r.version.toLong(), r.contacts.size, freshness)
    }

    override suspend fun deleteAccount(password: Secret) = mapped { password.withBytes { client.deleteAccount(it) } }

    override suspend fun toggleReaction(contact: ContactId, message: MessageId, emoji: String): Boolean =
        mapped { client.toggleReaction(contact.raw, message.raw, emoji) }

    override suspend fun emojiPrefs(): EmojiPrefs = mapped { client.emojiPrefs().ui() }

    override suspend fun noteEmojiUsed(emoji: String): EmojiPrefs = mapped { client.noteEmojiUsed(emoji).ui() }

    // A UByte would wrap a negative or large Int into a valid tone.
    override suspend fun setEmojiTone(tone: Int): EmojiPrefs =
        if (tone !in 0..5) throw CoreFailure.Invalid else mapped { client.setEmojiTone(tone.toUByte()).ui() }

    private fun com.getqxchat.core.EmojiPrefs.ui() = EmojiPrefs(recent, tone.toInt())

    override suspend fun sync(idleMs: Long) = mapped { client.sync(idleMs.toULong()) }

    override suspend fun contacts(): List<Contact> = mapped {
        client.contacts().map { Contact(ContactId(it.id), it.displayName, it.verified, it.blocked, keyChanged = it.keyChanged, checkFailed = it.checkFailed) }
    }

    override suspend fun messages(contact: ContactId): List<Message> = mapped {
        // The newest page: a long chat shows its last messages.
        client.messagePage(contact.raw, null, MESSAGE_PAGE.toUInt()).map(::message)
    }

    override suspend fun threadMessages(contact: ContactId, root: MessageId): List<Message> = mapped {
        client.threadMessages(contact.raw, root.raw).map(::message)
    }

    override suspend fun safety(contact: ContactId): Safety = mapped { client.safety(contact.raw).let { Safety(it.key, it.digits, it.words, it.qr) } }

    override suspend fun setVerified(contact: ContactId, key: String?) =
        mapped { client.setVerified(contact.raw, key) }

    override suspend fun checkFailed(contact: ContactId, key: String) = mapped { client.checkFailed(contact.raw, key) }

    override fun qrMatrix(text: String): QrMatrix = com.getqxchat.ui.core.mapped {
        val m = ffiQrMatrix(text)
        QrMatrix(m.size.toInt(), m.dark)
    }

    override suspend fun verifyQr(contact: ContactId, scanned: String): Boolean =
        mapped { client.verifyQr(contact.raw, scanned) == QrVerification.MATCH }

    override suspend fun settings(): AccountSettings = mapped { account(client.settings()) }

    override suspend fun setSettings(settings: AccountSettings) = mapped { client.setSettings(ffi(settings)) }

    override suspend fun applyPrivacyProfile(profile: PrivacyProfile): AccountSettings =
        mapped { account(client.applyPrivacyProfile(ffi(profile))) }

    override suspend fun deviceSettings(): DeviceSettings = mapped {
        val d = client.deviceSettings()
        DeviceSettings(d.notificationsEnabled, d.mediaCacheMb.toInt(), d.doNotDisturbUntilMs?.toLong())
    }

    override suspend fun setDeviceSettings(settings: DeviceSettings) =
        mapped { client.setDeviceSettings(FfiDeviceSettings(settings.notificationsEnabled, settings.mediaCacheMb.toUInt(), settings.doNotDisturbUntilMs?.toULong())) }

    override suspend fun loginName(): String? = mapped { client.loginName() }

    override suspend fun fingerprint(): String = mapped { client.fingerprint() }

    override suspend fun configSeq(): Long? = mapped { client.configSeq()?.toLong() }

    override suspend fun channelStatus(): ChannelStatus? = try {
        mapped {
            val s = client.channelStatus()
            val health = when (s.health) {
                FfiChannelHealth.OK -> ChannelHealth.Ok
                FfiChannelHealth.SPLIT_VIEW -> ChannelHealth.SplitView
                FfiChannelHealth.WITHHELD, FfiChannelHealth.AWAITING_WITNESSES, FfiChannelHealth.NOT_WITNESSED -> ChannelHealth.Withheld
                FfiChannelHealth.STALE -> ChannelHealth.Stale
            }
            ChannelStatus(s.name, health)
        }
    } catch (_: CoreFailure.NotFound) {
        null
    }

    override suspend fun channelPosts(limit: Int): List<ChannelPost> = mapped {
        client.channelPosts(null, limit.toUInt()).posts.map {
            val removed = when (it.removed) {
                null -> null
                FfiChannelRemoval.MODERATOR -> ChannelRemoval.Moderator
                FfiChannelRemoval.OWNER -> ChannelRemoval.Owner
            }
            ChannelPost(it.index.toLong(), it.author, it.day.toInt(), it.replyTo?.toLong(), it.text, removed)
        }
    }

    override suspend fun openChannel() = mapped { client.openChannel() }

    override suspend fun syncChannel(idleMs: Long): Boolean = mapped { client.syncChannel(idleMs.toULong()) == ChannelSync.CONTINUE }

    override suspend fun closeChannel() = mapped { client.closeChannel() }

    override suspend fun acknowledgeChannelSplitView() = mapped { client.acknowledgeChannelSplitView() }

    override suspend fun feedSplitView(): Boolean = mapped { client.feedSplitView() }

    override suspend fun acknowledgeFeedSplitView() = mapped { client.acknowledgeFeedSplitView() }

    // The other events (contact added, message, status) need no handling:
    // the state holder reloads after every sync.
    override suspend fun takeEvents(): CoreEvents = mapped {
        val events = client.takeEvents()
        CoreEvents(
            groupsChanged = events.filterIsInstance<CoreEvent.GroupChanged>().map { ContactId(it.contactId) }.distinct(),
            devicesChanged = events.any { it is CoreEvent.DevicesChanged },
            alarms = events.filterIsInstance<CoreEvent.Alarm>().map { e -> Alarm(alarmKind(e.alarm), e.contactId?.let(::ContactId)) },
            notifications = events.filterIsInstance<CoreEvent.Notification>().map { e ->
                val content = when (val c = e.content) {
                    FfiNotificationContent.NewMessage -> NotificationContent.NewMessage
                    is FfiNotificationContent.Sender -> NotificationContent.Sender(c.name)
                    is FfiNotificationContent.SenderAndText -> NotificationContent.SenderAndText(c.name, c.text)
                }
                Notification(ContactId(e.contactId), MessageId(e.messageId), e.unread.toInt(), content, e.silent)
            },
            calls = events.filterIsInstance<CoreEvent.CallMissed>().map { CallEvent.Missed(ContactId(it.contactId)) } + client.takeCallEvents().mapNotNull { e ->
                when (e) {
                    is FfiCallEvent.Incoming -> CallEvent.Incoming(CallId(e.callId), ContactId(e.contactId), e.media.video)
                    is FfiCallEvent.State -> CallEvent.Phase(
                        CallId(e.callId),
                        when (e.state) {
                            FfiCallState.Ringing -> CallPhase.Ringing
                            FfiCallState.Calling -> CallPhase.Calling
                            FfiCallState.Connecting -> CallPhase.Connecting
                            FfiCallState.Active -> CallPhase.Active
                            is FfiCallState.Ended -> CallPhase.Ended
                        },
                    )
                    is FfiCallEvent.MediaState -> CallEvent.PeerMedia(CallId(e.callId), e.media.microphone, e.media.camera, e.peer.toInt(), e.media.screen)
                    is FfiCallEvent.Peer -> when (e.change) {
                        FfiPeerChange.VERIFIED -> CallEvent.PeerTrust(CallId(e.callId), verified = true, peer = e.peer.toInt())
                        FfiPeerChange.REFUSED -> CallEvent.PeerTrust(CallId(e.callId), verified = false, peer = e.peer.toInt())
                        FfiPeerChange.JOINED, FfiPeerChange.LEFT -> CallEvent.Roster(CallId(e.callId))
                    }
                    is FfiCallEvent.Relay -> (e.relay as? com.getqxchat.core.CallRelay.Screen)?.let { CallEvent.ScreenAdmitted(CallId(e.callId), it.admitted) }
                    // Signalling is for the media layer.
                    is FfiCallEvent.Signal -> null
                    is FfiCallEvent.Host -> CallEvent.Host(CallId(e.callId), callHostEvent(e.event))
                }
            },
        )
    }

    private fun callHostEvent(event: FfiCallHostEvent): CallHostEvent = when (event) {
        FfiCallHostEvent.WaitingChanged -> CallHostEvent.WaitingChanged
        FfiCallHostEvent.Admitted -> CallHostEvent.Admitted
        FfiCallHostEvent.Denied -> CallHostEvent.Denied
        FfiCallHostEvent.Removed -> CallHostEvent.Removed
        is FfiCallHostEvent.MuteRequested -> CallHostEvent.MuteRequested(MemberId(event.by))
        FfiCallHostEvent.Moved -> CallHostEvent.Moved
        FfiCallHostEvent.KeyStalled -> CallHostEvent.KeyStalled
    }

    override suspend fun startCall(contact: ContactId, video: Boolean): CallId =
        mapped { CallId(client.startCall(contact.raw, FfiCallMedia(audio = true, video = video, screen = false))) }

    override suspend fun acceptCall(call: CallId) = mapped { client.acceptCall(call.raw) }

    override suspend fun declineCall(call: CallId) = mapped { client.declineCall(call.raw) }

    override suspend fun hangUp(call: CallId) = mapped { client.hangUp(call.raw) }

    override suspend fun connectCall(call: CallId) = mapped { client.connectCall(call.raw) }

    override suspend fun startCallWithWaitingRoom(contact: ContactId, video: Boolean): CallId = mapped {
        CallId(client.startCallWithWaitingRoom(contact.raw, FfiCallMedia(audio = true, video = video, screen = false)))
    }

    override suspend fun callHostInfo(call: CallId): CallHostInfo? = mapped {
        client.callHostInfo(call.raw)?.let {
            CallHostInfo(it.waitingRoom, it.host, it.canJoin, it.mustAsk, it.waitingSelf, it.waiting.map(::MemberId), it.removed.map(::MemberId))
        }
    }

    override suspend fun sendJoinRequest(call: CallId) = mapped { client.sendJoinRequest(call.raw) }

    override suspend fun admitToCall(call: CallId, member: MemberId) = mapped { client.admitToCall(call.raw, member.raw) }

    override suspend fun denyFromCall(call: CallId, member: MemberId) = mapped { client.denyFromCall(call.raw, member.raw) }

    override suspend fun muteAllInCall(call: CallId) = mapped { client.muteAllInCall(call.raw) }

    override suspend fun removeFromCall(call: CallId, member: MemberId) = mapped { client.removeFromCall(call.raw, member.raw) }

    override suspend fun syncCall(idleMs: Long): Boolean = mapped { client.syncCall(idleMs.toULong()) }

    override suspend fun startCallSound(tor: Boolean, others: Int): CallSound = mapped {
        val audio = client.startCallAudio(if (tor) com.getqxchat.core.CallTransport.TOR else com.getqxchat.core.CallTransport.DIRECT, others.coerceAtLeast(1).toUInt())
        object : CallSound {
            // Busy: this frame was dropped, the call goes on.
            override fun send(pcm: ShortArray): Boolean = try {
                audio.send(pcm.toList())
                true
            } catch (e: QxpException.Busy) {
                true
            } catch (e: QxpException) {
                false
            }

            override suspend fun receive(): Pair<Int, ShortArray>? = try {
                audio.receive().let { it.peer.toInt() to it.pcm.toShortArray() }
            } catch (e: QxpException) {
                null
            }

            // Not close(): a receive may still be running; the cleaner frees the handle.
            override fun end() = audio.end()
        }
    }

    override suspend fun setCallMedia(microphone: Boolean, camera: Boolean) =
        mapped { client.setMediaState(FfiMediaFlags(microphone, camera, screen = false, deafened = false)) }

    override suspend fun callPeers(call: CallId): List<CallPeer> = mapped {
        client.callList().firstOrNull { it.callId == call.raw }?.members.orEmpty().map { m ->
            CallPeer(
                m.peer.toInt(), m.name, m.verified, m.media?.microphone == true, m.media?.camera == true, m.media?.screen == true,
                m.leaf?.toInt(),
            )
        }
    }

    // SelfCorner lists the corners in the order of the core's SelfViewCorner.
    override suspend fun callSelfView(): SelfView = mapped {
        val v = client.callSelfView()
        SelfView(v.hidden, SelfCorner.entries[FfiSelfViewCorner.entries.indexOf(v.corner)])
    }

    override suspend fun setCallSelfView(view: SelfView) =
        mapped { client.setCallSelfView(FfiCallSelfView(view.hidden, FfiSelfViewCorner.entries[view.corner.ordinal])); Unit }

    override suspend fun appValues(): AppValues = mapped {
        val d = client.appData()
        AppValues(
            rows = d.rows.associate { it.id to it.value },
            chats = d.chats.associate { c ->
                ContactId(c.contactId) to ChatValues(
                    localName = c.localName,
                    note = c.note,
                    // A look this version cannot read falls back to the app theme.
                    theme = c.theme?.let { runCatching { ThemeJson.decodeChat(it) }.getOrNull() },
                    readUpToMs = c.readUpToMs?.toLong(),
                    rows = c.rows.associate { it.id to it.value },
                )
            },
        )
    }

    override suspend fun setTor(on: Boolean) = mapped { client.setNetwork(networkFor(on)) }

    override suspend fun torRelays() = mapped { client.torRelays().map(::torRelay) }

    override suspend fun torCircuit() = mapped { client.torCircuit()?.map(::torRelay) }

    override suspend fun setAppValues(values: AppValues) = mapped {
        client.setAppData(
            AppData(
                rows = values.rows.map { (id, v) -> RowValue(id, v) },
                chats = values.chats.map { (id, c) ->
                    FfiChatValues(
                        id.raw, c.localName, c.note, c.theme?.let(ThemeJson::encodeChat), c.readUpToMs?.toULong(),
                        c.rows.map { (row, v) -> RowValue(row, v) },
                    )
                },
            ),
        )
    }

    private val saving = Mutex()

    @Volatile override var changes = 0
        private set

    /**
     * One save at a time, and to its end: the core gives a change once, so a
     * cancelled caller would lose it. A lock's own save waits for one under way.
     */
    override suspend fun persist() = withContext(NonCancellable) {
        saving.withLock {
            unwritten?.let {
                vault.write(it)
                unwritten = null
            }
            val sealed = mapped { client.takeSealedChanges() }
            if (sealed.pages.isEmpty() && sealed.media.isEmpty() && sealed.state == null) return@withLock
            changes++
            try {
                vault.write(sealed)
            } catch (f: VaultFailure) {
                unwritten = sealed
                throw f
            }
        }
    }

    /** The admin listener session; it holds the operator key, in memory only. */
    @Volatile private var admin: AdminSession? = null

    override suspend fun adminConnect(url: String, key: Secret): List<String> = adminCall {
        val session = key.withBytes { AdminSession(url, it) }
        try {
            session.grantable().also { admin?.close(); admin = session }
        } catch (e: AdminException) {
            session.close()
            throw e
        }
    }

    override suspend fun ownProfile(): OwnProfile = mapped { client.ownProfile().let { OwnProfile(it.displayName, it.bio, it.pronouns, it.accent?.toInt(), it.status?.let(::statusOf), linksOf(it.blocks)) } }

    override suspend fun setProfile(profile: OwnProfile) = mapped {
        // The screen edits the links only: the rest of the page, set on another device, stays.
        val old = client.ownProfile()
        client.setProfile(
            com.getqxchat.core.OwnProfile(
                profile.displayName, profile.bio, profile.pronouns, profile.accent?.toUInt(),
                profile.status?.let { com.getqxchat.core.ProfileStatus(com.getqxchat.core.StatusKind.entries[it.kind.ordinal], it.text, it.expiresAtMs?.toULong()) },
                withLinks(old.blocks, profile.links),
                null,
                null,
            ),
        )
    }

    override suspend fun ownBanner(): ByteArray? = mapped { client.banner() }

    override suspend fun setBanner(image: ByteArray?) = mapped { client.setBanner(image) }

    override suspend fun setAvatar(image: ByteArray?) = mapped { client.setAvatar(image) }

    override suspend fun ownAvatar(): ByteArray? = mapped { client.avatar() }

    override suspend fun contactPicture(contact: ContactId, known: String?): ContactPicture? = mapped {
        client.contactProfile(contact.raw).avatar?.let { ContactPicture(it, if (it == known) null else cachedObject(it)) }
    }

    override suspend fun contactProfile(contact: ContactId): SharedProfile = mapped {
        val p = client.contactProfile(contact.raw)
        val banner = p.banner?.let { cachedObject(it) }
        SharedProfile(p.displayName, p.bio, p.pronouns, p.accent?.toInt(), p.status?.let(::statusOf), linksOf(p.blocks), banner)
    }

    private fun linksOf(blocks: List<ProfileBlock>): List<String> =
        blocks.filterIsInstance<ProfileBlock.Links>().flatMap { block -> block.links.map { it.url } }

    /** [blocks] with [urls] as its links, in their place; a link kept keeps its name. */
    private fun withLinks(blocks: List<ProfileBlock>, urls: List<String>): List<ProfileBlock> {
        val names = blocks.filterIsInstance<ProfileBlock.Links>().flatMap { it.links }.associate { it.url to it.name }
        val links = ProfileBlock.Links(urls.map { ProfileLinkEntry(it, names[it]) })
        val at = blocks.indexOfFirst { it is ProfileBlock.Links }
        return when {
            urls.isEmpty() -> blocks.filterNot { it is ProfileBlock.Links }
            at < 0 -> blocks + links
            else -> blocks.toMutableList().also { it[at] = links }
        }
    }

    /** One cached object (a banner, a group image): its pieces are in the vault once fetched. */
    private suspend fun cachedObject(media: String): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var piece = 0u
        while (true) {
            val blob = vault.mediaBlob(media, piece) ?: break
            out.write(client.openMediaPiece(media, piece, blob))
            piece++
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    override suspend fun groupAbout(group: ContactId): GroupAbout = mapped {
        val a = client.groupAbout(group.raw)
        GroupAbout(a.description, a.image?.let { cachedObject(it) }, a.hasImage, a.mayEdit)
    }

    override suspend fun setGroupDescription(group: ContactId, description: String) = mapped { client.setGroupDescription(group.raw, description) }

    override suspend fun setGroupImage(group: ContactId, image: ByteArray?) = mapped { client.setGroupImage(group.raw, image) }

    private fun statusOf(s: com.getqxchat.core.ProfileStatus) =
        ProfileStatus(StatusKind.entries[s.kind.ordinal], s.text, s.expiresAtMs?.toLong())

    override suspend fun adminAccountBadges(login: String): List<String> = adminCall { session().accountBadges(login) }

    override suspend fun adminGrant(login: String, badge: String) = adminCall { session().grant(login, badge) }

    override suspend fun adminRevoke(login: String, badge: String) = adminCall { session().revoke(login, badge) }

    private fun session() = admin ?: throw CoreFailure.AuthFailed

    override suspend fun forwardInfo(message: MessageId): ForwardNeeds = mapped {
        val n = client.forwardInfo(message.raw)
        ForwardNeeds(n.file, n.thumbnail)
    }

    override suspend fun forwardMessage(message: MessageId, targets: List<ContactId>): List<ForwardedMessage> {
        val needs = forwardInfo(message)
        var data: ByteArray? = null
        var thumbnail: ByteArray? = null
        if (needs.file) {
            val status = mapped { client.attachmentStatus(message.raw) }
            val full = status.full as? MediaStatus.Ready ?: throw CoreFailure.Invalid
            data = readMedia(full.media, full.pieces)
            val preview = status.thumbnail as? MediaStatus.Ready
            if (needs.thumbnail && preview != null) thumbnail = readMedia(preview.media, preview.pieces)
        }
        return mapped {
            client.forwardMessage(message.raw, targets.map { it.raw }, data, thumbnail).map { ForwardedMessage(MessageId(it.source), ContactId(it.conversation), MessageId(it.message)) }
        }
    }

    override suspend fun pinMessage(contact: ContactId, message: MessageId) = mapped { pinned { client.pinMessage(contact.raw, message.raw) } }

    override suspend fun unpinMessage(contact: ContactId, message: MessageId) = mapped { pinned { client.unpinMessage(contact.raw, message.raw) } }

    override suspend fun pinnedMessages(contact: ContactId): List<Message> = mapped { client.pinnedMessages(contact.raw).map(::message) }

    override suspend fun canPinMessages(contact: ContactId): Boolean = mapped { client.canPinMessages(contact.raw) }

    // the star is this device's own mark, nothing is sent.
    override suspend fun setSaved(contact: ContactId, message: MessageId, saved: Boolean) = mapped { client.setSaved(contact.raw, message.raw, saved) }

    override suspend fun savedMessages(): List<Message> = mapped {
        client.savedMessages().map { entry -> message(entry.message).copy(chat = ContactId(entry.conversation)) }
    }

    override suspend fun callLog(): List<CallLogEntry> = mapped { client.callLog().map(::callLogEntry) }

    override suspend fun deleteCallLogEntry(id: CallId) = mapped { client.deleteCallLogEntry(id.raw) }

    override suspend fun clearCallLog() = mapped { client.clearCallLog() }

    override suspend fun deleteLocal(contact: ContactId, messages: List<MessageId>): Int =
        mapped { client.deleteLocal(contact.raw, messages.map { it.raw }).toInt() }

    override suspend fun messageInfo(contact: ContactId, message: MessageId): MessageInfo = mapped {
        val i = client.messageInfo(contact.raw, message.raw)
        MessageInfo(
            MessageId(i.message), tick(i.state) ?: Tick.Sent, i.sentAtMs.toLong(),
            i.recipients.map { RecipientInfo(it.member?.let(::MemberId), it.delivered, it.deliveredAtMs?.toLong(), it.read, it.readAtMs?.toLong()) },
        )
    }

    override fun close() {
        keys.refuse()
        admin?.close()
        admin = null
        client.close()
    }

    override suspend fun sendMarkdown(contact: ContactId, text: String, replyTo: MessageId?, mentions: List<MemberId>, everyone: Boolean): MessageId =
        mapped { MessageId(client.send(contact.raw, OutgoingContent.Markdown(text, replyTo?.raw, mentions.map { it.raw }, everyone))) }

    override suspend fun search(text: String, contact: ContactId?, limit: Int, offset: Int): List<SearchHit> =
        mapped { client.search(text, contact?.raw, limit.toUInt(), offset.toUInt()).messages.map { SearchHit(ContactId(it.contactId), message(it.message)) } }
}

/** Admin calls block on their request: off the caller's thread. */
private suspend fun <T> adminCall(call: () -> T): T = withContext(Dispatchers.IO) {
    try {
        call()
    } catch (e: AdminException) {
        throw when (e) {
            is AdminException.Unauthorized -> CoreFailure.AuthFailed
            is AdminException.NotFound -> CoreFailure.NotFound
            is AdminException.Conflict -> CoreFailure.Conflict
            is AdminException.Invalid -> CoreFailure.Invalid
            is AdminException.Network -> CoreFailure.Network
        }
    }
}

private const val MESSAGE_PAGE = 200
private const val SHARED_MEDIA_PAGE = 30
/** The core takes a file name of at most 128 UTF-8 bytes, without directories. */
private const val MAX_NAME_BYTES = 128

/** [name] without its directories, shortened before its extension to fit the core's bound. */
internal fun fileName(name: String): String {
    val bare = name.substringAfterLast('/').substringAfterLast('\\')
    if (bare.encodeToByteArray().size <= MAX_NAME_BYTES) return bare
    val ext = bare.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.length <= 10 }?.let { ".$it" }.orEmpty()
    var base = bare.removeSuffix(ext)
    while ((base + ext).encodeToByteArray().size > MAX_NAME_BYTES) base = base.dropLast(1)
    return base + ext
}

/** The type the bytes say they are; the receiver checks them again whatever is claimed. */
private fun imageMime(b: ByteArray): String = when {
    b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg"
    b.size > 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "image/png"
    b.size > 12 && b.copyOfRange(8, 12).decodeToString() == "WEBP" -> "image/webp"
    else -> "application/octet-stream"
}

private fun role(r: FfiGroupRole) = when (r) {
    FfiGroupRole.OWNER -> GroupRole.Owner
    FfiGroupRole.ADMIN -> GroupRole.Admin
    FfiGroupRole.MODERATOR -> GroupRole.Moderator
}

private fun ffi(r: GroupRole) = when (r) {
    GroupRole.Owner -> FfiGroupRole.OWNER
    GroupRole.Admin -> FfiGroupRole.ADMIN
    GroupRole.Moderator -> FfiGroupRole.MODERATOR
}

private fun fileKind(k: FfiFileKind) = when (k) {
    FfiFileKind.FILE -> FileKind.File
    FfiFileKind.IMAGE -> FileKind.Image
    FfiFileKind.VIDEO -> FileKind.Video
    FfiFileKind.AUDIO -> FileKind.Audio
    FfiFileKind.VOICE -> FileKind.Voice
    FfiFileKind.AVATAR -> FileKind.Avatar
}

private fun message(m: MessageView) = Message(
    MessageId(m.id), m.fromMe, m.text, m.sentAtMs.toLong(), delivery(m.status),
    replyTo = when (val q = m.quote) {
        null -> null
        is FfiQuote.Text -> Quote.Text(q.fromMe, q.snippet, q.truncated, MessageId(q.id))
        is FfiQuote.Unsupported -> Quote.Unsupported(q.fromMe, MessageId(q.id))
        is FfiQuote.Unavailable -> Quote.Unavailable
    },
    reactions = m.reactions.map { Reaction(it.emoji, it.count.toInt(), it.mine) },
    edited = m.edited,
    kind = when (val k = m.kind) {
        FfiMessageKind.Text -> MessageKind.Text
        is FfiMessageKind.Poll -> MessageKind.Poll(k.question)
        is FfiMessageKind.Attachment -> MessageKind.Attachment(fileKind(k.file), k.size.toLong(), k.name, k.durationMs?.toLong(), k.waveform)
        FfiMessageKind.Deleted -> MessageKind.Deleted
        FfiMessageKind.ExpiryChange -> MessageKind.ExpiryChange
        FfiMessageKind.Unsupported -> MessageKind.Unsupported
    },
    sender = m.sender?.let(::MemberId),
    forwarded = m.forwarded,
    pinned = m.pinned,
    saved = m.saved,
    tick = tick(m.state),
    seenBy = m.seenBy?.map(::MemberId),
    markdown = m.format == com.getqxchat.core.TextFormat.MARKDOWN,
    threadReplies = m.threadReplies.toInt(),
    lost = when (m.notSent) {
        FfiNotSent.MESSAGE -> Lost.Message
        FfiNotSent.EDIT -> Lost.Edit
        FfiNotSent.DELETE -> Lost.Delete
        FfiNotSent.MAYBE_MESSAGE -> Lost.MaybeMessage
        FfiNotSent.UNKNOWN -> Lost.Unknown
        null -> null
    },
)

private fun tick(s: FfiMessageState): Tick? = when (s) {
    FfiMessageState.SENDING -> Tick.Sending
    FfiMessageState.SENT -> Tick.Sent
    FfiMessageState.DELIVERED -> Tick.Delivered
    FfiMessageState.READ -> Tick.Read
    FfiMessageState.RECEIVED -> null
}

private fun account(s: Settings) = AccountSettings(
    profile = when (s.profile) {
        FfiPrivacyProfile.STANDARD -> PrivacyProfile.Standard
        FfiPrivacyProfile.MAXIMUM -> PrivacyProfile.Maximum
    },
    typing = s.typing,
    readReceipts = s.readReceipts,
    defaultTimer = timer(s.defaultTimer),
    autoDownload = when (s.autoDownload) {
        FfiAutoDownload.WIFI_ONLY -> AutoDownload.WifiOnly
        FfiAutoDownload.ALWAYS -> AutoDownload.Always
        FfiAutoDownload.NEVER -> AutoDownload.Never
    },
    notify = when (s.notify) {
        FfiNotifyContent.NEW_MESSAGE_ONLY -> NotifyContent.NewMessageOnly
        FfiNotifyContent.OFF -> NotifyContent.Off
    },
    voiceBitrate = when (s.voiceBitrate) {
        FfiVoiceBitrate.KBPS16 -> VoiceBitrate.Kbps16
        FfiVoiceBitrate.KBPS24 -> VoiceBitrate.Kbps24
    },
)

private fun timer(t: FfiExpiryTimer) = when (t) {
    FfiExpiryTimer.OFF -> ExpiryTimer.Off
    FfiExpiryTimer.MIN1 -> ExpiryTimer.Min1
    FfiExpiryTimer.MIN5 -> ExpiryTimer.Min5
    FfiExpiryTimer.HOUR1 -> ExpiryTimer.Hour1
    FfiExpiryTimer.HOUR8 -> ExpiryTimer.Hour8
    FfiExpiryTimer.DAY1 -> ExpiryTimer.Day1
    FfiExpiryTimer.WEEK1 -> ExpiryTimer.Week1
    FfiExpiryTimer.WEEK4 -> ExpiryTimer.Week4
}

private fun ffi(t: ExpiryTimer) = when (t) {
    ExpiryTimer.Off -> FfiExpiryTimer.OFF
    ExpiryTimer.Min1 -> FfiExpiryTimer.MIN1
    ExpiryTimer.Min5 -> FfiExpiryTimer.MIN5
    ExpiryTimer.Hour1 -> FfiExpiryTimer.HOUR1
    ExpiryTimer.Hour8 -> FfiExpiryTimer.HOUR8
    ExpiryTimer.Day1 -> FfiExpiryTimer.DAY1
    ExpiryTimer.Week1 -> FfiExpiryTimer.WEEK1
    ExpiryTimer.Week4 -> FfiExpiryTimer.WEEK4
}

private fun ffi(p: PrivacyProfile) = when (p) {
    PrivacyProfile.Standard -> FfiPrivacyProfile.STANDARD
    PrivacyProfile.Maximum -> FfiPrivacyProfile.MAXIMUM
}

private fun ffi(s: AccountSettings) = Settings(
    profile = ffi(s.profile),
    typing = s.typing,
    readReceipts = s.readReceipts,
    defaultTimer = ffi(s.defaultTimer),
    autoDownload = when (s.autoDownload) {
        AutoDownload.WifiOnly -> FfiAutoDownload.WIFI_ONLY
        AutoDownload.Always -> FfiAutoDownload.ALWAYS
        AutoDownload.Never -> FfiAutoDownload.NEVER
    },
    notify = when (s.notify) {
        NotifyContent.NewMessageOnly -> FfiNotifyContent.NEW_MESSAGE_ONLY
        NotifyContent.Off -> FfiNotifyContent.OFF
    },
    voiceBitrate = when (s.voiceBitrate) {
        VoiceBitrate.Kbps16 -> FfiVoiceBitrate.KBPS16
        VoiceBitrate.Kbps24 -> FfiVoiceBitrate.KBPS24
    },
)

private fun delivery(status: MessageStatus): Delivery = when (status) {
    MessageStatus.PENDING -> Delivery.Sending
    MessageStatus.ACKED -> Delivery.Sent
    MessageStatus.INCLUDED -> Delivery.Confirmed
    MessageStatus.RECEIVED -> Delivery.Received
}

private fun alarmKind(alarm: FfiAlarm): AlarmKind = when (alarm) {
    FfiAlarm.TRANSPARENCY_LOG_ROLLBACK -> AlarmKind.TransparencyLogRollback
    FfiAlarm.TRANSPARENCY_LOG_FORK -> AlarmKind.TransparencyLogFork
    FfiAlarm.TRANSPARENCY_LOG_SPLIT_VIEW -> AlarmKind.TransparencyLogSplitView
    FfiAlarm.TRANSPARENCY_LOG_PROOF_REFUSED -> AlarmKind.TransparencyLogProofRefused
    FfiAlarm.TRANSPARENCY_LOG_STALE -> AlarmKind.TransparencyLogStale
    FfiAlarm.TOKEN_KEY_DUPLICATE -> AlarmKind.TokenKeyDuplicate
    FfiAlarm.TOKEN_KEY_GENERATION -> AlarmKind.TokenKeyGeneration
    FfiAlarm.TOKEN_KEY_ROTATED -> AlarmKind.TokenKeyRotated
    FfiAlarm.BADGE_KEY_DUPLICATE -> AlarmKind.BadgeKeyDuplicate
    FfiAlarm.DEPOSIT_OMITTED -> AlarmKind.DepositOmitted
    FfiAlarm.INVITE_REUSED -> AlarmKind.InviteReused
    FfiAlarm.INVITE_BAD_WELCOME -> AlarmKind.InviteBadWelcome
    FfiAlarm.INVITE_DUPLICATE_CONTACT -> AlarmKind.InviteDuplicateContact
    FfiAlarm.REMOVED_FROM_CONVERSATION -> AlarmKind.RemovedFromConversation
    FfiAlarm.CONVERSATION_FOREIGN_MEMBER -> AlarmKind.ConversationForeignMember
    FfiAlarm.FEED_SPLIT_VIEW -> AlarmKind.FeedSplitView
    FfiAlarm.FEED_PROOF_REFUSED -> AlarmKind.FeedProofRefused
    FfiAlarm.FEED_EQUIVOCATION -> AlarmKind.FeedEquivocation
    FfiAlarm.FEED_BAD_SIGNATURE -> AlarmKind.FeedBadSignature
    FfiAlarm.FEED_EPOCH_GAP -> AlarmKind.FeedEpochGap
    FfiAlarm.RETRY_OVERFLOW -> AlarmKind.RetryOverflow
    FfiAlarm.CONFIG_INVALID -> AlarmKind.ConfigInvalid
    FfiAlarm.CONFIG_ROLLBACK -> AlarmKind.ConfigRollback
    FfiAlarm.CONFIG_KEY_CHANGED -> AlarmKind.ConfigKeyChanged
    FfiAlarm.CONFIG_EXPIRED -> AlarmKind.ConfigExpired
    FfiAlarm.CONFIG_SPLIT_VIEW -> AlarmKind.ConfigSplitView
    FfiAlarm.CONFIG_NOT_LOGGED -> AlarmKind.ConfigNotLogged
    FfiAlarm.RELEASE_NOT_LOGGED -> AlarmKind.ReleaseNotLogged
    FfiAlarm.RELEASE_BELOW_MINIMUM -> AlarmKind.ReleaseBelowMinimum
    FfiAlarm.RELEASE_SPLIT_VIEW -> AlarmKind.ReleaseSplitView
    FfiAlarm.APP_RELEASE_SPLIT_VIEW -> AlarmKind.AppReleaseSplitView
    FfiAlarm.BACKUP_ROLLBACK -> AlarmKind.BackupRollback
    FfiAlarm.BACKUP_LOG_MISMATCH -> AlarmKind.BackupLogMismatch
    FfiAlarm.MESSAGE_WITHHELD -> AlarmKind.MessageWithheld
    FfiAlarm.ATTACHMENT_CORRUPT -> AlarmKind.AttachmentCorrupt
    FfiAlarm.CHANNEL_SPLIT_VIEW -> AlarmKind.ChannelSplitView
    FfiAlarm.CHANNEL_WITHHELD -> AlarmKind.ChannelWithheld
    FfiAlarm.CHANNEL_ENTRY_REJECTED -> AlarmKind.ChannelEntryRejected
    FfiAlarm.CHANNEL_NOT_WITNESSED -> AlarmKind.ChannelNotWitnessed
    FfiAlarm.CHANNEL_REVOCATION_WITHHELD -> AlarmKind.ChannelRevocationWithheld
    FfiAlarm.CONTACT_KEY_MISMATCH -> AlarmKind.ContactKeyMismatch
    FfiAlarm.CONTACT_KEY_CONFLICT -> AlarmKind.ContactKeyConflict
    FfiAlarm.KT_MAP_SPLIT_VIEW -> AlarmKind.KtMapSplitView
    FfiAlarm.CONTACT_KEY_WITHHELD -> AlarmKind.ContactKeyWithheld
    FfiAlarm.CONTACT_KEY_CHANGED -> AlarmKind.ContactKeyChanged
    FfiAlarm.DEVICE_CERT_UNKNOWN -> AlarmKind.DeviceCertUnknown
    FfiAlarm.CONTACT_KEY_REVOKED -> AlarmKind.ContactKeyRevoked
    FfiAlarm.PEER_DEVICE_UNLOGGED -> AlarmKind.PeerDeviceUnlogged
    FfiAlarm.UNKNOWN -> AlarmKind.Unknown
}

/** A pin refused by role is a conflict here, not a taken login. */
private inline fun <T> pinned(call: () -> T): T = mapped {
    try {
        call()
    } catch (e: QxpException.Conflict) {
        throw CoreFailure.Conflict
    }
}

/**
 * Work still running when the core closes (log out, account deleted, task
 * swiped away) ends as a cancellation: its result is moot, and an uncaught
 * exception there would crash the app.
 */
internal inline fun <T> mapped(call: () -> T): T = try {
    call()
} catch (e: QxpException) {
    throw failure(e)
} catch (e: IllegalStateException) {
    if (e.message?.endsWith("has already been destroyed") == true) throw kotlinx.coroutines.CancellationException("core closed").apply { initCause(e) }
    throw e
}

fun failure(e: QxpException): CoreFailure = when (e) {
    is QxpException.AuthFailed -> CoreFailure.AuthFailed
    is QxpException.NotFound -> CoreFailure.NotFound
    is QxpException.Conflict -> CoreFailure.LoginTaken
    is QxpException.Invalid -> CoreFailure.Invalid
    is QxpException.Quota -> CoreFailure.Quota
    is QxpException.KeyUnconfirmed -> CoreFailure.KeyUnconfirmed(ContactId(e.contact), e.key)
    is QxpException.Network, is QxpException.Timeout -> CoreFailure.Network
    is QxpException.Busy -> CoreFailure.Busy
    is QxpException.ConfigRefused -> CoreFailure.ConfigRefused(
        when (e.fault) {
            FfiConfigFault.INVALID -> ConfigFault.Invalid
            FfiConfigFault.ROLLBACK -> ConfigFault.Rollback
            FfiConfigFault.KEY_CHANGED -> ConfigFault.KeyChanged
            FfiConfigFault.EXPIRED -> ConfigFault.Expired
            FfiConfigFault.SPLIT_VIEW -> ConfigFault.SplitView
            FfiConfigFault.NOT_LOGGED -> ConfigFault.NotLogged
        },
    )
    is QxpException.Unsupported -> CoreFailure.Unsupported
    is QxpException.StateCorrupted -> CoreFailure.StateCorrupted
    is QxpException.NotProduction -> CoreFailure.NotProduction
    is QxpException.Vault -> CoreFailure.Other("vault: ${e.fault}")
    is QxpException.State -> CoreFailure.Other("state: ${e.reason}")
    is QxpException.Core -> CoreFailure.Other(e.reason)
    is QxpException.Stopped -> CoreFailure.Other("client stopped")
}

private fun torRelay(r: com.getqxchat.core.TorRelay) = TorRelay(
    r.nickname, r.fingerprint, r.country, r.bandwidthKbs.toInt(), r.guard, r.exit, r.badExit, r.fast, r.stable,
)

private fun callLogEntry(e: com.getqxchat.core.CallLogEntry) = CallLogEntry(
    id = CallId(e.id),
    contact = ContactId(e.contactId),
    outgoing = e.direction == com.getqxchat.core.CallDirection.OUTGOING,
    video = e.media.video,
    outcome = when {
        e.missed -> CallOutcome.Missed
        e.answered -> CallOutcome.Talked
        else -> when (e.end) {
            com.getqxchat.core.CallEnd.Declined -> CallOutcome.Declined
            com.getqxchat.core.CallEnd.Cancelled -> CallOutcome.Cancelled
            com.getqxchat.core.CallEnd.NoAnswer -> CallOutcome.NoAnswer
            com.getqxchat.core.CallEnd.AnsweredElsewhere -> CallOutcome.Elsewhere
            else -> CallOutcome.Failed
        }
    },
    startedMs = e.startedMs.toLong(),
    durationMs = e.durationMs.toLong(),
    missed = e.missed,
    expiresMs = e.expiresMs?.toLong(),
)
