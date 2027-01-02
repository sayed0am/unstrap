package org.openstrap.app.presentation

import org.jetbrains.compose.resources.StringResource
import org.openstrap.core.scores.rounded
import org.openstrap.ui.presentation.decimalNumber
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.phoneLocale
import org.openstrap.core.repositories.DailyMetric
import org.openstrap.ui.words.*

/**
 * A metric with its own detail screen: its title, unit, decimals shown, and the per-day series behind it. Stress has no
 * unit and blood oxygen's is the percent sign, the same in every language, so neither has a [unitId].
 */
enum class Metric(private val titleId: StringResource, private val unitId: StringResource?, val decimals: Int, val daily: DailyMetric) {
    HeartRate(Res.string.core_metric_heart_rate, Res.string.core_unit_bpm, 0, DailyMetric.HeartRate),
    RestingHr(Res.string.core_metric_resting_hr, Res.string.core_unit_bpm, 0, DailyMetric.RestingHr),
    Hrv(Res.string.core_metric_hrv, Res.string.core_unit_ms, 0, DailyMetric.SleepHrv),
    Spo2(Res.string.core_metric_spo2, null, 0, DailyMetric.Spo2),
    Stress(Res.string.core_metric_stress, null, 0, DailyMetric.Stress),
    SkinTemperature(Res.string.core_metric_skin_temperature, Res.string.core_unit_celsius, 1, DailyMetric.SkinTemperature),
    Breathing(Res.string.core_metric_breathing, Res.string.core_unit_breaths, 1, DailyMetric.Breathing),
    Steps(Res.string.core_metric_steps, Res.string.core_unit_steps, 0, DailyMetric.Steps),
    ;

    val title: String get() = Strings.app.get(titleId)

    val unit: String get() = when {
        unitId != null -> Strings.app.get(unitId)
        this == Spo2 -> "%"
        else -> ""
    }

    /**
     * [v] as this metric shows it: "13,860" steps, "36.5" °C, in [locale]'s digits and marks. A figure drawn in the dot
     * font passes [Units.DOT_LOCALE], since the font has only ASCII digits and a comma would read as a thousands mark.
     */
    fun format(v: Float, locale: PhoneLocale = phoneLocale()): String =
        if (this == Steps) Units.count(rounded(v).toLong(), locale) else decimalNumber(v, decimals, locale)

    /** [v] with its unit, wherever a value stands outside a labelled figure: "60 bpm", "57 ms", "98%", "799 steps". */
    fun formatWithUnit(v: Float, locale: PhoneLocale = phoneLocale()): String = when (unit) {
        "" -> format(v, locale)
        "%" -> format(v, locale) + unit
        else -> "${format(v, locale)} $unit"
    }

    /** A change from your normal, signed with a true minus (spec 2.3): "+0.2", "−0.3"; no sign is lost to rounding. */
    fun formatChange(d: Float, locale: PhoneLocale = phoneLocale()): String {
        val shown = format(kotlin.math.abs(d), locale)
        return (if (d < 0 && shown.any { it in '1'..'9' }) "\u2212" else "+") + shown
    }
}

/** How far back a metric detail looks: the selected day, or one value per day (per week, for a year). */
// Each range's length in days is its definition, read nowhere else.
@Suppress("MagicNumber")
internal enum class Range(private val labelId: StringResource, val days: Int) {
    Day(Res.string.core_metric_range_day, 1),
    Week(Res.string.core_metric_range_week, 7),
    Month(Res.string.core_metric_range_month, 30),
    Year(Res.string.core_metric_range_year, 365),
    ;

    val label: String get() = Strings.app.get(labelId)
}

/** Where a metric's number for a day comes from, which decides how its sentence talks about the day. */
internal enum class DaySource {
    /** From the night: breathing rate in sleep, and the strap's resting heart rate from your calmest stretch. */
    Night,

    /** The average of every reading dated that day: HRV, blood oxygen spot readings, skin temperature, stress. */
    Average,

    /** A running total or the latest reading: steps, heart rate. */
    SoFar,
}

internal fun daySource(metric: Metric): DaySource = when (metric) {
    Metric.Breathing, Metric.RestingHr -> DaySource.Night
    Metric.Hrv, Metric.Spo2, Metric.SkinTemperature, Metric.Stress -> DaySource.Average
    Metric.Steps, Metric.HeartRate -> DaySource.SoFar
}
