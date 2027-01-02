package org.openstrap.app.data.settings

import org.openstrap.core.scores.Days
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.openstrap.app.testing.ZoneRule
import org.openstrap.core.settings.SettingsKeys
import org.openstrap.core.settings.SettingsStore
import kotlinx.datetime.TimeZone
import java.util.TimeZone as JavaTimeZone

/**
 * The Habit Age Sunday last opened is kept as a date (item 17), so a flight doesn't offer the same week again. The
 * local midnight kept before reads back as its date.
 */
class HabitAgeSeenTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val zoneRule = ZoneRule()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val store: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("settings.preferences_pb").also { it.delete() } }
    }
    private val settings by lazy { SettingsStore(store) }
    private val sunday = LocalDate(2026, 11, 1)

    @After fun stop() = scope.cancel()

    @Test fun `none opened yet is null`() = runTest {
        assertNull(settings.habitAgeSeenAsOf.first())
    }

    @Test fun `a Sunday opened in Dubai is that Sunday in New York`() = runTest {
        JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("Asia/Dubai"))
        settings.setHabitAgeSeen(sunday)
        JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("America/New_York"))
        assertEquals(sunday, settings.habitAgeSeenAsOf.first())
    }

    @Test fun `the local midnight kept before reads back as its date`() = runTest {
        val dubai = TimeZone.of("Asia/Dubai")
        store.edit { it[longPreferencesKey(SettingsKeys.HABIT_AGE_SEEN)] = Days.start(sunday, dubai) }
        JavaTimeZone.setDefault(JavaTimeZone.getTimeZone(dubai.id))
        assertEquals(sunday, settings.habitAgeSeenAsOf.first())
        // Opened again since: the date wins.
        settings.setHabitAgeSeen(sunday.plus(7, DateTimeUnit.DAY))
        assertEquals(sunday.plus(7, DateTimeUnit.DAY), settings.habitAgeSeenAsOf.first())
    }
}
