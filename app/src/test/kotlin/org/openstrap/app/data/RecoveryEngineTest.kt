package org.openstrap.app.data

import kotlinx.datetime.atTime
import org.openstrap.core.scores.minusDays
import kotlinx.datetime.TimeZone
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.today
import java.lang.reflect.Proxy
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.openstrap.core.db.DailyMaxHr
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.scores.MaxHeartRate
import org.openstrap.core.scores.MaxHeartRates
import org.openstrap.core.scores.RecoveryEngine
import org.openstrap.core.scores.maxHeartRate
import org.openstrap.core.settings.UserProfile

class RecoveryEngineTest {
    private val date = LocalDate(2026, 10, 1)
    private val zone = TimeZone.UTC
    private val forty = UserProfile(birthYear = date.year - 40)

    /** A DAO answering only the reads max HR needs; every other `…Once` read is empty. */
    private fun dao(hr: List<HeartRateSample> = emptyList(), dailyMax: List<DailyMaxHr> = emptyList()): HealthDao =
        Proxy.newProxyInstance(HealthDao::class.java.classLoader, arrayOf(HealthDao::class.java)) { _, m, _ ->
            when (m.name) {
                "heartRateOnce" -> hr
                "dailyMaxHrOnce" -> dailyMax
                else -> if (m.name.endsWith("Once")) emptyList<Any>() else error("unexpected ${m.name}")
            }
        } as HealthDao

    /** Ten minutes at [bpm] at noon, [daysBack] days before [date]. */
    private fun effort(daysBack: Long, bpm: Int) = (0 until 10).map { i ->
        HeartRateSample(date.minusDays(daysBack).atTime(12, 0).epochSeconds(zone) + i * 60, bpm)
    }

    private fun maxHr(dao: HealthDao, profile: UserProfile = forty) = runBlocking { RecoveryEngine(dao).maxHeartRate(profile, date, zone) }

    @Test
    fun workoutMaxHrFollowsTheAppRule() {
        // Tanaka for 40, not 220 - age.
        assertEquals(180f, maxHr(dao()), 0.01f)
        // Two days that agree raise it.
        assertEquals(186f, maxHr(dao(effort(3, 188) + effort(10, 186))), 0.01f)
        // A tested value wins over both.
        assertEquals(183f, maxHr(dao(effort(3, 188) + effort(10, 186)), forty.copy(maxHeartRate = 183)), 0.01f)
    }

    @Test
    fun sharedMaxHrIsTheWorkoutRule() = runBlocking {
        // Efforts near today, so the shared one (always as of now) has peaks to learn from.
        fun near(daysBack: Long, bpm: Int) = (0 until 10).map { i ->
            HeartRateSample(today().minusDays(daysBack).atTime(12, 0).epochSeconds(phoneZone()) + i * 60, bpm)
        }
        val d = dao(near(3, 188) + near(10, 186))
        for (p in listOf(forty, forty.copy(maxHeartRate = 183), forty.copy(maxHeartRate = 250), UserProfile())) {
            val shared = MaxHeartRates(d, kotlinx.coroutines.flow.flowOf(p))
            val once = shared.now()
            assertEquals(RecoveryEngine(d).maxHeartRate(p).roundToInt(), once.bpm)
            assertEquals(once, kotlinx.coroutines.withTimeout(5_000) { shared.current.first { it != null } })
        }
        // A tested value wins and says so; one out of range is ignored.
        assertEquals(MaxHeartRate(183, MaxHeartRate.Source.Set), MaxHeartRates(d, kotlinx.coroutines.flow.flowOf(forty.copy(maxHeartRate = 183))).now())
        assertEquals(MaxHeartRate.Source.Learned, MaxHeartRates(d, kotlinx.coroutines.flow.flowOf(forty.copy(maxHeartRate = 250))).now().source)
    }

    @Test
    fun strapDailyMaxSpikesDontRaiseMaxHr() {
        val days = listOf(3L, 10L).map { date.minusDays(it) }
        val minutes = effort(3, 175) + effort(10, 176)
        // The strap's 205 on two days isn't backed by the minutes (175-176), so Tanaka stands.
        assertEquals(180f, maxHr(dao(minutes, days.map { DailyMaxHr(it, 205) })), 0.01f)
        // Within 10 bpm of the minutes it counts: 184 and 185 agree, raising max HR to 184.
        assertEquals(184f, maxHr(dao(minutes, listOf(DailyMaxHr(days[0], 184), DailyMaxHr(days[1], 185)))), 0.01f)
    }
}
