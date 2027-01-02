package org.openstrap.app.presentation

import org.openstrap.core.scores.rounded
import org.openstrap.ui.presentation.wholeNumber
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.phoneLocale
import kotlinx.datetime.TimeZone
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.SleepEdits
import org.openstrap.core.scores.Vo2max
import org.openstrap.core.settings.Goals
import org.openstrap.ui.words.*

/*
 * Text the data package used to write itself (audit finding A10). Data now hands over values only, and the screens
 * ask here for the words. The text is in res/values/strings_core_data.xml.
 */

/** A recovery contributor's line under its name in the score detail: "52 ms, +4% vs usual", "7 h 40 asleep". */
object RecoveryCopy {
    fun detail(d: Recovery.Detail, locale: PhoneLocale = phoneLocale(), strings: Strings = Strings.app): String = when (d) {
        is Recovery.Detail.Hrv ->
            strings.format(Res.string.core_data_recovery_hrv, whole(d.ms, locale), Signed.of(d.percentVsUsual, locale))
        is Recovery.Detail.RestingHr ->
            strings.format(Res.string.core_data_recovery_resting_hr, whole(d.bpm, locale), Signed.of(d.vsUsual, 0, locale))
        is Recovery.Detail.Asleep -> strings.format(Res.string.core_data_recovery_asleep, minutes(d.minutes, locale))
        is Recovery.Detail.SleepShortfall -> if (d.minutes == 0) strings.get(Res.string.core_data_recovery_no_shortfall)
        else strings.format(Res.string.core_data_recovery_shortfall, minutes(d.minutes, locale))
        is Recovery.Detail.LowestHeartRate ->
            strings.format(Res.string.core_data_recovery_lowest_hr, minutes(d.minutesBeforeWaking, locale))
        is Recovery.Detail.Temperature -> strings.format(Res.string.core_data_recovery_temperature, Signed.of(d.vsUsual, 1, locale))
        is Recovery.Detail.Breathing -> strings.format(Res.string.core_data_recovery_breathing, Signed.of(d.vsUsual, 1, locale))
        is Recovery.Detail.BloodOxygen -> strings.format(
            Res.string.core_data_recovery_blood_oxygen,
            whole(rounded(d.percent), locale),
            Signed.of(d.vsUsual, 1, locale),
        )
        is Recovery.Detail.Load -> strings.format(Res.string.core_data_recovery_load, whole(d.yesterday, locale), whole(d.usual, locale))
    }

    private fun whole(n: Int, locale: PhoneLocale) = wholeNumber(n, locale)

    private fun minutes(m: Int, locale: PhoneLocale) = Units.duration(m * Units.MINUTE, locale)
}

/** Why a sleep edit can't be saved ([SleepEdits.check]), as the edit sheet says it. */
object SleepEditCopy {
    fun text(
        p: SleepEdits.Problem,
        zone: TimeZone,
        use24Hour: Boolean = ClockSetting.use24Hour,
        locale: PhoneLocale = phoneLocale(),
        strings: Strings = Strings.app,
    ): String = when (p) {
        SleepEdits.Problem.WakeBeforeSleep -> strings.get(Res.string.core_data_edit_wake_before_sleep)
        is SleepEdits.Problem.TooShort ->
            strings.get(if (p.nap) Res.string.core_data_edit_nap_too_short else Res.string.core_data_edit_sleep_too_short)
        is SleepEdits.Problem.TooLong ->
            strings.get(if (p.nap) Res.string.core_data_edit_nap_too_long else Res.string.core_data_edit_sleep_too_long)
        SleepEdits.Problem.Future -> strings.get(Res.string.core_data_edit_future)
        SleepEdits.Problem.TooFarFromStrap -> strings.get(Res.string.core_data_edit_too_far)
        is SleepEdits.Problem.RunsInto -> strings.format(
            if (p.nap) Res.string.core_data_edit_runs_into_nap else Res.string.core_data_edit_runs_into_sleep,
            TimeOfDay.format(p.start, zone, use24Hour, locale),
        )
    }
}

/** The VO2max estimate's words: why there is none, and its FRIEND band. */
object Vo2maxCopy {
    fun reason(w: Vo2max.Withheld, strings: Strings = Strings.app): String = strings.get(
        when (w) {
            Vo2max.Withheld.Age -> Res.string.core_data_vo2_needs_age
            Vo2max.Withheld.Sex -> Res.string.core_data_vo2_needs_sex
            Vo2max.Withheld.Body -> Res.string.core_data_vo2_needs_body
            Vo2max.Withheld.Activity -> Res.string.core_data_vo2_needs_activity
            Vo2max.Withheld.Medication -> Res.string.core_data_vo2_medication
            Vo2max.Withheld.RestingHr -> Res.string.core_data_vo2_needs_resting_hr
        },
    )

    fun band(b: Vo2max.Friend.Band, strings: Strings = Strings.app): String = when (b) {
        Vo2max.Friend.Band.Below30 -> strings.get(Res.string.core_data_vo2_band_below_30)
        Vo2max.Friend.Band.P30to50 -> strings.get(Res.string.core_data_vo2_band_30_50)
        Vo2max.Friend.Band.P50to70 -> strings.get(Res.string.core_data_vo2_band_50_70)
        Vo2max.Friend.Band.P70to90 -> strings.get(Res.string.core_data_vo2_band_70_90)
        Vo2max.Friend.Band.Top10 -> strings.format(Res.string.core_data_vo2_band_top_10, TOP_BAND_PERCENT)
    }

    /** The top band's share of people, as its name says it. */
    private const val TOP_BAND_PERCENT = 10

    /** The estimate from your profile as a row's value: "40 to 45". */
    fun estimate(low: Int, high: Int, locale: PhoneLocale = phoneLocale()): String = Ranges.numbers(low, high, locale)

    /**
     * The estimate from your profile as a detail's hero: the low end in dots and the rest beside them, "40" and
     * "to 45 ml/kg/min", since the dots draw digits only and a range never takes a dash.
     */
    fun estimateHero(low: Int, high: Int, strings: Strings = Strings.app): Pair<String, String> =
        "$low" to strings.format(Res.string.core_data_vo2_estimate_rest, Units.count(high))
}

/** The goals sheet's words. */
object GoalCopy {
    /** "8,000 steps, 300 active kcal, 8 h sleep, 10 active hours", the numbers in the phone's language. */
    fun summary(g: Goals, locale: PhoneLocale = phoneLocale(), strings: Strings = Strings.app): String = strings.format(
        Res.string.core_data_goal_summary,
        Units.count(g.steps.toLong(), locale),
        Units.count(g.calories.toLong(), locale),
        Units.duration(g.sleepSeconds, locale),
        wholeNumber(g.activeHours, locale),
    )

    /** Under the calorie field when a typed value is outside [range]: "Pick a number from 200 to 3,000". */
    fun outOfRange(range: IntRange, locale: PhoneLocale = phoneLocale(), strings: Strings = Strings.app): String =
        strings.format(
            Res.string.core_data_goal_out_of_range,
            Units.count(range.first.toLong(), locale),
            Units.count(range.last.toLong(), locale),
        )
}
