@file:Suppress("TooManyFunctions") // One short overload for each question the screens still ask with java.time.

package org.openstrap.app.data

import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import org.openstrap.core.db.CheckInRow
import org.openstrap.core.db.DailyCaloriesRow
import org.openstrap.core.db.DailyPai
import org.openstrap.core.repositories.DailyMetric
import org.openstrap.core.repositories.DayData
import org.openstrap.core.repositories.DayRepository
import org.openstrap.core.repositories.HealthRepository
import org.openstrap.core.repositories.LiveSteps
import org.openstrap.core.repositories.SleepNight
import org.openstrap.core.repositories.WorkoutRepository
import org.openstrap.core.scores.DayStat
import org.openstrap.core.scores.Healthspan
import org.openstrap.core.scores.RecoveryResult
import org.openstrap.core.settings.UserProfile
import org.openstrap.core.strap.StepTotals

// The repositories in :core with java.time dates and zones, for the code that still uses them. Each only converts.

private fun <T> Map<kotlinx.datetime.LocalDate, T>.byJavaDay(): Map<LocalDate, T> = mapKeys { it.key.toJavaLocalDate() }

/** [SleepNight.date]. */
val SleepNight.day: LocalDate get() = date.toJavaLocalDate()

fun DayRepository.day(date: LocalDate, isToday: Boolean): Flow<DayData> = day(date.toKotlinLocalDate(), isToday)

/** [DayRepository.daysWithData]. */
fun DayRepository.datesWithData(): Flow<Set<LocalDate>> = daysWithData().map { days -> days.mapTo(HashSet()) { it.toJavaLocalDate() } }

suspend fun DayRepository.recovery(date: LocalDate, profile: UserProfile): RecoveryResult = recovery(date.toKotlinLocalDate(), profile)

suspend fun DayRepository.healthspan(date: LocalDate, profile: UserProfile): Healthspan.Outcome =
    healthspan(date.toKotlinLocalDate(), profile)

fun DayRepository.dailyPai(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, DailyPai>> =
    dailyPai(from.toKotlinLocalDate(), to.toKotlinLocalDate()).map { it.byJavaDay() }

fun DayRepository.dailyCalories(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, DailyCaloriesRow>> =
    dailyCalories(from.toKotlinLocalDate(), to.toKotlinLocalDate()).map { it.byJavaDay() }

fun DayRepository.dailySteps(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Int>> =
    dailySteps(from.toKotlinLocalDate(), to.toKotlinLocalDate()).map { it.byJavaDay() }

suspend fun DayRepository.mostStepsBefore(date: LocalDate): Int? = mostStepsBefore(date.toKotlinLocalDate())

suspend fun HealthRepository.recovery(date: LocalDate, profile: UserProfile): RecoveryResult = recovery(date.toKotlinLocalDate(), profile)

suspend fun HealthRepository.usualBedtime(date: LocalDate): LocalTime? = usualBedtime(date.toKotlinLocalDate())?.toJavaLocalTime()

fun HealthRepository.checkIn(date: LocalDate): Flow<CheckInRow?> = checkIn(date.toKotlinLocalDate())

suspend fun HealthRepository.saveCheckIn(date: LocalDate, feeling: Int?) = saveCheckIn(date.toKotlinLocalDate(), feeling)

fun HealthRepository.daily(
    metric: DailyMetric, from: LocalDate, to: LocalDate, zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
): Flow<List<DayStat>> = daily(metric, from.toKotlinLocalDate(), to.toKotlinLocalDate(), zone.toKotlinTimeZone())

suspend fun WorkoutRepository.dayMinuteHeartRate(date: LocalDate): List<Pair<Long, Int>> = dayMinuteHeartRate(date.toKotlinLocalDate())

fun LiveSteps.today(date: LocalDate, history: Int, live: StepTotals?): Int = today(date.toKotlinLocalDate(), history, live)

fun LiveSteps.current(date: LocalDate, live: StepTotals?): StepTotals? = current(date.toKotlinLocalDate(), live)
