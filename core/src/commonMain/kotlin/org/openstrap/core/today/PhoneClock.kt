package org.openstrap.core.today

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.scores.phoneZone

/** The phone's time and zone, each asked afresh, so it follows a change of either. Tests pass ones they move by hand. */
class PhoneClock(private val now: () -> Instant = Clock.System::now, val zone: () -> TimeZone = ::phoneZone) {
    fun seconds(): Long = now().epochSeconds

    /** The date now. */
    fun today(): LocalDate = now().toLocalDateTime(zone()).date

    /**
     * Today's date as it moves, for screens left open past midnight (audit C10): at once and again at each new minute
     * and on each of [changes], only when the date moved. A date read once when a view model is made stays on the day
     * it was made, so the day shown and today's live steps never roll over.
     */
    fun dates(changes: Flow<Unit> = emptyFlow()): Flow<LocalDate> {
        val minutes = flow {
            while (true) {
                emit(Unit)
                delay(MINUTE_MS - now().toEpochMilliseconds().mod(MINUTE_MS))
            }
        }
        return merge(minutes, changes).map { today() }.distinctUntilChanged()
    }

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
