package org.openstrap.core.today

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toLocalDateTime
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.plusDays

/** The next bedtime buzz: when it comes, and the [night] it is for, by the day that evening is on. */
data class NextBuzz(val night: LocalDate, val at: Instant)

/** What the pages show of the bedtime buzz: the [usual] bedtime in minutes after midnight and the [next] buzz, null for none. */
data class BedtimePlan(val usual: Int? = null, val next: NextBuzz? = null)

/** When the bedtime buzz comes and why one is skipped, apart from the phone so it can be tested. */
object BedtimeRule {
    private const val NOON = 12 * 60
    private const val SECONDS_A_MINUTE = 60

    /** An alarm set without exact alarms can come 10 minutes late, and this is just past that. */
    private val LATEST = 11.minutes

    /**
     * The next buzz after [now], [before] minutes ahead of [bedtime] (minutes after midnight), leaving out the night
     * that was already [handled]. A bedtime before noon is the next day's, so 00:30 belongs to the evening before it.
     * The one [planned], whose alarm is set, is still the next while its alarm may only be late.
     */
    @Suppress("LongParameterList") // The clock, the choice and what was done, all plain values.
    fun next(now: Instant, zone: TimeZone, bedtime: Int, before: Int, handled: LocalDate?, planned: Instant? = null): NextBuzz {
        val clock = LocalTime.fromSecondOfDay(bedtime * SECONDS_A_MINUTE)
        val today = now.toLocalDateTime(zone).date
        return generateSequence(today.minusDays(1)) { it.plusDays(1) }
            .filter { it != handled }
            .map { night ->
                val day = if (bedtime < NOON) night.plusDays(1) else night
                NextBuzz(night, Instant.fromEpochSeconds(day.atTime(clock).epochSeconds(zone)) - before.minutes)
            }
            .first { it.at > now || (it.at == planned && now - it.at <= LATEST) }
    }

    /** How things stand when a buzz is due. [worn] and [asleep] are null when the strap hasn't said. */
    data class Moment(
        val late: Duration,
        val workout: Boolean,
        val doNotDisturb: Boolean,
        val connected: Boolean,
        val worn: Boolean?,
        val asleep: Boolean?,
    )

    enum class Skip { Late, Workout, DoNotDisturb, NotConnected, OffWrist, Asleep }

    /** Why the buzz stays away at [m], null to play it. */
    fun skip(m: Moment): Skip? = when {
        m.late > LATEST -> Skip.Late
        m.workout -> Skip.Workout
        m.doNotDisturb -> Skip.DoNotDisturb
        !m.connected -> Skip.NotConnected
        m.worn == false -> Skip.OffWrist
        m.asleep == true -> Skip.Asleep
        else -> null
    }
}
