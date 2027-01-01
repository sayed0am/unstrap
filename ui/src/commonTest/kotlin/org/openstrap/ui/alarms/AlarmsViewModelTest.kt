package org.openstrap.ui.alarms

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
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.openstrap.core.strap.AlarmsOnStrap
import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.MoveReminder
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.core.strap.StrapAlarms
import org.openstrap.core.strap.StrapChoice
import org.openstrap.core.strap.StrapHealthSettings
import org.openstrap.core.strap.StrapRefusal

/** The strap's alarms and health settings as the pages see them, with a strap that can refuse, fail or take its time. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlarmsViewModelTest {
    private val strap = FakeStrap()
    private val logged = mutableListOf<String>()
    private val models = mutableListOf<AlarmsViewModel>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun vm() = AlarmsViewModel(strap.alarms, strap.health, logged::add).also { models += it }
    private fun refused(reason: String) = StrapProblem.Refused(reason)
    private fun alarm(slot: Int, hour: Int, days: Int = 0) = StrapAlarm(slot, hour, 0, days, enabled = true)

    @Test fun `an unexpected failure has no reason to show and is logged`() {
        strap.alarmsFailure = IllegalStateException("Room cannot verify the data integrity")
        val state = vm().state.value
        assertFalse(state.loading)
        assertEquals(StrapProblem.Refused(null), state.alarmsError)
        assertTrue(logged.single().contains("Room cannot verify"))
    }

    @Test fun `a failed first read is Failed and not an empty list and there is nothing to add to`() {
        strap.alarmsFailure = StrapRefusal("The strap isn't connected")
        val vm = vm()
        val state = vm.state.value
        assertEquals(AlarmsRead.Failed(refused("The strap isn't connected")), state.read)
        assertNull(state.most)
        assertFalse(state.canAdd)
        assertNull(vm.freeSlot())
    }

    @Test fun `a save during a refresh is refused and the refresh that was asked for still runs after`() {
        val vm = vm()
        assertEquals(AlarmsRead.Loaded, vm.state.value.read)
        // A write is in flight and waiting on the strap.
        val hold = CompletableDeferred<Unit>().also { strap.hold = it }
        val writing = vm.save(alarm(1, 7), isNew = true)
        assertTrue(vm.state.value.busy)
        // A push asks for a refresh meanwhile, and a second save comes in.
        vm.refresh()
        val second = vm.save(alarm(2, 8), isNew = true)
        assertTrue(second.isCompleted)
        assertFalse(second.getCompleted())
        val readsBefore = strap.reads
        hold.complete(Unit)
        assertTrue(writing.getCompleted())
        // One read for the write, one more for the refresh that was waiting.
        assertEquals(readsBefore + 2, strap.reads)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `a failed save completes false so the sheet stays open`() {
        val vm = vm()
        strap.saveFailure = StrapRefusal("Slot taken")
        assertFalse(vm.save(alarm(1, 7), isNew = true).getCompleted())
        assertEquals(refused("Slot taken"), vm.state.value.error)
    }

    @Test fun `a failed alarms read leaves the health settings read and its own error on the Alarms page`() {
        strap.alarmsFailure = StrapRefusal("Alarms unreadable")
        val state = vm().state.value
        assertEquals(refused("Alarms unreadable"), state.alarmsError)
        assertNull(state.healthError)
        assertEquals(strap.held, state.health)
    }

    @Test fun `a failed health read leaves the alarms read and keeps the last good settings`() {
        val vm = vm()
        strap.healthFailure = StrapRefusal("Settings unreadable")
        vm.refresh()
        val state = vm.state.value
        assertEquals(refused("Settings unreadable"), state.healthError)
        assertNull(state.alarmsError)
        assertEquals(AlarmsRead.Loaded, state.read)
        assertEquals(1, state.alarms.size)
        assertEquals(strap.held, state.health)
    }

    @Test fun `a failed save's reason survives the refresh that was queued meanwhile`() {
        val vm = vm()
        val hold = CompletableDeferred<Unit>().also { strap.hold = it }
        val writing = vm.save(alarm(1, 7), isNew = true)
        vm.refresh()
        hold.completeExceptionally(StrapRefusal("Slot taken"))
        assertFalse(writing.getCompleted())
        assertEquals(refused("Slot taken"), vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `alarms are in the order they ring and a new one takes the lowest free slot`() {
        strap.stored += alarm(2, 5)
        val vm = vm()
        assertEquals(listOf(2, 0), vm.state.value.alarms.map { it.slot })
        assertEquals(1, vm.freeSlot())
        assertTrue(vm.save(alarm(1, 23), isNew = true).getCompleted())
        assertNull(vm.freeSlot())
        assertFalse(vm.state.value.canAdd)
    }

    @Test fun `switching an alarm keeps what the strap has with it`() {
        strap.stored[0] = strap.stored[0].copy(own = "the strap's own")
        val vm = vm()
        vm.setEnabled(vm.state.value.alarms.single(), false)
        assertEquals("the strap's own", strap.stored.single().own)
        assertFalse(strap.stored.single().enabled)
    }

    @Test fun `alarms that changed on the strap are read again`() {
        val vm = vm()
        strap.stored[0] = strap.stored[0].copy(enabled = false)
        strap.alarmChanges.tryEmit(Unit)
        assertFalse(vm.state.value.alarms.single().enabled)
    }

    @Test fun `a setting changed on the strap shows without a read`() {
        val vm = vm()
        val reads = strap.reads
        strap.healthChanges.tryEmit(strap.held.copy(shareHeartRate = false))
        assertEquals(false, vm.state.value.health?.shareHeartRate)
        assertEquals(reads, strap.reads)
    }

    @Test fun `heart rate alerts need a reading every minute or faster`() {
        fun available(every: Int?) = AlarmsUiState(health = HealthSettings(heartRateEvery = every?.let { StrapChoice(it) })).alertsAvailable
        assertEquals(listOf(true, true, false, false, false), listOf(HealthSettings.CONTINUOUS, 1, 5, 0, null).map(::available))
    }

    @Test fun `a change before the settings were read asks the strap nothing`() {
        strap.healthFailure = StrapRefusal("Settings unreadable")
        val vm = vm()
        assertFalse(vm.change(HealthChange.HighHeartRate(150)).getCompleted())
        assertEquals(StrapProblem.NotLoaded, vm.state.value.error)
        assertTrue(strap.changes.isEmpty())
    }

    @Test fun `a refused change says the strap's reason on its page and one thing on the Strap page`() {
        val vm = vm()
        strap.changeFailure = StrapRefusal("refused")
        vm.change(HealthChange.HighHeartRate(150))
        assertEquals(refused("refused"), vm.state.value.error)
        vm.setShareHeartRate(false)
        assertEquals(StrapProblem.SettingNotTaken, vm.state.value.error)
        assertEquals("strap setting not taken: refused", logged.single())
    }

    @Test fun `a move reminder is changed from what the strap holds and left alone on a strap without one`() {
        val vm = vm()
        vm.updateMoveReminder { it.copy(from = 9 * 60) }
        assertEquals(HealthChange.Move(MoveReminder(true, 9 * 60, 21 * 60, null)), strap.changes.single())
        strap.held = strap.held.copy(moveReminder = null)
        vm.refresh()
        vm.updateMoveReminder { it.copy(on = false) }
        assertEquals(1, strap.changes.size)
        assertNull(vm.state.value.error)
    }

    /** A strap with room for 3 alarms that holds one. A save waits for [hold]. */
    private class FakeStrap {
        val stored = mutableListOf(StrapAlarm(0, 6, 0, StrapAlarm.WEEKDAYS, enabled = true))
        var held = HealthSettings(shareHeartRate = true, moveReminder = MoveReminder(true, 8 * 60, 21 * 60, null))
        val changes = mutableListOf<HealthChange>()
        val alarmChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val healthChanges = MutableSharedFlow<HealthSettings>(extraBufferCapacity = 1)
        var reads = 0
        var hold: CompletableDeferred<Unit>? = null
        var saveFailure: Exception? = null
        var alarmsFailure: Exception? = null
        var healthFailure: Exception? = null
        var changeFailure: Exception? = null

        val alarms = object : StrapAlarms {
            override val changes get() = alarmChanges
            override suspend fun read(): AlarmsOnStrap {
                reads++
                alarmsFailure?.let { throw it }
                return AlarmsOnStrap(3, stored.toList())
            }
            override suspend fun save(alarm: StrapAlarm, isNew: Boolean) {
                hold?.await()
                saveFailure?.let { throw it }
                stored.removeAll { it.slot == alarm.slot }
                stored += alarm
            }
            override suspend fun delete(alarm: StrapAlarm) { stored.removeAll { it.slot == alarm.slot } }
            override suspend fun deleteAll() = stored.clear()
        }

        val health = object : StrapHealthSettings {
            override val changes get() = healthChanges
            override suspend fun read(): HealthSettings = healthFailure?.let { throw it } ?: held
            override suspend fun change(change: HealthChange) {
                changeFailure?.let { throw it }
                this@FakeStrap.changes += change
            }
        }
    }
}
