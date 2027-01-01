package org.openstrap.ui.dashboard

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.openstrap.core.repositories.SleepNight
import org.openstrap.core.scores.DayStat
import org.openstrap.core.scores.History
import org.openstrap.core.scores.SleepHistory
import org.openstrap.core.scores.phoneZone

/** A day with the one [value]. */
private fun dayStat(day: LocalDate, value: Float) = DayStat(day, value, value, value, 1)

/**
 * The usual length of a night: mean ± 1 SD of the time asleep ([SleepNight.asleepSeconds]) of the [nights] ending
 * on [date] with a sleep, in seconds ([History.normal]). Null under [History.MIN_NORMAL_DAYS] such nights.
 */
fun sleepLengthNormal(nights: List<SleepNight>, date: LocalDate): History.Normal? = History.normal(
    nights.mapNotNull { n -> n.asleepSeconds?.toFloat()?.let { dayStat(n.date, it) } }, date,
)

/** A bedtime's usual band is never narrower than this either side: a few minutes later isn't news. */
const val BEDTIME_MIN_SPREAD_MINUTES = 30f

/**
 * Your usual bedtime as a band, in minutes after noon ([SleepHistory.minutesAfterNoon]): mean ± 1 SD of the main sleeps' starts of
 * the [nights] ending on [date] ([History.normal]), at least [BEDTIME_MIN_SPREAD_MINUTES] either side. Null under
 * [History.MIN_NORMAL_DAYS] nights with a sleep.
 */
fun bedtimeNormal(nights: List<SleepNight>, date: LocalDate, zone: TimeZone = phoneZone()): History.Normal? {
    val n = History.normal(
        nights.mapNotNull { night ->
            night.session?.let { SleepHistory.minutesAfterNoon(it.start, zone).toFloat() }?.let { dayStat(night.date, it) }
        },
        date,
    ) ?: return null
    val spread = maxOf(n.high - n.mean, BEDTIME_MIN_SPREAD_MINUTES)
    return n.copy(low = n.mean - spread, high = n.mean + spread)
}
