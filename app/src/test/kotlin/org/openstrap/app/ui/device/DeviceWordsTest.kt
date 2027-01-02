package org.openstrap.app.ui.device

import org.openstrap.ui.device.BackupCopy
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.zip.ZipException
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import okio.BufferedSink
import okio.BufferedSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.openstrap.app.ble.GattTimeoutException
import org.openstrap.app.device.CompanionLink
import org.openstrap.app.device.HelioLink
import org.openstrap.app.device.StrapCommandException
import org.openstrap.app.device.StrapController
import org.openstrap.core.workout.WorkoutState
import org.openstrap.app.export.AutoBackup
import org.openstrap.app.export.PhoneBackups
import org.openstrap.app.health.HealthConnectAutoSync
import org.openstrap.app.health.HealthConnectExporter
import org.openstrap.app.health.HealthConnectStore
import org.openstrap.app.health.HealthConnectWeight
import org.openstrap.app.testing.endMain
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.core.db.OpenStrapDatabase
import org.openstrap.core.phone.BackupOutcome
import org.openstrap.core.phone.Restored
import org.openstrap.core.repositories.BackupRepository
import org.openstrap.core.scores.WeightLog
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.strap.ConnectionState
import org.openstrap.ui.device.DeviceViewModel
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the Strap and You pages say through the app's own strap, backups and Health Connect (audit A2, A3). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceWordsTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val settings by lazy {
        SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("settings.preferences_pb").also { it.delete() } })
    }
    private lateinit var db: OpenStrapDatabase
    private val commands = Collections.synchronizedList(mutableListOf<String>())
    private val backups = FakeBackups()
    private val logged = Collections.synchronizedList(mutableListOf<String>())
    private var failure: Exception? = null
    private lateinit var vm: DeviceViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        val strap = recordingStrap()
        val exporter = HealthConnectExporter(context, db.healthDao())
        val log = WeightLog(db.healthDao(), settings, scope)
        vm = DeviceViewModel(
            settings, HelioLink(strap), CompanionLink(context, settings), { emptyFlow() },
            PhoneBackups(context.contentResolver, backups, AutoBackup(context, settings, flowOf(true), MutableStateFlow<WorkoutState>(WorkoutState.Idle), backups)),
            HealthConnectStore(
                exporter, HealthConnectAutoSync(context, settings, exporter, strap, log, scope),
                HealthConnectWeight(exporter.weightSource, settings, log, scope, context.packageName),
            ),
            sampleData = {}, log = logged::add,
        )
    }

    @After fun tearDown() {
        endMain(vm.viewModelScope.coroutineContext[Job], scope.coroutineContext[Job])
        db.close()
    }

    @Test fun `the strap's buttons reach the strap through the view model`() {
        vm.syncNow()
        vm.connect()
        vm.disconnect()
        assertEquals(listOf("syncNow", "connect", "disconnect"), commands.toList())
    }

    @Test fun `the strap page's switches write the settings`() = runBlocking {
        vm.setWearReminder(false).join()
        assertEquals(false, settings.wearReminder.first())
    }

    @Test fun `save a copy and restore say what the repository did`() = runBlocking {
        val file = folder.newFile("backup a.zip")
        val uri = Uri.fromFile(file).toString()
        vm.saveCopy(uri).join()
        assertEquals("unstrap saved a copy.", vm.message.value?.text())
        assertEquals("a copy", file.readText())

        backups.next = Result.failure(SecurityException("denied"))
        vm.saveCopy(uri).join()
        assertEquals(ErrorCopy.saveCopy(SecurityException()), vm.message.value?.text())

        backups.next = Result.success(Restored(1200, settings = true, skipped = 0))
        vm.restoreCopy(uri).join()
        assertEquals(BackupCopy.restored(1200, true, 0), vm.message.value?.text())

        backups.next = Result.failure(ZipException("bad"))
        vm.restoreCopy(uri).join()
        assertEquals("Couldn't restore the copy. That file isn't an unstrap copy.", vm.message.value?.text())
    }

    @Test fun `back up now with automatic backup off says so`() = runBlocking {
        vm.backUpNow().join()
        assertEquals(BackupCopy.outcome(BackupOutcome.Off), vm.message.value?.text())
        assertEquals(false, vm.backingUp.value)
    }

    @Test fun `a strap that refuses gives its reason, one that is silent is said so, and the log has the failure itself`() = runBlocking {
        fun said() = vm.message.value?.text()
        failure = IllegalStateException("broken")
        vm.findStrap().join()
        assertEquals("Couldn't buzz the strap.", said())
        vm.stopFindingStrap().join()
        assertEquals("Couldn't stop the strap buzzing.", said())
        logged.clear()
        failure = StrapCommandException("The strap isn't connected")
        vm.restartStrap().join()
        assertEquals("The strap isn't connected", said())
        failure = GattTimeoutException("op 0x1a timed out")
        vm.restartStrap().join()
        assertEquals("The strap didn't answer. Try again.", said())
        failure = IllegalStateException("broken")
        vm.restartStrap().join()
        assertEquals("Couldn't restart the strap.", said())
        assertEquals("restart strap failed: $failure", logged.last())
        assertEquals("restart strap failed: ${StrapCommandException("The strap isn't connected")}", logged.first())
    }

    /** Saves and restores nothing, and ends as [next] says. */
    private class FakeBackups : BackupRepository {
        var next: Result<Restored> = Result.success(Restored(0, settings = false, skipped = 0))
        override suspend fun write(to: BufferedSink) = to.use { it.writeUtf8("a copy"); next.getOrThrow(); Unit }
        override suspend fun restore(from: BufferedSource) = next.getOrThrow()
    }

    /** A strap that is never connected and only records the commands it is given. */
    private fun recordingStrap(): StrapController {
        val flows = mutableMapOf<String, Any>()
        return Proxy.newProxyInstance(StrapController::class.java.classLoader, arrayOf(StrapController::class.java)) { proxy, method, args ->
            when {
                method.name == "hashCode" -> System.identityHashCode(proxy)
                method.name == "equals" -> proxy === args?.firstOrNull()
                method.name == "toString" -> "recording strap"
                method.name == "getConnection" -> flows.getOrPut(method.name) { MutableStateFlow<ConnectionState>(ConnectionState.Disconnected) }
                StateFlow::class.java.isAssignableFrom(method.returnType) -> flows.getOrPut(method.name) { MutableStateFlow<Any?>(null) }
                SharedFlow::class.java.isAssignableFrom(method.returnType) -> flows.getOrPut(method.name) { MutableSharedFlow<Any?>() }
                method.returnType == java.lang.Boolean.TYPE -> false
                else -> {
                    commands += method.name
                    val failed = failure
                    @Suppress("UNCHECKED_CAST")
                    if (failed != null && args?.lastOrNull() is Continuation<*>) {
                        (args.last() as Continuation<Any?>).resumeWith(Result.failure(failed))
                        COROUTINE_SUSPENDED
                    } else Unit
                }
            }
        } as StrapController
    }
}
