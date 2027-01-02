package org.openstrap.app.data.settings

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate
import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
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
