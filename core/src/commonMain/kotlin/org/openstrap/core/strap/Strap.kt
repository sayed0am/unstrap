package org.openstrap.core.strap

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** A battery level in percent. [charging] is null when the strap doesn't say. */
data class Battery(val percent: Int, val charging: Boolean?)

/** The strap turned the app down: a wrong key, or something the person has to put right first. Trying again won't help. */
open class LoginRefusedException(message: String) : Exception(message)

/** The strap says it is time to sync: everything, or [only] the kinds it has news of, as [History.sync] takes them. */
data class SyncCall(val only: Set<Int>?)

/**
 * One connection to a strap: the basics every strap has, then the extras. The app calls [open], [logIn], and only then
 * the rest. It is made new for each connection, so it can keep what it learned about this one.
 */
interface Strap {
    /** True while the Bluetooth connection is up. */
    val connected: StateFlow<Boolean>

    /** Starts listening. Work that lasts as long as the connection runs in [scope]. */
    suspend fun open(scope: CoroutineScope)

    /** Proves the app may use the strap. Throws [LoginRefusedException] when it is turned down. */
    suspend fun logIn() = Unit

    /** Asks once what the rest needs to know, such as what the strap can do. Right after [logIn]. */
    suspend fun settle() = Unit

    /** The connection ended or is about to. Sends nothing. */
    fun close() = Unit

    /** Asks for the battery level. Null when the strap has none to give. */
    suspend fun battery(): Battery?

    /** Levels the strap sends by itself later. */
    val batteryChanges: Flow<Battery> get() = emptyFlow()

    /** The firmware version as the strap writes it. Null when it doesn't say. */
    suspend fun firmware(): String?

    // The extras. Each is null on a strap that can't do it, and the app then hides what needs it.

    val liveHeartRate: LiveHeartRate? get() = null

    val history: History? get() = null

    /** When the strap itself asks to be synced. It wakes an app that waits in the background. */
    val syncCalls: Flow<SyncCall> get() = emptyFlow()
}

/** A moment of live heart rate. */
data class HeartRateReading(
    /** Null when the strap says it has no reading, such as off the wrist. */
    val bpm: Int?,
    /** The time between the last beats in milliseconds, oldest first, from a strap that sends it. */
    val beatsMs: List<Double> = emptyList(),
)

/** Heart rate as it is measured, while someone is looking at it or recording a workout. */
interface LiveHeartRate {
    /**
     * Asks the strap for live heart rate and hands each reading to [onReading] until it is cancelled. Throws when the
     * strap won't. It doesn't tell the strap to stop: that is [stop], as a cancelled call can't send any more.
     */
    suspend fun stream(onReading: (HeartRateReading) -> Unit)

    /** Tells the strap to stop, after a [stream] that ended while the connection is still up. */
    suspend fun stop()
}
