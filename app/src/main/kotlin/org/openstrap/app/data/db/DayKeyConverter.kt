package org.openstrap.app.data.db

import androidx.room.TypeConverter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.app.data.DayKey

/**
 * Stores a day ([LocalDate]) as its [DayKey], its date's UTC midnight in epoch seconds, so a day keeps its date
 * whatever zone the phone is in. The day tables' columns stay `INTEGER NOT NULL`. Nothing else in the database is a
 * [LocalDate], so moments never go through this. The rows and queries are in :core, with the date both phones have.
 */
object DayKeyConverter {
    @TypeConverter fun toKey(date: LocalDate): Long = DayKey.of(date.toJavaLocalDate())

    @TypeConverter fun toDate(key: Long): LocalDate = DayKey.date(key).toKotlinLocalDate()
}
