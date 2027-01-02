package org.openstrap.app.export

import org.openstrap.core.settings.BackupFailure
import java.io.IOException

/** Why a backup failed, from what Android threw. */
object BackupFailures {
    /** What an exception thrown while writing means for the user. */
    // An early return per cause reads as the list of causes it is.
    @Suppress("ReturnCount")
    fun classify(e: Throwable): BackupFailure {
        var t: Throwable? = e
        while (t != null) {
            if (t is SecurityException) return BackupFailure.PermissionLost
            val m = t.message.orEmpty()
            if ("ENOSPC" in m || "No space" in m || "EDQUOT" in m) return BackupFailure.NoSpace
            if (t is java.io.FileNotFoundException) return BackupFailure.FolderGone
            t = t.cause
        }
        return if (e is IOException) BackupFailure.CantWrite else BackupFailure.Other
    }
}
