package org.openstrap.core.repositories

import okio.BufferedSink
import okio.BufferedSource
import org.openstrap.core.phone.Restored

/**
 * The backup zip: every table and the settings. Each phone opens the file, and what goes in it and how it comes back is
 * the same on both. Throws what went wrong, for the page to word.
 */
interface BackupRepository {
    /** The whole zip, records and settings, into [to], which is closed. */
    suspend fun write(to: BufferedSink)

    /** A zip from [write] in [from], which is closed, restored into what this phone is missing. Safe to run twice. */
    suspend fun restore(from: BufferedSource): Restored
}
