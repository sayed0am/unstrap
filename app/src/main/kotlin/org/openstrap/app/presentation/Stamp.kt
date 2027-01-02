package org.openstrap.app.presentation

import kotlinx.datetime.daysUntil
import org.openstrap.core.scores.Days
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.phoneLocale
import kotlinx.datetime.TimeZone
import org.openstrap.ui.words.*

/**
 * A moment as the You pages write it (text rules T5): "10:42" today, "Yesterday 10:42", "Tue 10 Nov, 10:42", and with
 * the year when it is from an earlier one, "10 Nov 2025, 10:42". [now] and [epoch] in epoch seconds.
 */
object Stamp {
    fun of(
        epoch: Long, now: Long, zone: TimeZone, use24Hour: Boolean = ClockSetting.use24Hour, locale: PhoneLocale = phoneLocale(),
        strings: Strings = Strings.app,
    ): String {
        val clock = TimeOfDay.format(epoch, zone, use24Hour, locale)
        val date = Days.date(epoch, zone)
        val today = Days.date(now, zone)
        return when {
            date == today -> clock
            date.daysUntil(today) == 1 -> strings.format(Res.string.you_stamp_yesterday, clock)
            date.year == today.year -> strings.format(Res.string.you_stamp_dated, DayWords.short(date, locale), clock)
            else -> strings.format(Res.string.you_stamp_dated, DayWords.dayMonthYear(date, locale), clock)
        }
    }
}
