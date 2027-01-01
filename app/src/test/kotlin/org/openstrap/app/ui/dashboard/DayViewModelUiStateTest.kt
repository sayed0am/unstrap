package org.openstrap.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.data.of
import org.openstrap.app.presentation.ChartPoint
import org.openstrap.app.presentation.StageSpan
import org.openstrap.app.presentation.TrendPoint
import org.openstrap.app.testing.FixedClock
import org.openstrap.app.testing.LocaleRule
import org.openstrap.app.testing.ZoneRule
import org.openstrap.app.testing.sleepNight
import org.openstrap.core.db.ActivityMinute
import org.openstrap.core.db.DailyCaloriesRow
import org.openstrap.core.db.DailyPai
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.db.HrvSample
import org.openstrap.core.db.SleepSession
import org.openstrap.core.db.SleepStage
import org.openstrap.core.repositories.DayData
import org.openstrap.core.repositories.DayRepository
import org.openstrap.core.repositories.DayValue
import org.openstrap.core.repositories.SleepDay
import org.openstrap.core.scores.Activity
import org.openstrap.core.scores.DayWindow
import org.openstrap.core.scores.Healthspan
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.RecoveryResult
import org.openstrap.core.scores.SleepEdits
import org.openstrap.core.settings.UserProfile
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.datetime.LocalDate as Day

