package org.openstrap.app.data

import org.openstrap.app.data.Recovery.BACK_ON_MINUTES
import org.openstrap.app.data.Recovery.BACK_ON_SKIN_C
import org.openstrap.app.data.Recovery.Minute

/**
 * Whether the strap is really back on a wrist from minute [i] of [minutes]: the [BACK_ON_MINUTES] from there are all
 * worn ([off] is [notWorn]) and their median skin temperature is [BACK_ON_SKIN_C] or more. Lying on a table or in a
 * bag the strap logs heart rates it made up, for a minute or for hours, and can even report that it is worn; its skin
 * temperature stays at the room's. Without any temperature there the heart rate alone decides.
 */
internal fun Recovery.backOn(minutes: List<Minute>, off: BooleanArray, i: Int): Boolean {
    val end = i + BACK_ON_MINUTES
    // A gap still open where the data ends isn't "off" ([notWorn]), so heart rate must reach the stretch's last third.
    val worn = end <= minutes.size && (i until end).none { off[it] } && (end - BACK_ON_MINUTES / 3 until end).any { minutes[it].hr != null }
    if (!worn) return false
    val skin = Stats.median((i until end).mapNotNull { minutes[it].skin })
    return skin == null || skin >= BACK_ON_SKIN_C
}
