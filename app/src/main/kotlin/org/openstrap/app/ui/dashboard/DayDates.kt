package org.openstrap.app.ui.dashboard

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.core.scores.SleepHistory
import org.openstrap.ui.dashboard.ActivityHistory
import org.openstrap.ui.dashboard.CaloriesDay
import org.openstrap.ui.dashboard.DayScreenState
import org.openstrap.ui.dashboard.DayUiState
import org.openstrap.ui.dashboard.DayViewModel
import org.openstrap.ui.dashboard.GoalFacts
import org.openstrap.ui.dashboard.HeartPointsDay
import org.openstrap.ui.dashboard.RecoveryFailure
import org.openstrap.ui.dashboard.WeekLater

// The day's state in :ui with java.time dates, for the screens, which still use them. Each only converts.

/** Nights of sleep loaded for the week view and the in-sleep vitals' usual values. */
const val SLEEP_NIGHTS = SleepHistory.NIGHTS

/** The data layer's, kept under its old name for the screens. */
typealias SleepNight = org.openstrap.core.repositories.SleepNight

private fun <T> Map<kotlinx.datetime.LocalDate, T>.byJavaDay(): Map<LocalDate, T> = mapKeys { it.key.toJavaLocalDate() }

/** [DayUiState.date]. */
val DayUiState.javaDate: LocalDate get() = date.toJavaLocalDate()

/** [DayScreenState.date]. */
val DayScreenState.javaDate: LocalDate get() = date.toJavaLocalDate()

/** [RecoveryFailure.date]. */
val RecoveryFailure.javaDate: LocalDate get() = date.toJavaLocalDate()

fun ActivityHistory.heartPointsOn(day: LocalDate): Map<LocalDate, HeartPointsDay> = heartPointsOn(day.toKotlinLocalDate()).byJavaDay()

fun ActivityHistory.caloriesOn(day: LocalDate, from: LocalDate): Map<LocalDate, CaloriesDay>? =
    caloriesOn(day.toKotlinLocalDate(), from.toKotlinLocalDate())?.byJavaDay()

fun ActivityHistory.stepsFacts(day: LocalDate, value: Int, goal: Int): GoalFacts? = stepsFacts(day.toKotlinLocalDate(), value, goal)

/** [ActivityHistory.heartPointsDays]. */
val ActivityHistory.heartPointsDates: Set<LocalDate> get() = heartPointsDays.mapTo(HashSet()) { it.toJavaLocalDate() }

/** [WeekLater.active]. */
val WeekLater.activeByDay: Map<LocalDate, Int> get() = active.byJavaDay()

/** [WeekLater.asleepByMorning]. */
val WeekLater.asleepByJavaMorning: Map<LocalDate, Long> get() = asleepByMorning.byJavaDay()

fun DayViewModel.select(date: LocalDate) = select(date.toKotlinLocalDate())

fun DayViewModel.weekThrough(end: LocalDate): Flow<WeekLater> = weekThrough(end.toKotlinLocalDate())
