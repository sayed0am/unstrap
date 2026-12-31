package org.openstrap.core.db

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the rows work out from their own columns, the same on both phones. */
class RowsTest {
    private val workout = AppWorkout(start = 1000, end = 2000, sportType = 1)

    @Test
    fun pausesAreReadBackAsTheyWereAdded() {
        val paused = workout.copy(pausedAt = 1300).withPause(1100, 1200).withPause(1300, 1350)
        assertEquals("1100-1200,1300-1350", paused.pauses)
        assertEquals(listOf(1100L..1200L, 1300L..1350L), paused.pauseRanges)
        assertEquals(null, paused.pausedAt)
        assertEquals(150, paused.pausedSeconds(2000))
    }

    @Test
    fun aPauseCountsOnlyInsideTheShownRange() {
        val paused = workout.copy(pauses = "1100-1200", shownStart = 1150, pausedAt = 1500)
        assertEquals(1150, paused.from)
        assertEquals(50 + 100, paused.pausedSeconds(1600))
    }

    @Test
    fun brokenPausesAndLapsAreLeftOut() {
        assertEquals(listOf(5L..9L), workout.copy(pauses = "x,1-,5-9,1-2-3").pauseRanges)
        assertEquals(listOf(1100L, 1200L), workout.copy(laps = "1100,,x,1200").lapMarks)
        assertEquals(emptyList(), workout.lapMarks)
    }

    @Test
    fun anUnreadableHourOfCaloriesIsZero() {
        val row = DailyCaloriesRow(LocalDate(2026, 11, 3), 1, 2000f, 400f, 1600f, 1440, false, 0f, 0f, hourly = "1.5,x,0.0,12")
        assertEquals(listOf(1.5f, 0f, 0f, 12f), row.hourlyKcal)
    }

    @Test
    fun aSleepIsMovedOnlyWithBothTimes() {
        assertFalse(SleepEdit(1, nap = false, start = 5).moved)
        assertTrue(SleepEdit(1, nap = false, start = 5, end = 9).moved)
    }
}
