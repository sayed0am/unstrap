package org.openstrap.core.scores

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.WeighIn
import org.openstrap.core.settings.UserProfile

/**
 * The rules of the weight log, apart from where it is kept. Your weight is the newest weigh-in, by the time it was
 * taken, and a day's weight is the newest one up to the end of that day. Every list is newest first, the removed ones
 * left out ([HealthDao.weighIns]).
 */
object Weights {
    /** The weights the log takes, typed or read: what the wheels offer. */
    val RANGE_KG = 25f..300f

    /** The weigh-in in force on [day]: the newest up to its end, or for a day before them all the first one. */
    fun on(entries: List<WeighIn>, day: LocalDate, zone: TimeZone): WeighIn? {
        val end = Days.end(day, zone)
        return entries.firstOrNull { it.time < end } ?: entries.lastOrNull()
    }

    /**
     * The epoch days from the first to the last whose weight differs between [before] and [after], null when none does.
     * Also null once the log is empty: with no weight there are no calories to work out, and the stored days stay.
     */
    @Suppress("ReturnCount") // each way out is a rule of its own
    fun changedDays(before: List<WeighIn>, after: List<WeighIn>, zone: TimeZone): LongRange? {
        if (after.isEmpty()) return null
        if (before.isEmpty()) return FIRST_DAY..LAST_DAY
        val starts = listOf(FIRST_DAY) + (before + after).map { Days.date(it.time, zone).toEpochDays() }.distinct().sorted()
        val changed = starts.indices.filter { i ->
            val day = LocalDate.fromEpochDays(starts[i])
            on(before, day, zone)?.kg != on(after, day, zone)?.kg
        }
        if (changed.isEmpty()) return null
        return starts[changed.first()]..(starts.getOrNull(changed.last() + 1)?.minus(1) ?: LAST_DAY)
    }

    /** Before any weigh-in and after any day there will be. */
    const val FIRST_DAY = 0L
    val LAST_DAY = LocalDate(9999, 12, 31).toEpochDays()
}

/** This profile with the weight it had on [day] ([Weights.on]), as it is while there are no weigh-ins. */
suspend fun UserProfile.on(day: LocalDate, dao: HealthDao, zone: TimeZone = phoneZone()): UserProfile =
    Weights.on(dao.weighInsOnce(), day, zone)?.let { copy(weightKg = it.kg) } ?: this
