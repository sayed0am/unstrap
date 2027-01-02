package org.openstrap.protocol.services

import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.MoveReminder
import org.openstrap.core.strap.StrapChoice

/** The strap's HEALTH group as the app knows it, and the keys each change writes. */
object HealthSettingsCodec {
    private const val EVERY_MINUTE = 1

    fun read(health: SettingsGroup): HealthSettings = HealthSettings(
        heartRateEvery = health.choice(SettingsCodec.KEY_HR_INTERVAL) {
            if (it == SettingsCodec.HR_CONTINUOUS) HealthSettings.CONTINUOUS else it
        },
        highHeartRate = health.choice(SettingsCodec.KEY_HIGH_HR_ALERT),
        lowHeartRate = health.choice(SettingsCodec.KEY_LOW_HR_ALERT),
        autoBloodOxygen = health[SettingsCodec.KEY_SMART_SPO2]?.bool,
        lowBloodOxygen = health.choice(SettingsCodec.KEY_LOW_SPO2_ALERT),
        shareHeartRate = health[SettingsCodec.KEY_HR_PUSH]?.bool,
        moveReminder = MoveReminderCodec.read(health),
    )

    private fun SettingsGroup.choice(key: Int, plain: (Int) -> Int = { it }): StrapChoice? =
        this[key]?.let { StrapChoice(it.number?.toInt()?.let(plain), it.choices.orEmpty().map(plain)) }

    /** The settings [change] writes to a strap that holds [health]. */
    fun write(health: SettingsGroup, change: HealthChange): List<Setting> = when (change) {
        is HealthChange.HeartRateEvery ->
            heartRateEvery(health, if (change.minutes == HealthSettings.CONTINUOUS) SettingsCodec.HR_CONTINUOUS else change.minutes)
        is HealthChange.HighHeartRate -> listOf(SettingsCodec.enumSetting(SettingsCodec.KEY_HIGH_HR_ALERT, change.bpm))
        is HealthChange.LowHeartRate -> listOf(SettingsCodec.enumSetting(SettingsCodec.KEY_LOW_HR_ALERT, change.bpm))
        is HealthChange.AutoBloodOxygen -> listOf(SettingsCodec.boolSetting(SettingsCodec.KEY_SMART_SPO2, change.on))
        is HealthChange.LowBloodOxygen -> listOf(SettingsCodec.enumSetting(SettingsCodec.KEY_LOW_SPO2_ALERT, change.percent))
        is HealthChange.ShareHeartRate -> listOf(SettingsCodec.boolSetting(SettingsCodec.KEY_HR_PUSH, change.on))
        is HealthChange.Move -> MoveReminderCodec.write(change.reminder)
    }

    /**
     * How often the strap measures HR. Like Zepp, continuous also turns on HR during activity, and a rate too slow for
     * alerts switches the HR alerts off.
     */
    private fun heartRateEvery(health: SettingsGroup, value: Int): List<Setting> = buildList {
        add(SettingsCodec.enumSetting(SettingsCodec.KEY_HR_INTERVAL, value))
        if (value == SettingsCodec.HR_CONTINUOUS && health[SettingsCodec.KEY_ACTIVITY_HR] != null) {
            add(SettingsCodec.boolSetting(SettingsCodec.KEY_ACTIVITY_HR, true))
        }
        if (value != SettingsCodec.HR_CONTINUOUS && value != EVERY_MINUTE) {
            for (key in listOf(SettingsCodec.KEY_HIGH_HR_ALERT, SettingsCodec.KEY_LOW_HR_ALERT)) {
                if ((health[key]?.number ?: 0L) != 0L) add(SettingsCodec.enumSetting(key, 0))
            }
        }
    }
}

/** The strap's own move reminder, HEALTH keys 0x41 to 0x46. The strap has no setting for how long is too long. */
object MoveReminderCodec {
    const val KEY_ON = 0x41
    const val KEY_FROM = 0x42
    const val KEY_TO = 0x43
    const val KEY_BREAK_ON = 0x44
    const val KEY_BREAK_FROM = 0x45
    const val KEY_BREAK_TO = 0x46

    /**
     * Every key of [reminder], written together as Zepp does (`ud40` R0). Read from Zepp's code only: writing these
     * keys has not been tested on a strap.
     */
    fun write(reminder: MoveReminder): List<Setting> = listOf(
        SettingsCodec.boolSetting(KEY_ON, reminder.on),
        SettingsCodec.timeSetting(KEY_FROM, reminder.from),
        SettingsCodec.timeSetting(KEY_TO, reminder.to),
    ) + reminder.midday?.let {
        listOf(
            SettingsCodec.boolSetting(KEY_BREAK_ON, it.on),
            SettingsCodec.timeSetting(KEY_BREAK_FROM, it.from),
            SettingsCodec.timeSetting(KEY_BREAK_TO, it.to),
        )
    }.orEmpty()

    /** The reminder as a HEALTH read ([health]) lists it, whatever the order of its keys; null without one. */
    fun read(health: SettingsGroup): MoveReminder? {
        fun switch(key: Int) = health[key]?.bool
        fun time(key: Int) = health[key]?.takeIf { it.type == SettingsCodec.TYPE_TIME }?.number?.toInt()
        val on = switch(KEY_ON)
        val from = time(KEY_FROM)
        val to = time(KEY_TO)
        val breakOn = switch(KEY_BREAK_ON)
        val breakFrom = time(KEY_BREAK_FROM)
        val breakTo = time(KEY_BREAK_TO)
        val midday = if (breakOn == null || breakFrom == null || breakTo == null) null else MoveReminder.Break(breakOn, breakFrom, breakTo)
        return if (on == null || from == null || to == null) null else MoveReminder(on, from, to, midday)
    }
}
