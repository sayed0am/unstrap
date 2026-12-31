package org.openstrap.core.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The database opens and keeps rows with the SQLite an iPhone gets, which Android's tests don't use. */
class OpenStrapDatabaseTest {
    private val db = Room.inMemoryDatabaseBuilder<OpenStrapDatabase>().setDriver(BundledSQLiteDriver()).build()
    private val dao = db.healthDao()

    @AfterTest fun close() = db.close()

    @Test fun daysAreKeptAsDates() = runTest {
        val day = LocalDate(2026, 11, 3)
        dao.insertRestingHr(listOf(RestingHeartRate(day, 55), RestingHeartRate(LocalDate(2026, 11, 5), 57)))
        assertEquals(listOf(RestingHeartRate(day, 55)), dao.restingHrOnce(day, LocalDate(2026, 11, 4)))
    }

    @Test fun nightsAndTheirStagesComeBack() = runTest {
        dao.insertSleepSessions(listOf(SleepSession(2000, 30_800)))
        dao.insertSleepStages(listOf(SleepStage(2000, 9200, 2000, 2)))
        assertEquals(listOf(SleepSession(2000, 30_800)), dao.sleepSessionsOnce(0, 40_000))
        assertEquals(listOf(SleepStage(2000, 9200, 2000, 2)), dao.sleepStagesOfSessionsEndingOnce(0, 40_000))
        assertEquals(setOf(8L), dao.hoursWithData(0, 100_000).first().toSet())
    }

    @Test fun savingTwiceReplacesTheRow() = runTest {
        dao.insertHeartRate(listOf(HeartRateSample(1000, 61, 0)))
        dao.insertHeartRate(listOf(HeartRateSample(1000, 64, 0)))
        assertEquals(listOf(HeartRateSample(1000, 64, 0)), dao.heartRateOnce(0, 5000))
    }

    @Test fun textAndDecimalsComeBack() = runTest {
        val entry = WeighIn("a", 1000, 78.4f)
        dao.upsertWeighIns(listOf(entry))
        assertEquals(listOf(entry), dao.weighInsOnce())
    }
}
