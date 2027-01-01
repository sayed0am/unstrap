package org.openstrap.core.strap

import kotlinx.coroutines.flow.Flow

/** A setting with a number: its [value], null when the strap's can't be read as one, and the [choices] the strap offers. */
data class StrapChoice(val value: Int?, val choices: List<Int> = emptyList())

/**
 * The strap's own move reminder: a switch, the hours it watches, and a midday break it stays quiet in. Times are minutes
 * after midnight. [midday] is null on a strap without one.
 */
data class MoveReminder(val on: Boolean, val from: Int, val to: Int, val midday: Break?) {
    data class Break(val on: Boolean, val from: Int, val to: Int)
}

/** What a strap measures by itself and when it warns. Each is null on a strap that doesn't have it. */
data class HealthSettings(
    /** Minutes between two heart rate readings, 0 for off or [CONTINUOUS]. */
    val heartRateEvery: StrapChoice? = null,
    /** Warns above this many bpm, 0 for off. */
    val highHeartRate: StrapChoice? = null,
    /** Warns below this many bpm, 0 for off. */
    val lowHeartRate: StrapChoice? = null,
    /** Measures blood oxygen by itself. */
    val autoBloodOxygen: Boolean? = null,
    /** Warns below this percent, 0 for off. */
    val lowBloodOxygen: StrapChoice? = null,
    /** Offers its heart rate to other devices. */
    val shareHeartRate: Boolean? = null,
    val moveReminder: MoveReminder? = null,
) {
    companion object {
        /** [heartRateEvery] of a strap that never stops measuring. */
        const val CONTINUOUS = -1
    }
}

/** One change to [HealthSettings], in the same numbers. */
sealed interface HealthChange {
    data class HeartRateEvery(val minutes: Int) : HealthChange
    data class HighHeartRate(val bpm: Int) : HealthChange
    data class LowHeartRate(val bpm: Int) : HealthChange
    data class AutoBloodOxygen(val on: Boolean) : HealthChange
    data class LowBloodOxygen(val percent: Int) : HealthChange
    data class ShareHeartRate(val on: Boolean) : HealthChange
    data class Move(val reminder: MoveReminder) : HealthChange
}

/** A strap's own health settings. Both calls throw [StrapRefusal] when it isn't done. */
interface StrapHealthSettings {
    suspend fun read(): HealthSettings

    /** Makes [change], after a [read]. A strap whose settings hang together changes the others with it. */
    suspend fun change(change: HealthChange)

    /** All the settings again each time one changed on the strap, after a [read]. */
    val changes: Flow<HealthSettings>
}
