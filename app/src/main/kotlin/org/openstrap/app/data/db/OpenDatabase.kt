package org.openstrap.app.data.db

import org.openstrap.core.scores.phoneZone
import android.content.Context
import android.util.Log
import androidx.room.Room
import org.openstrap.core.db.OpenStrapDatabase

/** The app's database, in its private storage. The first open after an update brings an older one up to date. */
@Suppress("SpreadOperator") // Five migrations, once at start.
fun openDatabase(context: Context): OpenStrapDatabase {
    val migrations = OpenStrapDatabase.migrations(
        zone = ::phoneZone,
        log = { Log.i("DayKeyMigration", it) },
    )
    return Room.databaseBuilder(context, OpenStrapDatabase::class.java, OpenStrapDatabase.FILE).addMigrations(*migrations).build()
}
