package org.openstrap.core.scores

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** A [from, to] window in epoch seconds covering one local calendar day. */
data class DayWindow(val from: Long, val to: Long) {
    companion object {
        fun of(date: LocalDate, zone: TimeZone): DayWindow = DayWindow(Days.start(date, zone), Days.end(date, zone) - 1)
    }
}
