package org.openstrap.core.scores

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A week on both phones. :app's WeeksTest has the first day of each language. */
class WeeksTest {
    @Test fun theWeekHoldsTheDayWhicheverDayItStartsOn() {
        for (first in DayOfWeek.entries) for (i in 0..370) {
            val date = LocalDate(2026, 1, 1).plus(i, DateTimeUnit.DAY)
            val days = Weeks.days(date, first)
            assertEquals(first, days.first().dayOfWeek)
            assertEquals(7, days.distinct().size)
            assertTrue(date in days)
            assertEquals(days.first() to days.last(), Weeks.start(date, first) to Weeks.end(date, first))
        }
    }

    @Test fun aSundayStartsOneWeekAndEndsAnother() {
        val sunday = LocalDate(2026, 3, 29)
        assertEquals(sunday, Weeks.start(sunday, DayOfWeek.SUNDAY))
        assertEquals(LocalDate(2026, 3, 23), Weeks.start(sunday, DayOfWeek.MONDAY))
    }

    @Test fun thePhoneHasAFirstDay() {
        assertEquals(Weeks.firstDay(), Weeks.start(LocalDate(2026, 11, 13)).dayOfWeek)
    }
}
