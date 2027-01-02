package org.openstrap.app.ui.today

import org.openstrap.ui.activity.dayDistance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayDistanceTest {
    @Test
    fun ourFigureWinsOverTheStraps() {
        assertEquals(4200f, dayDistance(4200f, 5000)!!, 0f)
        assertEquals(0f, dayDistance(0f, 5000)!!, 0f)
    }

    @Test
    fun theStrapsFigureFillsInWithoutOurs() {
        assertEquals(5000f, dayDistance(null, 5000)!!, 0f)
        assertNull(dayDistance(null, null))
    }
}
