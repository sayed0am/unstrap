package org.openstrap.app.data.db

import android.content.Context
import android.util.Log
import androidx.room.Room
import kotlinx.datetime.toKotlinTimeZone
import org.openstrap.core.db.OpenStrapDatabase
import java.time.ZoneId

/** The app's database, in its private storage. The first open after an update brings an older one up to date. */
@Suppress("SpreadOperator") // Five migrations, once at start.
fun openDatabase(context: Context): OpenStrapDatabase {
    val migrations = OpenStrapDatabase.migrations(
        zone = { ZoneId.systemDefault().toKotlinTimeZone() },
        log = { Log.i("DayKeyMigration", it) },
    )
    return Room.databaseBuilder(context, OpenStrapDatabase::class.java, OpenStrapDatabase.FILE).addMigrations(*migrations).build()
}
