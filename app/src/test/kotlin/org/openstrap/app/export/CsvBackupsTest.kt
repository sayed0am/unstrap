package org.openstrap.app.export

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.openstrap.core.workout.WorkoutState
import org.openstrap.app.testing.backupOf
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.core.backup.CsvBackups
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.db.WeighIn
import org.openstrap.core.phone.Restored
import org.openstrap.core.scores.DailyCaloriesHistory
import org.openstrap.core.scores.WeightLog
import org.openstrap.core.scores.WorkoutHeartRateCheck
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.Goals
import org.openstrap.core.settings.SettingsStore
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException

/** Save a copy and Restore through the repository: records and settings round trip, and a bad file is a failure, not a crash. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CsvBackupsTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var oldDb: OpenStrapDatabase
    private lateinit var newDb: OpenStrapDatabase
    private val logged = mutableListOf<String>()

    private fun settings(name: String) =
        SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("$name.preferences_pb").also { it.delete() } })

    private val oldSettings by lazy { settings("old") }
    private val newSettings by lazy { settings("new") }
    private val oldPhone by lazy { phone(oldDb, oldSettings) }
    private val newPhone by lazy { phone(newDb, newSettings) }
    private val scheduled = mutableListOf<BackupEvery>()

    private fun phone(db: OpenStrapDatabase, settings: SettingsStore): PhoneBackups {
        val copies = CsvBackups(
            db, settings, WeightLog(db.healthDao(), settings, scope),
            CsvBackups.Phone("1.0", BackupSnapshot(context, db), scheduled::add, logged::add),
        )
        return PhoneBackups(context.contentResolver, copies, AutoBackup(context, settings, flowOf(true), MutableStateFlow(WorkoutState.Idle), copies))
    }

    @Before fun open() {
        oldDb = inMemoryDb(); newDb = inMemoryDb()
    }

    @After fun close() {
        oldDb.close(); newDb.close(); scope.cancel()
    }

    private fun file(name: String): String = Uri.fromFile(File(folder.root, name)).toString()

    @Test fun `a copy restores its records and settings on another phone`() = runBlocking {
        val day = 1792195200L
        oldDb.healthDao().insertHeartRate((0 until 48).map { HeartRateSample(day + it * 3600L, 60 + it % 10) })
        oldSettings.saveGoals(Goals(steps = 9_000))
        val zip = file("copy.zip")

        oldPhone.saveCopy(zip)
        assertEquals(Restored(48, settings = true, skipped = 0), newPhone.restoreCopy(zip))
        assertEquals(9_000, newSettings.goals.first().steps)
        // Twice changes nothing.
        assertEquals(Restored(0, settings = false, skipped = 0), newPhone.restoreCopy(zip))
    }

    @Test fun `the weight log comes back with its removed ones, twice the same, and an entry removed here stays removed`() = runBlocking {
        val day = 1792195200L
        val old = listOf(
            WeighIn("a", day, 79.6f, updatedAt = 1), WeighIn("b", day + 86_400, 78.8f, updatedAt = 2, deleted = true),
            WeighIn("c", day + 172_800, 78.4f, WeighIn.HEALTH_CONNECT, "com.health.openscale", 3),
        )
        oldDb.healthDao().upsertWeighIns(old)
        val zip = file("weight.zip")
        oldPhone.saveCopy(zip)
        newPhone.restoreCopy(zip)
        assertEquals(old, newDb.healthDao().weighInsAll())
        assertEquals(78.4f to day + 172_800, newSettings.profile.first().let { it.weightKg to it.bodyMeasuredAt })
        newDb.healthDao().upsertWeighIns(listOf(old[0].copy(deleted = true, updatedAt = 9)))
        newPhone.restoreCopy(zip)
        assertEquals(listOf("c"), newDb.healthDao().weighInsOnce().map { it.id })
    }

    /** A backup with a row of heart rate and these settings. */
    private suspend fun zipWith(json: String): String {
        oldDb.healthDao().insertHeartRate(listOf(HeartRateSample(1792195200L, 60)))
        File(folder.root, "made.zip").writeBytes(backupOf(oldDb.healthDao(), settings = json))
        return file("made.zip")
    }

    @Test fun `a backup from before the weight log gives its profile's weight`() = runBlocking {
        newPhone.restoreCopy(
            zipWith("""{"version":1,"settings":{"profile_weight_kg":72.5,"profile_body_measured_at":1792195200,"profile_height_cm":176}}"""),
        )
        assertEquals(listOf(72.5f to 1792195200L), newDb.healthDao().weighInsOnce().map { it.kg to it.time })
        assertEquals(72.5f, newSettings.profile.first().weightKg)
    }

    @Test fun `a damaged settings file costs the settings only`() = runBlocking {
        assertEquals(Restored(1, settings = false, skipped = 0), newPhone.restoreCopy(zipWith("{\"version\":1,\"sett")))
        assertTrue("$logged", logged.single().startsWith("restore: settings not restored"))
    }

    @Test fun `how often to back up comes back, and its timer with it where backup is on`() = runBlocking {
        val zip = zipWith("""{"version":1,"settings":{"backup_every":"${BackupEvery.WEEK.name}"}}""")
        newPhone.restoreCopy(zip)
        assertEquals(emptyList<BackupEvery>(), scheduled)
        oldSettings.setBackupFolder("content://x", "Backups")
        oldPhone.restoreCopy(zip)
        assertEquals(listOf(BackupEvery.WEEK), scheduled)
    }

    @Test fun `restored calories are worked out again, the usual bedtime stays chosen`() = runBlocking {
        oldDb.healthDao().insertHeartRate(listOf(HeartRateSample(1792195200L, 60)))
        oldSettings.updateBedtimeBuzz { it.copy(on = true, time = 23 * 60) }
        newSettings.setLastSync(DailyCaloriesHistory.MODEL_KEY, DailyCaloriesHistory.MODEL.toLong())
        newSettings.updateBedtimeBuzz { it.copy(time = 22 * 60) }
        newSettings.updateBedtimeBuzz { it.copy(time = null) }
        val zip = file("copy.zip")
        oldPhone.saveCopy(zip)
        newPhone.restoreCopy(zip)
        assertNotEquals(DailyCaloriesHistory.MODEL.toLong(), newSettings.lastSync(DailyCaloriesHistory.MODEL_KEY))
        assertEquals(null, newSettings.bedtimeBuzz.first().time)
        // A second restore brings nothing, so there is nothing to work out.
        newSettings.setLastSync(DailyCaloriesHistory.MODEL_KEY, DailyCaloriesHistory.MODEL.toLong())
        newPhone.restoreCopy(zip)
        assertEquals(DailyCaloriesHistory.MODEL.toLong(), newSettings.lastSync(DailyCaloriesHistory.MODEL_KEY))
    }

    @Test fun `restored workouts have their heart rate checked, a sync under way included`() = runBlocking {
        val key = WorkoutHeartRateCheck.CHECKED_KEY
        val rule = WorkoutHeartRateCheck.RULE.toLong()
        oldDb.healthDao().insertHeartRate(listOf(HeartRateSample(1792195200L, 60)))
        val zip = file("copy.zip")
        oldPhone.saveCopy(zip)
        // The first check of all starts, and the restore lands before it is saved as done.
        val seen = newSettings.lastSync(key)
        newPhone.restoreCopy(zip)
        assertEquals(false, WorkoutHeartRateCheck.saveChecked(newSettings, seen))
        assertNotEquals(rule, newSettings.lastSync(key))
        // The next one covers what was restored.
        assertEquals(true, WorkoutHeartRateCheck.saveChecked(newSettings, newSettings.lastSync(key)))
        assertEquals(rule, newSettings.lastSync(key))
    }

    @Test fun `a file that isn't a copy and one that is gone are told apart`() = runBlocking {
        val notZip = File(folder.root, "notes.zip").apply { writeText("not a zip") }
        val result = runCatching { newPhone.restoreCopy(Uri.fromFile(notZip).toString()) }.exceptionOrNull()
        assertTrue("$result", result is IllegalArgumentException)
        val missing = runCatching { newPhone.restoreCopy(file("gone.zip")) }.exceptionOrNull()
        assertTrue("$missing", missing is FileNotFoundException)
    }
}
