package org.openstrap.protocol.helio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.openstrap.core.strap.LinkException
import org.openstrap.core.strap.StandardBluetooth
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.StrapLink
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.toHex
import org.openstrap.protocol.transport.Reassembler
import org.openstrap.protocol.transport.buildChunks
import org.openstrap.straps.testing.PretendLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Live heart rate when the strap refuses the start or doesn't answer it. */
@OptIn(ExperimentalCoroutinesApi::class)
class HelioLiveHeartRateTest {
    /** Answers the open with [open] and the subscribe with [subscribe], null for no answer, and keeps what it was sent. */
    private class Strap(var open: String?, var subscribe: String?) : StrapLink {
        override val payloadMtu = 244
        override val controlNotifications = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
        override val dataNotifications = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
        val sent = mutableListOf<String>()
        private var session = 0
        private val phone = Reassembler({ true }, { _, data, _ -> data }) { msg ->
            val hex = msg.payload.toHex()
            sent += hex
            when (hex) {
                OPEN -> open?.let { push(msg.endpoint, it) }
                SUBSCRIBE -> subscribe?.let { push(msg.endpoint, it) }
            }
        }

        fun push(endpoint: Int, hex: String) {
            val payload = hex.hexToBytes()
            buildChunks(endpoint, session++ and 0xFF, payload, payload.size, false, payloadMtu, false).forEach(dataNotifications::tryEmit)
        }

        fun reads(push: String) = push(Endpoints.HEART_RATE, push)

        fun starts() = sent.count { it == SUBSCRIBE }

        override suspend fun writeControl(data: ByteArray) {
            phone.accept(data)
        }

        override suspend fun writeData(data: ByteArray) = Unit
    }

    private val log = mutableListOf<String>()
    private val seen = mutableListOf<Int?>()

    /** Streams from [strap], which lists 0x001D and 0x0048, unencrypted. */
    private fun TestScope.stream(strap: Strap): Job {
        val session = ChannelSession(strap)
        session.start(backgroundScope)
        runCurrent()
        strap.push(Endpoints.SERVICES, "05011d0000")
        strap.push(Endpoints.SERVICES, "0501480000")
        runCurrent()
        val live = HelioLiveHeartRate(session, PretendLink(emptyMap())) { log += it }
        return backgroundScope.launch { live.stream { seen += it.bpm } }.also { runCurrent() }
    }

    /** People share the log, so it says that a reading came and never which. */
    @Test
    fun aGoodStartIsSentOnceAndItsFirstReadingLogged() = runTest {
        val strap = Strap(open = "0500", subscribe = "0401")
        stream(strap)
        strap.reads("054f00")
        strap.reads("055000")
        runCurrent()
        assertEquals(listOf<Int?>(79, 80), seen)
        advanceTimeBy(60_000)
        assertEquals(1, strap.sent.count { it == OPEN })
        assertEquals(1, strap.starts())
        assertEquals(listOf("live hr: first reading, 3 bytes"), log.filter { "reading" in it })
    }

    @Test
    fun aRefusedOpenStillSubscribesAndShowsTheReadings() = runTest {
        val strap = Strap(open = "0503", subscribe = "0401")
        stream(strap)
        assertEquals(1, strap.starts())
        strap.reads("054f00")
        runCurrent()
        assertEquals(listOf<Int?>(79), seen)
        assertTrue(log.any { "open refused" in it })
    }

    @Test
    fun anUnansweredOpenStillSubscribes() = runTest {
        val strap = Strap(open = null, subscribe = "0401")
        stream(strap)
        advanceTimeBy(15_001)
        assertEquals(1, strap.starts())
    }

    @Test
    fun aFailedStartIsTriedAgainUntilItWorks() = runTest {
        val strap = Strap(open = "0500", subscribe = null)
        stream(strap)
        // Unanswered for 5 s, then refused after the 2 s wait, then accepted after the 5 s one.
        advanceTimeBy(6_000)
        assertEquals(1, strap.starts())
        strap.subscribe = "0400"
        advanceTimeBy(1_500)
        assertEquals(2, strap.starts())
        strap.subscribe = "0401"
        advanceTimeBy(5_000)
        assertEquals(3, strap.starts())
        strap.reads("054f00")
        runCurrent()
        assertEquals(listOf<Int?>(79), seen)
        advanceTimeBy(60_000)
        assertEquals(3, strap.starts())
    }

    @Test
    fun readingsWithoutAnAnswerEndTheTries() = runTest {
        val strap = Strap(open = "0500", subscribe = null)
        stream(strap)
        strap.reads("054f00")
        advanceTimeBy(60_000)
        assertEquals(1, strap.starts())
    }

    @Test
    fun theTriesEndWithTheStream() = runTest {
        val strap = Strap(open = "0500", subscribe = null)
        val streaming = stream(strap)
        advanceTimeBy(6_000)
        streaming.cancel()
        runCurrent()
        val before = strap.sent.size
        advanceTimeBy(120_000)
        assertEquals(before, strap.sent.size)
    }

    @Test
    fun aStrapThatReadsNothingIsLoggedOnce() = runTest {
        val strap = Strap(open = "0500", subscribe = "0401")
        stream(strap)
        repeat(3) { strap.reads("050000") }
        runCurrent()
        assertEquals(emptyList(), seen)
        assertEquals(1, log.count { "sends no reading" in it })
    }

    /** A strap without 0x0048: the standard characteristic, with the same patience. */
    @Test
    fun theStandardStartAndKeepAliveMayFail() = runTest {
        val link = PretendLink(mapOf(StandardBluetooth.HEART_RATE to null, HelioBluetooth.HEART_RATE_CONTROL to null))
        var fails = true
        link.onWrite = { _, _ -> if (fails) throw LinkException("busy") }
        val session = ChannelSession(Strap(open = null, subscribe = null))
        backgroundScope.launch { HelioLiveHeartRate(session, link) { log += it }.stream { seen += it.bpm } }
        runCurrent()
        assertEquals(1, link.writes.size)
        fails = false
        advanceTimeBy(2_001)
        assertEquals(2, link.writes.size)
        fails = true
        advanceTimeBy(20_001)
        assertEquals(4, link.writes.size)
        link.send(StandardBluetooth.HEART_RATE, "00 48".hexToBytes())
        runCurrent()
        assertEquals(listOf<Int?>(72), seen)
    }

    private companion object {
        const val OPEN = "0401"
        const val SUBSCRIBE = "0301"
    }
}
