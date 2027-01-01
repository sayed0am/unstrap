package org.openstrap.app.data

import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import java.time.LocalDate
import java.time.ZoneId
import org.openstrap.core.scores.Days as SharedDays

/** :core's [SharedDays], a local day's bounds in epoch seconds, for the code that still uses java.time. */
object Days {
    fun date(epoch: Long, zone: ZoneId): LocalDate = SharedDays.date(epoch, zone.toKotlinTimeZone()).toJavaLocalDate()

    fun start(date: LocalDate, zone: ZoneId): Long = SharedDays.start(date.toKotlinLocalDate(), zone.toKotlinTimeZone())

    fun end(date: LocalDate, zone: ZoneId): Long = SharedDays.end(date.toKotlinLocalDate(), zone.toKotlinTimeZone())

    fun start(epoch: Long, zone: ZoneId): Long = SharedDays.start(epoch, zone.toKotlinTimeZone())

    fun end(epoch: Long, zone: ZoneId): Long = SharedDays.end(epoch, zone.toKotlinTimeZone())
}
