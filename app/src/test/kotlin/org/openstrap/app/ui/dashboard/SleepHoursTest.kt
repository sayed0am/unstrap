package org.openstrap.app.ui.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openstrap.app.data.db.SleepSession
import java.time.LocalDate
import java.time.ZoneOffset

/** The Sleep detail's Week: hours asleep against your goal, and what it says of them. */
class SleepHoursTest {
    private val date = LocalDate.of(2026, 11, 13)
    private val goal = 450 * 60L

    /** Nights ending on [date], oldest first, by their minutes asleep; null for a night with no sleep. */
    private fun state(vararg minutes: Int?, score: Int? = 80): DayUiState {
        val nights = minutes.mapIndexed { i, m ->
            val d = date.minusDays((minutes.size - 1 - i).toLong())
            val start = d.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
            SleepNight(d, m?.let { SleepSession(start, start + it * 60L, score = score) })
        }
        return DayUiState(date = date, nights = nights, sleep = nights.last().session, loaded = true)
    }

    private fun words(vararg minutes: Int?, today: Boolean = true) = SleepCopy.weekHours(sleepHours(state(*minutes), goal)!!, today)

    @Test fun `the week and the week before are averaged apart`() {
        val w = sleepHours(state(400, 420, 440, 460, 480, 500, 457, 482, 490, 456, 464, 452, 461, 444), goal)!!
        assertEquals(7, w.nights.size)
        assertEquals(464 * 60L, w.average / 60 * 60)
        assertEquals(451 * 60L, w.weekBefore!! / 60 * 60)
        assertEquals(490 * 60L, w.longest)
        assertEquals(6, w.reached)
        assertEquals(80, w.averageScore)
        assertEquals("Above your goal", SleepCopy.weekAgainstGoal(w))
        assertEquals("6 of 7 nights reached your goal. Last night was the shortest.", SleepCopy.weekHours(w, today = true))
        assertEquals("6 of 7 nights reached your goal. That night was the shortest.", SleepCopy.weekHours(w, today = false))
    }

    @Test fun `nights without sleep are left out, not counted as zero`() {
        val w = sleepHours(state(480, null, 480, null, 420, 420, null), goal)!!
        assertEquals(4, w.count)
        assertEquals(450 * 60L, w.average)
        assertEquals("At your goal", SleepCopy.weekAgainstGoal(w))
        assertNull(w.nights.last().second)
        // The night shown has no sleep, so nothing is said of it.
        assertEquals("2 of 4 nights reached your goal.", SleepCopy.weekHours(w, today = true))
        assertNull(w.weekBefore)
    }

    @Test fun `every night, no night and a single night have their own words`() {
        assertEquals("Every night reached your goal. Last night was the longest.", words(460, 455, 480))
        assertEquals("No night reached your goal.", words(400, 380, 390))
        assertEquals("Only one of the last 7 nights has sleep so far.", words(null, null, 480))
        // A tie is nobody's shortest, and two nights are too few to rank.
        assertEquals("1 of 3 nights reached your goal.", words(460, 400, 400))
        assertEquals("1 of 2 nights reached your goal.", words(460, 400))
    }

    @Test fun `no sleep in the week is null, whatever the week before had`() {
        assertNull(sleepHours(state(480, null, null, null, null, null, null, null), goal))
        assertNull(sleepHours(DayUiState(date = date), goal))
    }

    @Test fun `a week without scores has no average score`() {
        assertNull(sleepHours(state(480, 470, 460, score = null), goal)!!.averageScore)
    }
}
