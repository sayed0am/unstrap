package org.openstrap.app.ui.glow

import androidx.compose.ui.graphics.vector.ImageVector
import org.openstrap.app.ui.dashboard.Detail
import org.openstrap.app.presentation.Metric
import org.openstrap.app.ui.dashboard.Score
import org.openstrap.ui.theme.AppIcons

/** A metric's row icon (spec 2.5, Grouped list), drawn in its ink. Hugeicons names in the comments. */
internal fun Metric.rowIcon(): ImageVector = when (this) {
    Metric.HeartRate, Metric.RestingHr -> AppIcons.Heart // Favourite
    Metric.Hrv -> AppIcons.Pulse01
    Metric.Spo2 -> AppIcons.Drop // Droplet
    Metric.Stress -> AppIcons.Brain02
    Metric.SkinTemperature -> AppIcons.ThermometerSimple // Thermometer
    Metric.Breathing -> AppIcons.Lungs
    Metric.Steps -> AppIcons.Footprints // FootPrints
}

/**
 * A score's row icon. Recovery, which the spec's table leaves out, takes its tab's icon; Active minutes a timer;
 * Heart points the heart, in its ink.
 */
internal fun Score.rowIcon(): ImageVector = when (this) {
    Score.Recovery -> AppIcons.Plant
    Score.Energy -> AppIcons.BatteryCharging // BatteryCharging01
    Score.Sleep, Score.Regularity, Score.Naps -> AppIcons.Moon // Moon02
    Score.HeartPoints -> AppIcons.Heart // Favourite
    Score.ActiveMinutes -> AppIcons.Timer
    Score.Load -> AppIcons.Barbell // Dumbbell01
    Score.Vo2Max -> AppIcons.FastWind
    Score.Recover -> AppIcons.Hourglass
    Score.Calories -> AppIcons.Fire
    Score.Distance -> AppIcons.Route01
}

/** The row icon for what a row opens, when it's a metric's; null for anything else. */
internal fun Detail.rowIcon(): ImageVector? = when (this) {
    is Detail.OfMetric -> metric.rowIcon()
    is Detail.OfScore -> score.rowIcon()
    Detail.Recovery -> Score.Recovery.rowIcon()
    Detail.Sleep -> Score.Sleep.rowIcon()
    // Habit Age and the workouts aren't in the spec's table: an age in years, and a runner apart from Load's barbell.
    Detail.Healthspan -> AppIcons.CalendarBlank
    Detail.AllWorkouts -> AppIcons.PersonSimpleRun
    else -> null
}
