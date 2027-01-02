package org.openstrap.ui.alarms

import org.openstrap.ui.presentation.ClockSetting
import org.openstrap.ui.presentation.TimeOfDay
import org.openstrap.ui.presentation.Units
import kotlinx.datetime.LocalTime

/**
 * An alarm's time for the dot font, on the phone's clock: the digits ("6:40") and, on a 12 hour phone, the "AM" or
 * "PM" apart, since the font has no letters.
 */
fun dotClock(hour: Int, minute: Int, use24Hour: Boolean = ClockSetting.use24Hour): Pair<String, String?> {
    val text = TimeOfDay.format(LocalTime(hour, minute), use24Hour, Units.DOT_LOCALE)
    val space = text.indexOf(' ')
    return if (space < 0) text to null else text.substring(0, space) to text.substring(space + 1)
}
