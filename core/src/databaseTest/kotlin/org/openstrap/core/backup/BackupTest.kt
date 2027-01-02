package org.openstrap.core.backup

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import okio.Buffer
import org.openstrap.core.db.AppWorkout
import org.openstrap.core.db.AppWorkoutHeartRate
import org.openstrap.core.db.DeletedWorkout
import org.openstrap.core.db.DismissedWorkout
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.db.RecoveryHeartRateRow
import org.openstrap.core.db.RestingHeartRate
import org.openstrap.core.db.SleepSession
import org.openstrap.core.db.SleepStage
import org.openstrap.core.db.WeighIn
import org.openstrap.core.db.Workout
import org.openstrap.core.db.WorkoutHeartRate

/** A whole backup with the SQLite and the zip an iPhone gets. Every rule of a restore is tested in :app, on Android's. */
class BackupTest {
    private fun db() = Room.inMemoryDatabaseBuilder<OpenStrapDatabase>().setDriver(BundledSQLiteDriver()).build()
    private val old = db()
    private val new = db()

    @AfterTest fun close() {
        old.close()
        new.close()
    }

    private suspend fun backup(): Buffer = Buffer().also { CsvExporter(old.healthDao(), "1.0").exportZip(it, settings = "{}") }
    private suspend fun restore(zip: Buffer, batch: Int = CSV_PAGE) = CsvImporter(new, batch).importZip(zip.copy())

    private suspend fun rows(db: OpenStrapDatabase): List<String> =
        CSV_TABLES.map { t -> "${t.file} ${lines(t, db)}" }

    private suspend fun <T> lines(t: CsvTable<T>, db: OpenStrapDatabase) = t.read(db.healthDao(), 0, Long.MAX_VALUE / 2).map(t.row)

    private suspend fun fill() = old.healthDao().run {
        insertHeartRate((0 until 500).map { HeartRateSample(T + it * 60, 60 + it % 40) })
        insertSleepSessions(listOf(SleepSession(T, T + 28_800, day = T, score = 80)))
        insertSleepStages(listOf(SleepStage(T, T + 7200, T, SleepStage.DEEP)))
        insertRestingHr(listOf(RestingHeartRate(LocalDate(2026, 11, 3), 55)))
        insertWorkouts(listOf(strapWorkout(T + 90_000)))
        insertWorkoutHeartRate((0L until 30).map { WorkoutHeartRate(T + 90_000, T + 90_000 + it, 140) })
        insertRecoveryHeartRate(listOf(RecoveryHeartRateRow(T + 90_000, byteArrayOf(1, -85))))
        upsertWeighIns(listOf(WeighIn("a, \"b\"\né", T, 61.4f)))
    }

    private fun strapWorkout(start: Long) = Workout(start, start + 1800, 1, 1800, 300, 140, 165, 98, 3.4f, 1.6f, 120, 48, null, subtype = 1)

    @Test fun everythingComesBackAndASecondRestoreAddsNothing() = runTest {
        fill()
        val zip = backup()
        val first = restore(zip, batch = 100)
        assertEquals(536, first.total)
        assertEquals(0, first.skipped)
        assertEquals("{}", first.settings)
        assertEquals(rows(old), rows(new))
        val second = restore(zip)
        assertEquals(0, second.total)
        assertEquals(536, second.present)
        assertEquals(rows(old), rows(new))
    }

    @Test fun aWorkoutDeletedOnThisPhoneStaysDeletedWithItsHeartRate() = runTest {
        fill()
        new.healthDao().insertDeletedWorkouts(listOf(DeletedWorkout(T + 90_000, null, T + 95_000)))
        val result = restore(backup())
        assertEquals(0, result.rows["workout.csv"])
        assertEquals(0, result.rows["workout_hr.csv"])
        assertEquals(0, result.rows["recovery_hr.csv"])
        assertEquals(0, new.healthDao().workoutHeartRateOnce(T + 90_000).size)
    }

    @Test fun aWorkoutDiscardedOnThisPhoneStaysGoneAndOneTheStrapSentAgainGoes() = runTest {
        old.healthDao().insertAppWorkouts(listOf(AppWorkout(T, T + 600, 1)))
        old.healthDao().insertAppWorkoutHeartRate(listOf(AppWorkoutHeartRate(T, T + 1, 120)))
        old.healthDao().insertDeletedWorkouts(listOf(DeletedWorkout(T + 90_000, null, T + 95_000)))
        new.healthDao().insertDismissedWorkouts(listOf(DismissedWorkout(T - 60, T + 700)))
        new.healthDao().insertWorkouts(listOf(strapWorkout(T + 90_000)))
        new.healthDao().insertWorkoutHeartRate(listOf(WorkoutHeartRate(T + 90_000, T + 90_001, 140)))
        val result = restore(backup())
        assertEquals(0, result.rows["app_workout.csv"])
        assertEquals(0, result.rows["app_workout_hr.csv"])
        assertEquals(null, new.healthDao().workoutOnce(T + 90_000))
        assertEquals(0, new.healthDao().workoutHeartRateOnce(T + 90_000).size)
    }

    @Test fun aZipThatFailsPartWayChangesNothing() = runTest {
        fill()
        val was = rows(new)
        val zip = backup().readByteArray()
        assertFails { restore(Buffer().write(zip, 0, zip.size / 2), batch = 10) }
        assertFails { restore(Buffer().writeUtf8("not a zip")) }
        assertEquals(was, rows(new))
    }

    private companion object {
        /** 2026-10-17T00:00Z. */
        const val T = 1_792_195_200L
    }
}
