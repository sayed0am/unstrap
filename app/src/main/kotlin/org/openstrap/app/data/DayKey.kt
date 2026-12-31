package org.openstrap.app.data

import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.openstrap.core.scores.DayKey as SharedDayKey

/**
 * A stored day: its calendar date as the epoch second of that date's UTC midnight (3 Nov is 2026-11-03T00:00Z), the
 * same in every zone (item 17, user 2026-11-03). Rows keyed by a day keep their date after the phone changes zone,
 * where a local midnight would land on another date. Moments stay epoch seconds, and [Days] keeps the bounds of a day
 * in a zone. The key itself is :core's, with the date both phones have. This is the app's side, with java.time.
 */
object DayKey {
    const val SECONDS = SharedDayKey.SECONDS

    fun of(date: LocalDate): Long = SharedDayKey.of(date.toKotlinLocalDate())

    fun date(key: Long): LocalDate = SharedDayKey.date(key).toJavaLocalDate()

    /** The day [epoch] falls on in the phone's [zone]. */
    fun dayOf(epoch: Long, zone: ZoneId): LocalDate = Days.date(epoch, zone)

    /** The day [epoch] falls on where it happened, by its own [offset]: a Health Connect record's. */
    fun dayOf(epoch: Long, offset: ZoneOffset): LocalDate = Instant.ofEpochSecond(epoch).atOffset(offset).toLocalDate()

    /** An old key as its date in [zone], by the shared rule. Migration and old backups only. */
    fun fromLegacy(old: Long, zone: ZoneId): LocalDate = SharedDayKey.fromLegacy(old, zone.toKotlinTimeZone()).toJavaLocalDate()

    /** [date]'s local midnight in [zone], as the old keys had it: Health Connect ids and the backup's older columns. */
    fun legacyMidnight(date: LocalDate, zone: ZoneId): Long = Days.start(date, zone)

    /**
     * The dates whose local midnight in [zone] falls in [from, to]: what a read of moments `day BETWEEN from AND to`
     * gave when days were stored as local midnights, kept for the callers that still read a day table by a span of
     * moments. Empty when no midnight is in it.
     */
    fun datesIn(from: Long, to: Long, zone: ZoneId): ClosedRange<LocalDate> {
        val first = Days.date(from, zone).let { if (Days.start(it, zone) < from) it.plusDays(1) else it }
        return first..Days.date(to, zone)
    }
}
