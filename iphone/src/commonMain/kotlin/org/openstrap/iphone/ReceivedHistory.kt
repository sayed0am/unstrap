package org.openstrap.iphone

import org.openstrap.core.strap.BloodOxygenRecord
import org.openstrap.core.strap.BreathingRateRecord
import org.openstrap.core.strap.HeartRateRecord
import org.openstrap.core.strap.HistoryKeeper
import org.openstrap.core.strap.HrvRecord
import org.openstrap.core.strap.MinuteRecord
import org.openstrap.core.strap.RestingHeartRateRecord
import org.openstrap.core.strap.SkinTemperatureRecord
import org.openstrap.core.strap.SleepDayRecord
import org.openstrap.core.strap.StrapRecord
import org.openstrap.protocol.history.HistoryRecord
import org.openstrap.protocol.services.StrapReadiness

/** How much of one kind arrived, and from when to when, in seconds since 1970. */
data class ReceivedKind(val name: String, val records: Int, val first: Long?, val last: Long?)

/**
 * Counts what a sync hands over, until the app has its database. No reading is kept: only how many came, from when to
 * when, and which minutes of the last days are there. The strap keeps its history, so nothing is lost by it.
 */
class ReceivedHistory(private val saved: Saved) : HistoryKeeper {
    private val counts = LinkedHashMap<String, ReceivedKind>()

    /** For each hour, by the hours since 1970, a bit for each minute that arrived. The same minute twice counts once. */
    private val hours = HashMap<Long, Long>()

    init {
        saved[COUNTS]?.lines()?.forEach { line ->
            val fields = line.split(SEPARATOR)
            val name = fields.first()
            val numbers = fields.drop(1).map { it.toLongOrNull() }
            counts[name] = ReceivedKind(name, numbers.firstOrNull()?.toInt() ?: 0, numbers.getOrNull(1), numbers.getOrNull(2))
        }
        saved[HOURS]?.lines()?.forEach { line ->
            val (hour, minutes) = line.split(SEPARATOR).takeIf { it.size == 2 } ?: return@forEach
            hours[hour.toLongOrNull() ?: return@forEach] = minutes.toLongOrNull() ?: 0
        }
    }

    val kinds: List<ReceivedKind> get() = counts.values.toList()

    val total: Int get() = counts.values.sumOf { it.records }

    /** The start of the last minute that arrived. */
    val lastMinute: Long? get() = counts[MINUTES]?.last

    /** How many of the minutes from [from] up to [to] are here. */
    fun minutesBetween(from: Long, to: Long): Int = (from / MINUTE_S until to / MINUTE_S).count(::has)

    /** The longest stretches without a minute between [from] and [to], each with its start and its length in minutes. */
    fun gaps(from: Long, to: Long): List<Pair<Long, Int>> {
        val gaps = mutableListOf<Pair<Long, Int>>()
        var began: Long? = null
        for (minute in from / MINUTE_S..to / MINUTE_S) {
            val here = minute == to / MINUTE_S || has(minute)
            val start = began
            if (!here && start == null) began = minute
            if (here && start != null) {
                gaps += start * MINUTE_S to (minute - start).toInt()
                began = null
            }
        }
        return gaps.sortedByDescending { it.second }
    }

    private fun has(minute: Long): Boolean {
        val hour = hours[minute / MINUTES_AN_HOUR] ?: return false
        return hour shr (minute % MINUTES_AN_HOUR).toInt() and 1 == 1L
    }

    override suspend fun store(records: List<StrapRecord>, partialMinute: Long?) {
        for (r in records) {
            val name = nameOf(r)
            val at = timeOf(r)
            val before = counts[name] ?: ReceivedKind(name, 0, null, null)
            counts[name] = before.copy(
                records = before.records + 1,
                first = listOfNotNull(before.first, at).minOrNull(), last = listOfNotNull(before.last, at).maxOrNull(),
            )
            if (r is MinuteRecord) {
                val minute = r.time / MINUTE_S
                val hour = minute / MINUTES_AN_HOUR
                hours[hour] = (hours[hour] ?: 0) or (1L shl (minute % MINUTES_AN_HOUR).toInt())
            }
        }
        save()
    }

    private fun save() {
        val newest = hours.keys.maxOrNull() ?: 0
        hours.keys.removeAll { it <= newest - HOURS_KEPT }
        saved[HOURS] = hours.entries.joinToString("\n") { "${it.key}$SEPARATOR${it.value}" }
        saved[COUNTS] = counts.values.joinToString("\n") {
            listOf(it.name, it.records, it.first ?: "", it.last ?: "").joinToString(SEPARATOR)
        }
    }

    override suspend fun place(key: String): Long? = saved[PLACE + key]?.toLongOrNull()

    override suspend fun setPlace(key: String, time: Long) {
        saved[PLACE + key] = time.toString()
        val known = saved[PLACES]?.lines().orEmpty()
        if (key !in known) saved[PLACES] = (known + key).joinToString("\n")
    }

    override suspend fun firstMinuteAfter(time: Long): Long? = counts[MINUTES]?.first?.takeIf { it > time }

    /** Forgets everything, places too, so the next sync starts from the beginning. */
    fun clear() {
        saved[PLACES]?.lines()?.forEach { saved[PLACE + it] = null }
        for (name in listOf(PLACES, COUNTS, HOURS)) saved[name] = null
        counts.clear()
        hours.clear()
    }

    private fun nameOf(r: StrapRecord) = when (r) {
        is MinuteRecord -> MINUTES
        is HeartRateRecord -> "Heart rate"
        is HrvRecord -> "HRV ${r.measure}"
        is RestingHeartRateRecord -> "Resting heart rate"
        is BloodOxygenRecord -> "Blood oxygen"
        is SkinTemperatureRecord -> "Skin temperature"
        is BreathingRateRecord -> "Breathing rate"
        is SleepDayRecord -> "Sleep days"
        // The strap's own types go by their code's name: this is a test's list, not a screen people see.
        else -> r::class.simpleName ?: "Other"
    }

    private fun timeOf(r: StrapRecord): Long? = when (r) {
        is MinuteRecord -> r.time
        is HeartRateRecord -> r.time
        is HrvRecord -> r.time
        is RestingHeartRateRecord -> r.time
        is BloodOxygenRecord -> r.time
        is SkinTemperatureRecord -> r.time
        is BreathingRateRecord -> r.time
        is SleepDayRecord -> r.night?.start
        is StrapReadiness -> r.day
        is HistoryRecord -> r.timestamp
        else -> null
    }

    private companion object {
        const val MINUTES = "Minutes"
        const val COUNTS = "received"
        const val HOURS = "minutes"
        const val PLACE = "place."
        const val PLACES = "places"
        const val SEPARATOR = "|"
        const val MINUTE_S = 60L
        const val MINUTES_AN_HOUR = 60L
        const val HOURS_KEPT = 72
    }
}