/** The day view model only maps a [DayData] to what the screens draw (audit A3), and hands the Activity screens state (A11). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DayViewModelUiStateTest {
    @get:Rule val zone = ZoneRule()
    @get:Rule val locale = LocaleRule()

    private val date = LocalDate.of(2026, 1, 15)
    private fun at(h: Int, m: Int = 0) = date.atTime(h, m).toEpochSecond(ZoneOffset.UTC)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `an empty day maps to an empty loaded state`() {
        val s = DayViewModel.toUiState(DayData(date.toKotlinLocalDate()))
        assertTrue(s.loaded)
        assertEquals(date, s.date)
        assertEquals(DayWindow.of(date).from, s.dayStart)
        assertEquals(DayWindow.of(date).to, s.dayEnd)
        assertNull(s.restingHeartRate)
        assertFalse(s.restingEstimated)
        assertNull(s.sleep)
        assertNull(s.sleepBreakdown)
        assertEquals(List(24) { 0f }, s.hourlySteps)
    }

    @Test fun `steps come by the hour, and the shown total stays the repository's`() {
        val minutes = (0 until 5).map { ActivityMinute(at(9) + it * 60L, 100, 40, 1, null) } + ActivityMinute(at(13), 50, 40, 1, null)
        val s = DayViewModel.toUiState(DayData(date.toKotlinLocalDate(), minutes = minutes, steps = 900))
        assertEquals(900, s.steps)
        assertEquals(550, s.minuteSteps)
        assertEquals(500f, s.hourlySteps[9])
        assertEquals(50f, s.hourlySteps[13])
    }

    @Test fun `the trends carry their weekday labels, and today's resting value and flag come from the last day`() {
        val days = (6L downTo 0L).map { date.minusDays(it) }
        val data = DayData(
            date.toKotlinLocalDate(),
            restingTrend = days.map { DayValue(it.toKotlinLocalDate(), if (it == date) 52f else null) },
            restingEstimated = days.map { it == date },
        )
        val s = DayViewModel.toUiState(data)
        val label = { d: LocalDate -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2) }
        assertEquals(days.map { TrendPoint(label(it), if (it == date) 52f else null) }, s.restingTrend)
        assertEquals("Th", s.restingTrend.last().label)
        assertEquals(52, s.restingHeartRate)
        assertTrue(s.restingEstimated)
    }

    @Test fun `the sleep's stages become spans, and only naps with stages get a breakdown`() {
        val main = SleepSession(at(0), at(7), score = 80)
        val stages = listOf(SleepStage(at(0), at(3), main.start, SleepStage.DEEP), SleepStage(at(3), at(7), main.start, SleepStage.AWAKE))
        val nap = SleepSession(at(14), at(14, 30), nap = true)
        val bare = SleepSession(at(16), at(16, 20), nap = true)
        val napStages = listOf(SleepStage(at(14), at(14, 30), nap.start, SleepStage.LIGHT))
        val deleted = SleepEdits.Resolved(main, null)
        val data = DayData(
            date.toKotlinLocalDate(),
            sleep = SleepDay(
                main = main, mainStages = stages, naps = listOf(nap, bare), napStages = mapOf(nap.start to napStages, bare.start to emptyList()),
                previousScore = 70, mainAsDetected = main, strapStages = stages, deletedMain = deleted, neighbours = listOf(main, nap),
            ),
        )
        val s = DayViewModel.toUiState(data)
        assertEquals(main, s.sleep)
        assertEquals(stages.map { StageSpan(it.start, it.end, it.stage) }, s.sleepStages)
        assertEquals(s.sleepStages, s.strapSleepStages)
        assertEquals(3 * 3600L, s.sleepBreakdown?.asleepSeconds)
        assertEquals(setOf(nap.start, bare.start), s.napStages.keys)
        assertEquals(setOf(nap.start), s.napBreakdowns.keys)
        assertEquals(deleted, s.deletedSleep)
        assertEquals(listOf(main, nap), s.sleepNeighbours)
    }

    @Test fun `heart rate and the night's readings become charts`() {
        val hr = (0 until 10).map { HeartRateSample(at(10) + it * 60L, 60 + it) }
        val data = DayData(date.toKotlinLocalDate(), heartRate = hr, nightHeartRate = hr, sleepHrv = listOf(HrvSample(at(2), 55)), hrv = listOf(HrvSample(at(12), 45)))
        val s = DayViewModel.toUiState(data)
        assertEquals(69, s.latestHeartRate)
        assertTrue(s.heartRate.isNotEmpty())
        assertEquals(s.heartRate, s.sleepHeartRate)
        assertEquals(listOf(ChartPoint(at(2), 55f)), s.sleepHrv)
        assertEquals(listOf(ChartPoint(at(12), 45f)), s.hrv)
    }

    @Test fun `the day's lowest and highest come from the minutes, the strap's maximum when higher`() {
        // A one-minute dip and spike inside two 5-minute buckets that average them away.
        val hr = (0 until 10).map { HeartRateSample(at(10) + it * 60L, if (it == 3) 44 else if (it == 6) 151 else 70) }
        val s = DayViewModel.toUiState(DayData(date.toKotlinLocalDate(), heartRate = hr))
        assertEquals(hr.map { it.timestamp to it.bpm }, s.heartMinutes)
        assertEquals(listOf(65f, 86f), s.heartRate.map { it.y })
        assertEquals(44 to 151, s.heartRateRange)
        assertEquals(44 to 163, DayViewModel.toUiState(DayData(date.toKotlinLocalDate(), heartRate = hr, dailyMaxHeartRate = 163)).heartRateRange)
        assertEquals(44 to 151, DayViewModel.toUiState(DayData(date.toKotlinLocalDate(), heartRate = hr, dailyMaxHeartRate = 120)).heartRateRange)
        assertNull(DayViewModel.toUiState(DayData(date.toKotlinLocalDate())).heartRateRange)
    }

    @Test fun `the night's stored readings are kept for its lowest`() {
        val night = listOf(HeartRateSample(at(2), 52), HeartRateSample(at(2, 1), 46), HeartRateSample(at(2, 2), 55))
        val s = DayViewModel.toUiState(DayData(date.toKotlinLocalDate(), nightHeartRate = night))
        assertEquals(night.map { it.timestamp to it.bpm }, s.sleepHeartMinutes)
    }

    @Test fun `the Activity screens get the day's Heart points and energy as state`() = runTest {
        val repo = FakeDays()
        val clock = FixedClock(Instant.parse("2026-01-15T12:00:00Z"))
        val vm = DayViewModel(repo, clock = { clock.clock }, work = UnconfinedTestDispatcher(testScheduler))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.activityHistory.collect {} }
        val h = vm.activityHistory.first { it.date == date }
        assertEquals(date.minusDays(ActivityHistory.HEART_POINTS_DAYS - 1L) to date, repo.paiWindow)
        assertEquals(date.minusDays(ActivityHistory.CALORIES_DAYS - 1L) to date, repo.energyWindow)
        assertEquals(HeartPointsDay(12f, 80f), h.heartPointsOn(date)[date])
        assertEquals(emptyMap<LocalDate, HeartPointsDay>(), h.heartPointsOn(date.minusDays(1)))
        assertEquals(CaloriesDay(400f, 2400f, 150f, true), h.caloriesOn(date, date.minusDays(6))?.get(date))
        // A range only gets its own days, and another day's energy is still loading.
        assertEquals(setOf(date), h.caloriesOn(date, date)?.keys)
        assertNull(h.caloriesOn(date.minusDays(1), date.minusDays(7)))
        collector.cancel()
        vm.viewModelScope.coroutineContext[Job]?.cancel()
    }

    @Test fun `Steps' goal facts get the days before and the best before today`() = runTest {
        val repo = FakeDays()
        val clock = FixedClock(Instant.parse("2026-01-15T12:00:00Z"))
        val vm = DayViewModel(repo, clock = { clock.clock }, work = UnconfinedTestDispatcher(testScheduler))
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.activityHistory.collect {} }
        // The stored best is today's own, so the best before today is read from the whole history.
        repo.stored.value = org.openstrap.core.db.PersonalBest(
            org.openstrap.core.scores.Rewards.Kind.MOST_STEPS, 30000.0, date.atStartOfDay(ZoneOffset.UTC).toEpochSecond(),
        )
        var h = vm.activityHistory.first { it.date == date && it.stepsBest == 25000 }
        assertEquals(date.minusDays(ActivityHistory.STEPS_DAYS.toLong()) to date.plusDays(6), repo.stepsWindow)
        assertEquals(GoalFacts(9500, 8000, 25000, 12000, 3), h.stepsFacts(date, 9500, 8000))
        // An older stored best stands, raised to the loaded days' when they're higher.
        repo.stored.value = org.openstrap.core.db.PersonalBest(
            org.openstrap.core.scores.Rewards.Kind.MOST_STEPS, 11000.0, date.minusDays(100).atStartOfDay(ZoneOffset.UTC).toEpochSecond(),
        )
        h = vm.activityHistory.first { it.stepsBest == 12000 }
        assertEquals(12000, h.stepsFacts(date, 9500, 8000)!!.best)
        collector.cancel()
        vm.viewModelScope.coroutineContext[Job]?.cancel()
    }

    @Test fun `the day's state carries the sleep normals and the stress strip`() {
        val nights = (13 downTo 0).map { back ->
            val d = date.minusDays(back.toLong())
            val start = d.minusDays(1).atTime(23, 0).toEpochSecond(ZoneOffset.UTC)
            sleepNight(d, SleepSession(start, start + 8 * 3600, lightMinutes = 480 - back, deepMinutes = 0, remMinutes = 0))
        }
        val stress = listOf(org.openstrap.core.db.StressSample(at(9), 50), org.openstrap.core.db.StressSample(at(9, 30), 70))
        val s = DayViewModel.toUiState(DayData(date.toKotlinLocalDate(), nights = nights, stress = stress))
        assertEquals(14, s.sleepLengthNormal?.days)
        assertEquals(11 * 60f, s.bedtimeNormal!!.mean, 0.01f)
        assertEquals(24, s.stressStrip.size)
        assertEquals(0.6f, s.stressStrip[9]!!, 0.0001f)
        assertNull(s.stressStrip[10])
    }

    @Test fun `the week view gets the later days' active minutes and nights from the week's last day`() = runTest {
        val repo = FakeDays()
        val clock = FixedClock(Instant.parse("2026-01-25T12:00:00Z"))
        val vm = DayViewModel(repo, clock = { clock.clock }, work = UnconfinedTestDispatcher(testScheduler))
        // Thursday the 15th is shown, and its week ends on Sunday the 18th.
        val sunday = date.plusDays(3)
        fun night(morning: LocalDate) = sleepNight(morning, SleepSession(0, 8 * 3600, lightMinutes = 420))
        repo.changed = flowOf(Unit)
        repo.result = { d ->
            val day = org.openstrap.core.scores.ActivityDay(
                0, org.openstrap.core.scores.Activity.Mvpa(0, 0, 0), 0, null, 8000,
                byDay = mapOf(d to Activity.Mvpa(10, 5, 0), d.minusDays(1) to Activity.Mvpa(30, 0, 0)).mapKeys { it.key.toKotlinLocalDate() },
            )
            org.openstrap.core.scores.RecoveryResult(
                d.toKotlinLocalDate(), Recovery.Readiness(null, emptyList(), 30, false, emptyList(), false),
                Recovery.ChargeDay(emptyList(), null, null, 0f, 0f, 0f, 0f, null, null, anchored = true), emptyList(),
                0f, null, 52f, 190f, true, org.openstrap.core.scores.Recovery.StressThreshold(60, null, 0), activity = day,
            )
        }
        repo.nights = { d -> listOf(night(d.minusDays(1)), night(d)) }
        val w = vm.weekThrough(sunday).first { it.active.isNotEmpty() && it.asleepByMorning.isNotEmpty() }
        assertEquals(mapOf(sunday to 20, sunday.minusDays(1) to 30), w.active)
        // Sunday's night ended on Monday morning, so the nights are Monday's.
        assertEquals(setOf(sunday, sunday.plusDays(1)), w.asleepByMorning.keys)
        assertEquals(sunday.plusDays(1) to false, repo.dayAsked)
        // This week's last morning is today's, never tomorrow's.
        val today = LocalDate.of(2026, 1, 25)
        vm.weekThrough(today).first { it.asleepByMorning.isNotEmpty() }
        assertEquals(today to true, repo.dayAsked)
        // Active minutes that can't be worked out leave the nights standing.
        repo.result = null
        val nightsOnly = vm.weekThrough(sunday).first { it.asleepByMorning.isNotEmpty() }
        assertTrue(nightsOnly.active.isEmpty())
        vm.viewModelScope.coroutineContext[Job]?.cancel()
    }

    /** A day repository with one day of Heart points and energy, noting the windows asked for. */
    private inner class FakeDays : DayRepository {
        var paiWindow: Pair<LocalDate, LocalDate>? = null
        var energyWindow: Pair<LocalDate, LocalDate>? = null
        var stepsWindow: Pair<LocalDate, LocalDate>? = null
        val stored = kotlinx.coroutines.flow.MutableStateFlow<org.openstrap.core.db.PersonalBest?>(null)

        private fun day(ago: Int): Day = date.minusDays(ago.toLong()).toKotlinLocalDate()

        override fun dailySteps(from: Day, to: Day): Flow<Map<Day, Int>> {
            stepsWindow = from.toJavaLocalDate() to to.toJavaLocalDate()
            return flowOf(listOf(9000, 8000, 12000, 100).withIndex().associate { (ago, steps) -> day(ago) to steps })
        }

        override fun personalBest(kind: String): Flow<org.openstrap.core.db.PersonalBest?> = stored
        override suspend fun mostStepsBefore(date: Day): Int = 25000

        var result: ((LocalDate) -> RecoveryResult)? = null
        var changed: Flow<Unit> = emptyFlow()
        var nights: (LocalDate) -> List<org.openstrap.core.repositories.SleepNight> = { emptyList() }
        var dayAsked: Pair<LocalDate, Boolean>? = null

        override fun day(date: Day, isToday: Boolean): Flow<DayData> {
            dayAsked = date.toJavaLocalDate() to isToday
            return flowOf(DayData(date, isToday, nights = nights(date.toJavaLocalDate())))
        }
        override fun daysWithData(): Flow<Set<Day>> = flowOf(emptySet())
        override suspend fun hourlySteps(from: Day, to: Day): Map<Day, List<Float>> = emptyMap()
        override suspend fun recovery(date: Day, profile: UserProfile): RecoveryResult = result?.invoke(date.toJavaLocalDate()) ?: error("not read here")
        override suspend fun healthspan(date: Day, profile: UserProfile): Healthspan.Outcome = error("not read here")
        override fun changes(): Flow<Unit> = changed
        override fun deletedSleep(): Flow<List<SleepEdits.Resolved>> = flowOf(emptyList())
        override suspend fun setSleepTimes(strap: SleepSession, start: Long, end: Long) = Unit
        override suspend fun deleteSleep(strap: SleepSession) = Unit
        override suspend fun restoreSleep(strap: SleepSession) = Unit

        override fun dailyPai(from: Day, to: Day): Flow<Map<Day, DailyPai>> {
            paiWindow = from.toJavaLocalDate() to to.toJavaLocalDate()
            return flowOf(mapOf(day(0) to DailyPai(date.toString(), 12f, 80f, at(9))))
        }

        override fun dailyCalories(from: Day, to: Day): Flow<Map<Day, DailyCaloriesRow>> {
            energyWindow = from.toJavaLocalDate() to to.toJavaLocalDate()
            val row = DailyCaloriesRow(date.toKotlinLocalDate(), at(12), 2400f, 400f, 1700f, 600, true, workoutKcal = 150f, walkingKcal = 100f, hourly = "")
            return flowOf(mapOf(day(0) to row, day(10) to row))
        }
    }
}

/** The activity history, now part of [DayViewModel.screen]. */
private val DayViewModel.activityHistory get() = screen.map { it.activity }
