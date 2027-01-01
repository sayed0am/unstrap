package org.openstrap.app.ui.workout

import java.time.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.core.repositories.WorkoutSummaryData
import org.openstrap.ui.workout.WorkoutsViewModel

/** The data layer's summary, kept under its old name for the screens. */
typealias PhoneSummary = WorkoutSummaryData

/** [WorkoutsViewModel.dayMinuteHeartRate] with a java.time date, for the screens. */
suspend fun WorkoutsViewModel.dayMinuteHeartRate(date: LocalDate): List<Pair<Long, Int>> = dayMinuteHeartRate(date.toKotlinLocalDate())
