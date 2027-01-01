package org.openstrap.core.scores

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atTime
import org.openstrap.core.db.SleepSession

/** When you usually sleep, and which morning a sleep belongs to, as recovery works them out. */
class UsualSleepTest {
    private val date = LocalDate(2026, 10, 1)
    private val zone = TimeZone.UTC

    /** A main sleep from [from] to [to] (clock times) on each of the [nights] nights before [date]'s morning. */
    private fun sleeps(nights: Int, from: LocalTime, to: LocalTime) = (1..nights).map { back ->
        val d = date.minusDays(back.toLong() - 1)
        val start = (if (from > to) d.minusDays(1) else d).atTime(from).epochSeconds(zone)
        SleepSession(start = start, end = d.atTime(to).epochSeconds(zone))
    }

    @Test
    fun usualSleepIsTheMedianNight() {
        val nights = RecoveryEngine.usualSleep(sleeps(5, LocalTime(23, 0), LocalTime(7, 0)), date, zone)
        assertEquals(Recovery.CHARGE_RUN_DAYS + 1, nights.size)
        // The last one is the night into [date]'s morning.
        val last = date.minusDays(1).atTime(23, 0).epochSeconds(zone)..date.atTime(7, 0).epochSeconds(zone)
        assertEquals(last, nights.first())
        // Without any sleep: midnight to 06:00.
        assertEquals(date.atTime(0, 0).epochSeconds(zone)..date.atTime(6, 0).epochSeconds(zone), RecoveryEngine.usualSleep(emptyList(), date, zone).first())
    }

    @Test
    fun usualSleepAfterANightShiftCrossesNoon() {
        // Asleep 08:00 to 16:00 after night shifts: the range runs through noon instead of coming out empty.
        val days = RecoveryEngine.usualSleep(sleeps(5, LocalTime(8, 0), LocalTime(16, 0)), date, zone)
        assertEquals(date.atTime(8, 0).epochSeconds(zone)..date.atTime(16, 0).epochSeconds(zone), days.first())
    }

    @Test
    fun usualSleepWithBedtimesEitherSideOfNoon() {
        // Asleep at 11:50 one day and 12:10 the next, 8 hours each: the usual sleep is 12:00 to 20:00 on each day. Counted
        // from noon, the two bedtimes sat at its two ends and their median came out at midnight.
        val sleeps = (0 until 6).map { back ->
            val d = date.minusDays(back.toLong())
            val start = d.atTime(if (back % 2 == 0) LocalTime(11, 50) else LocalTime(12, 10)).epochSeconds(zone)
            SleepSession(start = start, end = start + 8 * 3600)
        }
        val days = RecoveryEngine.usualSleep(sleeps, date, zone)
        assertEquals(Recovery.CHARGE_RUN_DAYS + 1, days.size)
        days.forEachIndexed { back, range ->
            val d = date.minusDays(back.toLong())
            assertEquals(d.atTime(12, 0).epochSeconds(zone)..d.atTime(20, 0).epochSeconds(zone), range)
        }
        assertEquals(LocalTime(12, 0), RecoveryEngine.usualBedtime(sleeps, date, zone))
        // Bedtimes either side of midnight likewise average to midnight.
        val late = (0 until 6).map { back ->
            val d = date.minusDays(back.toLong())
            val start = if (back % 2 == 0) d.minusDays(1).atTime(23, 50).epochSeconds(zone) else d.atTime(0, 10).epochSeconds(zone)
            SleepSession(start = start, end = d.atTime(7, 0).epochSeconds(zone))
        }
        assertEquals(date.atTime(0, 0).epochSeconds(zone)..date.atTime(7, 0).epochSeconds(zone), RecoveryEngine.usualSleep(late, date, zone).first())
    }

    @Test
    fun circularMeanWrapsRoundTheClock() {
        assertEquals(0, RecoveryEngine.circularMean(listOf(23 * 3600 + 50 * 60, 10 * 60)))
        assertEquals(12 * 3600, RecoveryEngine.circularMean(listOf(11 * 3600 + 50 * 60, 12 * 3600 + 10 * 60)))
        assertEquals(null, RecoveryEngine.circularMean(emptyList()))
        assertEquals(null, RecoveryEngine.circularMean(listOf(0, 12 * 3600)))
    }

    @Test
    fun usualBedtimeIsTheUsualSleepsStart() {
        assertEquals(LocalTime(23, 0), RecoveryEngine.usualBedtime(sleeps(5, LocalTime(23, 0), LocalTime(7, 0)), date, zone))
        // No main sleep yet: unknown, not usualSleep's midnight stand-in.
        assertEquals(null, RecoveryEngine.usualBedtime(emptyList(), date, zone))
    }

    @Test
    fun aMorningsMainSleepIsTheOneThatEndedThatDay() {
        val berlin = TimeZoneContext.System.get("Europe/Berlin")
        val day = LocalDate(2026, 10, 17)
        // A sleep ending in the evening belongs to the day it ended on, not the next.
        val evening = SleepSession(start = day.atTime(13, 0).epochSeconds(berlin), end = day.atTime(19, 0).epochSeconds(berlin))
        assertEquals(mapOf(Days.start(day, berlin) to evening), RecoveryEngine.mainsByMorning(listOf(evening), berlin))
        // The day it ended wins over the strap's own day (user, 2026-11-04), in recovery as on the sleep screens.
        val assigned = evening.copy(day = DayKey.of(day.plusDays(1)))
        assertEquals(mapOf(Days.start(day, berlin) to assigned), RecoveryEngine.mainsByMorning(listOf(assigned), berlin))
    }
}
