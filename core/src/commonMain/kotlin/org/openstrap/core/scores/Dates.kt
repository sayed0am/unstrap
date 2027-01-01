package org.openstrap.core.scores

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

// Short names for the date sums the scores do everywhere.

internal fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)
internal fun LocalDate.plusDays(days: Long): LocalDate = plus(days, DateTimeUnit.DAY)
internal fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)
internal fun LocalDate.minusDays(days: Long): LocalDate = minus(days, DateTimeUnit.DAY)
