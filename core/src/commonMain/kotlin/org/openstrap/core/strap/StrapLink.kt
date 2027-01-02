package org.openstrap.core.strap

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** How the app's connection to the paired strap is. */
sealed interface ConnectionState {
    data object NotPaired : ConnectionState
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    /** Bluetooth is off on the phone, so nothing connects until it is on again. */
    data object BluetoothOff : ConnectionState
    data object Authenticating : ConnectionState
    data class Connected(val batteryPercent: Int?, val firmware: String?, val charging: Boolean = false) : ConnectionState
    /**
     * [keyRejected]: the strap refused the auth key, so retrying with the same key can't work. [retrying]: a reconnect
     * is scheduled, so it tries again by itself.
     */
    data class Failed(val reason: String, val keyRejected: Boolean = false, val retrying: Boolean = false) : ConnectionState
}

sealed interface SyncState {
    data object Idle : SyncState
    /** [progress] is the share of data types done (0 to 1), when known. [quiet]: it doesn't open the header's gap. */
    data class Running(val step: String, val progress: Float? = null, val quiet: Boolean = false) : SyncState
    data class Done(val atEpochSeconds: Long) : SyncState
    data class Failed(val reason: String) : SyncState
}

/**
 * When syncs last ran and how they ended, the one status the header chip, the Strap page, Today's stuck sync (spec 4.3)
 * and the widgets read. Epoch seconds. [lastSuccess] is the last full sync, and [failingSince] the first failure after
 * it, both kept across restarts (the app writes them); [lastAttempt] is null until a sync runs in this
 * process. [failingSince] is null while syncing works.
 */
data class SyncRecord(val lastSuccess: Long? = null, val lastAttempt: Long? = null, val failingSince: Long? = null) {
    /** A sync began at [now]. */
    fun attempted(now: Long): SyncRecord = copy(lastAttempt = now)

    /** A full sync finished well at [at]: the failure ends. A push's partial sync doesn't come here. */
    fun succeeded(at: Long): SyncRecord = SyncRecord(lastSuccess = at, lastAttempt = lastAttempt ?: at)

    /** A sync failed at [now]: the first failure after a good sync is when failing began. */
    fun failed(now: Long): SyncRecord = copy(lastAttempt = lastAttempt ?: now, failingSince = failingSince ?: now)

    /**
     * The record after the sync state moved from [previous] to [state] at [now]. Each step of a running sync is a new
     * [SyncState.Running], so only the first counts as an attempt. A failure seen without its running state (a state
     * flow can skip one) counts as an attempt of its own.
     */
    fun next(previous: SyncState, state: SyncState, now: Long): SyncRecord = when (state) {
        is SyncState.Running -> if (previous is SyncState.Running) this else copy(lastAttempt = now)
        is SyncState.Done -> SyncRecord(lastSuccess = state.atEpochSeconds, lastAttempt = lastAttempt ?: state.atEpochSeconds)
        is SyncState.Failed -> copy(
            lastAttempt = if (previous is SyncState.Running) lastAttempt ?: now else now,
            failingSince = failingSince ?: now,
        )
        SyncState.Idle -> this
    }
}

/** Details read from the strap at connect time. */
data class StrapInfo(
    val firmware: String?,
    val hardware: String?,
    val serial: String?,
    /** The strap offers the service firmware is sent through. */
    val dfuAvailable: Boolean,
    /** The strap can buzz until it is found. */
    val findDevice: Boolean = false,
    /** What else the strap's own code read at connect time. Only that code reads it. */
    val own: Any? = null,
    /** The strap can be restarted from the app. Known once [StrapLink.checkCanRestart] asked. */
    val canRestart: Boolean = false,
)

/** A strap seen while scanning. [rssi] is how strong its signal is, nearer to 0 for nearer. */
data class FoundStrap(val address: String, val name: String, val rssi: Int)

/**
 * The app's link to the paired strap, as the pages use it: how it is, and the few things they ask of it. What is asked
 * with a suspend function throws [StrapRefusal] when the strap says no or doesn't answer.
 */
interface StrapLink {
    val connection: StateFlow<ConnectionState>
    val sync: StateFlow<SyncState>

    /** When syncs last ran and how they ended, kept while the app runs, in the background too. */
    val syncRecord: StateFlow<SyncRecord>

    /** Once each time a sync ends, after everything it queued and the workout gap fill: for work that follows a sync. */
    val syncEnded: SharedFlow<Unit>

    /** Latest live heart-rate reading in bpm, or null when live HR is off. */
    val liveHeartRate: StateFlow<Int?>

    /** Versions and capabilities of the connected strap, or null before the first connect. */
    val info: StateFlow<StrapInfo?>

    /** True while Find strap is buzzing the strap. */
    val findingStrap: StateFlow<Boolean>

    fun connect()
    fun disconnect()

    /** A sync the user asked for (pull-to-refresh, the widget, the notification, Sync now). */
    fun syncNow()

    /** Reads whether the strap can be restarted, into [StrapInfo.canRestart]. Asked by the Strap page when it opens. */
    suspend fun checkCanRestart()

    /** Restarts the strap. The link drops and the usual reconnect brings it back. */
    suspend fun restartStrap()

    /** Find strap: buzzes until [stopFindingStrap], or until the strap stops by itself. */
    suspend fun findStrap()
    suspend fun stopFindingStrap()
}
