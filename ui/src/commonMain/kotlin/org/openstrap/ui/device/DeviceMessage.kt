package org.openstrap.ui.device

import org.openstrap.core.phone.BackupOutcome
import org.openstrap.core.phone.Restored

/** What something asked for on the Strap and You pages came to. The screen has the words. */
sealed interface DeviceMessage {
    /** The key pasted has [entered] letters and digits, not the 32 a key has. */
    data class KeyInvalid(val entered: Int) : DeviceMessage
    data object AddressInvalid : DeviceMessage

    /** Zepp sent no key for a strap. */
    data object NoKey : DeviceMessage
    data object SampleLoaded : DeviceMessage

    // The strap's own [reason] in the next ones, null when it gave none.
    data class FindFailed(val reason: String?) : DeviceMessage
    data class StopFindFailed(val reason: String?) : DeviceMessage
    data object Restarting : DeviceMessage
    data class RestartFailed(val reason: String?) : DeviceMessage

    data object CopySaved : DeviceMessage
    data class CopyNotSaved(val error: Throwable) : DeviceMessage
    data class CopyRestored(val restored: Restored) : DeviceMessage
    data class CopyNotRestored(val error: Throwable) : DeviceMessage

    /** The phone won't let the app keep writing to the folder picked. */
    data object FolderRefused : DeviceMessage
    data class BackedUp(val outcome: BackupOutcome) : DeviceMessage

    // The phone's health store, with how many [records] went across.
    data class HealthRestored(val records: Int) : DeviceMessage
    data class HealthNotRestored(val error: Throwable) : DeviceMessage
    data class HealthCopied(val records: Int) : DeviceMessage
    data class HealthNotCopied(val error: Throwable) : DeviceMessage
    data class HealthAutoOn(val records: Int) : DeviceMessage
    data class HealthAutoFailed(val error: Throwable) : DeviceMessage
    data class WeightNotRead(val error: Throwable) : DeviceMessage
}
