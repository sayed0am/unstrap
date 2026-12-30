package org.openstrap.straps.pretendhelio

import org.openstrap.protocol.ByteWriter
import org.openstrap.protocol.history.ActivityMode
import org.openstrap.protocol.history.HistoryDataType

/** What a pretend strap has recorded by now, ready to send. Type numbers are the Helio's own. */
interface PretendHistory {
    val types: Set<Int>

    /** The records of [type] from [since] on, each with its time and its bytes. */
    fun records(type: Int, since: Long): List<Pair<Long, ByteArray>>
}

/**
 * A strap worn day and night that goes on recording: a minute of activity each minute, and heart rate variability every
 * five minutes. The numbers are made up and follow the clock, so the same minute is the same each time it is asked for.
 */
class WornHistory(private val from: Long, private val now: () -> Long) : PretendHistory {
    override val types = setOf(HistoryDataType.ACTIVITY.code, HistoryDataType.HRV_RMSSD.code)

    override fun records(type: Int, since: Long): List<Pair<Long, ByteArray>> = when (type) {
        HistoryDataType.ACTIVITY.code -> times(since, MINUTE_S).map { it to minute(it) }
        HistoryDataType.HRV_RMSSD.code ->
            times(since, HRV_S).map { it to ByteWriter().u32(it).u8(ZONE).u8(HRV_MS + wave(it)).toByteArray() }
        else -> emptyList()
    }

    /** Whole steps of [step] seconds, up to the last one that is over. */
    private fun times(since: Long, step: Long): List<Long> {
        val first = (maxOf(from, since) + step - 1) / step * step
        return (first..now() - step step step).toList()
    }

    private fun minute(at: Long): ByteArray {
        val asleep = at % DAY_S / HOUR_S in NIGHT
        val state = if (asleep) ActivityMode.NREM else ActivityMode.SILENT
        val heartRate = (if (asleep) ASLEEP_BPM else AWAKE_BPM) + wave(at)
        return ByteWriter().u8(NIBBLE or state).u8(wave(at)).u8(0).u8(heartRate).u32(0).toByteArray()
    }

    private fun wave(at: Long) = (at / MINUTE_S % WAVE).toInt()

    private companion object {
        const val MINUTE_S = 60L
        const val HRV_S = 300L
        const val HOUR_S = 3_600L
        const val DAY_S = 86_400L

        /** Hours of the day in UTC. */
        val NIGHT = 19L..22L
        const val NIBBLE = 0x70
        const val WAVE = 12
        const val AWAKE_BPM = 70
        const val ASLEEP_BPM = 52
        const val HRV_MS = 40
        const val ZONE = 16
    }
}
