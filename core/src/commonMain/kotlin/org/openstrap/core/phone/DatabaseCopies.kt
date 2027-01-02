package org.openstrap.core.phone

import org.openstrap.core.db.OpenStrapDatabase

/** A copy of the database, in a file of its own that [delete] removes. */
class DatabaseCopy(val database: OpenStrapDatabase, private val delete: () -> Unit) : AutoCloseable {
    override fun close() {
        database.close()
        delete()
    }
}

/**
 * Makes copies of the database as it is at one moment, for a backup to read: a sync that writes while the zip is being
 * written can't leave one table in it from before and another from after (data integrity item 23).
 */
fun interface DatabaseCopies {
    /** A new copy, with nothing left behind when it can't be made. Throws then. */
    suspend fun take(): DatabaseCopy
}
