package org.openstrap.core.today

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atTime
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.plusDays
import org.openstrap.core.today.Moment
import org.openstrap.core.today.MomentResolver

/**
 * [MomentResolver.nextChange]: every boundary of widgets spec 7 and v2 4.1, overlaps and past midnight, and that it
 * agrees with [MomentResolver.resolve]: the moment just before is the one now, at it another, and a minute by minute
 * scan finds no change earlier.
 */
class MomentNextChangeTest {
    private val utc: TimeZone = TimeZone.UTC
    private val today = LocalDate(2026, 10, 23) // a Friday

    private fun at(h: Int, m: Int, date: LocalDate = today, zone: TimeZone = utc): Instant = Instant.fromEpochSeconds(date.atTime(h, m).epochSeconds(zone))
    private fun epoch(h: Int, m: Int, date: LocalDate = today): Long = at(h, m, date).epochSeconds

    /** Three Fridays before [today] at [h]:[m]: enough for a weekday usual. */
    private fun fridays(h: Int, m: Int) = (1..3).map { epoch(h, m, today.minusDays(7 * it)) }

    private data class In(
        val day: LocalDate? = null,
        val recording: Boolean = false,
        val lastWorkoutEnd: Long? = null,
        val sleepEnd: Long? = null,
        val bedtime: LocalTime? = LocalTime(23, 0),
        val starts: List<Long> = emptyList(),
        val zone: TimeZone = TimeZone.UTC,
    )

    private fun next(now: Instant, i: In = In()): Instant? = MomentResolver.nextChange(
        now, i.zone, i.day ?: now.toLocalDateTime(i.zone).date, i.recording, i.lastWorkoutEnd, i.sleepEnd, i.bedtime, i.starts,
    )

    /** The moment at [t] read as [MomentResolver.nextChange] reads it: past midnight the new day, without today's sleep. */
    private fun momentAt(t: Instant, day: LocalDate, i: In): Moment {
        val date = t.toLocalDateTime(i.zone).date
        val later = date > day
        return MomentResolver.resolve(t, i.zone, if (later) date else day, i.recording, i.lastWorkoutEnd, if (later) null else i.sleepEnd, i.bedtime, i.starts)
    }

    /**
     * Checks [next] at [now] against [MomentResolver.resolve] and a minute by minute scan, and returns it with the
     * moment it changes to.
     */
    private fun checked(now: Instant, i: In = In()): Pair<Instant, Moment>? {
        val day = i.day ?: now.toLocalDateTime(i.zone).date
        val current = momentAt(now, day, i)
        val r = next(now, i)
        val scan = generateSequence(now + 60.seconds) { it + 60.seconds }
            .takeWhile { it <= now + MomentResolver.NEXT_CHANGE_HORIZON_SECONDS.seconds }
            .firstOrNull { momentAt(it, day, i) != current }
        if (r == null) {
            assertNull(scan, "no change from $now, but the scan found one at $scan")
            return null
        }
        assertEquals(current, momentAt(r - 1.seconds, day, i), "just before $r")
        assertNotEquals(current, momentAt(r, day, i), "at $r")
        assertTrue(scan != null && r <= scan && scan.epochSeconds - r.epochSeconds < 60, "the scan from $now found a change at $scan, before $r")
        return r to momentAt(r, day, i)
    }

    // Each boundary

    @Test fun afterEndsTwoHoursAfterTheWorkout() {
        assertEquals(at(14, 0) to Moment.Midday, checked(at(12, 30), In(lastWorkoutEnd = epoch(12, 0))))
    }

    @Test fun theWorkoutWindowStartsAndEnds45MinutesEitherSide() {
        val i = In(starts = fridays(16, 0))
        assertEquals(at(15, 15) to Moment.WorkoutWindow, checked(at(14, 0), i))
        assertEquals(at(16, 45) to Moment.Midday, checked(at(15, 15), i))
    }

    @Test fun wakingEndsThreeHoursAfterTheMainSleep() {
        assertEquals(at(9, 30) to Moment.Midday, checked(at(7, 0), In(sleepEnd = epoch(6, 30))))
    }

    @Test fun withoutAMainSleepTheMorningStartsAt0500AndEndsAt0800() {
        assertEquals(at(5, 0) to Moment.Waking, checked(at(4, 0)))
        assertEquals(at(8, 0) to Moment.Midday, checked(at(5, 0)))
    }

    @Test fun eveningAndNightStartBeforeBedtime() {
        assertEquals(at(18, 0) to Moment.Evening, checked(at(12, 0), In(sleepEnd = epoch(7, 0))))
        assertEquals(at(22, 15) to Moment.Night, checked(at(20, 0), In(sleepEnd = epoch(7, 0))))
        assertEquals(at(18, 0) to Moment.Evening, checked(at(12, 0), In(bedtime = null)))
        assertEquals(at(17, 30) to Moment.Evening, checked(at(12, 0), In(sleepEnd = epoch(7, 0), bedtime = LocalTime(20, 30))))
    }

    // Past midnight

