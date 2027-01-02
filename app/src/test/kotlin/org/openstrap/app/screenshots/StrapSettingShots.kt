package org.openstrap.app.screenshots

import org.openstrap.ui.device.SignedIn
import org.openstrap.ui.device.SignInFor
import org.openstrap.ui.device.ZeppSignIn
import org.openstrap.ui.device.StrapSetup
import androidx.compose.runtime.Composable
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okio.BufferedSink
import okio.BufferedSource
import org.junit.After
import org.junit.Test
import org.openstrap.app.device.CompanionLink
import org.openstrap.app.device.HelioLink
import org.openstrap.core.workout.WorkoutState
import org.openstrap.app.export.AutoBackup
import org.openstrap.app.export.PhoneBackups
import org.openstrap.app.health.HealthConnectAutoSync
import org.openstrap.app.health.HealthConnectExporter
import org.openstrap.app.health.HealthConnectStore
import org.openstrap.app.health.HealthConnectWeight
import org.openstrap.app.testing.SettingsStrap
import org.openstrap.app.testing.alarmsViewModel
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.ui.alarms.MoveReminderScreen
import org.openstrap.ui.parts.GlassHost
import org.openstrap.ui.parts.LocalGlassHost
import org.openstrap.ui.device.DeviceScreen
import org.openstrap.core.phone.Restored
import org.openstrap.core.repositories.BackupRepository
import org.openstrap.core.scores.WeightLog
import org.openstrap.core.settings.PairedDevice
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.strap.ConnectionState
import org.openstrap.ui.device.DeviceViewModel
import org.robolectric.annotation.Config
import java.io.File

/** Pins the Strap page with Move reminder and Share heart rate, and the Move reminder page (#91, #83). */
class StrapSettingShots : ScreenshotTest() {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val file = File(context.cacheDir, "strap_${System.nanoTime()}.preferences_pb")
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file }) }
    private val db = inMemoryDb()
    private val strap = SettingsStrap()

    @After fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun page(name: String) {
        runBlocking { settings.savePairedDevice(PairedDevice("AA:BB:CC:DD:EE:FF", "00".repeat(16), "Amazfit Helio Strap")) }
        val exporter = HealthConnectExporter(context, db.healthDao())
        val log = WeightLog(db.healthDao(), settings, scope)
        val companion = CompanionLink(context, settings)
        val vm = DeviceViewModel(
            settings, HelioLink(strap.controller), companion, { emptyFlow() },
            PhoneBackups(context.contentResolver, Backups, AutoBackup(context, settings, flowOf(true), MutableStateFlow<WorkoutState>(WorkoutState.Idle), Backups)),
            HealthConnectStore(
                exporter, HealthConnectAutoSync(context, settings, exporter, strap.controller, log, scope),
                HealthConnectWeight(exporter.weightSource, settings, log, scope, context.packageName),
            ),
            sampleData = {},
        )
        val alarms = alarmsViewModel(strap.controller)
        shoot(
            "strap", name, grainy = true,
            prepare = {
                compose.waitUntil(WAIT_MS) { vm.paired.value != null }
                awaitLight()
            },
        ) {
            CompositionLocalProvider(LocalGlassHost provides GlassHost()) {
                Box(Modifier.fillMaxWidth().height(914.dp)) {
                    val state by alarms.state.collectAsState()
                    DeviceScreen(
                        vm, Setup, PaddingValues(), onRequestBluetooth = {}, alarms = state, zeppSignedIn = true,
                        lastSeen = null, onAlarms = {}, onPhoneAlerts = {}, onHealthAlerts = {}, onMoveReminder = {},
                        onShareHeartRate = {}, onFirmware = {}, onZeppAccount = {}, onBack = {},
                    )
                }
            }
        }
    }

    private fun move(name: String, connected: Boolean = true) {
        if (!connected) strap.connection.value = ConnectionState.Disconnected
        val alarms = alarmsViewModel(strap.controller)
        shoot("strap", name) {
            val state by alarms.state.collectAsState()
            Box(Modifier.fillMaxWidth().height(914.dp)) {
                MoveReminderScreen(state, connected = connected, PaddingValues(), onChange = {}, onRetry = {}, onBack = {})
            }
        }
    }

    @Test fun strapPage() = page("strap_page")

    @Test fun moveReminder() = move("move_reminder")

    @Test fun moveReminderUnread() = move("move_reminder_unread", connected = false)

    @Test @Config(qualifiers = "+es") fun spanishMoveReminder() = move("move_reminder_es")

    @Test @Config(qualifiers = "+zh-rCN") fun chineseMoveReminder() = move("move_reminder_zh")

    /** What the page asks of the phone, none of it asked here. */
    private object Setup : StrapSetup {
        override val strapName = "Amazfit Helio Strap"
        override val signIn = object : ZeppSignIn {
            @Composable
            override fun Show(purpose: SignInFor, server: String?, onDismiss: () -> Unit, onSignedIn: (SignedIn) -> Unit) = Unit
        }

        override fun turnOnBluetooth() = Unit
        override fun needsLocation() = false
        override fun turnOnLocation() = Unit
        override fun keepConnected(address: String) = Unit
        override fun leaveOutOfBatterySaving() = Unit
    }

    private object Backups : BackupRepository {
        override suspend fun write(to: BufferedSink) = to.close()
        override suspend fun restore(from: BufferedSource) = Restored(0, settings = false, skipped = 0)
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
