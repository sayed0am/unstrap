package org.openstrap.core.strap

import kotlinx.coroutines.flow.Flow

/** The strap couldn't be asked, or said no. [message] is its reason, fit to show. */
class StrapRefusal(override val message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * One alarm the strap rings by itself. [slot] is its place on the strap. [days] has a bit for each day, [MONDAY] first;
 * 0 rings once, and [WORKDAYS] follows the strap's own calendar of workdays.
 */
data class StrapAlarm(
    val slot: Int,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val enabled: Boolean,
    /**
     * What else the strap keeps with this alarm, for the strap's own code alone. The app hands it back as it came, so
     * saving an alarm never loses it. Null for a new alarm.
     */
    val own: Any? = null,
) {
    init {
        require(hour in 0..LAST_HOUR && minute in 0..LAST_MINUTE) { "bad time $hour:$minute" }
        require(days in 0..EVERY_DAY || days == WORKDAYS) { "bad days $days" }
    }

    companion object {
        const val MONDAY = 0x01
        const val EVERY_DAY = 0x7F
        const val WEEKDAYS = 0x1F
        const val WEEKEND = 0x60
        const val WORKDAYS = 0x80

        private const val LAST_HOUR = 23
        private const val LAST_MINUTE = 59
    }
}

/** The alarms on a strap, and the [most] it can hold. */
data class AlarmsOnStrap(val most: Int, val alarms: List<StrapAlarm>)

/** A strap's own alarms, which ring without the phone. Every call throws [StrapRefusal] when it isn't done. */
interface StrapAlarms {
    suspend fun read(): AlarmsOnStrap

    /** Puts [alarm] in its slot: a free one when it [isNew], else over the alarm there. */
    suspend fun save(alarm: StrapAlarm, isNew: Boolean)

    suspend fun delete(alarm: StrapAlarm)

    suspend fun deleteAll()

    /** The alarms changed on the strap by themselves, such as a one-time alarm that switched itself off. */
    val changes: Flow<Unit>
}
