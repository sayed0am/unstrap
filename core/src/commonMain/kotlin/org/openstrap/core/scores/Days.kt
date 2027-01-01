package org.openstrap.core.scores

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A local day's bounds in epoch seconds. A day runs from its local midnight to the next one, which is 23 or 25 hours
 * on when the clocks change, so it's never `start + 86400`. Where a clock change skips midnight, the day starts at the
 * first moment it has.
 */
object Days {
    /** The local date [epoch] falls on in [zone]. */
    fun date(epoch: Long, zone: TimeZone): LocalDate = Instant.fromEpochSeconds(epoch).toLocalDateTime(zone).date

    /** The local midnight that starts [date]. */
    fun start(date: LocalDate, zone: TimeZone): Long = date.atStartOfDayIn(zone).epochSeconds

    /** The local midnight after [date], the first second not in it. */
    fun end(date: LocalDate, zone: TimeZone): Long = start(date.plus(1, DateTimeUnit.DAY), zone)

    /** The local midnight that starts the day [epoch] falls in. */
    fun start(epoch: Long, zone: TimeZone): Long = start(date(epoch, zone), zone)

    /** The local midnight after the day [epoch] falls in, the first second not in it. */
    fun end(epoch: Long, zone: TimeZone): Long = end(date(epoch, zone), zone)
}
