package org.openstrap.core.settings

import kotlin.concurrent.Volatile

/**
 * The system distances are written in: kilometres and metres, or miles and feet. It follows the profile's Metric and
 * Imperial choice and only changes what is shown. Stored distances, GPX and the Health Connect export stay metric.
 */
enum class UnitSystem(
    /** Metres in the unit a long distance, a split and a pace are counted in: a kilometre, a mile. */
    val splitMeters: Double,
) {
    Metric(METERS_PER_KM),
    Imperial(METERS_PER_MILE),
}

private const val METERS_PER_KM = 1000.0
private const val METERS_PER_MILE = 1609.344

/**
 * The [UnitSystem] in force, kept here so data code, widgets, notifications and tests can write a distance without a
 * Context, as the clock setting does for 12 or 24 hours. [SettingsStore] sets it from the
 * profile when the app starts and whenever the profile changes. Until then it's metric.
 */
object UnitSetting {
    @Volatile var system: UnitSystem = UnitSystem.Metric
}
