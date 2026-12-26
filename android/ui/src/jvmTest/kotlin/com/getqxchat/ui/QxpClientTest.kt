package com.getqxchat.ui

import com.getqxchat.core.ChannelSync
import com.getqxchat.core.ConfigFault
import com.getqxchat.core.DeviceSettings
import com.getqxchat.core.ExpiryTimer
import com.getqxchat.core.NotifyContent
import com.getqxchat.core.OutgoingContent
import com.getqxchat.core.PrivacyProfile
import com.getqxchat.core.Network
import com.getqxchat.core.QxpClient
import com.getqxchat.core.QxpException
import com.getqxchat.core.checkProductionConfig
import com.getqxchat.core.passphraseAcceptable
import com.getqxchat.core.qrDecode
import com.getqxchat.core.qrMatrix
import com.getqxchat.core.runVectors
import com.getqxchat.core.safetyNumber
import com.getqxchat.core.vectorCaseCount

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// Runs on the host JVM against the host build of qxp-ffi, through the same
// generated bindings and JNA as the app.
class QxpClientTest {
    private val signedConfig = File(requireNotNull(System.getProperty("qxp.testConfig")) { "run through Gradle" }).readBytes()

    private suspend fun open(state: ByteArray? = null) = QxpClient.fromSignedConfig(signedConfig, state, Network.Offline)

    @Test
    fun stateExportedAndReopenedKeepsTheIdentity() = runBlocking<Unit> {
        val first = open()
        first.ensureDevice()
        val identity = first.identityPublic()
        val state = first.exportState()
        first.close()

        assertEquals(32, identity.size)
        assertArrayEquals("QXPS".toByteArray(), state.copyOfRange(0, 4))

        val reopened = open(state)
        reopened.ensureDevice()
        assertArrayEquals(identity, reopened.identityPublic())
        reopened.close()
    }

    @Test
    fun clientWithoutDeviceHasNoIdentity() = runBlocking<Unit> {
        open().use { client ->
            try {
                client.identityPublic()
                fail("identity before ensureDevice")
            } catch (e: QxpException.State) {
                assertEquals("no device", e.reason)
            }
        }
    }

