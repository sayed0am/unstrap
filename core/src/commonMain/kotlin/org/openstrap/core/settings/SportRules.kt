package org.openstrap.core.settings

import kotlinx.datetime.LocalDate
import org.openstrap.core.scores.Workouts
import org.openstrap.core.scores.today

private const val SECONDS_A_MINUTE = 60L

fun UserProfile.age(date: LocalDate = today()): Int? = ageIn(date.year)

/** The group a sport's time comes from, by its family. */
fun AskToEndGroup.Companion.of(sportType: Int): AskToEndGroup = when (Workouts.family(sportType)) {
    Workouts.Family.MindBody -> AskToEndGroup.MindBody
    Workouts.Family.Games -> AskToEndGroup.Games
    else -> AskToEndGroup.Most
}

/** How long [sportType] waits still before the app asks, in seconds, or null when it doesn't ask. */
fun AskToEnd.stillSecondsFor(sportType: Int): Long? = if (!on) null else minutes(AskToEndGroup.of(sportType))?.let { it * SECONDS_A_MINUTE }
