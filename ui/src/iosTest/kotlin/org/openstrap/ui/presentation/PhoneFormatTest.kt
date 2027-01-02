package org.openstrap.ui.presentation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** The iPhone writes numbers and dates as Android does, which the app's own tests check on Android. */
class PhoneFormatTest {
    private val uk = PhoneLocale("en_GB")
    private val german = PhoneLocale("de_DE")
    private val day = LocalDate(2025, 10, 21)

    @Test
    fun numbersFollowTheLanguage() {
        assertEquals("23,410", groupedNumber(23_410, uk))
        assertEquals("23.410", groupedNumber(23_410, german))
        assertEquals("1.4", decimalNumber(1.4, 1, uk))
        assertEquals("1,4", decimalNumber(1.4, 1, german))
        assertEquals("1234.50", decimalNumber(1234.5, 2, PLAIN_LOCALE))
        assertEquals("8000", wholeNumber(8_000, uk))
        assertEquals("-3", wholeNumber(-3, uk))
    }

    @Test
    fun aHalfRoundsUp() {
        assertEquals("0.3", decimalNumber(0.25, 1, uk))
        assertEquals("3", decimalNumber(2.5, 0, uk))
    }

    @Test
    fun clocksKeepTwoDigits() {
        assertEquals("5:07", clockNumber(uk, 5, 7))
        assertEquals("1:02:03", clockNumber(uk, 1, 2, 3))
        assertEquals("07", wholeNumber(7, uk, digits = 2))
    }

    @Test
    fun datesFollowThePattern() {
        assertEquals("Tue 21 Oct", day.written("EEE d MMM", uk))
        assertEquals("Tue 21 Oct 2025", day.written("EEE d MMM yyyy", uk))
        assertEquals("October 2025", day.written("LLLL yyyy", uk))
        assertEquals("1 Jan 2027", LocalDate(2027, 1, 1).written("d MMM yyyy", uk))
    }

    @Test
    fun timesFollowThePattern() {
        assertEquals("22:05", LocalTime(22, 5).written("HH:mm", uk))
        assertEquals("10:05 PM", LocalTime(22, 5).written("h:mm a", PhoneLocale("en_US")))
        assertEquals("00:00", LocalTime(0, 0).written("HH:mm", uk))
    }

    @Test
    fun weekdaysAreTheRightOnes() {
        assertEquals("Monday", DayOfWeek.MONDAY.written(NameLength.Full, uk))
        assertEquals("Sun", DayOfWeek.SUNDAY.written(NameLength.Short, uk))
        assertEquals("S", DayOfWeek.SATURDAY.written(NameLength.Narrow, uk))
    }

    @Test
    fun theWeekStartsWhereTheRegionSays() {
        assertEquals(DayOfWeek.MONDAY, uk.firstDay())
        assertEquals(DayOfWeek.SUNDAY, PhoneLocale("en_US").firstDay())
        assertEquals(DayOfWeek.SATURDAY, PhoneLocale("ar_EG").firstDay())
    }

    @Test
    fun wordsAreFoundWithoutTheirMarks() {
        assertEquals("resting", "Résting".searchable())
        assertEquals("October", "october".startUpper(uk))
    }
}
