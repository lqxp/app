package com.getqxchat.desktop

import com.getqxchat.core.Network
import com.getqxchat.core.QxpClient
import com.getqxchat.core.safetyNumber
import kotlin.time.measureTimedValue

/** Key generation blocks the client thread: call it off the UI thread. */
suspend fun runCoreChecks(signedConfig: ByteArray): CoreReport {
    val opened = measureTimedValue { QxpClient.fromSignedConfig(signedConfig, null, Network.Offline) }
    val client = opened.value
    val device = measureTimedValue { client.ensureDevice() }
    val identity = client.identityPublic()
    val state = client.exportState()
    client.close()

    val reopened = QxpClient.fromSignedConfig(signedConfig, state, Network.Offline)
    val sameIdentity = reopened.identityPublic().contentEquals(identity)
    reopened.close()

    val peer = ByteArray(identity.size) { it.toByte() }
    return CoreReport(
        identityPrefix = identity.take(8).joinToString("") { "%02x".format(it) },
        identityBytes = identity.size,
        openMillis = opened.duration.inWholeMilliseconds,
        deviceMillis = device.duration.inWholeMilliseconds,
        stateBytes = state.size,
        reopened = sameIdentity,
        safetyNumber = safetyNumber(identity, peer),
    )
}
