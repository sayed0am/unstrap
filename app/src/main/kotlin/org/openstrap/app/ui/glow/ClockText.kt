package org.openstrap.app.ui.glow

import org.openstrap.core.scores.phoneZone
import org.openstrap.app.presentation.TimeOfDay
import org.openstrap.app.presentation.Units

/** A time of day from [epoch] seconds in the phone's zone, "07:45" or "7:45 AM" by the phone's setting. */
internal fun clock(epoch: Long): String = TimeOfDay.format(epoch, phoneZone())

/** A length of time for a big figure: dot digits with the unit words between them, "7 h 40". Text uses [Units.duration]. */
internal fun clockDuration(seconds: Long): String = Units.clockDuration(seconds, Units.DOT_LOCALE)
