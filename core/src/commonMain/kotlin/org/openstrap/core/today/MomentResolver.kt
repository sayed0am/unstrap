package org.openstrap.core.today

import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalDateTimeOffsetInfo
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.SleepHistory
import org.openstrap.core.scores.Stats
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.plusDays

/** The part of the day Today is shaped for (spec 4.1), highest priority first. */
enum class Moment { During, After, WorkoutWindow, Waking, Night, Evening, Midday }

/**
 * Which [Moment] it is now (spec 4.1). It only reads what the app already has (a recording, workouts, the night's
 * sleep and your usual bedtime) and works out nothing about the body. When moments overlap the first in [Moment]
 * wins.
 */
object MomentResolver {
    /** How long after waking the morning lasts, with Recovery as the Today hero; Charge leads after it. */
    const val WAKING_HOURS = 3
    private const val WAKING_SECONDS = WAKING_HOURS * 3600L

    /** How long a finished workout stays the moment. */
    const val AFTER_SECONDS = 2 * 3600L

    /** The workout window runs this long either side of your usual workout time. */
    const val WINDOW_MINUTES = 45

    /**
     * Night starts this long before your usual bedtime, and evening [EVENING_MINUTES] before it or at [EVENING_LATEST],
     * whichever is earlier, so a late bedtime doesn't keep Midday into the evening.
     */
    const val NIGHT_LEAD_MINUTES = 45
    const val EVENING_MINUTES = 180
    val EVENING_LATEST: LocalTime = LocalTime(18, 0)

    /** Night ends here, the morning after. */
    val NIGHT_ENDS: LocalTime = LocalTime(4, 0)

    /** The morning starts here when no main sleep ended today. */
    val WAKE_FALLBACK: LocalTime = LocalTime(5, 0)

    /** Bedtime when none is known yet. Evening then starts at [EVENING_LATEST], before the three hours ahead of it. */
    val BEDTIME_FALLBACK: LocalTime = LocalTime(22, 0)

    /** Usual workout time looks back this many days and needs at least [USUAL_WORKOUT_MIN] workouts. */
    const val USUAL_WORKOUT_DAYS = 28
    const val USUAL_WORKOUT_MIN = 3

    /** True once [now] is [WAKING_HOURS] past [wake] (epoch seconds). */
    fun wakingOver(now: Long, wake: Long): Boolean = now - wake >= WAKING_SECONDS

    /**
     * The moment at [now] for [day]. [lastWorkoutEnd] and [sleepEnd] (today's main sleep) are epoch seconds,
     * [workoutStarts] the start of every workout, phone or strap, for [usualWorkoutTime]. A past [day] is always
     * [Moment.Waking]: it shows how that day began.
     */
    fun resolve(
        now: Instant,
        zone: TimeZone,
        day: LocalDate,
        recording: Boolean,
        lastWorkoutEnd: Long?,
        sleepEnd: Long?,
        usualBedtime: LocalTime?,
        workoutStarts: List<Long>,
    ): Moment {
        val local = now.toLocalDateTime(zone)
        if (day < local.date) return Moment.Waking
        val t = now.epochSeconds
        val clock = local.time
        if (recording) return Moment.During
        if (lastWorkoutEnd != null && t >= lastWorkoutEnd && t - lastWorkoutEnd < AFTER_SECONDS) return Moment.After
        val usualWorkout = usualWorkoutTime(workoutStarts, now, zone)
        if (usualWorkout != null && inWindow(clock, usualWorkout)) return Moment.WorkoutWindow
        val wake = sleepEnd ?: local.date.atTime(WAKE_FALLBACK).epochSeconds(zone)
        if (t >= wake && !wakingOver(t, wake)) return Moment.Waking
        // Evening and night are read on a clock that starts at noon, so night runs on past midnight to 04:00.
        val bed = SleepHistory.minutesAfterNoon(usualBedtime ?: BEDTIME_FALLBACK)
        val nightEnds = SleepHistory.minutesAfterNoon(NIGHT_ENDS)
        val nightStarts = (bed - NIGHT_LEAD_MINUTES).coerceAtLeast(0)
        val m = SleepHistory.minutesAfterNoon(clock)
        if (m in nightStarts until nightEnds) return Moment.Night
        if (m in eveningStarts(bed) until minOf(nightStarts, nightEnds)) return Moment.Evening
        return Moment.Midday
    }

