package org.openstrap.iphone

/** Where the connection is. */
enum class Stage {
    /** No strap was paired yet, or it was forgotten. */
    NO_STRAP,

    /** Bluetooth isn't on, or not allowed for the app: [StrapState.bluetooth] says which. */
    NO_BLUETOOTH,

    /** Searching for a strap to pair. */
    LOOKING,

    /** The strap is out of reach, or about to connect. */
    WAITING,
    LOGGING_IN,
    CONNECTED,

    /** The strap turned the key down. It isn't tried again. */
    REFUSED,
}

/** A sync that ended. */
data class SyncNote(
    /** Seconds since 1970. */
    val at: Long,
    val seconds: Int,
    val records: Int,
    val why: SyncReason,
    /** Whether the app was in the background when it began. */
    val background: Boolean,
    /** Null when all of it worked. */
    val problem: String?,
)

enum class SyncReason { ASKED, OPENED, CONNECTED, CATCH_UP, STRAP_PING, STRAP_NEWS }

/** All the screen shows. */
data class StrapState(
    val stage: Stage = Stage.NO_STRAP,
    val bluetooth: BluetoothState = BluetoothState.STARTING,
    val battery: Int? = null,
    val charging: Boolean = false,
    val firmware: String? = null,
    /** Live heart rate, while the screen is open. */
    val bpm: Int? = null,
    /** How far a running sync is, from 0 to 1. Null when none runs. */
    val syncProgress: Double? = null,
    /** The last syncs, the newest first. */
    val syncs: List<SyncNote> = emptyList(),
    val received: List<ReceivedKind> = emptyList(),
    /** Of the 1,440 minutes before the last one that arrived, how many are here. */
    val dayMinutes: Int = 0,
    val lastMinute: Long? = null,
)
