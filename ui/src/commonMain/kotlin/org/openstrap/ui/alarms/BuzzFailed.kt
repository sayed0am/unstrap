package org.openstrap.ui.alarms

import org.openstrap.core.catching

/** A buzz tried out from a page that didn't play. [reason] is the strap's own, null when it gave none. */
data class BuzzFailed(val reason: String?)

/** Runs [play], and says so when it failed. */
internal suspend fun buzzFailure(play: suspend () -> Unit): BuzzFailed? =
    catching { play() }.exceptionOrNull()?.let { BuzzFailed(it.message) }
