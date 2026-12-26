package org.openstrap.app.health

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.openstrap.app.data.WeightLog
import org.openstrap.app.data.catching
import org.openstrap.app.data.settings.SettingsStore

/**
 * Reads weigh-ins from Health Connect while the user's "Use weight from Health Connect" is on: as the app comes to the
 * front, at most every [GAP_S]. Never in the background, which would need a permission of its own. The permission
 * taken back turns the switch off, for the Health Connect page to say why; what was read stays.
 */
class HealthConnectWeight(
    private val source: Source,
    private val settings: SettingsStore,
    private val log: WeightLog,
    /** The app's scope: a read outlives the screen it began on. */
    private val scope: CoroutineScope,
    /** This app's package, whose own records are left alone. */
    private val self: String,
    private val clock: () -> Long = { System.currentTimeMillis() / MILLIS },
) {
    /** The Health Connect calls a read makes ([HealthConnectExporter]), apart so a test can stand in for them. */
    interface Source {
        fun isAvailable(): Boolean

        suspend fun canRead(): Boolean

        /** Every app's weight records from [from] to [to], epoch seconds. */
        suspend fun weights(from: Long, to: Long): List<FoundWeight>
    }

    private val one = Mutex()

    /** The app came to the front. Never throws. */
    fun appOpened() {
        scope.launch {
            catching {
                val state = settings.weightRead.first()
                // Health Connect away for now (an update, Android 12's app removed) is not the user's no: the switch stays.
                if (!state.on || !source.isAvailable()) return@catching
                if (!source.canRead()) return@catching settings.stopWeightRead()
                val now = clock()
                if (state.lastRead == null || now - state.lastRead !in 0 until GAP_S) read(now)
            }.onFailure { failed(it) }
        }
    }

    /** The switch, on with the permission granted: reads at once. The switch stays on if that fails, which throws. */
    suspend fun turnOn() {
        settings.setWeightRead(true)
        catching { read(clock()) }.onFailure { failed(it); throw it }
    }

    suspend fun turnOff() = settings.setWeightRead(false)

    private suspend fun read(now: Long) = one.withLock {
        val from = now - WeightImport.DAYS * DAY_S
        val found = source.weights(from, now)
        log.read { here -> WeightImport.read(found, here, from, now, self) }
        settings.setWeightReadAt(now)
        Log.i(TAG, "health connect: weight read")
    }

    private suspend fun failed(e: Throwable) {
        if (e is SecurityException) {
            catching { settings.stopWeightRead() }.onFailure { Log.w(TAG, "health connect: weight not turned off: $it") }
        }
        Log.w(TAG, "health connect: weight not read: $e")
    }

    private companion object {
        const val TAG = "unstrap"
        const val GAP_S = 15 * 60L
        const val DAY_S = 86_400L
        const val MILLIS = 1000L
    }
}
