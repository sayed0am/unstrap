package org.openstrap.app.device

import kotlin.math.abs

/**
 * Picks one heart rate source when the strap sends several at once.
 *
 * - The live stream the app asked for, on the Helio the 0x0048 push ([offer]). It leads for every sport, as Zepp records
 *   it (`g0j.f`) and only shows the session frames (`h6v.g`). The Helio's has no contact field, and a user saw it stuck
 *   near 80 bpm off the arm.
 * - The `14` frames of a workout session on 0x0019, once a second ([offerSession]). Their layout changes with the sport,
 *   and read wrong they gave a rowing workout a counter for its heart rate (issue 150). So their number is only a
 *   fallback for when the live stream hasn't spoken for [LIVE_LEADS_MS], which would otherwise lose the readings. What
 *   they do say over it is 0: no reading, e.g. off the arm. That holds the live stream off for [OFF_ARM_MS] at a time.
 *
 * Both uses need frames that can be trusted: the plain layout with one mask, or a longer one once its number has
 * followed the live stream for [FRAMES_TO_TRUST] frames in a row. Rowing's longer one is read right (seen on the strap),
 * but other sports can have their own, and a misread field that is mostly 0 would silence a whole workout.
 *
 * Not thread safe: callers hold one lock around it. Times are in milliseconds from one clock.
 */
internal class HeartRateSources {
    sealed interface Decision {
        /** Show and record [bpm]. */
        data class Reading(val bpm: Int) : Decision
        /** The strap has no reading: show none, record nothing. */
        data object NoReading : Decision
        /** Another source is in charge: drop it. */
        data object Ignore : Decision
    }

    private var lastLive = Long.MIN_VALUE
    private var lastShown = Long.MIN_VALUE

    /** The last trusted session frame that said 0, until one with a heart rate comes. */
    private var offArmAt = Long.MIN_VALUE

    /** The last heart rate of the live stream, to check the session frames against. */
    private var liveBpm: Int? = null

    /** Session frames in a row that agreed with [liveBpm]; at [FRAMES_TO_TRUST] this workout's are trusted. */
    private var agreeing = 0

    /** A value of the live stream. [bpm] null with [noReading] false means it had no usable heart rate. */
    fun offer(bpm: Int?, noReading: Boolean, now: Long): Decision {
        val suppressed = fresh(offArmAt, OFF_ARM_MS, now)
        lastLive = now
        if (!suppressed) liveBpm = bpm
        return when {
            suppressed -> Decision.Ignore
            noReading -> none()
            bpm == null -> Decision.Ignore
            else -> shown(bpm, now)
        }
    }

    /** A session frame, its arguments as in [offer]. [plain] is true for a frame led by one mask. */
    fun offerSession(bpm: Int?, noReading: Boolean, plain: Boolean, now: Long): Decision {
        val live = fresh(lastLive, LIVE_LEADS_MS, now)
        if (agreeing < FRAMES_TO_TRUST && live) agreeing = if (agrees(bpm)) agreeing + 1 else 0
        if (!plain && agreeing < FRAMES_TO_TRUST) return Decision.Ignore
        return when {
            noReading -> {
                offArmAt = now
                none()
            }
            bpm == null -> Decision.Ignore
            else -> {
                offArmAt = Long.MIN_VALUE
                if (live) Decision.Ignore else shown(bpm, now)
            }
        }
    }

    private fun agrees(bpm: Int?): Boolean = liveBpm.let { bpm != null && it != null && abs(bpm - it) <= AGREES_BPM }

    private fun shown(bpm: Int, now: Long): Decision {
        lastShown = now
        return Decision.Reading(bpm)
    }

    private fun none(): Decision {
        lastShown = Long.MIN_VALUE
        return Decision.NoReading
    }

    /** True when a reading is shown but none came for [STALE_MS]: the shown number should go. */
    fun isStale(now: Long): Boolean = lastShown != Long.MIN_VALUE && !fresh(lastShown, STALE_MS, now)

    /** The shown reading has been cleared. */
    fun cleared() {
        lastShown = Long.MIN_VALUE
    }

    /** A new link or stream: nothing heard yet. What the session frames proved stands, as the workout goes on. */
    fun reset() {
        lastLive = Long.MIN_VALUE
        lastShown = Long.MIN_VALUE
        offArmAt = Long.MIN_VALUE
        liveBpm = null
    }

    /** A new workout, maybe of another sport: its session frames prove themselves again. */
    fun newWorkout() {
        agreeing = 0
        offArmAt = Long.MIN_VALUE
    }

    private fun fresh(at: Long, window: Long, now: Long) = at != Long.MIN_VALUE && now - at < window

    companion object {
        /** The live stream comes once a second; after this long without it the session frames stand in. */
        const val LIVE_LEADS_MS = 5_000L
        /** How long a session frame's 0 holds the live stream off; the frames come once a second. */
        const val OFF_ARM_MS = 5_000L
        /** Zepp's watchdog on the session frames is 10 s; a number older than this isn't shown. */
        const val STALE_MS = 10_000L
        const val AGREES_BPM = 10
        /** Longer than a counter of seconds takes to pass through [AGREES_BPM] either side of a heart rate (21). */
        const val FRAMES_TO_TRUST = 30
    }
}