    /** How far ahead [nextChange] looks. Without a recording some moment always ends within a day. */
    const val NEXT_CHANGE_HORIZON_SECONDS = 2 * 86_400L

    /**
     * When the moment [resolve] gives at [now] next changes, from the same inputs and rules, for the Moment widget's
     * alarm (widgets spec 7). Null while [recording] (a recording has no known end, and its end updates the widget
     * anyway), for a past [day] (always [Moment.Waking]), and when nothing changes within
     * [NEXT_CHANGE_HORIZON_SECONDS].
     *
     * Past local midnight it reads the new day as Today does once the clock moves on: the day is the new date and
     * [sleepEnd], today's main sleep, no longer applies, so the morning starts at [WAKE_FALLBACK] until a sync brings
     * the night in (which updates the widgets on its own).
     *
     * Every instant where any rule can flip is a candidate, and the first candidate where [resolve] gives another
     * moment is the answer, so the two can't disagree: just before it the moment is still the one at [now].
     */
    fun nextChange(
        now: Instant,
        zone: TimeZone,
        day: LocalDate,
        recording: Boolean,
        lastWorkoutEnd: Long?,
        sleepEnd: Long?,
        usualBedtime: LocalTime?,
        workoutStarts: List<Long>,
    ): Instant? {
        val today = now.toLocalDateTime(zone).date
        if (recording || day < today) return null
        val t = now.epochSeconds
        val until = t + NEXT_CHANGE_HORIZON_SECONDS
        fun at(s: Long): Moment {
            val date = Days.date(s, zone)
            val later = date > day
            return resolve(
                Instant.fromEpochSeconds(s), zone, if (later) date else day, false, lastWorkoutEnd,
                if (later) null else sleepEnd, usualBedtime, workoutStarts,
            )
        }
        val current = at(t)
        return changeCandidates(t, until, zone, lastWorkoutEnd, sleepEnd, usualBedtime, workoutStarts)
            .firstOrNull { at(it) != current }?.let { Instant.fromEpochSeconds(it) }
    }

    /** Every instant in (from, until] where a rule in [resolve] can start or stop holding, in order. */
    private fun changeCandidates(
        from: Long, until: Long, zone: TimeZone, lastWorkoutEnd: Long?, sleepEnd: Long?, usualBedtime: LocalTime?,
        workoutStarts: List<Long>,
    ): List<Long> {
        val out = mutableListOf<Long>()
        // After a workout, and the morning after today's main sleep.
        lastWorkoutEnd?.let { out += it; out += it + AFTER_SECONDS }
        sleepEnd?.let { out += it; out += it + WAKING_SECONDS }
        // A workout start leaving the usual time's look-back changes the usual time, and so the window.
        val dropouts = workoutStarts.map { it + USUAL_WORKOUT_DAYS * 86_400L + 1 }.filter { it in from + 1..until }
        out += dropouts
        val first = Days.date(from, zone).minusDays(1)
        val last = Days.date(until, zone)
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()
        val midnights = days.map { Days.start(it, zone) }
        // The usual workout time follows the weekday, so it can move at each midnight and at each dropout.
        val usuals = (listOf(from) + midnights + dropouts)
            .mapNotNull { usualWorkoutTime(workoutStarts, Instant.fromEpochSeconds(it), zone) }.toSet()
        // Clock minutes where evening, night, the window and the fallback morning start or end.
        val bed = SleepHistory.minutesAfterNoon(usualBedtime ?: BEDTIME_FALLBACK)
        val minutes = buildSet {
            listOf(0, eveningStarts(bed), bed - NIGHT_LEAD_MINUTES, SleepHistory.minutesAfterNoon(NIGHT_ENDS))
                .forEach { add((it.coerceAtLeast(0) + 720).mod(1440)) }
            usuals.forEach { u ->
                val m = u.toSecondOfDay() / 60
                add((m - WINDOW_MINUTES).mod(1440)); add((m + WINDOW_MINUTES).mod(1440))
            }
        }
        out += midnights
        days.forEach { d ->
            val fallback = d.atTime(WAKE_FALLBACK).epochSeconds(zone)
            out += fallback; out += fallback + WAKING_SECONDS
            minutes.forEach { m ->
                // A clock time the clocks going back pass twice is a boundary both times.
                val local = d.atTime(LocalTime.fromSecondOfDay(m * 60))
                out += local.epochSeconds(zone); secondTime(local, zone)?.let { out += it }
            }
        }
        // The clocks going forward skip clock times: a boundary inside the gap passes at the jump.
        out += zone.transitionsAfter(Instant.fromEpochSeconds(from)).map { it.transitionInstant.epochSeconds }.takeWhile { it <= until }
        return out.filter { it in from + 1..until }.distinct().sorted()
    }

