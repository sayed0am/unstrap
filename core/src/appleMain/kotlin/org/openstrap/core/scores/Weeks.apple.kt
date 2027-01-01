package org.openstrap.core.scores

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSCalendar

/** Apple counts the days from Sunday, 1. */
internal actual fun phoneFirstDay(): DayOfWeek {
    val fromSunday = NSCalendar.currentCalendar.firstWeekday.toInt() - 1
    return DayOfWeek.entries.first { it.isoDayNumber % Weeks.DAYS == fromSunday }
}
