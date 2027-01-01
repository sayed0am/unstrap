package org.openstrap.core.scores

import kotlin.math.roundToInt

/** Your usual heart rate drop in the first minute after a workout. */
object UsualDrop {
    /** It is the median of this many recent ones, once there are [MIN]. */
    const val OF = 10
    const val MIN = 3

    /** The median of the latest [OF] of [drops] (newest first), null with fewer than [MIN]. */
    fun of(drops: List<Int>): Int? {
        val recent = drops.take(OF).sorted()
        if (recent.size < MIN) return null
        val mid = recent.size / 2
        return if (recent.size % 2 == 1) recent[mid] else ((recent[mid - 1] + recent[mid]) / 2.0).roundToInt()
    }
}
