package org.openstrap.core.today

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.plusDays
import org.openstrap.core.today.Moment
import org.openstrap.core.today.MomentResolver

/** Every moment's first and last minute, and every overlap in the priority list (spec 4.1). */
class MomentResolverTest {
    private val zone: TimeZone = TimeZone.UTC
    private val today = LocalDate(2026, 10, 23) // a Friday

    private fun at(h: Int, m: Int, date: LocalDate = today): Instant = Instant.fromEpochSeconds(date.atTime(h, m).epochSeconds(zone))
    private fun epoch(h: Int, m: Int, date: LocalDate = today): Long = at(h, m, date).epochSeconds

    /** Three Fridays before [today] at [h]:[m]: enough for a weekday usual. */
    private fun fridays(h: Int, m: Int) = (1..3).map { epoch(h, m, today.minusDays(7 * it)) }

    private fun moment(
        now: Instant,
        day: LocalDate = now.toLocalDateTime(zone).date,
        recording: Boolean = false,
        lastWorkoutEnd: Long? = null,
        sleepEnd: Long? = null,
        bedtime: LocalTime? = LocalTime(23, 0),
        starts: List<Long> = emptyList(),
    ) = MomentResolver.resolve(now, zone, day, recording, lastWorkoutEnd, sleepEnd, bedtime, starts)

    // During

    @Test fun aRecordingIsDuringOverEverythingElse() {
        assertEquals(Moment.During, moment(at(7, 0), recording = true, lastWorkoutEnd = epoch(6, 30), sleepEnd = epoch(6, 0), starts = fridays(7, 0)))
        assertEquals(Moment.During, moment(at(23, 30), recording = true))
    }

    // After

    @Test fun afterRunsFromTheWorkoutsEndForTwoHours() {
        val end = epoch(12, 0)
        assertEquals(Moment.Midday, moment(at(11, 59), lastWorkoutEnd = end))
        assertEquals(Moment.After, moment(at(12, 0), lastWorkoutEnd = end))
        assertEquals(Moment.After, moment(at(13, 59), lastWorkoutEnd = end))
        assertEquals(Moment.Midday, moment(at(14, 0), lastWorkoutEnd = end))
    }

    @Test fun afterWinsOverTheWorkoutWindowWakingNightAndEvening() {
        assertEquals(Moment.After, moment(at(18, 30), lastWorkoutEnd = epoch(18, 0), starts = fridays(18, 0)))
        assertEquals(Moment.After, moment(at(7, 0), lastWorkoutEnd = epoch(6, 50), sleepEnd = epoch(6, 0)))
        assertEquals(Moment.After, moment(at(22, 30), lastWorkoutEnd = epoch(22, 0)))
        assertEquals(Moment.After, moment(at(20, 30), lastWorkoutEnd = epoch(20, 0)))
    }

    @Test fun afterCrossesMidnight() {
        assertEquals(Moment.After, moment(at(0, 30, today.plusDays(1)), lastWorkoutEnd = epoch(23, 30)))
    }

    // Workout window

    @Test fun theWorkoutWindowRuns45MinutesEitherSideOfYourUsualTime() {
        val starts = fridays(16, 0)
        assertEquals(Moment.Midday, moment(at(15, 14), starts = starts))
        assertEquals(Moment.WorkoutWindow, moment(at(15, 15), starts = starts))
        assertEquals(Moment.WorkoutWindow, moment(at(16, 44), starts = starts))
        assertEquals(Moment.Midday, moment(at(16, 45), starts = starts))
    }

    @Test fun theWorkoutWindowWinsOverWakingNightAndEvening() {
        assertEquals(Moment.WorkoutWindow, moment(at(7, 0), sleepEnd = epoch(6, 30), starts = fridays(7, 0)))
        assertEquals(Moment.WorkoutWindow, moment(at(22, 30), starts = fridays(22, 30)))
        assertEquals(Moment.WorkoutWindow, moment(at(20, 30), starts = fridays(20, 30)))
    }

    @Test fun theWorkoutWindowCrossesMidnight() {
        // Three late sessions on other weekdays: the all-days usual is 23:50, so 00:20 on Saturday is in its window.
        val starts = listOf(19, 20, 21).map { epoch(23, 50, LocalDate(2026, 10, it)) }
        assertEquals(Moment.WorkoutWindow, moment(at(0, 20, today.plusDays(1)), starts = starts))
        assertEquals(Moment.Night, moment(at(0, 35, today.plusDays(1)), starts = starts))
    }

