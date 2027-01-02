package org.openstrap.app.device

import kotlin.time.Duration.Companion.minutes
import org.openstrap.core.scores.Days
import kotlinx.datetime.atTime
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.today
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.openstrap.app.testing.BuzzStrap
import org.openstrap.app.testing.ZoneRule
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.core.db.SleepSession
import org.openstrap.core.repositories.HealthRepository
import org.openstrap.core.scores.plusDays
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.today.BedtimePlan
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The bedtime buzz from its settings to the alarm it sets, and from the alarm to the strap (#87). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BedtimeBuzzTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val zone = ZoneRule()
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val db = inMemoryDb()
    private val settings by lazy {
        SettingsStore(
            PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("settings.preferences_pb").also { it.delete() } },
        )
    }
    private val strap = BuzzStrap()
    private var recording = false
    private val buzz by lazy { BedtimeBuzz(app, scope, settings, strap.controller, HealthRepository(db.healthDao()), { recording }) }
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val today: LocalDate = today(TimeZone.UTC)
    /** [today] as the plan and the settings keep it. */
    private val tonight = today

    @After fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun turnOn(time: Int?) = runBlocking {
        settings.updateBedtimeBuzz { it.copy(on = true, time = time, pattern = BuzzPattern.ONE_LONG) }
        buzz.schedule()
    }

    private fun due() = runBlocking { buzz.due(tonight, Clock.System.now()) }

    @Test fun `on sets one alarm, and off clears it`() {
        turnOn(23 * 60)
        val next = buzz.plan.value!!.next!!
        assertEquals(1, alarms.scheduledAlarms.size)
        assertEquals(next.at.toEpochMilliseconds(), alarms.scheduledAlarms.single().triggerAtMs)
        runBlocking { settings.updateBedtimeBuzz { it.copy(on = false) }; buzz.schedule() }
        assertEquals(0, alarms.scheduledAlarms.size)
        assertNull(buzz.plan.value!!.next)
    }

    @Test fun `the usual bedtime comes from the nights, and without one there is no alarm`() {
        turnOn(null)
        assertEquals(BedtimePlan(null, null), buzz.plan.value)
        assertEquals(0, alarms.scheduledAlarms.size)
        val from = today.minusDays(2).atTime(23, 9).epochSeconds(TimeZone.UTC)
        runBlocking { db.healthDao().insertSleepSessions(listOf(SleepSession(from, from + 8 * 3600))); buzz.schedule() }
        assertEquals(23 * 60 + 9, buzz.plan.value!!.usual)
        assertEquals(22 to 39, buzz.plan.value!!.next!!.at.toLocalDateTime(TimeZone.UTC).let { it.hour to it.minute })
    }

    @Test fun `the usual bedtime is the one Today counts down to`() {
        val nights = listOf(23 * 60, 23 * 60 + 20, 24 * 60 + 10, 25 * 60 + 40, 24 * 60 + 5).mapIndexed { i, minutes ->
            val from = Days.start(today.minusDays(i + 2L), TimeZone.UTC) + minutes * 60
            SleepSession(from, from + 7 * 3600)
        }
        runBlocking { db.healthDao().insertSleepSessions(nights) }
        turnOn(null)
        val shown = runBlocking { HealthRepository(db.healthDao()).usualBedtime(today) }!!
        assertEquals(shown.hour * 60 + shown.minute, buzz.plan.value!!.usual)
    }

    @Test fun `it buzzes once a night, and sets the next night's`() {
        turnOn(23 * 60)
        due()
        due()
        assertEquals(listOf(BuzzPattern.ONE_LONG.millis), strap.buzzes.toList())
        assertEquals(tonight, runBlocking { settings.bedtimeHandled.first() })
        assertEquals(true, buzz.plan.value!!.next!!.night != tonight)
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test fun `the next night's alarm is set before the strap is waited for`() {
        turnOn(23 * 60)
        strap.onBuzz = { assertEquals(true, buzz.plan.value!!.next!!.night != tonight) }
        due()
        assertEquals(1, strap.buzzes.size)
    }

    @Test fun `a sync while the alarm is late leaves it set`() {
        // A bedtime whose buzz was due a minute ago, planned before it was.
        val at = Instant.fromEpochSeconds((Clock.System.now().epochSeconds / 60 - 1) * 60)
        val bedtime = (at + 30.minutes).toLocalDateTime(TimeZone.UTC).let { it.hour * 60 + it.minute }
        runBlocking {
            settings.updateBedtimeBuzz { it.copy(on = true, time = bedtime, before = 30) }
            settings.setBedtimePlanned(at)
            buzz.schedule()
        }
        assertEquals(at, buzz.plan.value!!.next!!.at)
        assertEquals(at.toEpochMilliseconds(), alarms.scheduledAlarms.single().triggerAtMs)
    }

    @Test fun `a skipped buzz isn't sent later that night`() {
        turnOn(23 * 60)
        recording = true
        due()
        recording = false
        due()
        assertEquals(emptyList<Any>(), strap.buzzes.toList())
    }

    @Test fun `Do Not Disturb and a strap off the body keep it still`() {
        turnOn(23 * 60)
        strap.worn.value = false
        due()
        strap.worn.value = true
        val notifications = app.getSystemService(NotificationManager::class.java)
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        runBlocking { buzz.due(tonight.plusDays(1), Clock.System.now()) }
        assertEquals(emptyList<Any>(), strap.buzzes.toList())
    }

    @Test fun `an alarm left over after it was turned off does nothing`() {
        due()
        assertEquals(emptyList<Any>(), strap.buzzes.toList())
        assertNull(runBlocking { settings.bedtimeHandled.first() })
    }
}
