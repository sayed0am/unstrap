package org.openstrap.core.scores

import kotlinx.datetime.LocalDate

/** Max heart rate as the Heart rate zones page shows it: the [bpm], where it comes from, and the day it was [learnedOn]. */
data class MaxHeartRate(val bpm: Int, val source: Source, val learnedOn: LocalDate? = null) {
    enum class Source {
        /** You set it yourself ([org.openstrap.core.settings.UserProfile.maxHeartRate]). */
        Set,
        /** Your workouts went higher than the estimate, on two days that agree ([Recovery.observedPeak]). */
        Learned,
        /** Tanaka's estimate from your age. */
        Age,
        /** The strap's own value, from the Zepp profile. */
        Strap,
        /** Nothing to go on: 190. */
        Guess,
    }
}
