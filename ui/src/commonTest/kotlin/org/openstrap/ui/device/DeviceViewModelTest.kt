package org.openstrap.ui.device

import androidx.lifecycle.viewModelScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.openstrap.core.phone.BackgroundLink
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.phone.BackupOutcome
import org.openstrap.core.phone.Backups
import org.openstrap.core.phone.HealthStore
import org.openstrap.core.phone.Restored
import org.openstrap.core.settings.BackupEvery
import org.openstrap.core.settings.PairedDevice
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.FoundStrap
import org.openstrap.core.strap.StrapRefusal
import org.openstrap.ui.FakeStrapLink
import org.openstrap.ui.alarms.MemoryStore

/** Pairing, the strap's commands, backups and the health store, and what each says it came to. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceViewModelTest {
    private val settings = SettingsStore(MemoryStore())
    private val strap = FakeStrapLink()
    private val background = FakeBackground()
    private val backups = FakeBackups()
    private val health = FakeHealth()
    private val logged = mutableListOf<String>()
    private val seen = MutableSharedFlow<FoundStrap>(extraBufferCapacity = 4)
    private var scan = { seen as kotlinx.coroutines.flow.Flow<FoundStrap> }
    private lateinit var vm: DeviceViewModel

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        vm = DeviceViewModel(settings, strap, background, { scan() }, backups, health, sampleData = {}, log = logged::add)
    }

    @AfterTest fun tearDown() {
        vm.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private val message get() = vm.message.value

    @Test fun `a pasted key and address are cleaned up before pairing`() = runTest {
        vm.pair(" aa:bb:cc:00:11:22 ", "My strap", "0X 00:11 22 33 44 55 66 77 88 99 AA bb cc dd ee ff")
        assertEquals(PairedDevice("AA:BB:CC:00:11:22", KEY, "My strap"), settings.pairedDevice.first())
        assertEquals(listOf("connect"), strap.asked)
        assertNull(message)
    }

    @Test fun `a wrong key or address pairs nothing and says which`() = runTest {
        vm.pair("AA:BB:CC:00:11:22", "My strap", "0x0011")
        assertEquals(DeviceMessage.KeyInvalid(4), message)
        vm.pair("AA-BB", "My strap", KEY)
        assertEquals(DeviceMessage.AddressInvalid, message)
        assertNull(settings.pairedDevice.first())
        assertTrue(strap.asked.isEmpty())
    }

    @Test fun `pairing offers the background link once on a phone that has one`() {
        background.supported = true
        vm.pair("AA:BB:CC:00:11:22", "My strap", KEY)
        assertTrue(vm.offerBackground.value)
        vm.backgroundOffered()
        background.linked.value = true
        vm.pair("AA:BB:CC:00:11:22", "My strap", KEY)
        assertFalse(vm.offerBackground.value)
    }

    @Test fun `a Zepp sign-in is kept with or without a key for the strap`() = runTest {
        val account = ZeppAccount("token", "5", "https://example.com/", false)
        vm.signInAndPair(account, null).join()
        assertEquals(DeviceMessage.NoKey, message)
        assertEquals(account, settings.zeppAccount.first())
        vm.signInAndPair(account, PairedDevice("AA:BB:CC:00:11:22", KEY, "My strap")).join()
        assertEquals(KEY, settings.pairedDevice.first()?.authKeyHex)
    }

    @Test fun `forgetting the strap disconnects and unlinks it too`() = runTest {
        vm.pair("AA:BB:CC:00:11:22", "My strap", KEY)
        vm.forget().join()
        assertEquals(listOf("connect", "disconnect"), strap.asked)
        assertEquals(listOf("AA:BB:CC:00:11:22"), background.unlinked)
        assertNull(settings.pairedDevice.first())
    }

    @Test fun `find strap and restart that fail give the strap's reason or none`() = runTest {
        strap.failure = StrapRefusal("The strap isn't connected")
        vm.findStrap().join()
        assertEquals(DeviceMessage.FindFailed("The strap isn't connected"), message)
        vm.stopFindingStrap().join()
        assertEquals(DeviceMessage.StopFindFailed("The strap isn't connected"), message)
        assertEquals(listOf("find strap failed: ${strap.failure}", "stop finding strap failed: ${strap.failure}"), logged)
        vm.restartStrap().join()
        assertEquals(DeviceMessage.RestartFailed("The strap isn't connected"), message)
        strap.failure = IllegalStateException("broken")
        vm.restartStrap().join()
        assertEquals(DeviceMessage.RestartFailed(null), message)
        assertEquals("restart strap failed: ${strap.failure}", logged.last())
        strap.failure = null
        vm.restartStrap().join()
        assertEquals(DeviceMessage.Restarting, message)
    }

    @Test fun `straps found are listed once each with the nearest first and a scan that fails ends`() {
        vm.startScan()
        listOf(FoundStrap("A", "one", -70), FoundStrap("B", "two", -50), FoundStrap("A", "one", -40)).forEach { seen.tryEmit(it) }
        assertEquals(listOf("A" to -40, "B" to -50), vm.scan.value.found.map { it.address to it.rssi })
        vm.stopScan()
        assertFalse(vm.scan.value.scanning)
        scan = { flow { error("Bluetooth is off") } }
        vm.startScan()
        assertEquals(ScanUiState(error = "Bluetooth is off"), vm.scan.value)
    }

    @Test fun `saving and restoring a copy say what came of it`() = runTest {
        vm.saveCopy("a place").join()
        assertEquals(DeviceMessage.CopySaved, message)
        vm.restoreCopy("a place").join()
        assertEquals(DeviceMessage.CopyRestored(Restored(12, true, 1)), message)
        val full = IllegalStateException("full").also { backups.failure = it }
        vm.saveCopy("a place").join()
        assertEquals(DeviceMessage.CopyNotSaved(full), message)
        vm.restoreCopy("a place").join()
        assertEquals(DeviceMessage.CopyNotRestored(full), message)
        assertEquals(listOf("save a copy failed: $full", "restore a copy failed: $full"), logged)
    }

    @Test fun `a folder picked is backed up into at once and only a failure is said`() = runTest {
        vm.chooseBackupFolder("a folder").join()
        assertEquals(1, backups.runs)
        assertNull(message)
        backups.outcome = BackupOutcome.Recording
        vm.chooseBackupFolder("a folder").join()
        assertEquals(DeviceMessage.BackedUp(BackupOutcome.Recording), message)
        backups.keeps = false
        vm.chooseBackupFolder("a folder").join()
        assertEquals(DeviceMessage.FolderRefused, message)
        assertEquals(2, backups.runs)
    }

    @Test fun `a second back up now while one runs does nothing`() = runTest {
        val hold = CompletableDeferred<Unit>().also { backups.hold = it }
        val first = vm.backUpNow()
        assertTrue(vm.backingUp.value)
        vm.backUpNow().join()
        assertEquals(1, backups.runs)
        hold.complete(Unit)
        first.join()
        assertFalse(vm.backingUp.value)
        assertEquals(DeviceMessage.BackedUp(BackupOutcome.Done("today.zip")), message)
    }

    @Test fun `the health store says how many records went across or why not`() = runTest {
        vm.importHealthConnect().join()
        assertEquals(DeviceMessage.HealthRestored(3), message)
        vm.exportHealthConnect().join()
        assertEquals(DeviceMessage.HealthCopied(3), message)
        vm.setAutoHealthConnect(true).join()
        assertEquals(DeviceMessage.HealthAutoOn(3), message)
        vm.clearMessage()
        vm.setAutoHealthConnect(false).join()
        vm.setWeightRead(true).join()
        assertNull(message)
        val gone = IllegalStateException("gone").also { health.failure = it }
        vm.importHealthConnect().join()
        assertEquals(DeviceMessage.HealthNotRestored(gone), message)
        vm.exportHealthConnect().join()
        assertEquals(DeviceMessage.HealthNotCopied(gone), message)
        vm.setAutoHealthConnect(true).join()
        assertEquals(DeviceMessage.HealthAutoFailed(gone), message)
        vm.setWeightRead(true).join()
        assertEquals(DeviceMessage.WeightNotRead(gone), message)
        vm.clearMessage()
        // A check as the page opens isn't something the user asked for, so it only logs.
        vm.checkAutoHealthConnect().join()
        assertNull(message)
        assertEquals("health connect: auto sync check failed: $gone", logged.last())
    }

    private class FakeBackground : BackgroundLink {
        override var supported = false
        override val linked = MutableStateFlow(false)
        override val offerHidden = MutableStateFlow(false)
        override val unrestricted = MutableStateFlow(false)
        val unlinked = mutableListOf<String>()
        override suspend fun check() = Unit
        override suspend fun unlink(address: String) { unlinked += address }
    }

    private class FakeBackups : Backups {
        var failure: Exception? = null
        var outcome: BackupOutcome = BackupOutcome.Done("today.zip")
        var keeps = true
        var runs = 0
        var hold: CompletableDeferred<Unit>? = null
        override suspend fun saveCopy(place: String) { failure?.let { throw it } }
        override suspend fun restoreCopy(place: String) = failure?.let { throw it } ?: Restored(12, true, 1)
        override suspend fun chooseFolder(place: String) = keeps
        override suspend fun setEvery(every: BackupEvery) = Unit
        override suspend fun folder() = BackupFolder()
        override suspend fun turnOff() = Unit
        override suspend fun backUpNow(): BackupOutcome {
            runs++
            hold?.await()
            return outcome
        }
    }

    private class FakeHealth : HealthStore {
        var failure: Exception? = null
        private fun records() = failure?.let { throw it } ?: 3
        override suspend fun restore() = records()
        override suspend fun copyNow() = records()
        override suspend fun startAutoSync() = records()
        override suspend fun checkAutoSync() { records() }
        override suspend fun startWeight() { records() }
        override suspend fun stopWeight() = Unit
    }

    private companion object {
        /** A made-up key. */
        const val KEY = "00112233445566778899aabbccddeeff"
    }
}
