package org.openstrap.core.phone

import kotlinx.datetime.LocalDate
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.BackupFailure

/** How a backup that was asked for ended. */
sealed interface BackupOutcome {
    /** Written, as [name]. */
    data class Done(val name: String) : BackupOutcome

    /** A workout is recording: nothing written, try again later. */
    data object Recording : BackupOutcome

    /** Automatic backup is off. */
    data object Off : BackupOutcome
    data class Failed(val failure: BackupFailure) : BackupOutcome
}

/** What a restore brought back: how many [records], whether any of the [settings], and the rows it couldn't read. */
data class Restored(val records: Int, val settings: Boolean, val skipped: Int)

/** The backup folder's names as read on [today], the day the next backup is counted from; null until read. */
data class BackupFolder(val names: List<String> = emptyList(), val today: LocalDate? = null)

/**
 * Copies of everything the app keeps, in the phone's own files. A place is the phone's address for a file or folder the
 * user picked, as text.
 */
interface Backups {
    /** Writes every record and the settings to [place]. Throws what went wrong. */
    suspend fun saveCopy(place: String)

    /** Brings back from [place] what this phone is missing. Safe to run twice. Throws what went wrong. */
    suspend fun restoreCopy(place: String): Restored

    /** Starts automatic backup into [place]. False, with nothing changed, when the phone won't let the app keep it. */
    suspend fun chooseFolder(place: String): Boolean

    suspend fun setEvery(every: BackupEvery)

    /** What's in the backup folder now. */
    suspend fun folder(): BackupFolder

    /** Stops automatic backup and lets go of its folder. The backups already there stay. */
    suspend fun turnOff()

    /** One backup now, the automatic one's way. During a workout it waits for the end instead. */
    suspend fun backUpNow(): BackupOutcome
}
