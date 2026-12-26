package com.getqxchat.ui.state

import com.getqxchat.ui.core.CallHostInfo
import com.getqxchat.ui.core.CallId
import com.getqxchat.ui.core.ContactId
import com.getqxchat.ui.core.SelfCorner
import com.getqxchat.ui.core.Verification

enum class CallKind { Voice, Video }

/**
 * Where a one-to-one call stands. The layout follows the videoconference
 * pattern: pre-join check, tile stage, floating control bar.
 */
enum class CallStage { PreJoin, Outgoing, Incoming, Waiting, Active, Ended }

/**
 * A call as the core reports it: placing, ringing, accepting and hanging up
 * go through the core's Studio connection, and the peer's microphone and
 * camera come from its events. [id] is null before the core
 * placed the call. Native capture (APPS-STACK K8) is not there yet: no
 * audio or video leaves the device.
 */
data class CallState(
    val contact: ContactId,
    val name: String,
    val kind: CallKind,
    val stage: CallStage,
    val transport: CallTransport = CallTransport.Direct,
    val micOn: Boolean = true,
    val cameraOn: Boolean = kind == CallKind.Video,
    val elapsedSec: Int = 0,
    /** The call was not placed or answered: the system refuses the microphone. */
    val micRefused: Boolean = false,
    val peerMuted: Boolean = false,
    val weakConnection: Boolean = false,
    /** Post-quantum keys agreed for the media (shown once the call runs). */
    val postQuantum: Boolean = true,
    /** The conversation shows with the call in a bar on top (the web "docked" view). */
    val docked: Boolean = false,
    /** This device shares its screen in place of the camera. */
    val sharing: Boolean = false,
    /** The share sheet is open: quality and what to optimise for, then Start. */
    val shareSheet: Boolean = false,
    /** Waiting for the system's consent and the relay's answer. */
    val shareAsking: Boolean = false,
    val shareProblem: ShareProblem? = null,
    val screenPreset: ScreenPreset = ScreenPreset.P1080,
    val screenHint: ScreenHint = ScreenHint.Text,
    /** A call of a group conversation, rung to every member. */
    val groupCall: Boolean = false,
    /** Our role in that group; a role holder may open a waiting room. */
    val ownRole: com.getqxchat.ui.core.GroupRole? = null,
    /** The group call starts with a waiting room (hosts only). */
    val waitingRoom: Boolean = false,
    /** The others in a group call, from the core's peers ([membersOf]); empty for a one-to-one call. */
    val others: List<CallMember> = emptyList(),
    /** The group's members, to name the waiting list and map a tile to its member. */
    val members: List<com.getqxchat.ui.core.GroupMember> = emptyList(),
    /** Members whose call keys were refused: nothing of theirs plays, for the rest of the call. */
    val refusedPeers: Set<Int> = emptySet(),
    val layout: CallLayout = CallLayout.Gallery,
    val panel: CallPanel? = null,
    /** Collapsed to a small floating card (picture in picture). */
    val minimized: Boolean = false,
    /** This device's own tile, which the user may hide (it tires to watch oneself). */
    val selfViewHidden: Boolean = false,
    /** Its corner on a one-to-one stage; both are kept by the core for this device. */
    val selfCorner: SelfCorner = SelfCorner.BottomEnd,
    /** The user verified this contact (safety words or QR). */
    val contactVerified: Boolean = false,
    /** The contact's key changed, maybe during the call, and the user has not verified it again. */
    val contactKeyChanged: Boolean = false,
    /** [contactKeyChanged] because the numbers did not match. */
    val contactCheckFailed: Boolean = false,
    /** The contact's call keys are bound to its MLS leaf (the core's `Verified` peer change). */
    val peerAnnounced: Boolean = false,
    /** Its call keys did not verify: its media must not play. */
    val peerRefused: Boolean = false,
    val id: CallId? = null,
    /** Tor can carry the call only while the Tor switch is on; with it off Arti never runs. */
    val torAvailable: Boolean = true,
    /** Group-call admission and host rights; null for one-to-one or before first read. */
    val host: CallHostInfo? = null,
) {
    val group: Boolean get() = groupCall || others.isNotEmpty()

    /** What the header of a one-to-one call says (three states). */
    val peerTrust: Verification
        get() = when {
            contactCheckFailed -> Verification.CheckFailed
            peerRefused || contactKeyChanged -> Verification.KeyChanged
            contactVerified && peerAnnounced -> Verification.Verified
            else -> Verification.Automatic
        }

    /** The server sees this device's address only on the direct path. */
    val serverSeesAddress: Boolean get() = transport == CallTransport.Direct

    /** What is known of the contact now: its key may change while the call runs. */
    fun following(contacts: List<com.getqxchat.ui.core.Contact>): CallState =
        contacts.firstOrNull { it.id == contact }?.let { copy(contactVerified = it.verified, contactKeyChanged = it.keyChanged, contactCheckFailed = it.checkFailed) } ?: this

    fun toggleMic(): CallState = copy(micOn = !micOn)

    fun toggleCamera(): CallState = copy(cameraOn = !cameraOn)

    fun toggleSharing(): CallState = copy(sharing = !sharing)

    /** The transport is chosen before the call, never switched during it. */
    fun withTransport(t: CallTransport): CallState =
        if ((stage == CallStage.PreJoin || stage == CallStage.Incoming) && (t == CallTransport.Direct || torAvailable)) copy(transport = t) else this

    fun hangUp(): CallState = copy(stage = CallStage.Ended, micOn = false, cameraOn = false, sharing = false, shareSheet = false, shareAsking = false)
}

/** The corner nearest to a point of a [width] x [height] stage, x from the left. */
fun nearestCorner(x: Float, y: Float, width: Float, height: Float, rtl: Boolean): SelfCorner {
    val start = (x < width / 2) != rtl
    return if (y < height / 2) {
        if (start) SelfCorner.TopStart else SelfCorner.TopEnd
    } else if (start) SelfCorner.BottomStart else SelfCorner.BottomEnd
}

/** "m:ss" under an hour, "h:mm:ss" above. */
fun callDuration(sec: Int): String {
    val h = sec / 3600
    val m = sec % 3600 / 60
    val s = (sec % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
}

enum class CallLayout { Gallery, Speaker }

enum class CallPanel { People, Chat }

/** One person in a group call, as the stage and the people panel show them. */
data class CallMember(
    val name: String,
    val verified: Boolean,
    val keyChanged: Boolean = false,
    val micOn: Boolean = true,
    val cameraOn: Boolean = true,
    val speaking: Boolean = false,
    val weakConnection: Boolean = false,
    /** Its number in the call; null for this device's own tile. */
    val peer: Int? = null,
    /** Its verified MLS leaf in the group, used to map host controls to a member. */
    val leaf: Int? = null,
    /** It shares its screen (never for a member whose keys were refused). */
    val sharing: Boolean = false,
)

/** The call shows as a bar over the conversation. */
val CallState.inDock: Boolean get() = docked && (stage == CallStage.Active || stage == CallStage.Outgoing)

/** The call shows as a small window over the app. */
val CallState.inPip: Boolean get() = minimized && stage == CallStage.Active
