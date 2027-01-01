package org.openstrap.app.data

import org.openstrap.protocol.services.SportSession.State

/** What a recording workout does when the strap changes its session itself. */
enum class StrapAction { PAUSE, RESUME, END }

/** A recording workout and the strap's own session (0x0019). */
object StrapSession {
    /**
     * The answer to the strap changing its session's state itself, as Zepp's `uv60.i()` follows it: a pause or resume
     * only when it changes something, a stop ends the workout. Zepp leaves a start or an abandon alone, and so does this.
     */
    fun strapAction(state: State, paused: Boolean): StrapAction? = when (state) {
        State.PAUSE -> StrapAction.PAUSE.takeIf { !paused }
        State.RESUME -> StrapAction.RESUME.takeIf { paused }
        State.STOP -> StrapAction.END
        else -> null
    }

    /**
     * The state that closes the strap's session: STOP for a workout that is kept, ABANDON for one that isn't, so the
     * strap drops its record.
     */
    fun closingState(kept: Boolean) = if (kept) State.STOP else State.ABANDON
}
