package org.openstrap.ui.alarms

import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.today.NextBuzz

/** An evening's hours: a buzz from 17:00 to 05:00 is tonight's or tomorrow night's, whichever side of midnight it's on. */
private const val EVENING = 17
private const val MORNING = 5

/** The next buzz as the page says it: "Tonight at 22:39", "Today at 08:30" (someone who sleeps by day) or "Tomorrow at 22:39". */
data class ShownBuzz(val day: Day, val time: LocalTime) {
    enum class Day { Tonight, Today, Tomorrow }

    companion object {
        /** [next] as it reads [now]. */
        fun of(next: NextBuzz, now: Instant, zone: TimeZone): ShownBuzz {
            val at = next.at.toLocalDateTime(zone)
            val today = now.toLocalDateTime(zone).date
            val night = at.hour >= EVENING || at.hour < MORNING
            val day = when {
                night && next.night <= today -> Day.Tonight
                !night && at.date == today -> Day.Today
                else -> Day.Tomorrow
            }
            return ShownBuzz(day, at.time)
        }
    }
}
