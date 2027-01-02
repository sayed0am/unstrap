package org.openstrap.core.workout

import org.openstrap.core.db.AppWorkout
import org.openstrap.core.db.AppWorkoutRound
import org.openstrap.core.db.AppWorkoutSet
import org.openstrap.core.scores.Phase
import org.openstrap.core.scores.Phases
import org.openstrap.core.scores.SportTypes
import org.openstrap.core.scores.Structure
import org.openstrap.core.scores.WorkoutRecorder

/** The workout in progress, as the screens, the notification and the recorder all see it. */
sealed interface WorkoutState {
    data object Idle : WorkoutState
    /**
     * [workout] as stored: its pauses, and [AppWorkout.pausedAt] while paused. Zones are shares of [maxHeartRate].
     * [endPrompt] is the end proposed by "Looks like you've stopped", while that question is open.
     */
    data class Recording(
        val workout: AppWorkout,
        val maxHeartRate: Int,
        val endPrompt: Long? = null,
        val inCar: Boolean = false,
        /** Strength: the sets so far, and when the rest under way ends (null when not resting). */
        val sets: List<AppWorkoutSet> = emptyList(),
        val restUntil: Long? = null,
        /** Strength: the exercise the next sets are of, null for numbered sets; and a log card after each set. */
        val exercise: String? = null,
        val logSets: Boolean = false,
        /** Strength: false when this workout was started with sets not tracked. */
        val trackSets: Boolean = true,
        /**
         * A structured workout ([Structure]): its rounds so far, which say the phase
         * ([Phases]), and the seconds added to the rest under way (+10 s).
         */
        val rounds: List<AppWorkoutRound> = emptyList(),
        val restExtra: Long = 0,
        /**
         * The parts whose last save to the database failed, each tracked on its own so one success can't hide another
         * failure. It records on in memory and the next change saves again, but a process death now would lose what is
         * unsaved.
         */
        val failing: Set<SavePart> = emptySet(),
        /**
         * End was tried and its save failed: the workout is still recording, and the live screen says "Not saved yet"
         * with Try again, which runs End again.
         */
        val endFailed: Boolean = false,
    ) : WorkoutState {
        /** Something isn't saved: the notification and the live screen say so. */
        val saveFailed: Boolean get() = endFailed || failing.isNotEmpty()

        /** This state with [part]'s last save [failed] or not, and the other parts as they were. */
        fun withSave(part: SavePart, failed: Boolean): Recording =
            if ((part in failing) == failed) this else copy(failing = if (failed) failing + part else failing - part)

        /** Parsed once per state, not on every read: the rounds' clock reads it each second. */
        val structure: Structure? by lazy { Structure.parse(workout.structure) }

        /** The phase now, by the workout's active time. */
        fun phase(now: Long): Phase? = structure?.let { s ->
            Phases.phase(s, rounds, { t -> WorkoutRecorder.activeSeconds(workout, minOf(t, now)) }, restExtra)
        }
        val paused: Boolean get() = workout.pausedAt != null
        val strength: Boolean get() = trackSets && workout.sportType in SportTypes.STRENGTH
        /** A set under way. */
        val inSet: Boolean get() = sets.lastOrNull()?.let { it.end == null } == true
        val resting: Boolean get() = restUntil != null

        /** The sets as the screens count them: the one under way counts, so set 1 reads 1 while it is being done. */
        val setsCounted: Int get() = sets.size

        /** The rounds (or reps) as the screens count them: the one under way counts, so round 1 reads 1 from its start. */
        val roundsCounted: Int get() = rounds.size
    }
    /**
     * Saved; its summary shows until it is dismissed. [preview] is a debug build opening the summary for a stored
     * workout: nothing live, and nothing written just by showing it.
     */
    data class Ended(val start: Long, val preview: Boolean = false) : WorkoutState
}

/** The parts of a recording workout that are saved separately, each with its own failure flag. */
enum class SavePart { Workout, Sets, Rounds, HeartRate }

/** A workout is in progress: recording, or ended with its summary still showing. */
val WorkoutState.inProgress: Boolean get() = this is WorkoutState.Recording || this is WorkoutState.Ended

/** What starting a workout came to. */
enum class StartResult { Started, AlreadyRecording, Failed }

/** What the phone knows of its GPS for the workout: not wanted, waiting for a first fix, fixes coming, or not available. */
enum class GpsState { Off, Searching, Fixed, Unavailable }

/**
 * The heart rate after a workout [start] ended at [end], for the summary's heart rate drop: what the strap sent, a
 * reading a second (epoch seconds, bpm), until [until].
 */
data class CalmDown(val start: Long, val end: Long, val until: Long, val readings: List<Pair<Long, Int>>) {
    companion object {
        /** How long the strap is listened to after the end, in seconds. */
        const val LASTS_S = 120L
    }
}
