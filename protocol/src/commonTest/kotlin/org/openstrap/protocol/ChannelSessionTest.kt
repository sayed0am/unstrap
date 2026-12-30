package org.openstrap.protocol

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.openstrap.protocol.auth.AuthException
import org.openstrap.protocol.services.BatteryInfo
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.transport.ChunkFlags
import org.openstrap.straps.pretendhelio.SimulatedStrap
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChannelSessionTest {
    private val key = "3c4a6f0e9b1d22e7a8c5f01b6d9e4a77".hexToBytes()

    @Test
    fun fullHandshakeThenEncryptedRequest() = runTest {
        val strap = SimulatedStrap(key)
        val session = ChannelSession(strap)
        session.start(backgroundScope)
        session.handshake(key)
        assertTrue(session.isAuthenticated)
        // Auth info `00` goes first, as Zepp sends it on every connect.
        assertTrue(strap.authInfoAsked)
        assertTrue(session.services.requiresEncryption(Endpoints.BATTERY))

        val reply = session.request(Endpoints.BATTERY, BatteryInfo.GET) { it[0].toInt() == 4 }
        assertEquals(77, BatteryInfo.parseChannel(reply)!!.level)
        // The phone acknowledged the device's multi-chunk replies.
        assertTrue(strap.phoneAcks.isNotEmpty())
    }

    @Test
    fun encryptedMessagesAskForAndGetAnAck() = runTest {
        val strap = SimulatedStrap(key)
        val logs = mutableListOf<String>()
        val session = ChannelSession(strap, log = { logs += it })
        session.start(backgroundScope)
        session.handshake(key)

        // Encrypted, and sent without asking for a reply: Zepp still sets ACK_REQ on it (sk7.java:97).
        session.send(Endpoints.BATTERY, BatteryInfo.GET, wantReply = false)
        val (_, _, flags) = withTimeout(5_000) { strap.received.first { it.first == Endpoints.BATTERY } }
        assertTrue(flags and ChunkFlags.NEEDS_ACK != 0)
        assertEquals(1, strap.encryptedAcks)
        assertTrue(logs.none { it.startsWith("no ACK") }, "$logs")
    }

    @Test
    fun encryptedMessageReportedLostIsSentAgain() = runTest {
        val strap = SimulatedStrap(key)
        val session = ChannelSession(strap)
        session.start(backgroundScope)
        session.handshake(key)

        strap.loseNextEncrypted = true
        session.send(Endpoints.BATTERY, BatteryInfo.GET)
        assertEquals(2, strap.received.replayCache.count { it.first == Endpoints.BATTERY })
    }

    @Test
    fun answersPingWithPongWithoutAckRequest() = runTest {
        val strap = SimulatedStrap(key)
        val session = ChannelSession(strap)
        session.start(backgroundScope)
        session.handshake(key)

        strap.ping()
        val (_, payload, flags) = withTimeout(5_000) { strap.received.first { it.first == Endpoints.CONNECT } }
        assertContentEquals(byteArrayOf(0x04), payload)
        // FIRST | LAST, and no ACK_REQ: the strap doesn't acknowledge pongs.
        assertEquals(ChunkFlags.FIRST or ChunkFlags.LAST, flags)
        assertEquals(1, session.pings)
    }

    @Test
    fun wrongKeyFailsWithStatus() = runTest {
        val strap = SimulatedStrap(key)
        val session = ChannelSession(strap)
        session.start(backgroundScope)
        val e = runCatching { session.handshake("00000000000000000000000000000000".hexToBytes()) }.exceptionOrNull()
        assertTrue(e is AuthException && e.status == 0x26, "got $e")
    }
}
