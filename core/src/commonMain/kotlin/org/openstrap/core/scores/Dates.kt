package org.openstrap.core.scores

import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

// Short names for the date sums the scores do everywhere.

internal fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)
internal fun LocalDate.plusDays(days: Long): LocalDate = plus(days, DateTimeUnit.DAY)
internal fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)
internal fun LocalDate.minusDays(days: Long): LocalDate = minus(days, DateTimeUnit.DAY)

internal fun nowSeconds(): Long = Clock.System.now().epochSeconds

/**
 * This time on [zone]'s clock in epoch seconds, as java.time has it: a time the clocks skip moves on by what they
 * skipped, and one that comes twice is the first of the two.
 */
internal fun LocalDateTime.epochSeconds(zone: TimeZone): Long = toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).epochSeconds
