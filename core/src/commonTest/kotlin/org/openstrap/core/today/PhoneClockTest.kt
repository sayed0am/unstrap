package org.openstrap.core.today

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext

/** The date moves on at midnight on the minute tick, and at once when the phone's clock or zone changes (audit C10). */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneClockTest {
    private var now = Instant.parse("2026-01-15T23:59:30Z")
    private var zone: TimeZone = TimeZone.UTC
    private val clock = PhoneClock({ now }, { zone })
    private val jan15 = LocalDate(2026, 1, 15)
    private val jan16 = LocalDate(2026, 1, 16)

    @Test fun `today moves on at the first minute past midnight once`() = runTest {
        val dates = mutableListOf<LocalDate>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { clock.dates().collect { dates += it } }
        runCurrent()
        assertEquals(listOf(jan15), dates)
        now += 1.minutes
        // Not before the minute ends: the clock is only read on the tick.
        advanceTimeBy(29_000)
        assertEquals(listOf(jan15), dates)
        advanceTimeBy(1_001)
        assertEquals(listOf(jan15, jan16), dates)
        // Later minutes of the same day add nothing.
        now += 5.minutes
        advanceTimeBy(5.minutes)
        assertEquals(listOf(jan15, jan16), dates)
    }

    @Test fun `a change of the clock or the zone is read at once`() = runTest {
        val changes = MutableSharedFlow<Unit>()
        val dates = mutableListOf<LocalDate>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { clock.dates(changes).collect { dates += it } }
        runCurrent()
        zone = TimeZoneContext.System.get("Asia/Dubai")
        changes.emit(Unit)
        now += 3.days
        changes.emit(Unit)
        assertEquals(listOf(jan15, jan16, LocalDate(2026, 1, 19)), dates)
    }
}
