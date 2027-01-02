package org.openstrap.app.ui.workout

import org.openstrap.ui.workout.readyLast
import kotlinx.datetime.atTime
import kotlinx.datetime.TimeZone
import org.openstrap.core.scores.epochSeconds
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openstrap.core.db.Workout
import org.openstrap.core.scores.WorkoutAnalysis

/** Ready's hero with no goal shows last time (board HaloReadyEveryKind): one big figure, the rest in a line. */
class ReadyLastTest {
    @get:org.junit.Rule val localeRule = org.openstrap.app.testing.LocaleRule()

    private val today = LocalDate(2026, 11, 13)
    private val wednesday = LocalDate(2026, 11, 11).atTime(18, 0).epochSeconds(TimeZone.UTC)

    private fun analysis(sport: Int, seconds: Long, meters: Float? = null, sets: Int? = null) = WorkoutAnalysis(
        Workout(wednesday, wednesday + seconds, sport, seconds.toInt(), null, null, null, null, null, null, null, null, null),
        wednesday + seconds, emptyList(), null, null, null, null, List(5) { 0 }, 190, fromPhone = true,
        distanceMeters = meters, sets = sets,
    )

    @Test fun `a walk shows its distance, then its time and pace`() {
        val hero = readyLast(analysis(3, 28 * 60 + 10, meters = 2400f), today, TimeZone.UTC)!!.hero!!
        assertEquals("2.4", hero.number)
        assertEquals("km", hero.unit)
        assertEquals("28 min 10 at 11:44 per km", hero.line)
    }

    @Test fun `strength shows its sets and its time`() {
        val hero = readyLast(analysis(52, 43 * 60 + 5, sets = 15), today, TimeZone.UTC)!!.hero!!
        assertEquals("15", hero.number)
        assertEquals("sets", hero.unit)
        assertEquals("43 min 05 in all", hero.line)
    }

    @Test fun `anything else shows its minutes`() {
        val hero = readyLast(analysis(60, 30 * 60), today, TimeZone.UTC)!!.hero!!
        assertEquals("30", hero.number)
        assertEquals("min", hero.unit)
        assertNull(hero.line)
    }
}
