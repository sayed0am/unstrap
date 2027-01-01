package org.openstrap.core.scores

import kotlinx.datetime.LocalDate
import org.openstrap.core.db.DailyAggregate

/** One local day of a metric: the average (the total, for steps), lowest and highest sample, and how many samples. */
data class DayStat(val date: LocalDate, val value: Float, val min: Float, val max: Float, val count: Int) {
    companion object {
        fun parseDay(day: String): LocalDate? = runCatching { LocalDate.parse(day) }.getOrNull()

        fun of(row: DailyAggregate): DayStat? =
            parseDay(row.day)?.let { DayStat(it, row.value.toFloat(), row.min.toFloat(), row.max.toFloat(), row.count) }
    }
}
