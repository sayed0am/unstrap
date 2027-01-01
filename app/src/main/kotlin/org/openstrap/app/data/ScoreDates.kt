package org.openstrap.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinDayOfWeek
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import org.openstrap.core.db.BadgeRow
import org.openstrap.core.db.WeekResult
import org.openstrap.core.scores.DayStat
import org.openstrap.core.scores.DayWindow
import org.openstrap.core.scores.History
import org.openstrap.core.scores.Rewards

// The scores in :core with java.time dates and zones, for the code that still uses them. Each only converts.

fun DayWindow.Companion.of(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): DayWindow =
    of(date.toKotlinLocalDate(), zone.toKotlinTimeZone())

/** A day with the one [value]. */
fun dayStat(day: LocalDate, value: Float): DayStat = DayStat(day.toKotlinLocalDate(), value, value, value, 1)

/** [DayStat.date]. */
val DayStat.day: LocalDate get() = date.toJavaLocalDate()

fun History.normal(stats: List<DayStat>, end: LocalDate, days: Int = History.NORMAL_DAYS): History.Normal? =
    normal(stats, end.toKotlinLocalDate(), days)

fun History.summary(stats: List<DayStat>, from: LocalDate, to: LocalDate): History.Summary? =
    summary(stats, from.toKotlinLocalDate(), to.toKotlinLocalDate())

fun History.weekly(stats: List<DayStat>, firstDay: DayOfWeek): List<DayStat> = weekly(stats, firstDay.toKotlinDayOfWeek())

fun Rewards.weekStart(date: LocalDate, firstDay: DayOfWeek): LocalDate = Weeks.start(date, firstDay)

fun Rewards.inARow(weeks: List<WeekResult>, thisWeek: LocalDate): Int = inARow(weeks, thisWeek.toKotlinLocalDate())

fun Rewards.goalAt(row: BadgeRow, weeks: List<WeekResult>, firstDay: DayOfWeek, zone: ZoneId): Int? =
    goalAt(row, weeks, firstDay.toKotlinDayOfWeek(), zone.toKotlinTimeZone())
