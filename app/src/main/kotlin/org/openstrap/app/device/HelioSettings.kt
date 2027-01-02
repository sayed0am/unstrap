package org.openstrap.app.device

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import org.openstrap.app.R
import org.openstrap.app.ble.GattTimeoutException
import org.openstrap.app.i18n.Strings
import org.openstrap.core.strap.AlarmsOnStrap
import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.core.strap.StrapAlarms
import org.openstrap.core.strap.StrapHealthSettings
import org.openstrap.core.strap.StrapRefusal
import org.openstrap.protocol.services.HealthSettingsCodec
import org.openstrap.protocol.services.SettingsGroup
import org.openstrap.protocol.services.plain
import org.openstrap.protocol.services.toAlarm

/** The Helio Strap's alarms, over the app's connection to it. */
class HelioAlarms(private val strap: StrapController) : StrapAlarms {
    override val changes: Flow<Unit> get() = strap.alarmsChanged

    override suspend fun read(): AlarmsOnStrap =
        asked { strap.readAlarms() }.let { (caps, alarms) -> AlarmsOnStrap(caps.maxCount, alarms.map { it.plain() }) }

    override suspend fun save(alarm: StrapAlarm, isNew: Boolean) = asked { strap.saveAlarm(alarm.toAlarm(), isNew) }

    override suspend fun delete(alarm: StrapAlarm) = asked { strap.deleteAlarm(alarm.slot) }

    override suspend fun deleteAll() = asked { strap.clearAlarms() }
}

/**
 * The Helio Strap's health settings, over the app's connection to it. A write has to name the version of the settings it
 * was made from, so this keeps them as last read, with what the strap changed since.
 */
class HelioHealthSettings(private val strap: StrapController) : StrapHealthSettings {
    private var held: SettingsGroup? = null

    override val changes: Flow<HealthSettings>
        get() = strap.settingsChanged.mapNotNull { pushed -> held?.updatedWith(pushed)?.also { held = it }?.let(HealthSettingsCodec::read) }

    override suspend fun read(): HealthSettings =
        HealthSettingsCodec.read(asked { strap.readHealthSettings() }.also { held = it })

    override suspend fun change(change: HealthChange) {
        val health = held ?: throw StrapRefusal(Strings.app.get(R.string.you_alarms_not_loaded))
        asked { strap.writeHealthSettings(health.version, HealthSettingsCodec.write(health, change)) }
    }
}

/** Runs [ask], and gives a refusal or no answer as the reason the person is shown. */
internal suspend fun <T> asked(ask: suspend () -> T): T = try {
    ask()
} catch (e: StrapCommandException) {
    throw StrapRefusal(e.message ?: Strings.app.get(R.string.you_alarms_read_failed), e)
} catch (e: GattTimeoutException) {
    throw StrapRefusal(Strings.app.get(R.string.you_error_no_answer), e)
}
