package org.openstrap.protocol.sync

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.services.ReadinessCodec
import org.openstrap.protocol.services.StrapReadiness
import org.openstrap.protocol.u32
import org.openstrap.straps.pretendhelio.SimulatedStrap
import org.openstrap.straps.testing.MemoryKeeper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ZeppChannelJobsTest {
    private val key = "3c4a6f0e9b1d22e7a8c5f01b6d9e4a77".hexToBytes()
    private val monday = 1_794_182_400L
    private val now = monday + 3 * 86_400
    private val keeper = MemoryKeeper()

    /** A 44-byte score record of version 4.3. */
    private fun record(day: Long, score: Int): ByteArray =
        ByteWriter().u32(day).u32(day + 8 * 3600).u8(0).u8(4).u8(50).u8(55).u8(0).u8(4).u8(3).u8(score).toByteArray() + ByteArray(28) { -1 }

    @Test
    fun scoresAreHandedOverAndTheNextRequestStartsAfterTheNewest() = runTest {
        val asked = mutableListOf<Long>()
        val strap = SimulatedStrap(key, moreServices = "4900 00")
        strap.answer = { endpoint, payload ->
            assertEquals(Endpoints.READINESS, endpoint)
            asked += payload.u32(1)
            byteArrayOf((ReadinessCodec.SCORE + 1).toByte(), 0, 2) + record(monday, 74) + record(monday + 86_400, 81)
        }
        val session = ChannelSession(strap)
        session.start(backgroundScope)
        session.handshake(key)
        val jobs = ZeppChannelJobs(session, keeper, TimeZone.UTC, ZeppChannelJobs.ModuleVersions(), { now }, {})
        repeat(2) { assertTrue(jobs.readiness(ReadinessCodec.SCORE)) }
        assertEquals(listOf(74, 81), keeper.records.take(2).map { (it as StrapReadiness).score })
        assertEquals(monday + 86_401, keeper.places["gdsp_readiness_08"])
        assertEquals(listOf(ZeppCursors.default(now, TimeZone.UTC), monday + 86_401), asked)
    }
}
