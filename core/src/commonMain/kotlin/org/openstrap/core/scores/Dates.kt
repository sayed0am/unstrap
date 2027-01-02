package org.openstrap.core.scores

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

internal fun nowSeconds(): Long = Clock.System.now().epochSeconds

/**
 * This time on [zone]'s clock in epoch seconds, as java.time has it: a time the clocks skip moves on by what they
 * skipped, and one that comes twice is the first of the two.
 */
fun LocalDateTime.epochSeconds(zone: TimeZone): Long = toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).epochSeconds

internal fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** The zone the phone is in now. */
fun phoneZone(): TimeZone = TimeZoneContext.System.currentTimeZone()

fun today(zone: TimeZone = phoneZone()): LocalDate = Days.date(nowSeconds(), zone)

/** What the clock says at [epoch] in [zone]. */
fun clockTime(epoch: Long, zone: TimeZone): LocalTime = Instant.fromEpochSeconds(epoch).toLocalDateTime(zone).time

/** What the phone's clock says now in [zone]. */
fun clockNow(zone: TimeZone = phoneZone()): LocalTime = clockTime(nowSeconds(), zone)
