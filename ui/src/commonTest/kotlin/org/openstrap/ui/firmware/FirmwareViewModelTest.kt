package org.openstrap.ui.firmware

import androidx.lifecycle.viewModelScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.strap.FirmwareImage
import org.openstrap.core.strap.FirmwareUpdate
import org.openstrap.core.strap.InstallStage
import org.openstrap.core.strap.NotAnImageException
import org.openstrap.core.strap.StrapFirmware
import org.openstrap.core.strap.StrapInfo
import org.openstrap.core.strap.UpdatePart
import org.openstrap.ui.FakeStrapLink
import org.openstrap.ui.alarms.MemoryStore

/** The steps of a firmware update, with a strap's firmware that waits, fails or answers as the test says. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirmwareViewModelTest {
    private val settings = SettingsStore(MemoryStore())
    private val strap = FakeStrapLink()
    private val firmware = FakeFirmware()
    private val logged = mutableListOf<String>()
    private lateinit var vm: FirmwareViewModel

    private val account = ZeppAccount("token", "5", "https://example.com/", china = true)
    private val info = StrapInfo("3.27", "1", "serial", dfuAvailable = true)
    private val part = UpdatePart("firmware", "3.28", 10, known = true)
    private val image = FirmwareImage(ByteArray(4), part, null, emptyList())

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        vm = FirmwareViewModel(strap, firmware, settings, logged::add)
    }

    @AfterTest fun tearDown() {
        vm.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private fun failed(problem: FirmwareProblem) = FirmwareStep.Failed(problem)

    @Test fun `a check needs an account and the strap's version`() = runTest {
        vm.check()
        assertEquals(failed(FirmwareProblem.NoAccount), vm.step.value)
        vm.saveAccount(" token ", " 5 ", " ", false).join()
        assertEquals(ZeppAccount("token", "5", ZeppAccount.DEFAULT_API_BASE, false), settings.zeppAccount.first())
        vm.check()
        assertEquals(failed(FirmwareProblem.NoVersion), vm.step.value)
        strap.info.value = info
        vm.check()
        assertEquals(FirmwareStep.Checked(null), vm.step.value)
    }

    @Test fun `a sign-in without a strap keeps the region saved before`() = runTest {
        vm.saveSignIn(account, null).join()
        assertEquals(false, settings.zeppAccount.first()?.china)
        vm.saveSignIn(account, true).join()
        vm.saveSignIn(account.copy(china = false), null).join()
        assertEquals(true, settings.zeppAccount.first()?.china)
    }

    @Test fun `a failed check or download keeps the failure for the words and the log`() = runTest {
        vm.saveSignIn(account, true).join()
        strap.info.value = info
        val down = IllegalStateException("down").also { firmware.failure = it }
        vm.check()
        assertEquals(failed(FirmwareProblem.Check(down)), vm.step.value)
        vm.download(part)
        assertEquals(failed(FirmwareProblem.Download(down)), vm.step.value)
        assertEquals(listOf("firmware check failed: $down", "firmware download failed: $down"), logged)
    }

    @Test fun `a part the app can't install isn't fetched`() {
        vm.download(part.copy(kind = "odd", known = false))
        assertEquals(failed(FirmwareProblem.UnknownPart("odd")), vm.step.value)
    }

    @Test fun `a download shows how far it is and nothing else interrupts it`() = runTest {
        val hold = CompletableDeferred<Unit>().also { firmware.hold = it }
        vm.download(part)
        firmware.progress!!(0.5f)
        assertEquals(FirmwareStep.Downloading(part, 0.5f), vm.step.value)
        vm.check()
        vm.reset()
        vm.loadFile("a file").join()
        assertEquals(FirmwareStep.Downloading(part, 0.5f), vm.step.value)
        hold.complete(Unit)
        assertEquals(FirmwareStep.Ready(image), vm.step.value)
        // A callback that comes after the end doesn't pull the step back.
        firmware.progress!!(0.9f)
        assertEquals(FirmwareStep.Ready(image), vm.step.value)
    }

    @Test fun `a picked file of the wrong size says so and any other failure only that it wasn't read`() = runTest {
        firmware.failure = NotAnImageException(10)
        vm.loadFile("a file").join()
        assertEquals(failed(FirmwareProblem.FileSize(10)), vm.step.value)
        assertTrue(logged.isEmpty())
        firmware.failure = IllegalStateException("denied")
        vm.loadFile("a file").join()
        assertEquals(failed(FirmwareProblem.FileUnread), vm.step.value)
        assertEquals("firmware: file not read: ${firmware.failure}", logged.single())
    }

    @Test fun `what has to be put right before an install`() {
        assertEquals(listOf<InstallBlock>(InstallBlock.NotConnected), vm.blockers())
        strap.connection.value = ConnectionState.Connected(null, "3.27")
        strap.info.value = info.copy(dfuAvailable = false)
        assertEquals(listOf(InstallBlock.BatteryUnknown, InstallBlock.NoService), vm.blockers())
        strap.info.value = info
        strap.connection.value = ConnectionState.Connected(30, "3.27")
        assertEquals(listOf<InstallBlock>(InstallBlock.BatteryLow(30, 30)), vm.blockers())
        strap.connection.value = ConnectionState.Connected(31, "3.27")
        assertTrue(vm.blockers().isEmpty())
    }

    @Test fun `nothing is sent to the strap while updates are off`() {
        strap.connection.value = ConnectionState.Connected(80, "3.27")
        vm.install(image)
        assertEquals(failed(FirmwareProblem.UpdatesOff), vm.step.value)
        assertEquals(0, firmware.installs)
    }

    private inner class FakeFirmware : StrapFirmware {
        var failure: Exception? = null
        var hold: CompletableDeferred<Unit>? = null
        var progress: ((Float) -> Unit)? = null
        var installs = 0
        override suspend fun check(account: ZeppAccount): FirmwareUpdate? = failure?.let { throw it }
        override suspend fun download(part: UpdatePart, onProgress: (Float) -> Unit): FirmwareImage {
            progress = onProgress
            hold?.await()
            return failure?.let { throw it } ?: image
        }
        override suspend fun read(place: String): FirmwareImage = failure?.let { throw it } ?: image
        override suspend fun install(image: FirmwareImage, onProgress: (InstallStage, Float?) -> Unit) { installs++ }
    }
}
