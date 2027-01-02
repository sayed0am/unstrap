package org.openstrap.app.ui.dashboard

import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.core.today.TodayCard

/** The card's name in Edit Today, in the app's language. Empty for the cards it doesn't list. */
val TodayCard.label: String get() = label()

/** [label] in [strings]. */
fun TodayCard.label(strings: Strings = Strings.app): String = when (this) {
    TodayCard.Suggestion -> strings.get(R.string.day_card_suggestion)
    TodayCard.Alerts -> strings.get(R.string.day_card_alerts)
    TodayCard.CheckIn -> strings.get(R.string.day_card_check_in)
    TodayCard.BodyMorning -> strings.get(R.string.day_card_body_morning)
    TodayCard.LastNight -> strings.get(R.string.day_card_last_night)
    TodayCard.HeartRate -> strings.get(R.string.day_card_heart_rate)
    TodayCard.Stress -> strings.get(R.string.day_card_stress)
    TodayCard.Activity -> strings.get(R.string.day_card_activity)
    TodayCard.Recovery -> strings.get(R.string.day_card_recovery)
    TodayCard.Charge -> strings.get(R.string.day_card_charge)
    TodayCard.LoadToday -> strings.get(R.string.day_card_load)
    TodayCard.Recover -> strings.get(R.string.day_card_recover)
    TodayCard.Workout -> strings.get(R.string.day_card_workout)
    TodayCard.Week -> strings.get(R.string.day_card_week)
    TodayCard.HabitAge -> strings.get(R.string.day_card_habit_age)
    TodayCard.StartWorkout -> strings.get(R.string.day_card_start_workout)
    TodayCard.Weight -> strings.get(R.string.day_card_weight)
    TodayCard.Hero, TodayCard.EditToday -> ""
}
