package org.openstrap.app.data.settings

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import java.time.Instant
import java.time.LocalDate
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.core.scores.HeartZones
import org.openstrap.core.scores.SportSettings
import org.openstrap.core.scores.Workouts
import org.openstrap.core.settings.AskToEnd
import org.openstrap.core.settings.AskToEndGroup
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.CallBuzz
import org.openstrap.core.settings.CallBuzzLength
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.UserProfile

// The app's side of the settings in :core: the file they are in, and what still needs java.time, the app's words or
// workout types that haven't moved.

private const val SECONDS_A_MINUTE = 60L

private val Context.dataStore by preferencesDataStore(name = "settings")

/** The app's settings, in its private storage. */
fun openSettings(context: Context): SettingsStore = SettingsStore(context.dataStore, strapName = "Helio Strap")

fun UserProfile.age(today: LocalDate = LocalDate.now()): Int? = ageIn(today.year)

/** The Sunday of the last Habit Age estimate opened ([SettingsStore.habitAgeSeenAsOf]). */
val SettingsStore.habitAgeSeenSunday: Flow<LocalDate?> get() = habitAgeSeenAsOf.map { it?.toJavaLocalDate() }

suspend fun SettingsStore.setHabitAgeSeen(sunday: LocalDate) = setHabitAgeSeen(sunday.toKotlinLocalDate())

/** The night whose bedtime buzz was sent or skipped last ([SettingsStore.bedtimeHandled]). */
val SettingsStore.bedtimeHandledNight: Flow<LocalDate?> get() = bedtimeHandled.map { it?.toJavaLocalDate() }

suspend fun SettingsStore.setBedtimeHandled(night: LocalDate) = setBedtimeHandled(night.toKotlinLocalDate())

/** When the bedtime buzz whose alarm is set comes, null for none ([SettingsStore.bedtimePlanned]). */
val SettingsStore.bedtimePlannedAt: Flow<Instant?> get() = bedtimePlanned.map { it?.toJavaInstant() }

suspend fun SettingsStore.setBedtimePlannedAt(at: Instant?) = setBedtimePlanned(at?.toKotlinInstant())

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

/** The group a sport's time comes from, by its family. */
fun AskToEndGroup.Companion.of(sportType: Int): AskToEndGroup = when (Workouts.family(sportType)) {
    Workouts.Family.MindBody -> AskToEndGroup.MindBody
    Workouts.Family.Games -> AskToEndGroup.Games
    else -> AskToEndGroup.Most
}

/** How long [sportType] waits still before the app asks, in seconds, or null when it doesn't ask. */
fun AskToEnd.stillSecondsFor(sportType: Int): Long? = if (!on) null else minutes(AskToEndGroup.of(sportType))?.let { it * SECONDS_A_MINUTE }

val BuzzPattern.label: String
    get() = Strings.app.get(
        when (this) {
            BuzzPattern.ONE_SHORT -> R.string.core_settings_buzz_single
            BuzzPattern.TWO_SHORT -> R.string.core_settings_buzz_double
            BuzzPattern.THREE_SHORT -> R.string.core_settings_buzz_triple
            BuzzPattern.ONE_LONG -> R.string.core_settings_buzz_long
        },
    )

val CallBuzz.label: String
    get() = Strings.app.get(
        when (this) {
            CallBuzz.STEADY -> R.string.core_settings_call_steady
            CallBuzz.PULSED -> R.string.core_settings_call_pulsed
            CallBuzz.GENTLE -> R.string.core_settings_call_gentle
        },
    )

/** "3 s", or "Until answered". */
val CallBuzzLength.label: String
    get() = seconds?.let { Strings.app.format(R.string.core_unit_seconds, it.toString()) }
        ?: Strings.app.get(R.string.core_settings_call_until_answered)
