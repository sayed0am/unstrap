package org.openstrap.ui.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.openstrap.core.db.Workout
import org.openstrap.core.scores.WorkoutAnalysis

/** A workout's detail tells "no such workout" from "still loading", and each answer names its workout. */
class OpenedWorkoutTest {
    private fun analysis(start: Long) = WorkoutAnalysis(
        Workout(start, start + 600, 1, 600, 50, 140, 160, 90, null, null, null, null, null),
        start + 600, emptyList(), null, null, null, null, List(5) { 0 }, 190,
    )

    @Test fun `no workout at the key is missing and not loading`() {
        assertEquals(OpenedWorkout.Missing(100), OpenedWorkout.of(100, null))
        assertNotEquals(OpenedWorkout.Loading, OpenedWorkout.of(100, null))
    }

    @Test fun `a workout at the key is found`() {
        val a = analysis(100)
        assertEquals(OpenedWorkout.Found(a), OpenedWorkout.of(100, a))
    }

    @Test fun `a missing answer for one key is not the answer for another`() {
        assertNotEquals(OpenedWorkout.Missing(100), OpenedWorkout.Missing(200))
    }
}
