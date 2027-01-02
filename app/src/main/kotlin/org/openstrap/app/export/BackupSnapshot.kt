package org.openstrap.app.export

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import java.io.File
import java.util.UUID
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.phone.DatabaseCopies
import org.openstrap.core.phone.DatabaseCopy

/**
 * Copies of [source] in the app's cache, for a backup to read. `VACUUM INTO` makes the copy from committed data only,
 * and holds the database only while it copies (a second or two for a year of minutes), not while the zip is written, so
 * a sync waits that long at most. Each copy has its own file, so two never share one.
 */
class BackupSnapshot(private val context: Context, private val source: OpenStrapDatabase) : DatabaseCopies {

    /** Copies the database and opens the copy. Blocking: call it off the main thread. */
    @Suppress("TooGenericExceptionCaught")
    override suspend fun take(): DatabaseCopy {
        val file = File(context.cacheDir, "$PREFIX${UUID.randomUUID()}.db")
        try {
            // VACUUM takes no bind arguments, so the path, which is the app's own, goes in quoted.
            source.openHelper.writableDatabase.execSQL("VACUUM INTO '${file.path.replace("'", "''")}'")
            val copy = Room.databaseBuilder(context, OpenStrapDatabase::class.java, file.path).build()
            return DatabaseCopy(copy) { SQLiteDatabase.deleteDatabase(file) }
        } catch (e: Throwable) {
            // A copy that never opened is not left behind, whatever went wrong. Rethrown as it was.
            SQLiteDatabase.deleteDatabase(file)
            throw e
        }
    }

    private companion object {
        /** The start of a copy's file name in the app's cache; every copy adds its own id, so no two share a file. */
        const val PREFIX = "backup-snapshot-"
    }
}
