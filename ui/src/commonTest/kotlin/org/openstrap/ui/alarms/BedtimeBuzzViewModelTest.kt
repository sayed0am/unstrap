package org.openstrap.ui.alarms

import androidx.lifecycle.viewModelScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import org.openstrap.core.settings.BedtimeBuzzSettings
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.today.BedtimePlan
import org.openstrap.core.today.NextBuzz
import org.openstrap.core.today.PhoneClock

/** The Bedtime buzz page's choices, and how it says the next buzz (#87). */
@OptIn(ExperimentalCoroutinesApi::class)
class BedtimeBuzzViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val test = TestScope(main)
    private var now = Instant.parse("2026-11-13T23:59:30Z")
    private val plan = MutableStateFlow<BedtimePlan?>(null)
    private val alerts = FakeAlerts()
    private lateinit var vm: BedtimeBuzzViewModel

    @BeforeTest fun setUp() {
        Dispatchers.setMain(main)
        vm = BedtimeBuzzViewModel(SettingsStore(MemoryStore()), plan, alerts::preview, PhoneClock({ now }, { TimeZone.UTC }))
    }

    @AfterTest fun tearDown() {
        vm.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private val friday = LocalDate(2026, 11, 13)

    private fun shown(now: String, night: LocalDate, at: String) =
        ShownBuzz.of(NextBuzz(night, Instant.parse("${at}:00Z")), Instant.parse("${now}:00Z"), TimeZone.UTC)

    @Test fun `the next buzz is tonight's on both sides of midnight`() {
        val late = LocalTime(22, 39)
        val pastMidnight = LocalTime(0, 20)
        val morning = LocalTime(8, 30)
        assertEquals(ShownBuzz(ShownBuzz.Day.Tonight, late), shown("2026-11-13T09:00", friday, "2026-11-13T22:39"))
        assertEquals(ShownBuzz(ShownBuzz.Day.Tonight, pastMidnight), shown("2026-11-13T23:00", friday, "2026-11-14T00:20"))
        assertEquals(ShownBuzz(ShownBuzz.Day.Tonight, pastMidnight), shown("2026-11-14T00:05", friday, "2026-11-14T00:20"))
        assertEquals(ShownBuzz(ShownBuzz.Day.Tomorrow, late), shown("2026-11-13T23:00", LocalDate(2026, 11, 14), "2026-11-14T22:39"))
        assertEquals(ShownBuzz(ShownBuzz.Day.Today, morning), shown("2026-11-14T06:00", friday, "2026-11-14T08:30"))
        assertEquals(ShownBuzz(ShownBuzz.Day.Tomorrow, morning), shown("2026-11-13T20:00", friday, "2026-11-14T08:30"))
    }

    @Test fun `tomorrow's buzz becomes tonight's when midnight passes with the page open`() = test.runTest {
        plan.value = BedtimePlan(next = NextBuzz(LocalDate(2026, 11, 14), Instant.parse("2026-11-14T22:39:00Z")))
        backgroundScope.launch { vm.next.collect {} }
        runCurrent()
        assertEquals(ShownBuzz.Day.Tomorrow, vm.next.value?.day)
        now += 1.minutes
        advanceTimeBy(1.minutes)
        assertEquals(ShownBuzz.Day.Tonight, vm.next.value?.day)
    }

    @Test fun `a set time turns the buzz on and the usual one can be gone back to`() = test.runTest {
        vm.setTime(22 * 60).join()
        assertEquals(BedtimeBuzzSettings(on = true, time = 22 * 60), vm.chosen.value)
        vm.setTime(null).join()
        vm.setBefore(60).join()
        assertEquals(BedtimeBuzzSettings(on = true, before = 60), vm.chosen.value)
        vm.setOn(false).join()
        assertEquals(BedtimeBuzzSettings(on = false, before = 60), vm.chosen.value)
    }

    @Test fun `a picked buzz is kept and played and one that fails is said until the page closes`() = test.runTest {
        vm.setPattern(BuzzPattern.ONE_LONG).join()
        assertEquals(listOf<Any>(BuzzPattern.ONE_LONG), alerts.played)
        assertNull(vm.playError.value)
        alerts.fail = IllegalStateException()
        vm.setPattern(BuzzPattern.THREE_SHORT).join()
        assertEquals(BuzzPattern.THREE_SHORT, vm.chosen.value?.pattern)
        assertEquals(BuzzFailed(null), vm.playError.value)
        vm.clearPlayError()
        assertNull(vm.playError.value)
    }
}
