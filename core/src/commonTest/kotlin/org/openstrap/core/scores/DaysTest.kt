package org.openstrap.core.scores

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** A day's bounds on both phones, over the clock changes. :app's SharedHelpersTest has the same with java.time. */
class DaysTest {
    private val berlin = TimeZoneContext.System.get("Europe/Berlin")
    private fun at(s: String) = Instant.parse(s).epochSeconds

    @Test fun anOrdinaryDayIs24Hours() {
        val d = LocalDate(2026, 6, 10)
        assertEquals(at("2026-06-09T22:00:00Z"), Days.start(d, berlin))
        assertEquals(24 * 3600L, Days.end(d, berlin) - Days.start(d, berlin))
    }

    @Test fun theDayTheClocksGoForwardIs23Hours() {
        val d = LocalDate(2026, 3, 29)
        val start = Days.start(d, berlin)
        assertEquals(23 * 3600L, Days.end(d, berlin) - start)
        for (t in listOf(start, start + 2 * 3600, Days.end(d, berlin) - 1)) {
            assertEquals(start, Days.start(t, berlin))
            assertEquals(Days.end(d, berlin), Days.end(t, berlin))
            assertEquals(d, Days.date(t, berlin))
        }
        assertEquals(LocalDate(2026, 3, 30), Days.date(Days.end(d, berlin), berlin))
    }

    @Test fun theDayTheClocksGoBackIs25Hours() {
        val d = LocalDate(2026, 10, 25)
        assertEquals(25 * 3600L, Days.end(d, berlin) - Days.start(d, berlin))
        assertEquals(Days.start(d, berlin), Days.start(at("2026-10-25T01:30:00Z"), berlin))
    }

    /** Santiago's clocks go from 00:00 to 01:00, so the day starts at 01:00. */
    @Test fun aDayWhoseMidnightIsSkippedStartsAtItsFirstMoment() {
        val santiago = TimeZoneContext.System.get("America/Santiago")
        val d = LocalDate(2025, 9, 7)
        assertEquals(at("2025-09-07T04:00:00Z"), Days.start(d, santiago))
        assertEquals(23 * 3600L, Days.end(d, santiago) - Days.start(d, santiago))
    }

    @Test fun theDatesWhoseMidnightIsInASpan() {
        val d = LocalDate(2026, 11, 3)
        val last = LocalDate(2026, 11, 5)
        val midnight = Days.start(d, berlin)
        assertEquals(d..last, DayKey.datesIn(midnight, Days.start(last, berlin), berlin))
        assertEquals(LocalDate(2026, 11, 4)..last, DayKey.datesIn(midnight + 1, Days.start(last, berlin) + 3600, berlin))
        assertTrue(DayKey.datesIn(midnight + 1, midnight + 2, berlin).isEmpty())
    }
}
