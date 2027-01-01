package org.openstrap.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toKotlinLocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.testing.FixedClock
import org.openstrap.app.testing.ZoneRule
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.app.testing.profile
import org.openstrap.core.db.ActivityMinute
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.repositories.HealthRepository
import org.openstrap.core.scores.DailyCaloriesHistory
import org.openstrap.core.scores.DayWindow
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Data integrity item 18: a day's calories are worked out by one rule, whether its page works it out or a sync writes its
 * row, so the page and the week's bar show the same kcal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DailyCaloriesOneRuleTest {
    @get:Rule val zone = ZoneRule()

    private lateinit var db: OpenStrapDatabase

    /** A day in the year before today's, so the age, and with it max HR as of that day, differs from today's. */
    private val day = LocalDate.of(2025, 12, 30)
    private val clock = FixedClock(Instant.parse("2026-01-02T12:00:00Z"))
    private val you = profile(birthYear = 1990)

    @Before fun setUp() {
        db = inMemoryDb()
        // Two hours of raised heart rate with few steps: minutes the heart rate branch counts on their share of the
        // reserve, below its 6 MET cap, so max HR moves their kcal.
        runBlocking {
            val from = DayWindow.of(day).from + 9 * 3600
            db.healthDao().insertActivity((0 until 120).map { ActivityMinute(from + it * 60L, 5, 10, 1, 120) })
            db.healthDao().insertHeartRate((0 until 120).map { HeartRateSample(from + it * 60L, 120) })
        }
    }

    @After fun tearDown() = db.close()

    private suspend fun stored(d: LocalDate): Float {
        return checkNotNull(db.healthDao().dailyCaloriesOnce(d.toKotlinLocalDate(), d.toKotlinLocalDate()).singleOrNull()) { "no row for $d" }.totalKcal
    }

    @Test fun `a past day's page shows what the sync wrote for it`() = runBlocking {
        DailyCaloriesHistory(db.healthDao()).update(you, profileChanged = true, zone = TimeZone.UTC, now = clock.now)
        val synced = stored(day)

        val page = HealthRepository(db.healthDao()) { clock.now }.recovery(day, you).calories
        assertNotNull(page)
        assertEquals(synced, page!!.totalKcal, 0.01f)
        assertEquals(synced, stored(day), 0.01f)
    }

    @Test fun `today's page and the rows written after it agree`() = runBlocking {
        val today = LocalDate.of(2026, 1, 2)
        val from = DayWindow.of(today).from + 6 * 3600
        db.healthDao().insertActivity((0 until 60).map { ActivityMinute(from + it * 60L, 5, 10, 1, 120) })
        db.healthDao().insertHeartRate((0 until 60).map { HeartRateSample(from + it * 60L, 120) })

        val page = checkNotNull(HealthRepository(db.healthDao()) { clock.now }.recovery(today, you).calories)
        DailyCaloriesHistory(db.healthDao()).update(you, profileChanged = true, zone = TimeZone.UTC, now = clock.now)
        assertEquals(page.totalKcal, stored(today), 0.01f)
    }
}
