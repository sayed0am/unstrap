package org.openstrap.core.repositories

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.nowSeconds
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.strap.StepTotals

/**
 * Today's step count from synced minutes plus the strap's live counter.
 *
 * A plausible live total is used as is (it also covers minutes another app already fetched). On firmware 3.25
 * the live total carries a large constant offset (11,368 steps with 1,836 m), while its increments stay right.
 * Then the counter is anchored to the synced history: each time the history total changes, the live reading
 * at that moment is remembered, and only the steps counted since are added on top.
 *
 * The anchor is state, so the app keeps one instance, built once at start, that Today and the
 * widgets share: a fresh one would show only the history total until the next sync (audit A5).
 *
 * The strap's reading carries no date, and it stays as it was while the strap is away. So the instance [follow]s the
 * readings and keeps the local day each one came on: after midnight the last one is yesterday's total, and it counts
 * for nothing until the strap sends a new one (data integrity item 10).
 */
class LiveSteps {
    /** The anchor and the last reading, changed in one step, as Today and the widgets ask from different threads. */
    private val kept = MutableStateFlow(Kept())

    /** Keeps the day of each reading of [readings] as it comes, [today] being the local date then, for as long as [scope] lives. */
    fun follow(readings: Flow<StepTotals?>, scope: CoroutineScope, today: () -> LocalDate = { Days.date(nowSeconds(), phoneZone()) }) {
        scope.launch { readings.collect { read(it, today()) } }
    }

    /** The strap sent [live] on [date]. */
    fun read(live: StepTotals?, date: LocalDate) {
        if (live != null) kept.update { it.copy(lastReading = live, readOn = date) }
    }

    /** [date]'s steps: a new day starts a new anchor, so yesterday's never carries over. */
    fun today(date: LocalDate, history: Int, live: StepTotals?): Int {
        val now = kept.updateAndGet { it.anchored(date, history, live) }
        val counted = now.current(date, live)
        return when {
            counted == null -> history
            counted.isPlausible -> maxOf(history, counted.steps)
            else -> history + (counted.steps - now.liveAtAnchor)
        }
    }

    /**
     * [live] when it counts on [date], else null: a reading that came on another day is that day's total. One not seen
     * yet has only just come, so it is today's. Leaves the anchor alone, for a caller that has no history to count from.
     */
    fun current(date: LocalDate, live: StepTotals?): StepTotals? = kept.value.current(date, live)

    private data class Kept(
        val day: LocalDate? = null,
        val anchoredHistory: Int = -1,
        val liveAtAnchor: Int = 0,
        /** The last reading the strap sent and the local day it came on, from [read]. */
        val lastReading: StepTotals? = null,
        val readOn: LocalDate? = null,
    ) {
        fun current(date: LocalDate, live: StepTotals?): StepTotals? = live?.takeUnless { it == lastReading && readOn != date }

        /** With the anchor [history] and [live] need on [date]: only an implausible count is added from one. */
        fun anchored(date: LocalDate, history: Int, live: StepTotals?): Kept {
            val today = if (date == day) this else copy(day = date, anchoredHistory = -1, liveAtAnchor = 0)
            val steps = current(date, live)?.takeUnless { it.isPlausible }?.steps ?: return today
            // Re-anchor on new synced data, and when the counter goes backwards (midnight reset or strap restart).
            val kept = history == today.anchoredHistory && steps >= today.liveAtAnchor
            return if (kept) today else today.copy(anchoredHistory = history, liveAtAnchor = steps)
        }
    }
}
