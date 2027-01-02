package org.openstrap.ui.samples

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.openstrap.core.scores.nowSeconds
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.AlarmsOnStrap
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.FirmwareImage
import org.openstrap.core.strap.FirmwareUpdate
import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.InstallStage
import org.openstrap.core.strap.MoveReminder
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.core.strap.StrapAlarms
import org.openstrap.core.strap.StrapChoice
import org.openstrap.core.strap.StrapFirmware
import org.openstrap.core.strap.StrapHealthSettings
import org.openstrap.core.strap.StrapInfo
import org.openstrap.core.strap.StrapLink
import org.openstrap.core.strap.StrapRefusal
import org.openstrap.core.strap.SyncRecord
import org.openstrap.core.strap.SyncState
import org.openstrap.core.strap.UpdatePart

/** A strap that only says yes, for the Strap page and what it opens. */
internal class SampleStrap : StrapLink {
    private val near = ConnectionState.Connected(BATTERY, FIRMWARE)
    override val connection = MutableStateFlow<ConnectionState>(near)
    override val sync = MutableStateFlow<SyncState>(SyncState.Done(nowSeconds()))
    override val syncRecord = MutableStateFlow(SyncRecord(lastSuccess = nowSeconds(), lastAttempt = nowSeconds()))
    override val syncEnded = MutableSharedFlow<Unit>()
    override val liveHeartRate = MutableStateFlow<Int?>(RESTING)
    override val info = MutableStateFlow<StrapInfo?>(
        StrapInfo(FIRMWARE, hardware = null, serial = null, dfuAvailable = true, findDevice = true, canRestart = true),
    )
    override val findingStrap = MutableStateFlow(false)

    override fun connect() { connection.value = near }
    override fun disconnect() { connection.value = ConnectionState.Disconnected }
    override fun syncNow() { sync.value = SyncState.Done(nowSeconds()) }
    override suspend fun checkCanRestart() = Unit
    override suspend fun restartStrap() = Unit
    override suspend fun findStrap() { findingStrap.value = true }
    override suspend fun stopFindingStrap() { findingStrap.value = false }

    val alarms = object : StrapAlarms {
        private var all = listOf(
            StrapAlarm(slot = 0, hour = 7, minute = 0, days = 0b0011111, enabled = true),
            StrapAlarm(slot = 1, hour = 9, minute = 30, days = 0b1100000, enabled = false),
        )
        override val changes = MutableSharedFlow<Unit>()
        override suspend fun read() = AlarmsOnStrap(most = 10, all)
        override suspend fun save(alarm: StrapAlarm, isNew: Boolean) { all = all.filter { it.slot != alarm.slot } + alarm }
        override suspend fun delete(alarm: StrapAlarm) { all = all.filter { it.slot != alarm.slot } }
        override suspend fun deleteAll() { all = emptyList() }
    }

    val health = object : StrapHealthSettings {
        private var now = HealthSettings(
            heartRateEvery = StrapChoice(1, listOf(0, 1, 5, 10, 30)),
            highHeartRate = StrapChoice(120, listOf(0, 100, 110, 120, 130, 140, 150)),
            lowHeartRate = StrapChoice(0, listOf(0, 40, 45, 50)),
            autoBloodOxygen = true,
            lowBloodOxygen = StrapChoice(85, listOf(0, 80, 85, 90)),
            shareHeartRate = false,
            moveReminder = MoveReminder(true, 9 * 60, 18 * 60, MoveReminder.Break(true, 12 * 60, 14 * 60)),
        )
        override val changes = MutableSharedFlow<HealthSettings>()
        override suspend fun read() = now

        override suspend fun change(change: HealthChange) {
            now = when (change) {
                is HealthChange.HeartRateEvery -> now.copy(heartRateEvery = now.heartRateEvery?.copy(value = change.minutes))
                is HealthChange.HighHeartRate -> now.copy(highHeartRate = now.highHeartRate?.copy(value = change.bpm))
                is HealthChange.LowHeartRate -> now.copy(lowHeartRate = now.lowHeartRate?.copy(value = change.bpm))
                is HealthChange.AutoBloodOxygen -> now.copy(autoBloodOxygen = change.on)
                is HealthChange.LowBloodOxygen -> now.copy(lowBloodOxygen = now.lowBloodOxygen?.copy(value = change.percent))
                is HealthChange.ShareHeartRate -> now.copy(shareHeartRate = change.on)
                is HealthChange.Move -> now.copy(moveReminder = change.reminder)
            }
        }
    }

    /** Never has an update, and reads no files. */
    val firmware = object : StrapFirmware {
        override suspend fun check(account: ZeppAccount): FirmwareUpdate? = null
        override suspend fun download(part: UpdatePart, onProgress: (Float) -> Unit): FirmwareImage = refuse()
        override suspend fun read(place: String): FirmwareImage = refuse()
        override suspend fun install(image: FirmwareImage, onProgress: (InstallStage, Float?) -> Unit) = refuse()
    }

    /** Beats on while the app is open, calm or, with [effort], as in a workout. */
    suspend fun beat(effort: () -> Boolean) {
        while (true) {
            delay(A_SECOND_MS)
            val now = liveHeartRate.value ?: RESTING
            val goal = if (effort()) WORKING else RESTING
            liveHeartRate.value = now + (goal - now).coerceIn(-STEP, STEP) + (-1..1).random()
        }
    }

    private fun refuse(): Nothing = throw StrapRefusal("The strap is made up")

    private companion object {
        const val BATTERY = 80
        const val FIRMWARE = "1.0"
        const val RESTING = 64
        const val WORKING = 138
        const val STEP = 2
        const val A_SECOND_MS = 1_000L
    }
}