    @Test fun nightRunsOnPastMidnightTo0400() {
        assertEquals(at(4, 0, today.plusDays(1)) to Moment.Midday, checked(at(22, 15), In(sleepEnd = epoch(7, 0))))
    }

    @Test fun afterMidnightTheMorningIsTheNewDaysNotTodaysSleep() {
        // Up at 22:00 after a day sleep: waking would run to 01:00, but at midnight that sleep is yesterday's.
        assertEquals(at(0, 0, today.plusDays(1)) to Moment.Night, checked(at(22, 30), In(sleepEnd = epoch(22, 0))))
    }

    @Test fun afterALateWorkoutCrossesMidnightIntoNight() {
        assertEquals(at(1, 30, today.plusDays(1)) to Moment.Night, checked(at(23, 40), In(lastWorkoutEnd = epoch(23, 30))))
    }

    @Test fun aBedtimeAfterMidnightStartsNightAfterMidnight() {
        assertEquals(at(0, 45, today.plusDays(1)) to Moment.Night, checked(at(23, 0), In(sleepEnd = epoch(7, 0), bedtime = LocalTime(1, 30))))
    }

    @Test fun theWorkoutWindowCrossesMidnight() {
        val starts = listOf(19, 20, 21).map { epoch(23, 50, LocalDate(2026, 10, it)) }
        assertEquals(at(0, 35, today.plusDays(1)) to Moment.Night, checked(at(23, 30), In(sleepEnd = epoch(7, 0), starts = starts)))
    }

    // Overlaps

    @Test fun afterOverTheWindowEndsAtAftersEndThenTheWindowCarriesOn() {
        val i = In(lastWorkoutEnd = epoch(15, 0), starts = fridays(16, 0))
        assertEquals(at(17, 0) to Moment.Midday, checked(at(15, 30), i))
        val j = In(lastWorkoutEnd = epoch(14, 30), starts = fridays(16, 0))
        assertEquals(at(16, 30) to Moment.WorkoutWindow, checked(at(15, 30), j))
    }

    @Test fun wakingOverEveningEndsAtWakingsEndIntoNight() {
        assertEquals(at(23, 0) to Moment.Night, checked(at(21, 0), In(sleepEnd = epoch(20, 0))))
    }

    @Test fun aMidnightWithNothingChangingIsNotAChange() {
        val r = checked(at(23, 0), In(sleepEnd = epoch(7, 0)))
        assertEquals(at(4, 0, today.plusDays(1)), r?.first)
    }

    @Test fun aWorkoutLeavingTheUsualTimesLookBackEndsTheWindow() {
        // Three workouts in 28 days, the oldest started 28 days ago at 17:40: once it's out there's no usual time.
        val oldest = epoch(17, 40, today.minusDays(28))
        val starts = listOf(oldest, epoch(18, 0, today.minusDays(10)), epoch(18, 0, today.minusDays(5)))
        assertEquals(Instant.fromEpochSeconds(oldest + 28 * 86_400L + 1) to Moment.Midday, checked(at(17, 30), In(sleepEnd = epoch(7, 0), starts = starts)))
    }

    // None

    @Test fun aRecordingHasNoKnownEnd() {
        assertNull(next(at(17, 0), In(recording = true, lastWorkoutEnd = epoch(12, 0), starts = fridays(18, 0))))
    }

    @Test fun aPastDayIsAlwaysWaking() {
        assertNull(next(at(17, 0), In(day = today.minusDays(1))))
    }

    // The property, swept

    @Test fun itAgreesWithResolveFromEveryPointOfADay() {
        val scenarios = listOf(
            In(),
            In(sleepEnd = epoch(6, 40)),
            In(sleepEnd = epoch(6, 40), lastWorkoutEnd = epoch(18, 50), starts = fridays(18, 0)),
            In(bedtime = null, starts = listOf(19, 20, 21).map { epoch(23, 50, LocalDate(2026, 10, it)) }),
            In(sleepEnd = epoch(11, 0), bedtime = LocalTime(2, 0), lastWorkoutEnd = epoch(13, 7)),
        )
        for (i in scenarios) {
            var now = at(0, 0)
            while (now < at(0, 0, today.plusDays(1))) { checked(now, i); now = now + (37 * 60).seconds }
        }
    }

    @Test fun itAgreesWithResolveAcrossTheClocksGoingBackAndForward() {
        val london = TimeZoneContext.System.get("Europe/London")
        // 2026-10-25 passes 01:00 to 02:00 twice, 2026-03-29 skips it. The window's end (01:15) and night's start
        // (01:45) sit inside it: going back, the window and evening come round again.
        listOf(LocalDate(2026, 10, 24), LocalDate(2026, 3, 28)).forEach { eve ->
            val starts = (1..3).map { eve.minusDays(it).atTime(0, 30).epochSeconds(london) }
            val i = In(bedtime = LocalTime(2, 30), starts = starts, zone = london)
            var now = Instant.fromEpochSeconds(eve.atTime(12, 0).epochSeconds(london))
            val end = now + 86_400.seconds
            while (now < end) { checked(now, i); now = now + (23 * 60).seconds }
        }
    }
}
