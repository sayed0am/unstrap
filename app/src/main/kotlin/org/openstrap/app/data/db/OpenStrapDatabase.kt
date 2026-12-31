package org.openstrap.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import org.openstrap.core.db.ActivityExtendedMinute
import org.openstrap.core.db.ActivityMinute
import org.openstrap.core.db.AppWorkout
import org.openstrap.core.db.AppWorkoutHeartRate
import org.openstrap.core.db.AppWorkoutRound
import org.openstrap.core.db.AppWorkoutRoutePoint
import org.openstrap.core.db.AppWorkoutSet
import org.openstrap.core.db.BadgeRow
import org.openstrap.core.db.BreathRate
import org.openstrap.core.db.CheckInRow
import org.openstrap.core.db.DailyCaloriesRow
import org.openstrap.core.db.DailyMaxHr
import org.openstrap.core.db.DayTagRow
import org.openstrap.core.db.DeletedWorkout
import org.openstrap.core.db.DismissedWorkout
import org.openstrap.core.db.ExerciseRow
import org.openstrap.core.db.HabitAgeWeekRow
import org.openstrap.core.db.HealthAlertRow
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.db.HrvSample
import org.openstrap.core.db.HrvSdnnSample
import org.openstrap.core.db.NightMetricsRow
import org.openstrap.core.db.OsaEventRow
import org.openstrap.core.db.OsaResultRow
import org.openstrap.core.db.PaiSample
import org.openstrap.core.db.PersonalBest
import org.openstrap.core.db.RawRecord
import org.openstrap.core.db.RecoveryHeartRateRow
import org.openstrap.core.db.RestingHeartRate
import org.openstrap.core.db.SavedWorkout
import org.openstrap.core.db.SkinTemperature
import org.openstrap.core.db.SleepEdit
import org.openstrap.core.db.SleepSession
import org.openstrap.core.db.SleepSpo2Sample
import org.openstrap.core.db.SleepStage
import org.openstrap.core.db.Spo2Sample
import org.openstrap.core.db.SportEffectRow
import org.openstrap.core.db.StrapReadinessRow
import org.openstrap.core.db.StressSample
import org.openstrap.core.db.WearEventRow
import org.openstrap.core.db.WeekResult
import org.openstrap.core.db.WeighIn
import org.openstrap.core.db.Workout
import org.openstrap.core.db.WorkoutHeartRate
import java.time.ZoneId

@Database(
    entities = [
        HeartRateSample::class,
        ActivityMinute::class,
        SleepSession::class,
        SleepStage::class,
        Spo2Sample::class,
        StressSample::class,
        HrvSample::class,
        RestingHeartRate::class,
        SkinTemperature::class,
        BreathRate::class,
        PaiSample::class,
        HrvSdnnSample::class,
        Workout::class,
        WorkoutHeartRate::class,
        SportEffectRow::class,
        StrapReadinessRow::class,
        SleepSpo2Sample::class,
        OsaEventRow::class,
        OsaResultRow::class,
        DailyMaxHr::class,
        RecoveryHeartRateRow::class,
        ActivityExtendedMinute::class,
        RawRecord::class,
        HealthAlertRow::class,
        CheckInRow::class,
        DayTagRow::class,
        NightMetricsRow::class,
        AppWorkout::class,
        AppWorkoutHeartRate::class,
        DismissedWorkout::class,
        AppWorkoutRoutePoint::class,
        AppWorkoutSet::class,
        WearEventRow::class,
        HabitAgeWeekRow::class,
        DeletedWorkout::class,
        DailyCaloriesRow::class,
        SleepEdit::class,
        AppWorkoutRound::class,
        SavedWorkout::class,
        ExerciseRow::class,
        PersonalBest::class,
        BadgeRow::class,
        WeekResult::class,
        WeighIn::class,
    ],
    version = OpenStrapDatabase.VERSION,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14), AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16), AutoMigration(from = 16, to = 17), AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19), AutoMigration(from = 19, to = 20),
        AutoMigration(from = 20, to = 21), AutoMigration(from = 21, to = 22), AutoMigration(from = 22, to = 23),
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25, spec = SleepEditMigration::class),
        AutoMigration(from = 28, to = 29), AutoMigration(from = 29, to = 30),
        AutoMigration(from = 32, to = 33), AutoMigration(from = 33, to = 34),
    ],
)
@TypeConverters(DayKeyConverter::class)
abstract class OpenStrapDatabase : RoomDatabase() {
    abstract fun healthDao(): HealthDao

    companion object {
        const val VERSION = 34

        /**
         * Migrations Room can't make itself, after the automatic ones above. [zone] is asked for when the day keys are
         * converted ([DayKeyMigration]), so it is the phone's zone when the database first opens after the upgrade.
         */
        fun migrations(zone: () -> ZoneId = ZoneId::systemDefault): Array<Migration> =
            arrayOf(WorkoutsMigration, IndicesMigration, DayKeyMigration(zone), MinuteSleepMigration, OrphanSleepEditMigration)

        /** [migrations] in the phone's zone. */
        val MIGRATIONS = migrations()

        fun create(context: Context): OpenStrapDatabase =
            Room.databaseBuilder(context, OpenStrapDatabase::class.java, "openstrap.db").addMigrations(*MIGRATIONS).build()
    }
}