    @Test
    fun tamperedConfigurationIsRefused() = runBlocking<Unit> {
        val tampered = signedConfig.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 1).toByte()
        try {
            QxpClient.fromSignedConfig(tampered, null, Network.Offline)
            fail("tampered configuration accepted")
        } catch (e: QxpException.ConfigRefused) {
            assertEquals(ConfigFault.INVALID, e.fault)
        }
    }

    @Test
    fun damagedStateIsRefused() = runBlocking<Unit> {
        try {
            open(ByteArray(64) { 0x5a })
            fail("damaged state accepted")
        } catch (e: QxpException.Invalid) {
            // expected: postcard cannot decode it
        }
    }

    @Test
    fun cancelledCallIsSkippedAndTheClientStaysUsable() = runBlocking<Unit>(Dispatchers.Default) {
        open().use { client ->
            // Device creation keeps the client thread busy (SLH-DSA
            // signature) while the second call waits in the queue.
            val device = async(start = CoroutineStart.UNDISPATCHED) { client.ensureDevice() }
            val state = async(start = CoroutineStart.UNDISPATCHED) { client.exportState() }
            state.cancel()
            try {
                state.await()
                fail("cancelled call returned")
            } catch (e: CancellationException) {
                // expected
            }
            device.await()
            assertEquals(1uL, client.cancelledCalls())
            assertEquals(32, client.identityPublic().size)
        }
    }

    @Test
    fun offlineClientFailsWithANetworkError() = runBlocking<Unit> {
        open().use { client ->
            try {
                client.register("alice", "correct horse battery staple".encodeToByteArray(), "Alice")
                fail("registered offline")
            } catch (e: QxpException.Network) {
                assertEquals("offline", e.reason)
            }
        }
    }

    @Test
    fun releaseBuildsRefuseATestConfiguration() {
        // No production key yet: every configuration is refused.
        try {
            checkProductionConfig(signedConfig, ByteArray(0))
            fail("test configuration accepted without a production key")
        } catch (_: QxpException.NotProduction) {
            // expected
        }
        try {
            checkProductionConfig(signedConfig, ByteArray(32) { 7 })
            fail("test configuration accepted under another key")
        } catch (_: QxpException.NotProduction) {
            // expected
        }
    }

    @Test
    fun passphraseFloorMatchesTheCore() {
        assertTrue(passphraseAcceptable("correct horse battery staple".encodeToByteArray()))
        assertFalse(passphraseAcceptable("abcdefghijkl".encodeToByteArray()))
        assertFalse(passphraseAcceptable(byteArrayOf(0xff.toByte(), 0xfe.toByte())))
    }

    @Test
    fun safetyNumberMatchesTheCrossTargetFixture() {
        // Inputs and output of `identity.safety_number` in
        // crates/qxp-vectors/data/fixture.json of lqxp.
        val ik = "102f4e6d8cabcae90827466584a3c2e15484732022face0386ded9ddd7ed328b".chunked(2)
            .map { it.toInt(16).toByte() }.toByteArray()
        val peer = ByteArray(32) { (it * 31 + 21).toByte() }
        val expected = "754950536327953300067406916394989522617939627697735056212004"
        assertEquals(expected, safetyNumber(ik, peer))
        assertEquals(expected, safetyNumber(peer, ik))
    }

    @Test
    fun knownAnswerVectorsPass() {
        val suites = runVectors()
        assertEquals(9, suites.size)
        for (s in suites) assertTrue("${s.name}: ${s.failures.firstOrNull()}", s.failures.isEmpty())
        // 8 NIST ACVP files and the cross-target fixture: every case ran and passed.
        assertEquals(vectorCaseCount().toLong(), suites.sumOf { it.passed.toLong() })
        assertFalse(suites.any { it.passed == 0uL })
    }

    @Test
    fun settingsGoThroughTheCoreAndStayInTheState() = runBlocking<Unit> {
        open().use { client ->
            val standard = client.settings()
            assertEquals(PrivacyProfile.STANDARD, standard.profile)
            assertTrue(standard.typing)
            val maximum = client.applyPrivacyProfile(PrivacyProfile.MAXIMUM)
            assertFalse(maximum.typing)
            assertEquals(NotifyContent.OFF, maximum.notify)
            assertEquals(ExpiryTimer.DAY1, maximum.defaultTimer)
            val changed = maximum.copy(readReceipts = true)
            client.setSettings(changed)
            assertEquals(changed, client.settings())
            client.setDeviceSettings(DeviceSettings(notificationsEnabled = true, mediaCacheMb = 128u, doNotDisturbUntilMs = null))
            try {
                client.setDeviceSettings(DeviceSettings(notificationsEnabled = true, mediaCacheMb = 127u, doNotDisturbUntilMs = null))
                fail("a media cache below 128 MiB accepted")
            } catch (_: QxpException.Invalid) {
            }
            open(client.exportState()).use { reopened ->
                assertEquals(changed, reopened.settings())
                assertEquals(DeviceSettings(notificationsEnabled = true, mediaCacheMb = 128u, doNotDisturbUntilMs = null), reopened.deviceSettings())
            }
        }
    }

    @Test
    fun accountFactsOfAClientWithoutAccount() = runBlocking<Unit> {
        open().use { client ->
            assertEquals(null, client.loginName())
            assertEquals(1uL, client.configSeq())
            client.ensureDevice()
            val fingerprint = client.fingerprint()
            assertTrue(fingerprint, Regex("[0-9]{30}").matches(fingerprint))
        }
    }

    @Test
    fun messageCallsRefuseWhatTheCoreRefuses() = runBlocking<Unit> {
        // Well-formed ids (16 bytes) of a conversation and a message this client does not have.
        val conversation = "AAAAAAAAAAAAAAAAAAAAAA"
        val message = "AQEBAQEBAQEBAQEBAQEBAQ"
        open().use { client ->
            try {
                client.toggleReaction(conversation, message, "not an emoji")
                fail("an emoji outside the list accepted")
            } catch (_: QxpException.Invalid) {
            }
            try {
                client.toggleReaction(conversation, message, "👍")
                fail("a reaction on an unknown message accepted")
            } catch (_: QxpException.NotFound) {
            }
            try {
                client.send(conversation, OutgoingContent.Text("hi", "not an id", emptyList(), false))
                fail("a malformed reply target accepted")
            } catch (_: QxpException.Invalid) {
            }
            try {
                client.messagePage(conversation, null, 20u)
                fail("a page of an unknown conversation")
            } catch (_: QxpException.NotFound) {
            }
            try {
                client.editHistory(conversation, message)
                fail("the history of an unknown message")
            } catch (_: QxpException.NotFound) {
            }
        }
    }

    @Test
    fun qrCodesAreEncodedAndDecoded() {
        // Five bytes fit a version 1 code at level M: 21 x 21 modules,
        // the first row starting with a finder pattern (seven dark modules).
        val m = qrMatrix("hello")
        assertEquals(21u, m.size)
        assertEquals(21 * 21, m.dark.size)
        assertTrue(m.dark.take(7).all { it })
        assertFalse(m.dark[7])
        try {
            qrDecode("hello")
            fail("a foreign code decoded")
        } catch (_: QxpException.Invalid) {
        }
    }

    @Test
    fun aConfigurationWithoutChannelHasNone() = runBlocking<Unit> {
        open().use { client ->
            try {
                client.channelStatus()
                fail("a channel without configuration")
            } catch (_: QxpException.NotFound) {
            }
            assertEquals(ChannelSync.RECONNECT, client.syncChannel(10uL))
            client.closeChannel()
        }
    }
}
