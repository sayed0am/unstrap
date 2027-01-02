package org.openstrap.core.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.BufferedSource
import org.openstrap.core.catching
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.phone.DatabaseCopies
import org.openstrap.core.phone.Restored
import org.openstrap.core.repositories.BackupRepository
import org.openstrap.core.scores.DailyCaloriesHistory
import org.openstrap.core.scores.WeightLog
import org.openstrap.core.scores.WorkoutHeartRateCheck
import org.openstrap.core.scores.phoneIo
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.SettingsStore

/**
 * [BackupRepository] as zips of CSV files ([CsvExporter], [CsvImporter]) with the settings beside them
 * ([SettingsBackup]).
 */
class CsvBackups(
    private val database: OpenStrapDatabase,
    private val settings: SettingsStore,
    /** The weight log a restore writes to: the profile's weight follows it, and an older backup's weight starts it. */
    private val weightLog: WeightLog,
    private val phone: Phone,
    /** Where the zip is written and read: reading and writing files block. */
    private val io: CoroutineDispatcher = phoneIo,
) : BackupRepository {

    /** What a backup needs from the phone it runs on. */
    class Phone(
        /** The version of the app, which the zip names. */
        val app: String,
        val copies: DatabaseCopies,
        /** Sets the timer of automatic backup, which is on here, to how often a restore says. */
        val schedule: (BackupEvery) -> Unit,
        /** Takes what went wrong without stopping the backup or restore. */
        val warn: (String) -> Unit,
    )

    /**
     * The zip, read from a copy of the database made as it starts ([DatabaseCopies]), so a sync running meanwhile can't
     * change some tables in it and not others. Without room for the copy it reads the database as it goes.
     */
    override suspend fun write(to: BufferedSink) {
        val json = SettingsBackup.toJson(settings.backupValues(SettingsBackup::carries))
        // The same lock as the automatic backup and restore (the automatic one calls this while holding it).
        DataJobs.exclusive { withContext(io) {
            val copy = catching { phone.copies.take() }
                .onFailure { phone.warn("backup: no copy of the database to read, reading it as it goes: $it") }
                .getOrNull()
            copy.use { CsvExporter((it?.database ?: database).healthDao(), phone.app).exportZip(to, settings = json) }
        } }
    }

    override suspend fun restore(from: BufferedSource): Restored = weightLog.restoring {
        val result = DataJobs.exclusive { withContext(io) { CsvImporter(database).importZip(from) } }
        // A damaged settings file costs the settings only, not the records already restored.
        val restored = result.settings?.let { json ->
            catching { settings.restoreValues(SettingsBackup.fromJson(json), SettingsBackup::missing) }
                .onFailure { phone.warn("restore: settings not restored: $it") }
                .getOrDefault(0)
        } ?: 0
        // The backup's calories may follow an older rule, so the next sync writes every day again.
        if (result.total > 0) {
            DailyCaloriesHistory.rewriteAll(settings)
            // And its workouts may still have a wrong heart rate.
            WorkoutHeartRateCheck.checkAll(settings)
        }
        if (restored > 0) scheduleBackup()
        Restored(result.total, restored > 0, result.skipped)
    }

    /** How often to back up may have been restored: with backup already on here, its schedule follows. */
    private suspend fun scheduleBackup() {
        val backup = settings.backup.first()
        if (!backup.on) return
        catching { phone.schedule(backup.every) }.onFailure { phone.warn("restore: backup not scheduled again: $it") }
    }
}
