package org.openstrap.ui.workout

import androidx.lifecycle.viewModelScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.openstrap.core.db.SportEffectRow
import org.openstrap.core.db.Workout
import org.openstrap.core.repositories.WorkoutRepository
import org.openstrap.core.repositories.WorkoutSummaryData
import org.openstrap.core.scores.WorkoutAnalysis
import org.openstrap.core.scores.WorkoutSuggestions
import org.openstrap.core.today.PhoneClock

/** The workouts view model without a phone or a database, so it runs on both phones' tests. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutsViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val test = TestScope(main)
    private var now = Instant.parse("2026-01-15T23:59:30Z")
    private val repo = FakeWorkouts()
    private lateinit var vm: WorkoutsViewModel

    @BeforeTest fun setUp() {
        Dispatchers.setMain(main)
        vm = WorkoutsViewModel(repo, PhoneClock({ now }, { TimeZone.UTC }), work = main)
    }

    @AfterTest fun tearDown() {
        vm.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test fun `the suggestions read from the new yesterday after midnight`() = test.runTest {
        backgroundScope.launch { vm.suggestions.collect {} }
        runCurrent()
        assertEquals(listOf(at("2026-01-14T00:00:00Z")), repo.suggestedFrom)
        now += 1.minutes
        advanceTimeBy(1.minutes)
        assertEquals(listOf(at("2026-01-14T00:00:00Z"), at("2026-01-15T00:00:00Z")), repo.suggestedFrom)
    }

    @Test fun `a workout deleted while it is open is missing`() = test.runTest {
        val seen = mutableListOf<OpenedWorkout>()
        backgroundScope.launch { vm.opened.collect { seen += it } }
        vm.open(START)
        vm.deleteStrapWorkout(START)
        assertEquals(listOf(OpenedWorkout.Loading, OpenedWorkout.Found(repo.workout), OpenedWorkout.Missing(START)), seen)
        assertEquals(now.epochSeconds, repo.deletedAt)
    }

    @Test fun `a backfill that fails leaves the summary alone and a preview starts none`() = test.runTest {
        vm.phoneSummary(START, backfill = false).first()
        assertEquals(emptyList(), repo.backfilled)
        assertNull(vm.phoneSummary(START).first())
        assertEquals(listOf(START), repo.backfilled)
    }

    @Test fun `your usual drop is asked for with some to spare`() = test.runTest {
        assertEquals(25, vm.usualDrop(START))
        assertEquals(20, repo.dropsAsked)
    }

    private fun at(time: String) = Instant.parse(time).epochSeconds

    private class FakeWorkouts : WorkoutRepository {
        val workout = WorkoutAnalysis(
            Workout(START, START + 600, 1, 600, 50, 140, 160, 90, null, null, null, null, null),
            START + 600, emptyList(), null, null, null, null, List(5) { 0 }, 190,
        )
        val suggestedFrom = mutableListOf<Long>()
        val backfilled = mutableListOf<Long>()
        var deletedAt: Long? = null
        var dropsAsked = 0
        private val open = MutableStateFlow<WorkoutAnalysis?>(workout)

        override fun workouts(): Flow<List<WorkoutAnalysis>> = flowOf(listOf(workout))
        override fun effects(): Flow<List<SportEffectRow>> = emptyFlow()
        override fun maxHeartRate(): Flow<Int> = flowOf(190)
        override fun open(start: Long): Flow<WorkoutAnalysis?> = open
        override fun phoneSummary(start: Long): Flow<WorkoutSummaryData?> = flowOf(null)
        override suspend fun dayMinuteHeartRate(date: LocalDate): List<Pair<Long, Int>> = emptyList()

        override fun suggestions(from: Long, now: () -> Long): Flow<List<WorkoutSuggestions.Suggestion>> {
            suggestedFrom += from
            return flowOf(emptyList())
        }

        override suspend fun recoveryDrops(before: Long, count: Int): List<Int> {
            dropsAsked = count
            return listOf(20, 25, 40)
        }

        override suspend fun backfillEffect(start: Long) {
            backfilled += start
            error("no profile")
        }

        override suspend fun deleteStrapWorkout(start: Long, now: Long) {
            deletedAt = now
            open.value = null
        }
    }

    private companion object {
        const val START = 1_768_500_000L
    }
}
