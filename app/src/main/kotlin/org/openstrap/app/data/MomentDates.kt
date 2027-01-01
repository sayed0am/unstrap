package org.openstrap.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinLocalTime
import kotlinx.datetime.toKotlinTimeZone
import org.openstrap.core.today.Moment
import org.openstrap.core.today.MomentInputs
import org.openstrap.core.today.MomentResolver

// What picks the layout of Today, in :core, with java.time dates and zones, for the code that still uses them. Each
// only converts.

@Suppress("LongParameterList") // As the resolver's own.
fun MomentResolver.resolve(
    now: Instant, zone: ZoneId, day: LocalDate, recording: Boolean, lastWorkoutEnd: Long?, sleepEnd: Long?,
    usualBedtime: LocalTime?, workoutStarts: List<Long>,
): Moment = momentInputs(day, recording, lastWorkoutEnd, sleepEnd, usualBedtime, workoutStarts).resolve(now, zone)

fun MomentResolver.usualWorkoutTime(starts: List<Long>, now: Instant, zone: ZoneId): LocalTime? =
    usualWorkoutTime(starts, now.toKotlinInstant(), zone.toKotlinTimeZone())?.toJavaLocalTime()

fun MomentInputs.resolve(now: Instant, zone: ZoneId): Moment = resolve(now.toKotlinInstant(), zone.toKotlinTimeZone())

fun MomentInputs.nextChange(now: Instant, zone: ZoneId): Instant? =
    nextChange(now.toKotlinInstant(), zone.toKotlinTimeZone())?.toJavaInstant()

/** [MomentInputs.usualBedtime]. */
val MomentInputs.bedtime: LocalTime? get() = usualBedtime?.toJavaLocalTime()

/** These inputs with [bedtime]. */
fun MomentInputs.withBedtime(bedtime: LocalTime?): MomentInputs = copy(usualBedtime = bedtime?.toKotlinLocalTime())

@Suppress("LongParameterList") // As [MomentInputs]'s own.
fun momentInputs(
    day: LocalDate, recording: Boolean, lastWorkoutEnd: Long?, sleepEnd: Long?, usualBedtime: LocalTime?, workoutStarts: List<Long>,
): MomentInputs =
    MomentInputs(day.toKotlinLocalDate(), recording, lastWorkoutEnd, sleepEnd, usualBedtime?.toKotlinLocalTime(), workoutStarts)
