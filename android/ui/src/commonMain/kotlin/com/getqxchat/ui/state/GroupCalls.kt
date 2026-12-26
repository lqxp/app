package com.getqxchat.ui.state

import com.getqxchat.ui.core.CallPeer

/**
 * Quality a shared screen is asked at, the web client's presets:
 * height cap (null: the source's own) and frame rate.
 */
enum class ScreenPreset(val height: Int?, val fps: Int) {
    P720(720, 30),
    P1080(1080, 30),
    P1080x60(1080, 60),
    Native(null, 30),
}

/** Text keeps the resolution on a short link, motion the frame rate. */
enum class ScreenHint { Text, Motion }

/**
 * Why our screen is not shared: the relay had no room for it, the user or
 * the system refused the capture, the capture failed, or the system ended
 * it (the user stopped it from the system's own control).
 */
enum class ShareProblem { Refused, Denied, Failed, Lost }

/**
 * The members of a group call from the core's peers, in the order of their
 * numbers so a tile keeps its place. A member plays only once its call keys
 * are bound to its MLS leaf and never after a refusal ([refused]: the
 * peers whose announcement did not verify): it then shows no sound, no
 * camera and no screen whatever its flags say.
 */
fun membersOf(peers: List<CallPeer>, refused: Set<Int>): List<CallMember> {
    return peers.sortedBy { it.peer }.map { p ->
        val plays = p.verified && p.peer !in refused
        CallMember(
            name = p.name.orEmpty(),
            verified = plays,
            keyChanged = p.peer in refused,
            micOn = plays && p.microphone,
            cameraOn = plays && p.camera,
            peer = p.peer,
            sharing = plays && p.screen,
            leaf = p.leaf,
        )
    }
}

/** The member whose screen the stage shows large: a shared screen goes first. */
val CallState.presenter: CallMember? get() = others.firstOrNull { it.sharing }

/** The other side of a one-to-one call plays: its keys were not refused. */
val CallState.peerPlays: Boolean get() = !peerRefused
