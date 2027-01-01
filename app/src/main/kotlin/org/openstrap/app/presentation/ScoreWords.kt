package org.openstrap.app.presentation

import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.core.scores.BodySignals
import org.openstrap.core.scores.CheckIn
import org.openstrap.core.scores.Healthspan
import org.openstrap.core.scores.SleepRegularity
import org.openstrap.core.scores.Strength
import org.openstrap.core.scores.Vo2max
import org.openstrap.core.scores.WorkoutTarget

// The words for what the scores return. The scores themselves hold none, so they can move to :core (docs/iphone-plan.md).

/** Its name for the push text, lower case: "resting heart rate". */
val BodySignals.Family.label: String
    get() = Strings.app.get(
        when (this) {
            BodySignals.Family.Cardiac -> R.string.core_body_family_cardiac
            BodySignals.Family.Thermal -> R.string.core_body_family_thermal
            BodySignals.Family.Respiratory -> R.string.core_body_family_respiratory
        },
    )

val SleepRegularity.Band.label: String
    get() = Strings.app.get(
        when (this) {
            SleepRegularity.Band.Irregular -> R.string.core_regularity_irregular
            SleepRegularity.Band.Fair -> R.string.core_regularity_fair
            SleepRegularity.Band.Regular -> R.string.core_regularity_regular
            SleepRegularity.Band.VeryRegular -> R.string.core_regularity_very_regular
        },
    )

val Healthspan.Habit.label: String
    get() = Strings.app.get(
        when (this) {
            Healthspan.Habit.Strength -> R.string.core_healthspan_habit_strength
            Healthspan.Habit.Vo2max -> R.string.core_healthspan_habit_vo2max
            Healthspan.Habit.Steps -> R.string.core_healthspan_habit_steps
            Healthspan.Habit.Regularity -> R.string.core_healthspan_habit_regularity
            Healthspan.Habit.RestingHr -> R.string.core_healthspan_habit_resting_hr
            Healthspan.Habit.TimeAsleep -> R.string.core_healthspan_habit_time_asleep
        },
    )

/** Why there is no Habit Age, as a sentence. */
val Healthspan.Withheld.reason: String
    get() = Strings.app.get(
        when (this) {
            Healthspan.Withheld.NoAge -> R.string.core_healthspan_withheld_no_age
            Healthspan.Withheld.Age -> R.string.core_healthspan_withheld_age
            Healthspan.Withheld.Sex -> R.string.core_healthspan_withheld_sex
            Healthspan.Withheld.Medication -> R.string.core_healthspan_withheld_medication
            Healthspan.Withheld.Learning -> R.string.core_healthspan_withheld_learning
            Healthspan.Withheld.RestingHr -> R.string.core_healthspan_withheld_resting_hr
            Healthspan.Withheld.Steps -> R.string.core_healthspan_withheld_steps
            Healthspan.Withheld.Regularity -> R.string.core_healthspan_withheld_regularity
            Healthspan.Withheld.Sleep -> R.string.core_healthspan_withheld_sleep
        },
    )

/** The worksheet's question, Jurca 2005 Figure 1 (shortened): the user's usual activity, in [Vo2max.SRPA_SCORES]'s order. */
val Vo2max.activityLevels: List<String>
    get() = listOf(
        R.string.core_vo2_activity_inactive, R.string.core_vo2_activity_light, R.string.core_vo2_activity_aerobic_low,
        R.string.core_vo2_activity_aerobic_mid, R.string.core_vo2_activity_aerobic_high,
    ).map(Strings.app::get)

private val CHECK_IN_LABELS = listOf(
    R.string.core_checkin_poor, R.string.core_checkin_low, R.string.core_checkin_ok,
    R.string.core_checkin_good, R.string.core_checkin_great,
)

fun CheckIn.label(feeling: Int): String = Strings.app.get(CHECK_IN_LABELS[feeling.coerceIn(MIN, MAX) - MIN])

/** The exercise list's built in lifts ([Strength.exerciseList]). */
val Strength.commonLifts: List<String>
    get() = listOf(
        R.string.core_strength_bench_press, R.string.core_strength_squat, R.string.core_strength_deadlift,
        R.string.core_strength_overhead_press, R.string.core_strength_barbell_row, R.string.core_strength_pull_up,
        R.string.core_strength_lat_pulldown, R.string.core_strength_romanian_deadlift, R.string.core_strength_hip_thrust,
        R.string.core_strength_leg_press, R.string.core_strength_lunge, R.string.core_strength_dumbbell_curl,
        R.string.core_strength_triceps_extension, R.string.core_strength_push_up, R.string.core_strength_dips,
        R.string.core_strength_plank,
    ).map(Strings.app::get)

/** "Zone 2", or "Zone 2 to 3". */
val WorkoutTarget.Zones.label: String
    get() = if (low == high) {
        Strings.app.format(R.string.core_coach_zone, low + 1)
    } else {
        Strings.app.format(R.string.core_coach_zones, low + 1, high + 1)
    }

val WorkoutTarget.Time.label: String get() = Strings.app.format(R.string.core_coach_minutes, seconds / 60)

val WorkoutTarget.Kcal.label: String get() = Strings.app.format(R.string.core_coach_kcal, kcal)
