package org.openstrap.app.ui.alarms

import org.openstrap.ui.alarms.phoneAlertsSummary
import org.openstrap.ui.alarms.quietClock
import org.openstrap.ui.alarms.alarmsSummary
import org.openstrap.ui.alarms.dotClock
import org.openstrap.ui.alarms.healthAlertsSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.core.strap.StrapChoice
import org.openstrap.ui.alarms.AlarmsUiState

/** What the Strap page's rows say about the alarms and alerts. */
class StrapRowsTest {
    @Test fun `alarms wait for the strap, then name the first one that's on`() {
        assertNull(alarmsSummary(AlarmsUiState()))
        assertEquals("None", alarmsSummary(AlarmsUiState(most = 10)))
        val alarms = listOf(StrapAlarm(0, 6, 40, StrapAlarm.WEEKDAYS, enabled = true), StrapAlarm(1, 8, 0, StrapAlarm.WEEKEND, enabled = true), StrapAlarm(2, 9, 0, 0, enabled = false))
        assertEquals("06:40, Weekdays and 1 more", alarmsSummary(AlarmsUiState(most = 10, alarms = alarms)))
        assertEquals("06:40, Weekdays", alarmsSummary(AlarmsUiState(most = 10, alarms = alarms.take(1))))
        assertEquals("All off", alarmsSummary(AlarmsUiState(most = 10, alarms = alarms.drop(2))))
    }

    private fun health(high: Int? = null, low: Int? = null, oxygen: Int? = null, auto: Boolean? = null) = HealthSettings(
        highHeartRate = high?.let { StrapChoice(it) }, lowHeartRate = low?.let { StrapChoice(it) },
        lowBloodOxygen = oxygen?.let { StrapChoice(it) }, autoBloodOxygen = auto,
    )

    @Test fun `health alerts in a few words, or Off`() {
        assertNull(healthAlertsSummary(AlarmsUiState()))
        assertEquals("Off", healthAlertsSummary(AlarmsUiState(health = health(high = 0))))
        assertEquals("Over 140 bpm", healthAlertsSummary(AlarmsUiState(health = health(high = 140))))
        assertEquals("Over 140, under 40 bpm", healthAlertsSummary(AlarmsUiState(health = health(high = 140, low = 40))))
        assertEquals("Under 40 bpm", healthAlertsSummary(AlarmsUiState(health = health(low = 40))))
        assertEquals("Oxygen below 90%", healthAlertsSummary(AlarmsUiState(health = health(oxygen = 90))))
        assertEquals("Heart rate and oxygen", healthAlertsSummary(AlarmsUiState(health = health(high = 150, oxygen = 90))))
        assertEquals(
            "Heart rate and oxygen",
            healthAlertsSummary(AlarmsUiState(health = health(high = 150, low = 40, oxygen = 90))),
        )
    }

    @Test fun `the oxygen alert counts only with auto blood oxygen on, as Zepp gates it`() {
        fun group(auto: Boolean) = health(oxygen = 90, auto = auto)
        assertEquals("Oxygen below 90%", healthAlertsSummary(AlarmsUiState(health = group(auto = true))))
        assertEquals("Off", healthAlertsSummary(AlarmsUiState(health = group(auto = false))))
        assertEquals(false, AlarmsUiState(health = group(auto = false)).oxygenAlertAvailable)
    }

    @Test fun `phone alerts in words`() {
        assertEquals("Calls and notifications", phoneAlertsSummary(calls = true, notifications = true))
        assertEquals("Calls", phoneAlertsSummary(calls = true, notifications = false))
        assertEquals("Notifications", phoneAlertsSummary(calls = false, notifications = true))
        assertEquals("Off", phoneAlertsSummary(calls = false, notifications = false))
    }

    @Test fun `alarm and quiet hour times follow the phone's clock, the dots without letters`() {
        val was = org.openstrap.ui.presentation.ClockSetting.use24Hour
        val locale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.US)
            assertEquals("06:40" to null, dotClock(6, 40, use24Hour = true))
            assertEquals("6:40" to "AM", dotClock(6, 40, use24Hour = false))
            assertEquals("10:00" to "PM", dotClock(22, 0, use24Hour = false))
            org.openstrap.ui.presentation.ClockSetting.use24Hour = false
            val alarms = listOf(StrapAlarm(0, 6, 40, StrapAlarm.WEEKDAYS, enabled = true))
            assertEquals("6:40 AM, Weekdays", alarmsSummary(AlarmsUiState(most = 10, alarms = alarms)))
            assertEquals("10:00 PM", quietClock(22 * 60))
            org.openstrap.ui.presentation.ClockSetting.use24Hour = true
            assertEquals("22:00", quietClock(22 * 60))
        } finally {
            org.openstrap.ui.presentation.ClockSetting.use24Hour = was
            java.util.Locale.setDefault(locale)
        }
    }
}
