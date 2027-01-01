package org.openstrap.protocol.services

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.core.strap.StrapChoice

/** The strap's alarms and health settings in the app's own types, and back. */
class PlainSettingsTest {
    private fun health(vararg settings: Setting) = SettingsGroup(SettingsCodec.GROUP_HEALTH, 3, settings.associateBy { it.key })
    private fun enum(key: Int, value: Int, vararg choices: Int) = SettingsCodec.enumSetting(key, value).copy(choices = choices.toList())
    private fun keys(health: SettingsGroup, every: Int) =
        HealthSettingsCodec.write(health, HealthChange.HeartRateEvery(every)).associate { it.key to it.number?.toInt() }

    @Test fun `an edited alarm goes back with the parts the app doesn't know`() {
        val sent = Alarm(3, 6, 30, Alarm.WEEKDAYS, enabled = false, smart = true, flags = 0xF3, source = 2, title = "Gym")
        assertEquals(sent, sent.plain().toAlarm())
        val edited = sent.plain().copy(hour = 7, enabled = true).toAlarm()
        assertEquals(sent.copy(hour = 7, enabled = true), edited)
        assertContentEquals(AlarmCodec.modify(sent.copy(hour = 7, enabled = true), titles = true), AlarmCodec.modify(edited, titles = true))
    }

    @Test fun `a new alarm goes out as the app always wrote one`() {
        val new = StrapAlarm(1, 7, 0, StrapAlarm.WORKDAYS, enabled = true)
        assertEquals(Alarm(1, 7, 0, Alarm.WORKDAYS, enabled = true), new.toAlarm())
    }

    @Test fun `a strap that lists nothing has nothing`() {
        assertEquals(HealthSettings(), HealthSettingsCodec.read(health()))
    }

    @Test fun `continuous has its own number among the minutes`() {
        val read = HealthSettingsCodec.read(health(enum(SettingsCodec.KEY_HR_INTERVAL, 0xFE, 0, 1, 10, 0xFE)))
        assertEquals(StrapChoice(HealthSettings.CONTINUOUS, listOf(0, 1, 10, HealthSettings.CONTINUOUS)), read.heartRateEvery)
        assertNull(read.highHeartRate)
    }

    @Test fun `continuous turns on heart rate during activity on a strap that has it`() {
        val interval = enum(SettingsCodec.KEY_HR_INTERVAL, 10)
        val activity = SettingsCodec.boolSetting(SettingsCodec.KEY_ACTIVITY_HR, false)
        assertEquals(mapOf(1 to 0xFE, 4 to 1), keys(health(interval, activity), HealthSettings.CONTINUOUS))
        assertEquals(mapOf(1 to 0xFE), keys(health(interval), HealthSettings.CONTINUOUS))
    }

    @Test fun `a rate too slow for the alerts switches off those that are on`() {
        val both = health(enum(SettingsCodec.KEY_HIGH_HR_ALERT, 150), enum(SettingsCodec.KEY_LOW_HR_ALERT, 0))
        assertEquals(mapOf(1 to 10, 2 to 0), keys(both, 10))
        assertEquals(mapOf(1 to 1), keys(both, 1))
        assertEquals(mapOf(1 to 0xFE), keys(both, HealthSettings.CONTINUOUS))
    }
}
