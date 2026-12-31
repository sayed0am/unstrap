package org.openstrap.core.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.datetime.TimeZoneContext
import org.junit.Rule
import org.junit.Test
import kotlin.io.path.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteIfExists
import kotlin.test.assertEquals

/**
 * Every old version updates to the newest, with the migrations run on a plain SQLite connection as an iPhone would.
 * :app runs the same migrations with Android's own SQLite, and with rows in them.
 */
class MigrationsTest {
    private val file = createTempDirectory("unstrap-migrations").resolve("test.db")

    @get:Rule val helper = MigrationTestHelper(Path("schemas"), file, BundledSQLiteDriver(), OpenStrapDatabase::class)

    @Test fun everyVersionUpdatesToTheNewest() {
        for (version in 1 until OpenStrapDatabase.VERSION) {
            helper.createDatabase(version).close()
            helper.runMigrationsAndValidate(OpenStrapDatabase.VERSION, OpenStrapDatabase.migrations().toList()).close()
            file.deleteIfExists()
        }
    }

    @Test fun oldDaysBecomeDatesAndTwoForOneDateKeepTheHighest() {
        val dubai = 1_793_649_600L // 3 November 2026 00:00 in Dubai.
        helper.createDatabase(27).use {
            it.execSQL("INSERT INTO daily_max_hr (day, bpm) VALUES ($dubai, 171)")
            // The same date's midnight in London, 4 hours later.
            it.execSQL("INSERT INTO daily_max_hr (day, bpm) VALUES (${dubai + 4 * 3600}, 180)")
            it.execSQL("INSERT INTO day_tag (day, tag) VALUES ($dubai, 'travel')")
            it.execSQL("INSERT INTO day_tag (day, tag) VALUES (${dubai + 4 * 3600}, 'travel')")
        }
        val log = mutableListOf<String>()
        val migrations = OpenStrapDatabase.migrations({ TimeZoneContext.System.get("Asia/Dubai") }, log::add).toList()
        helper.runMigrationsAndValidate(OpenStrapDatabase.VERSION, migrations).use { db ->
            val date = 1_793_664_000L // 2026-11-03T00:00Z
            assertEquals(listOf(date to 180L), db.rows("SELECT day, bpm FROM daily_max_hr") { it.getLong(0) to it.getLong(1) })
            assertEquals(listOf(date to "travel"), db.rows("SELECT day, tag FROM day_tag") { it.getLong(0) to it.getText(1) })
        }
        assertEquals(1, log.size)
    }
}