    @Test fun noUsualWorkoutTimeMeansNoWorkoutWindow() {
        assertEquals(Moment.Midday, moment(at(16, 0), starts = fridays(16, 0).take(2)))
    }

    // Waking

    @Test fun wakingRunsThreeHoursFromTheEndOfTheMainSleep() {
        val wake = epoch(6, 30)
        assertEquals(Moment.Midday, moment(at(6, 29), sleepEnd = wake))
        assertEquals(Moment.Waking, moment(at(6, 30), sleepEnd = wake))
        assertEquals(Moment.Waking, moment(at(9, 29), sleepEnd = wake))
        assertEquals(Moment.Midday, moment(at(9, 30), sleepEnd = wake))
    }

    @Test fun withoutAMainSleepWakingRunsFrom0500To0800() {
        assertEquals(Moment.Night, moment(at(3, 59)))
        assertEquals(Moment.Midday, moment(at(4, 59)))
        assertEquals(Moment.Waking, moment(at(5, 0)))
        assertEquals(Moment.Waking, moment(at(7, 59)))
        assertEquals(Moment.Midday, moment(at(8, 0)))
    }

    @Test fun wakingWinsOverNightAndEvening() {
        // Up at 21:00 after a day sleep: still waking when night and evening would have started.
        assertEquals(Moment.Waking, moment(at(22, 30), sleepEnd = epoch(21, 0)))
        assertEquals(Moment.Waking, moment(at(20, 30), sleepEnd = epoch(20, 0)))
        // Woken early: waking from 03:00, before night ends.
        assertEquals(Moment.Waking, moment(at(3, 0), sleepEnd = epoch(3, 0)))
    }

    @Test fun wakingLastsThreeHoursFromTheEndOfSleep() {
        val wake = epoch(6, 30)
        assertEquals(false, MomentResolver.wakingOver(epoch(9, 29), wake))
        assertEquals(true, MomentResolver.wakingOver(epoch(9, 30), wake))
    }

    // Night

    @Test fun nightRunsFrom45MinutesBeforeBedtimeTo0400() {
        assertEquals(Moment.Evening, moment(at(22, 14)))
        assertEquals(Moment.Night, moment(at(22, 15)))
        assertEquals(Moment.Night, moment(at(23, 59)))
    }

    @Test fun nightCrossesMidnightAndEndsAt0400() {
        val saturday = today.plusDays(1)
        assertEquals(Moment.Night, moment(at(0, 0, saturday)))
        assertEquals(Moment.Night, moment(at(3, 59, saturday)))
        assertEquals(Moment.Midday, moment(at(4, 0, saturday)))
    }

    @Test fun aBedtimeAfterMidnightStartsNightAfterMidnight() {
        val late = LocalTime(0, 30)
        assertEquals(Moment.Evening, moment(at(23, 44), bedtime = late))
        assertEquals(Moment.Night, moment(at(23, 45), bedtime = late))
        val later = LocalTime(1, 30)
        assertEquals(Moment.Evening, moment(at(0, 44, today.plusDays(1)), bedtime = later))
        assertEquals(Moment.Night, moment(at(0, 45, today.plusDays(1)), bedtime = later))
    }

    @Test fun nightWinsOverEvening() {
        // Evening would run to 23:00 here; night takes it from 22:15.
        assertEquals(Moment.Night, moment(at(22, 59)))
    }

    // Evening

    @Test fun eveningRunsFromThreeHoursBeforeBedtimeUntilNight() {
        val early = LocalTime(20, 30)
        assertEquals(Moment.Midday, moment(at(17, 29), bedtime = early))
        assertEquals(Moment.Evening, moment(at(17, 30), bedtime = early))
        assertEquals(Moment.Evening, moment(at(19, 44), bedtime = early))
        assertEquals(Moment.Night, moment(at(19, 45), bedtime = early))
    }