    /** When [local] comes the second time, as the clocks going back pass it twice. Null for any other time. */
    private fun secondTime(local: LocalDateTime, zone: TimeZone): Long? =
        (zone.offsetInfoFor(local) as? LocalDateTimeOffsetInfo.Overlap)?.let { local.toInstant(it.offsetAfter).epochSeconds }

    /**
     * Your usual workout time at [now]: the median start, as a clock time, of the workouts in the last
     * [USUAL_WORKOUT_DAYS] days on [now]'s weekday when there are [USUAL_WORKOUT_MIN] or more, else of all of them when
     * there are that many, else null (no workout window yet).
     */
    fun usualWorkoutTime(starts: List<Long>, now: Instant, zone: TimeZone): LocalTime? {
        val from = now.epochSeconds - USUAL_WORKOUT_DAYS * 86_400L
        val recent = starts.filter { it in from until now.epochSeconds }.map { Instant.fromEpochSeconds(it).toLocalDateTime(zone) }
        val weekday: DayOfWeek = now.toLocalDateTime(zone).dayOfWeek
        val sameDay = recent.filter { it.dayOfWeek == weekday }
        val pick = when {
            sameDay.size >= USUAL_WORKOUT_MIN -> sameDay
            recent.size >= USUAL_WORKOUT_MIN -> recent
            else -> return null
        }
        return Stats.median(pick.map { it.time.toSecondOfDay() / 60 })?.let { LocalTime.fromSecondOfDay(it.toInt() * 60) }
    }

    /** Within [WINDOW_MINUTES] either side of [usual], the end minute left out, across midnight too. */
    private fun inWindow(clock: LocalTime, usual: LocalTime): Boolean {
        val d = (clock.toSecondOfDay() / 60 - usual.toSecondOfDay() / 60 + 720).mod(1440) - 720
        return d in -WINDOW_MINUTES until WINDOW_MINUTES
    }

    /** Where evening starts on the noon clock for a [bed] on it: [EVENING_MINUTES] before it, [EVENING_LATEST] at the latest. */
    private fun eveningStarts(bed: Int): Int = minOf(bed - EVENING_MINUTES, SleepHistory.minutesAfterNoon(EVENING_LATEST)).coerceAtLeast(0)
}

/**
 * What [MomentResolver] reads, kept together for the Moment widget: it renders from these and schedules its next
 * update from the same ones.
 */
data class MomentInputs(
    val day: LocalDate,
    val recording: Boolean,
    val lastWorkoutEnd: Long?,
    val sleepEnd: Long?,
    val usualBedtime: LocalTime?,
    val workoutStarts: List<Long>,
) {
    fun resolve(now: Instant, zone: TimeZone): Moment =
        MomentResolver.resolve(now, zone, day, recording, lastWorkoutEnd, sleepEnd, usualBedtime, workoutStarts)

    fun nextChange(now: Instant, zone: TimeZone): Instant? =
        MomentResolver.nextChange(now, zone, day, recording, lastWorkoutEnd, sleepEnd, usualBedtime, workoutStarts)
}
