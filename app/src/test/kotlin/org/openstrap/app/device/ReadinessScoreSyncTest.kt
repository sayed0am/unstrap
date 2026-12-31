package org.openstrap.app.device

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.toJavaLocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.data.db.OpenStrapDatabase
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.services.ReadinessCodec
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

/** Which readiness scores a sync keeps when Zepp has written its own over the strap's (#120). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReadinessScoreSyncTest {
    private object NoCursors : SyncCursors {
        override suspend fun get(key: String): Long? = null
        override suspend fun set(key: String, epochSeconds: Long) = Unit
    }

    private lateinit var db: OpenStrapDatabase
    private val monday = LocalDate.of(2026, 11, 9)

    @Before fun open() {
        db = inMemoryDb()
    }

    @After fun close() = db.close()

    private fun midnight(day: LocalDate) = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()

    /** A 44-byte score record of version 4.[sub]. */
    private fun record(day: LocalDate, sub: Int, score: Int): ByteArray {
        val at = midnight(day)
        return ByteWriter().u32(at).u32(at + 8 * 3600).u8(0).u8(4).u8(50).u8(55).u8(0).u8(4).u8(sub).u8(score).toByteArray() +
            ByteArray(28) { -1 }
    }

    private fun keeper() = RoomHistoryKeeper(db.healthDao(), NoCursors, HistoryStore(db.healthDao(), ZoneOffset.UTC) {}, {}) {}

    /** One sync's scores, as the strap's reply holds them. */
    private suspend fun RoomHistoryKeeper.sync(vararg records: ByteArray) {
        val head = byteArrayOf((ReadinessCodec.SCORE + 1).toByte(), 0, records.size.toByte())
        store(checkNotNull(ReadinessCodec.parseScores(records.fold(head) { all, record -> all + record })))
    }

    private suspend fun saved() =
        db.healthDao().strapReadinessAll().sortedBy { it.day.toJavaLocalDate() }.map { Triple(it.day.toJavaLocalDate(), it.score, it.algorithmVersion) }

    @Test fun `a score Zepp wrote back doesn't replace the strap's own`() = runTest {
        val keeper = keeper()
        keeper.sync(record(monday, 3, 74))
        keeper.sync(record(monday, 4, 80), record(monday.plusDays(1), 4, 81))
        assertEquals(listOf(Triple(monday, 74, "4.3"), Triple(monday.plusDays(1), 81, "4.4")), saved())
    }

    @Test fun `the strap's own score replaces Zepp's and its own earlier one`() = runTest {
        val keeper = keeper()
        keeper.sync(record(monday, 4, 80))
        keeper.sync(record(monday, 3, 74))
        assertEquals(listOf(Triple(monday, 74, "4.3")), saved())
        keeper.sync(record(monday, 3, 76))
        assertEquals(listOf(Triple(monday, 76, "4.3")), saved())
    }

    @Test fun `a newer score of Zepp's replaces its earlier one`() = runTest {
        val keeper = keeper()
        keeper.sync(record(monday, 4, 80))
        keeper.sync(record(monday, 4, 82))
        assertEquals(listOf(Triple(monday, 82, "4.4")), saved())
    }

    @Test fun `several days in one reply are all saved`() = runTest {
        keeper().sync(record(monday, 3, 74), record(monday.plusDays(1), 3, 90), record(monday.plusDays(2), 3, 91))
        assertEquals(listOf(74, 90, 91), saved().map { it.second })
    }
}
