package org.openstrap.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openstrap.protocol.services.SportSession.State

class StrapSessionTest {
    @Test
    fun theWorkoutFollowsTheStrapsOwnStateChanges() {
        assertEquals(StrapAction.PAUSE, StrapSession.strapAction(State.PAUSE, paused = false))
        assertNull(StrapSession.strapAction(State.PAUSE, paused = true))
        assertEquals(StrapAction.RESUME, StrapSession.strapAction(State.RESUME, paused = true))
        assertNull(StrapSession.strapAction(State.RESUME, paused = false))
        assertEquals(StrapAction.END, StrapSession.strapAction(State.STOP, paused = false))
        assertEquals(StrapAction.END, StrapSession.strapAction(State.STOP, paused = true))
        // Zepp leaves these alone.
        assertNull(StrapSession.strapAction(State.START, paused = false))
        assertNull(StrapSession.strapAction(State.ABANDON, paused = false))
    }

    @Test
    fun aWorkoutThatIsntKeptAbandonsTheStrapsSession() {
        assertEquals(State.STOP, StrapSession.closingState(kept = true))
        assertEquals(State.ABANDON, StrapSession.closingState(kept = false))
    }
}
