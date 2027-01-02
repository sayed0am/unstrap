package org.openstrap.app.presentation

import org.openstrap.ui.presentation.LoadBand
import org.openstrap.ui.presentation.LoadBands
import org.junit.Assert.assertEquals
import org.junit.Test
import org.openstrap.core.scores.WorkoutLoadBand

/** The chart's usual band and the Load tag agree on where usual ends. */
class LoadBandEdgesTest {
    @Test fun theShareIsTheDayBands() = assertEquals(LoadBands.BAND, WorkoutLoadBand.BAND)

    @Test fun aLoadOnAnEdgeIsUsualToTheTag() {
        val (low, high) = WorkoutLoadBand.edges(100f)!!
        assertEquals(LoadBand.Usual, LoadBands.of(low.toFloat(), 100f))
        assertEquals(LoadBand.Usual, LoadBands.of(high.toFloat(), 100f))
        assertEquals(LoadBand.Above, LoadBands.of(high + 1f, 100f))
    }
}
