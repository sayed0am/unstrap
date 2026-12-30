package org.openstrap.iphone

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.openstrap.protocol.helio.HelioKind
import org.openstrap.straps.pretendhelio.PretendHelio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The whole path with a pretend strap: pair, stay connected, sync when it is time, and come back. */
@OptIn(ExperimentalCoroutinesApi::class)
class StrapKeeperTest {
    private class Memory(val all: MutableMap<String, String> = mutableMapOf()) : Saved {
        override fun get(name: String) = all[name]
        override fun set(name: String, value: String?) { if (value == null) all.remove(name) else all[name] = value }
    }

    /** One start of the app. The strap and what is [saved] outlive it. */
    private class App(test: TestScope, val saved: Memory = Memory(), start: Long = START) {
        private val scope = test.backgroundScope

        /** Ends at the real time, as the sync itself looks at the phone's clock. */
        val now = { start + test.currentTime / 1000 }
        val lines = mutableListOf<String>()
        val bluetooth = PretendBluetooth(scope, { lines += it }, now)
        var holding = 0

        /** iOS wants the time back, by what it was asked for. */
        val ends = mutableMapOf<String, () -> Unit>()
        private val awake = object : Awake {
            override fun hold(why: String, onEnd: () -> Unit): Awake.Hold {
                holding++
                ends[why] = onEnd
                var held = true
                return Awake.Hold { if (held) holding--; held = false }
            }
        }
        val keeper = StrapKeeper(
            scope, HelioKind,
            PhoneParts(bluetooth, saved, awake, { lines += it }, now),
        )
        val state get() = keeper.state.value
        fun pair(key: String = PretendHelio.KEY, onLogin: () -> Unit = {}) = keeper.start(key.hexToByteArray(), onLogin)
    }

    private fun TestScope.wait(time: kotlin.time.Duration) {
        advanceTimeBy(time)
        runCurrent()
    }

