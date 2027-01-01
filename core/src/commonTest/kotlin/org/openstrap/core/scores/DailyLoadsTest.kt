package org.openstrap.core.scores

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atTime

/** The load trend's days are calendar days, so a clock change among them loses none. */
class DailyLoadsTest {
    private val zone = TimeZoneContext.System.get("America/New_York")

    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).epochSeconds(zone)

    private fun check(today: LocalDate) {
        // One workout a day for a week, each with its own load.
        val loads = (0L..6L).map { at(today.minusDays(it), 18) to 10f + it }
        val daily = WorkoutEffectEngine.dailyLoads(loads, today, zone)
        assertEquals(Recovery.CTL_DAYS, daily.size)
        assertEquals(listOf(16f, 15f, 14f, 13f, 12f, 11f, 10f), daily.takeLast(7))
        assertEquals(0f, daily.dropLast(7).sum(), 0f)
    }

    @Test fun autumnA25HourDay() = check(LocalDate(2026, 11, 3))

    @Test fun springA23HourDay() = check(LocalDate(2026, 3, 10))

    @Test fun twoWorkoutsOnADayAddUp() {
        val today = LocalDate(2026, 6, 10)
        assertEquals(30f, WorkoutEffectEngine.dailyLoads(listOf(at(today, 7) to 10f, at(today, 19) to 20f), today, zone).last(), 0f)
    }
}
