package org.openstrap.app.data

import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinDayOfWeek
import kotlinx.datetime.toKotlinLocalDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import org.openstrap.core.scores.Weeks as SharedWeeks

/** :core's [SharedWeeks], what "a week" is everywhere in the app, for the code that still uses java.time. */
object Weeks {
    const val DAYS = SharedWeeks.DAYS

    /** The first day of the week in [locale]. */
    fun firstDay(locale: Locale = Locale.getDefault()): DayOfWeek = WeekFields.of(locale).firstDayOfWeek

    fun start(date: LocalDate, firstDay: DayOfWeek = firstDay()): LocalDate =
        SharedWeeks.start(date.toKotlinLocalDate(), firstDay.toKotlinDayOfWeek()).toJavaLocalDate()

    fun end(date: LocalDate, firstDay: DayOfWeek = firstDay()): LocalDate =
        SharedWeeks.end(date.toKotlinLocalDate(), firstDay.toKotlinDayOfWeek()).toJavaLocalDate()

    fun days(date: LocalDate, firstDay: DayOfWeek = firstDay()): List<LocalDate> =
        SharedWeeks.days(date.toKotlinLocalDate(), firstDay.toKotlinDayOfWeek()).map { it.toJavaLocalDate() }
}
