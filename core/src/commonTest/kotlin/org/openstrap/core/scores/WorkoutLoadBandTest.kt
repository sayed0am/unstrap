package org.openstrap.core.scores

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WorkoutLoadBandTest {
    @Test fun edgesAreAQuarterEitherSideOfTheMedian() {
        assertEquals(75 to 125, WorkoutLoadBand.of(listOf(100, 90, 110, 100)))
    }

    @Test fun edgesRoundToWholeNumbers() {
        assertEquals(38 to 63, WorkoutLoadBand.edges(50f))
        assertEquals(15 to 26, WorkoutLoadBand.edges(20.4f))
    }

    @Test fun fewerThanThreeLoadsHaveNoBand() {
        assertNull(WorkoutLoadBand.of(listOf(100, 120)))
        assertNull(WorkoutLoadBand.of(listOf(null, 0, 100, 110)))
        assertNull(WorkoutLoadBand.of(emptyList()))
    }

    @Test fun missingAndZeroLoadsAreIgnored() {
        assertEquals(75 to 125, WorkoutLoadBand.of(listOf(null, 100, 0, 100, 100)))
    }

    @Test fun noUsualHasNoEdges() {
        assertNull(WorkoutLoadBand.edges(null))
        assertNull(WorkoutLoadBand.edges(0f))
    }
}
