package org.openstrap.app.presentation

import org.jetbrains.compose.resources.StringResource
import org.openstrap.core.scores.Workouts
import org.openstrap.core.scores.today
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.phoneLocale
import kotlinx.datetime.LocalDate
import org.openstrap.core.today.Moment
import org.openstrap.ui.words.*

/**
 * The header's title for [date] on Today, by [DayWords]: "Today", "Yesterday", the weekday within the week ("Tuesday"),
 * then the date ("Tue 21 Oct").
 */
fun dayTitle(date: LocalDate, today: LocalDate = today(), locale: PhoneLocale = phoneLocale()): String =
    DayWords.relative(date, today, locale)

/**
 * The header's title on Today (spec 3.1): the [moment] for today, [dayTitle] for a past day, which keeps its name.
 * During a workout it's the sport ("Running"), after one it names it when it can ("After your ride"): [sportType] is
 * the one recording, or the last one done.
 */
fun todayTitle(
    moment: Moment, date: LocalDate, sportType: Int? = null, today: LocalDate = today(), locale: PhoneLocale = phoneLocale(),
    strings: Strings = Strings.app,
): String =
    if (date < today) dayTitle(date, today, locale) else when (moment) {
        Moment.During -> sportType?.let { sportDoing(it, strings) } ?: strings.get(Res.string.core_header_during_workout)
        Moment.After -> sportType?.let { sportNoun(it, strings) }?.let { strings.format(Res.string.core_header_after_sport, it) }
            ?: strings.get(Res.string.core_header_after_workout)
        Moment.WorkoutWindow -> strings.get(Res.string.core_header_workout_window)
        Moment.Waking -> strings.get(Res.string.core_header_waking)
        Moment.Night -> strings.get(Res.string.core_header_night)
        Moment.Evening -> strings.get(Res.string.core_header_evening)
        Moment.Midday -> strings.get(Res.string.core_header_midday)
    }

/**
 * The sports with a short noun, each with its noun ("run"), what you're doing in it ("Running"), the workout window's
 * sentence ("You usually run around now.") and the evening list's item ("a run").
 */
private enum class ShortSport(
    val noun: StringResource, val doing: StringResource, val usually: StringResource, val one: StringResource,
) {
    Run(
        Res.string.core_header_sport_run, Res.string.core_header_doing_run, Res.string.core_today_window_usually_run,
        Res.string.core_today_evening_one_run,
    ),
    Walk(
        Res.string.core_header_sport_walk, Res.string.core_header_doing_walk, Res.string.core_today_window_usually_walk,
        Res.string.core_today_evening_one_walk,
    ),
    Ride(
        Res.string.core_header_sport_ride, Res.string.core_header_doing_ride, Res.string.core_today_window_usually_ride,
        Res.string.core_today_evening_one_ride,
    ),
    Swim(
        Res.string.core_header_sport_swim, Res.string.core_header_doing_swim, Res.string.core_today_window_usually_swim,
        Res.string.core_today_evening_one_swim,
    ),
    Hike(
        Res.string.core_header_sport_hike, Res.string.core_header_doing_hike, Res.string.core_today_window_usually_hike,
        Res.string.core_today_evening_one_hike,
    ),
    Row(
        Res.string.core_header_sport_row, Res.string.core_header_doing_row, Res.string.core_today_window_usually_row,
        Res.string.core_today_evening_one_row,
    ),
}

// Sport ids as the strap numbers them, read here only, so naming each would add nothing.
@Suppress("MagicNumber")
private fun shortSport(sportType: Int): ShortSport? = when (sportType) {
    1, 2, 11 -> ShortSport.Run
    3, 40, 215 -> ShortSport.Walk
    4, 8, 143 -> ShortSport.Ride
    6, 7 -> ShortSport.Swim
    15, 224 -> ShortSport.Hike
    23 -> ShortSport.Row
    else -> null
}

/** A sport as a short noun ("run", "ride"), for "After your run", or null where none reads well, so it says "workout". */
internal fun sportNoun(sportType: Int, strings: Strings = Strings.app): String? = shortSport(sportType)?.let { strings.get(it.noun) }

/** The workout window's sentence for [sportType]: "You usually run around now.", or "work out" for any other sport or none. */
internal fun sportUsually(sportType: Int?, strings: Strings = Strings.app): String =
    strings.get(sportType?.let(::shortSport)?.usually ?: Res.string.core_today_window_usually_workout)

/** The verb of [sportType] for "You usually ___ around now": "run", "work out" for any other sport or none. */
internal fun sportVerb(sportType: Int?, strings: Strings = Strings.app): String = strings.get(
    when (sportType?.let(::shortSport)) {
        ShortSport.Run -> Res.string.core_today_window_verb_run
        ShortSport.Walk -> Res.string.core_today_window_verb_walk
        ShortSport.Ride -> Res.string.core_today_window_verb_ride
        ShortSport.Swim -> Res.string.core_today_window_verb_swim
        ShortSport.Hike -> Res.string.core_today_window_verb_hike
        ShortSport.Row -> Res.string.core_today_window_verb_row
        null -> Res.string.core_today_window_verb_workout
    },
)

/** One workout of [sportType] as an item of the evening list: "a run", or "a workout" for any other sport. */
internal fun sportOne(sportType: Int, strings: Strings = Strings.app): String =
    strings.get(shortSport(sportType)?.one ?: Res.string.core_today_evening_one_workout)

/** A sport as what you're doing ("Running"), for the header during it; its name where no verb reads well. */
internal fun sportDoing(sportType: Int, strings: Strings = Strings.app): String =
    shortSport(sportType)?.let { strings.get(it.doing) } ?: Workouts.sportName(sportType)