    @Test fun eveningStartsAt1800AtTheLatestHoweverLateBedtimeIs() {
        // Three hours before 23:00 would be 20:00, so 18:45 showed Midday.
        assertEquals(Moment.Midday, moment(at(17, 59)))
        assertEquals(Moment.Evening, moment(at(18, 0)))
        assertEquals(Moment.Evening, moment(at(18, 45)))
        assertEquals(Moment.Evening, moment(at(22, 14)))
        assertEquals(Moment.Midday, moment(at(17, 59), bedtime = LocalTime(1, 30)))
        assertEquals(Moment.Evening, moment(at(18, 0), bedtime = LocalTime(1, 30)))
    }

    @Test fun eveningStartsAt1800WhenBedtimeIsUnknown() {
        assertEquals(Moment.Midday, moment(at(17, 59), bedtime = null))
        assertEquals(Moment.Evening, moment(at(18, 0), bedtime = null))
        assertEquals(Moment.Evening, moment(at(21, 14), bedtime = null))
        assertEquals(Moment.Night, moment(at(21, 15), bedtime = null))
    }

    @Test fun aBedtimeInTheAfternoonStartsEveningNoEarlierThanNoon() {
        assertEquals(Moment.Evening, moment(at(12, 0), bedtime = LocalTime(14, 0)))
        assertEquals(Moment.Night, moment(at(13, 15), bedtime = LocalTime(14, 0)))
    }

    // Midday and past days

    @Test fun middayIsEverythingElse() {
        assertEquals(Moment.Midday, moment(at(12, 0)))
        assertEquals(Moment.Midday, moment(at(15, 0), sleepEnd = epoch(7, 0)))
    }

    @Test fun pastDaysAreAlwaysWaking() {
        val yesterday = today.minusDays(1)
        assertEquals(Moment.Waking, moment(at(23, 30), day = yesterday))
        assertEquals(Moment.Waking, moment(at(12, 0), day = yesterday, recording = true, lastWorkoutEnd = epoch(11, 0), starts = fridays(12, 0)))
        assertEquals(Moment.Waking, moment(at(19, 0), day = today.minusDays(30)))
    }

    // Usual workout time

    private fun usual(starts: List<Long>, now: Instant = at(12, 0)) = MomentResolver.usualWorkoutTime(starts, now, zone)

    @Test fun usualWorkoutTimeIsTheMedianStartOnTheSameWeekday() {
        // Fridays at 06:50, 07:00 and 07:30, every other day at 18:00.
        val fridays = listOf(epoch(6, 50, today.minusDays(7)), epoch(7, 0, today.minusDays(14)), epoch(7, 30, today.minusDays(21)))
        val others = (1..6).map { epoch(18, 0, today.minusDays(it)) }
        assertEquals(LocalTime(7, 0), usual(fridays + others))
    }

    @Test fun withFewerThanThreeOnTheWeekdayAllDaysCount() {
        val starts = listOf(
            epoch(7, 0, today.minusDays(7)), epoch(7, 0, today.minusDays(14)), // two Fridays
            epoch(12, 0, today.minusDays(4)), epoch(18, 0, today.minusDays(3)), epoch(18, 0, today.minusDays(2)),
        )
        assertEquals(LocalTime(12, 0), usual(starts))
    }

    @Test fun anEvenCountTakesTheMiddleTwosMean() {
        val starts = listOf(epoch(7, 0, today.minusDays(1)), epoch(8, 0, today.minusDays(2)), epoch(9, 0, today.minusDays(3)), epoch(10, 0, today.minusDays(4)))
        assertEquals(LocalTime(8, 30), usual(starts))
    }

    @Test fun fewerThanThreeWorkoutsGiveNoUsualTime() {
        assertNull(usual(emptyList()))
        assertNull(usual(listOf(epoch(7, 0, today.minusDays(1)), epoch(7, 0, today.minusDays(2)))))
    }

    @Test fun onlyTheLast28DaysCount() {
        val old = (29..31).map { epoch(7, 0, today.minusDays(it)) }
        assertNull(usual(old))
        val edge = (26..28).map { epoch(13, 0, today.minusDays(it)) }
        // At 12:00 today, 28 days back reaches 12:00 that day, so its 13:00 workout is in.
        assertEquals(LocalTime(13, 0), usual(edge))
        // Workouts later than now (a clock change, a bad record) don't count either.
        assertNull(usual(listOf(epoch(13, 0), epoch(14, 0), epoch(15, 0))))
    }
}
