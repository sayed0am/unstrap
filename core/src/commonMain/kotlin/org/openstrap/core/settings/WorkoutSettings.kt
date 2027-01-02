package org.openstrap.core.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.openstrap.core.scores.HeartZones
import org.openstrap.core.scores.SportSettings
import org.openstrap.core.scores.Workouts

/**
 * The side of Ready's Outdoor or Indoor switch you last chose, per sport (spec 6.3), by the sport's key
 * ([Workouts.Sides.outdoor]), true for indoor. Sports never switched aren't in it.
 */
val SettingsStore.workoutSides: Flow<Map<Int, Boolean>> get() = workoutSidesText.map(Workouts::parseSides).distinctUntilChanged()

suspend fun SettingsStore.setWorkoutSide(sport: Int, indoor: Boolean) =
    updateWorkoutSidesText { Workouts.formatSides(Workouts.parseSides(it) + (sport to indoor)) }

/**
 * What Ready was set to the last time each sport started (workouts spec 4), by the sport's tile
 * ([Workouts.tileType]). Sports never started aren't in it.
 */
val SettingsStore.sportSettings: Flow<Map<Int, SportSettings>>
    get() = sportSettingsText.map { all -> all.mapValues { SportSettings.parse(it.value) } }.distinctUntilChanged()

suspend fun SettingsStore.setSportSettings(sport: Int, settings: SportSettings) =
    setSportSettingsText(Workouts.tileType(sport), settings.encode())

/** Your heart rate zones, one set for every sport; [HeartZones.STANDARD] until moved. */
val SettingsStore.heartZones: Flow<HeartZones>
    get() = heartZonesText.map { HeartZones.parse(it) ?: HeartZones.STANDARD }.distinctUntilChanged()

/**
 * Stores [zones] ([HeartZones.STANDARD] clears them). What reads zones follows [heartZones], so they're in use once
 * stored, and a write that fails leaves the ones in use as they are on disk.
 */
suspend fun SettingsStore.setHeartZones(zones: HeartZones) = setHeartZonesText(if (zones.standard) null else zones.encode())
