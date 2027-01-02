package org.openstrap.app.data

import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toJavaZoneId
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.plusDays
import org.openstrap.core.scores.clockTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.openstrap.app.presentation.sportName
import org.openstrap.app.testing.ZoneRule
import org.openstrap.core.scores.DayWindow
import org.openstrap.core.scores.HeartRate
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.SportTypes
import org.openstrap.core.scores.Stats
import org.openstrap.core.scores.Workouts

/** Days, HeartRate and SportTypes, the shared helpers the engines move onto in wave 3. */
class SharedHelpersTest {
    // A zone the tests' own zones differ from, so nothing leans on the default.
    @get:Rule val zoneRule = ZoneRule(TimeZone.of("Asia/Kathmandu"))

    private val berlin = TimeZone.of("Europe/Berlin")

    @Test
    fun quantileMatchesRecoverysPercentile() {
        val r = Random(11)
        repeat(200) {
            val values = List(1 + r.nextInt(30)) { r.nextFloat() * 100 }
            val p = r.nextFloat()
            assertEquals(Recovery.percentile(values, p)!!, Stats.quantile(values, p)!!, 1e-3f)
        }
    }

    /* ----------------------------------------------- Days ------------------------------------------------ */

    @Test
    fun anOrdinaryDayIs24Hours() {
        val d = LocalDate(2026, 6, 10)
        assertEquals(24 * 3600L, Days.end(d, berlin) - Days.start(d, berlin))
        assertEquals(Instant.parse("2026-06-09T22:00:00Z").epochSeconds, Days.start(d, berlin))
    }

    @Test
    fun theDayTheClocksGoForwardIs23Hours() {
        val d = LocalDate(2026, 3, 29)
        val start = Days.start(d, berlin)
        assertEquals(Instant.parse("2026-03-28T23:00:00Z").epochSeconds, start)
        assertEquals(23 * 3600L, Days.end(d, berlin) - start)
        // Any moment in the day gives the same bounds, its last second too.
        for (t in listOf(start, start + 2 * 3600, Days.end(d, berlin) - 1)) {
            assertEquals(start, Days.start(t, berlin))
            assertEquals(Days.end(d, berlin), Days.end(t, berlin))
            assertEquals(d, Days.date(t, berlin))
        }
        assertEquals(d.plusDays(1), Days.date(Days.end(d, berlin), berlin))
    }

    @Test
    fun theDayTheClocksGoBackIs25Hours() {
        val d = LocalDate(2026, 10, 25)
        val start = Days.start(d, berlin)
        assertEquals(Instant.parse("2026-10-24T22:00:00Z").epochSeconds, start)
        assertEquals(25 * 3600L, Days.end(d, berlin) - start)
        assertEquals(start, Days.start(Instant.parse("2026-10-25T01:30:00Z").epochSeconds, berlin))
    }

    @Test
    fun aDayWhoseMidnightIsSkippedStartsAtItsFirstMoment() {
        // Chile moves its clocks at midnight: on the first Sunday of September 2026, 00:00 becomes 01:00.
        val santiago = TimeZone.of("America/Santiago")
        val d = LocalDate(2026, 9, 6)
        if (santiago.toJavaZoneId().rules.getTransition(LocalDateTime(d, LocalTime(0, 0)).toJavaLocalDateTime()) == null) return
        assertEquals(LocalTime(1, 0), clockTime(Days.start(d, santiago), santiago))
        assertEquals(23 * 3600L, Days.end(d, santiago) - Days.start(d, santiago))
    }

    @Test
    fun daysMatchDayWindow() {
        for (d in listOf(LocalDate(2026, 3, 29), LocalDate(2026, 10, 25), LocalDate(2026, 1, 1))) {
            val w = DayWindow.of(d, berlin)
            assertEquals(w.from, Days.start(d, berlin))
            assertEquals(w.to + 1, Days.end(d, berlin))
        }
    }

    /* --------------------------------------------- HeartRate --------------------------------------------- */

    @Test
    fun validHeartRateIs30To230() {
        assertEquals(30..230, HeartRate.VALID)
        assertEquals("BETWEEN 30 AND 230", HeartRate.SQL_VALID)
        assertFalse(HeartRate.isValid(29))
        assertTrue(HeartRate.isValid(30))
        assertTrue(HeartRate.isValid(230))
        assertFalse(HeartRate.isValid(231))
    }

    /* --------------------------------------------- SportTypes -------------------------------------------- */

    @Test
    fun sportSetsAreTheOnesTheyReplace() {
        assertEquals(setOf(1, 2, 11), SportTypes.RUNS)
        assertEquals(setOf(24, 50, 52, 222, 226), SportTypes.STRENGTH)
        assertEquals(setOf(3, 15, 40, 215, 224, 225), SportTypes.WALKS)
        assertTrue(SportTypes.HIKES.all { it in SportTypes.WALKS })
    }

    @Test
    fun everySportHasAName() {
        val all = SportTypes.ON_FOOT + SportTypes.RIDES + SportTypes.SWIMS + SportTypes.STRENGTH + SportTypes.ROWING_MACHINE
        for (id in all) assertTrue("no name for $id", Workouts.sportName(id) != "Workout")
    }
}