    @Test
    fun pairsSyncsAndShowsHeartRate() = runTest {
        val app = App(this)
        var logins = 0
        app.keeper.setVisible(true)
        app.pair { logins++ }
        runCurrent()
        assertEquals(Stage.LOOKING, app.state.stage)
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, app.state.stage)
        assertEquals(1, logins)
        assertEquals(77, app.state.battery)
        assertEquals("3.27.0.1", app.state.firmware)
        assertNotNull(app.state.bpm)
        val sync = app.state.syncs.single()
        assertEquals(SyncReason.CONNECTED, sync.why)
        assertNull(sync.problem)
        assertFalse(sync.background)
        assertEquals(1440, app.state.dayMinutes)
        assertEquals(0, app.holding, "extra time from iOS never given back")
    }

    @Test
    fun stopsTheHeartRateWithTheAppInTheBackground() = runTest {
        val app = App(this)
        app.keeper.setVisible(true)
        app.pair()
        wait(10.seconds)
        app.keeper.setVisible(false)
        wait(5.seconds)
        assertNull(app.state.bpm)
        app.keeper.setVisible(true)
        wait(5.seconds)
        assertNotNull(app.state.bpm)
        // Opened again a moment after a sync, so there is no second one.
        assertEquals(1, app.state.syncs.size)
    }

    /** The night: nobody touches the phone, and only the strap's sign of life brings the minutes. */
    @Test
    fun aPingSyncsInTheBackground() = runTest {
        val app = App(this)
        app.pair()
        wait(10.seconds)
        assertEquals(SyncReason.CATCH_UP, app.state.syncs.single().why)
        wait(6.hours)
        assertEquals(1, app.state.syncs.size)
        app.bluetooth.ping()
        wait(10.seconds)
        val night = app.state.syncs.first()
        assertEquals(SyncReason.STRAP_PING, night.why)
        assertTrue(night.background)
        assertNull(night.problem)
        assertEquals(1440, app.state.dayMinutes)
        assertEquals(0, app.holding)
    }

    /** Whichever second of a minute the syncs fall on. */
    @Test
    fun aSecondPingRightAfterSyncsNothing() = runTest {
        for (second in 0..55 step 5) {
            val app = App(this, start = START / 60 * 60 - 60 + second)
            app.pair()
            wait(10.seconds)
            assertEquals(1, app.state.syncs.size)
            app.bluetooth.ping()
            wait(10.seconds)
            assertEquals(1, app.state.syncs.size, "at second $second")
            wait(3.minutes)
            app.bluetooth.ping()
            wait(10.seconds)
            assertEquals(2, app.state.syncs.size, "at second $second")
            app.keeper.forget()
        }
    }

    @Test
    fun comesBackAfterHoursOutOfReach() = runTest {
        val app = App(this)
        app.pair()
        wait(5.minutes)
        app.bluetooth.move(near = false)
        val gone = app.now()
        wait(7.hours)
        assertEquals(Stage.WAITING, app.state.stage)
        assertNull(app.state.battery)
        app.bluetooth.move(near = true)
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, app.state.stage)
        assertEquals(listOf(SyncReason.CATCH_UP, SyncReason.CATCH_UP), app.state.syncs.map { it.why })
        assertEquals(1440, app.state.dayMinutes)
        // The wish for the strap went to iOS at once, with no wait.
        assertEquals(2, app.bluetooth.asked.size)
        assertTrue(app.bluetooth.asked.last() <= gone + 1, "asked for only later")
    }

    @Test
    fun goesOnWhereItWasAfterARestart() = runTest {
        val saved = Memory()
        val first = App(this, saved)
        first.pair()
        wait(10.seconds)
        val minutes = first.state.received.first { it.name == "Minutes" }.records
        // iOS ended the app, and the strap comes back to a new one.
        val second = App(this, saved)
        assertTrue(second.keeper.paired)
        assertEquals(first.state.syncs, second.state.syncs)
        assertEquals(first.state.dayMinutes, second.state.dayMinutes)
        second.keeper.setVisible(true)
        second.pair()
        wait(20.minutes)
        second.keeper.setVisible(false)
        second.keeper.setVisible(true)
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, second.state.stage)
        assertEquals(SyncReason.OPENED, second.state.syncs.first().why)
        assertTrue(second.state.received.first { it.name == "Minutes" }.records in minutes + 15..minutes + 40)
    }

    @Test
    fun aWrongKeyIsNotTriedAgain() = runTest {
        val app = App(this)
        var logins = 0
        app.pair("0".repeat(32)) { logins++ }
        wait(1.hours)
        assertEquals(Stage.REFUSED, app.state.stage)
        assertEquals(0, logins)
        assertEquals(1, app.bluetooth.asked.size)
        assertFalse(app.keeper.paired, "tied to a strap it can't use")
        // The right one afterwards works.
        app.pair { logins++ }
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, app.state.stage)
        assertEquals(1, logins)
    }

    /** A strap that lets go each time must not cost the phone's battery, nor the strap's. */
    @Test
    fun waitsLongerAfterEachConnectionThatEndsAtOnce() = runTest {
        val app = App(this)
        app.pair()
        val waits = List(6) {
            while (app.state.stage != Stage.CONNECTED) wait(1.seconds)
            val dropped = dropOnce(app)
            val before = app.bluetooth.asked.size
            while (app.bluetooth.asked.size == before) wait(1.seconds)
            app.bluetooth.asked.last() - dropped
        }
        assertEquals(listOf(5L, 15, 60, 300, 300, 300), waits)
        while (app.state.stage != Stage.CONNECTED) wait(1.seconds)
        wait(2.minutes)
        assertEquals(dropOnce(app), app.bluetooth.asked.last(), "a connection that held is wanted back at once")
        assertEquals(0, app.holding)
    }

    /** Lets go of the strap and has it back in reach at once. Returns when that was. */
    private fun TestScope.dropOnce(app: App): Long {
        app.bluetooth.move(near = false)
        app.bluetooth.move(near = true)
        runCurrent()
        return app.now()
    }

    /** Paired, and in the 60 seconds after three connections in a row that ended at once. */
    private fun TestScope.waitingApp(): App {
        val app = App(this)
        app.pair()
        repeat(3) {
            while (app.state.stage != Stage.CONNECTED) wait(1.seconds)
            dropOnce(app)
        }
        wait(20.seconds)
        assertEquals(3, app.bluetooth.asked.size)
        assertEquals(1, app.holding, "iOS could put the app to sleep with no wish for the strap")
        return app
    }

    /** Asleep without a wish for the strap, the app would never be woken again. */
    @Test
    fun asksForTheStrapBeforeIosPutsTheAppToSleep() = runTest {
        val app = waitingApp()
        app.ends.getValue("wait")()
        runCurrent()
        assertEquals(app.now(), app.bluetooth.asked.last())
        assertEquals(4, app.bluetooth.asked.size)
        assertEquals(0, app.holding)
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, app.state.stage)
        assertEquals(4, app.bluetooth.asked.size)
    }

    @Test
    fun openingTheAppEndsTheWait() = runTest {
        val app = waitingApp()
        app.keeper.setVisible(true)
        runCurrent()
        assertEquals(4, app.bluetooth.asked.size)
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, app.state.stage)
        assertEquals(0, app.holding)
    }

    @Test
    fun bluetoothThatGoesOffDuringTheWaitIsWaitedFor() = runTest {
        val app = waitingApp()
        app.bluetooth.state.value = BluetoothState.OFF
        wait(10.minutes)
        assertEquals(Stage.NO_BLUETOOTH, app.state.stage)
        assertEquals(3, app.bluetooth.asked.size)
        assertEquals(0, app.holding)
        app.bluetooth.state.value = BluetoothState.ON
        wait(6.minutes)
        assertEquals(Stage.CONNECTED, app.state.stage)
    }

    @Test
    fun forgettingDuringTheWaitEndsIt() = runTest {
        val app = waitingApp()
        app.keeper.forget()
        wait(10.minutes)
        assertEquals(3, app.bluetooth.asked.size)
        assertEquals(0, app.holding)
        assertEquals(Stage.NO_STRAP, app.state.stage)
    }

    /** People share the log, so it says how much came, never what. */
    @Test
    fun theLogHoldsNoKeyAndNoReadings() = runTest {
        val app = App(this)
        app.keeper.setVisible(true)
        app.pair()
        wait(1.minutes)
        assertNotNull(app.state.bpm)
        assertEquals(1440, app.state.dayMinutes)
        assertTrue(app.lines.any { it.startsWith("history ") && " bytes (" in it }, "the sync isn't in the log at all")
        val bytes = Regex("[0-9a-f]{8,}")
        // What the strap says about itself and about a transfer: no readings.
        val about = listOf("services", "auth info", "device features", "battery version", "gdsp <")
        val told = app.lines.filter { line -> bytes.containsMatchIn(line) && about.none { line.startsWith(it) } }
        assertEquals(emptyList(), told)
        assertTrue(app.lines.none { PretendHelio.KEY in it.lowercase() })
        assertTrue(app.lines.none { it.startsWith("live hr") && "push" in it && " < " in it })
    }

    /** What came before the drop stays, the sync is written down as cut off, and the next connection goes on with it. */
    @Test
    fun aSyncThatIsCutOffIsTriedAgain() = runTest {
        val app = App(this)
        app.keeper.setVisible(true)
        app.pair()
        while (app.state.syncProgress == null) runNext()
        app.bluetooth.move(near = false)
        wait(1.seconds)
        assertEquals("The connection ended", app.state.syncs.single().problem)
        assertEquals(Stage.WAITING, app.state.stage)
        assertNull(app.state.syncProgress)
        assertEquals(1, app.holding, "only the wait for the next try")
        app.bluetooth.move(near = true)
        wait(20.seconds)
        assertEquals(0, app.holding)
        assertNull(app.state.syncs.first().problem)
        assertEquals(1440, app.state.dayMinutes)
    }

    private fun TestScope.runNext() = advanceTimeBy(1)

    @Test
    fun waitsForBluetoothAndSaysSo() = runTest {
        val app = App(this)
        app.pair()
        wait(5.minutes)
        app.bluetooth.state.value = BluetoothState.OFF
        app.bluetooth.move(near = false)
        wait(1.minutes)
        assertEquals(Stage.NO_BLUETOOTH, app.state.stage)
        assertEquals(BluetoothState.OFF, app.state.bluetooth)
        app.bluetooth.state.value = BluetoothState.ON
        app.bluetooth.move(near = true)
        wait(10.seconds)
        assertEquals(Stage.CONNECTED, app.state.stage)
    }

    @Test
    fun forgettingLeavesNothing() = runTest {
        val app = App(this)
        app.pair()
        wait(10.seconds)
        app.keeper.forget()
        wait(1.hours)
        assertEquals(Stage.NO_STRAP, app.state.stage)
        assertTrue(app.state.received.isEmpty() && app.state.syncs.isEmpty())
        assertFalse(app.keeper.paired)
        assertEquals(emptyMap(), app.saved.all)
        assertEquals(1, app.bluetooth.asked.size, "it connected again")
    }

    private companion object {
        val START = Clock.System.now().epochSeconds
    }
}
