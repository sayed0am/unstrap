package org.openstrap.core.scores

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * What "a week" is everywhere in the app: it starts on the first day the phone is set to, Monday on most phones outside
 * the Americas and Sunday in the US, so "this week" is the same week on every screen.
 */
object Weeks {
    const val DAYS = 7

    /** The first day of the week on this phone. */
    fun firstDay(): DayOfWeek = phoneFirstDay()

    /** The first day of [date]'s week: [date] itself when it's [firstDay]. */
    fun start(date: LocalDate, firstDay: DayOfWeek = firstDay()): LocalDate =
        date.minus((date.dayOfWeek.isoDayNumber - firstDay.isoDayNumber).mod(DAYS), DateTimeUnit.DAY)

    /** The last day of [date]'s week. */
    fun end(date: LocalDate, firstDay: DayOfWeek = firstDay()): LocalDate = start(date, firstDay).plus(DAYS - 1, DateTimeUnit.DAY)

    /** The seven days of [date]'s week, first to last. */
    fun days(date: LocalDate, firstDay: DayOfWeek = firstDay()): List<LocalDate> =
        start(date, firstDay).let { s -> List(DAYS) { s.plus(it, DateTimeUnit.DAY) } }
}

internal expect fun phoneFirstDay(): DayOfWeek
