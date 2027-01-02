package org.openstrap.app.data

import kotlin.time.Duration.Companion.days
import org.openstrap.core.scores.epochSeconds
import kotlinx.datetime.atTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test
import org.openstrap.core.db.WorkoutHeartRate
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.Stats
import org.openstrap.core.scores.Workouts
import org.openstrap.core.today.MomentResolver

/** The medians moved onto [Stats] (D14) keep each caller's own variant. */
class MedianVariantsTest {
    @Test fun `the usual workout time takes the whole minute below a half`() {
        val zone = TimeZone.UTC
        val now = Instant.parse("2026-10-17T20:00:00Z")
        // Two Saturdays at 07:00 and 07:01 each: the mean of the middle two, 07:00.5, cut to 07:00.
        val starts = listOf(1L, 2L).flatMap { w ->
            val d = (now - (w * 7).days).toLocalDateTime(zone).date
            listOf(d.atTime(7, 0).epochSeconds(zone), d.atTime(7, 1).epochSeconds(zone))
        }
        assertEquals(LocalTime(7, 0), MomentResolver.usualWorkoutTime(starts, now, zone))
    }

    @Test fun `the usual load is the mean of the middle two`() {
        assertEquals(105f, Workouts.usualLoad(listOf(100, 110, 90, 120))!!, 0f)
        assertEquals(100f, Workouts.usualLoad(listOf(100, 110, 90))!!, 0f)
    }

    @Test fun `a heart rate at a moment is a reading that was taken`() {
        val hr = listOf(WorkoutHeartRate(0, 100, 120), WorkoutHeartRate(0, 101, 130))
        assertEquals(130, Workouts.heartRateAt(hr.map { it.timestamp to it.bpm }, 100))
    }

    @Test fun `the percentile interpolates`() {
        assertEquals(2.5f, Recovery.percentile(listOf(4f, 1f, 3f, 2f), 0.5f)!!, 1e-6f)
        assertEquals(1.3f, Recovery.percentile(listOf(4f, 1f, 3f, 2f), 0.1f)!!, 1e-6f)
    }
}
