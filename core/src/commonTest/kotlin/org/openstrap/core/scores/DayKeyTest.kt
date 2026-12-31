package org.openstrap.core.scores

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals

/** A stored day's key, and old keys read back as dates. :app's DayKeyTest has the same with java.time. */
class DayKeyTest {
    private fun start(date: LocalDate, zone: String) = date.atStartOfDayIn(TimeZoneContext.System.get(zone)).epochSeconds

    @Test fun aKeyIsTheDatesUtcMidnight() {
        assertEquals(1_793_664_000L, DayKey.of(LocalDate(2026, 11, 3)))
        assertEquals(LocalDate(2026, 11, 3), DayKey.date(1_793_664_000L))
        assertEquals(LocalDate(1969, 12, 31), DayKey.date(-1))
    }

    /** Santiago's clocks change at midnight, so one day starts at 01:00. */
    @Test fun anOldKeyComesBackAsItsDateEveryDayOfTheYear() {
        for (zone in listOf("Asia/Dubai", "Europe/London", "America/New_York", "Pacific/Auckland", "Asia/Kathmandu", "America/Santiago")) {
            var date = LocalDate(2026, 1, 1)
            while (date.year == 2026) {
                assertEquals(date, DayKey.fromLegacy(start(date, zone), TimeZoneContext.System.get(zone)), "$date in $zone")
                date = date.plus(1, DateTimeUnit.DAY)
            }
        }
    }

    @Test fun anOldKeyFromAnotherZoneRoundsToTheNearestMidnight() {
        val date = LocalDate(2026, 1, 15)
        assertEquals(date, DayKey.fromLegacy(start(date, "Asia/Dubai"), TimeZoneContext.System.get("America/New_York")))
        assertEquals(date, DayKey.fromLegacy(start(date, "America/New_York"), TimeZoneContext.System.get("Asia/Dubai")))
        assertEquals(LocalDate(2026, 1, 14), DayKey.fromLegacy(start(date, "Pacific/Auckland"), TimeZoneContext.System.get("Europe/London")))
    }
}
