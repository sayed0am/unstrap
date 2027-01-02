package org.openstrap.core.workout

import kotlinx.coroutines.flow.StateFlow
import org.openstrap.core.scores.Route
import org.openstrap.core.scores.WorkoutRecorder

/** The workout being recorded, as what shows it reads it: where it is, and its figures as they come in. */
interface LiveWorkout {
    val state: StateFlow<WorkoutState>

    /** The fixes so far, empty without GPS. */
    val route: StateFlow<List<Route.Point>>

    /** What it has burned, null until it can be worked out. */
    val kcal: StateFlow<WorkoutRecorder.Kcal?>
    val stats: StateFlow<WorkoutRecorder.Stats?>

    /** Every live reading kept: epoch seconds and bpm. */
    val history: StateFlow<List<Pair<Long, Int>>>

    /** The last few minutes of them, at once as they arrive. */
    val recent: StateFlow<List<Pair<Long, Int>>>

    /** The seconds spent in each heart rate zone. */
    val zoneSeconds: StateFlow<List<Int>>
}
