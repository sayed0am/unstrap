package org.openstrap.app.presentation

import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.core.scores.Rewards

/** Each of [Rewards.BADGES]' title, by its id. */
private val TITLES = mapOf(
    "first_workout" to R.string.core_badge_first_workout,
    "first_10k_steps" to R.string.core_badge_first_10k_steps,
    "workouts_10" to R.string.core_badge_workouts_10,
    "workouts_50" to R.string.core_badge_workouts_50,
    "workouts_100" to R.string.core_badge_workouts_100,
    "workouts_500" to R.string.core_badge_workouts_500,
    "km_100" to R.string.core_badge_km_100,
    "km_500" to R.string.core_badge_km_500,
    "km_1000" to R.string.core_badge_km_1000,
    "steps_1m" to R.string.core_badge_steps_1m,
    "goal_first" to R.string.core_badge_goal_first,
    "goal_4" to R.string.core_badge_goal_4,
    "goal_12" to R.string.core_badge_goal_12,
    "goal_26" to R.string.core_badge_goal_26,
    "goal_52" to R.string.core_badge_goal_52,
    "first_run" to R.string.core_badge_first_run,
    "first_5k" to R.string.core_badge_first_5k,
    "first_10k" to R.string.core_badge_first_10k,
    "first_indoor" to R.string.core_badge_first_indoor,
    "first_log" to R.string.core_badge_first_log,
    "first_tabata" to R.string.core_badge_first_tabata,
    "first_reps" to R.string.core_badge_first_reps,
    "first_mind" to R.string.core_badge_first_mind,
    "first_game" to R.string.core_badge_first_game,
)

/** The letters on a badge's art, for the ones without a number: a translator may change them. */
private val LETTERS = mapOf(
    "first_run" to R.string.core_badge_art_run,
    "first_indoor" to R.string.core_badge_art_indoor,
    "first_log" to R.string.core_badge_art_log,
    "first_tabata" to R.string.core_badge_art_tabata,
    "first_reps" to R.string.core_badge_art_reps,
    "first_mind" to R.string.core_badge_art_mind,
    "first_game" to R.string.core_badge_art_game,
)

val Rewards.Badge.title: String get() = Strings.app.get(TITLES.getValue(id))

/** The short text on its art. */
val Rewards.Badge.short: String get() = LETTERS[id]?.let { Strings.app.get(it) } ?: art
