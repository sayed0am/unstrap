package org.openstrap.ui.samples

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.openstrap.core.db.AppWorkout
import org.openstrap.core.db.AppWorkoutHeartRate
import org.openstrap.core.db.AppWorkoutRound
import org.openstrap.core.db.AppWorkoutRoutePoint
import org.openstrap.core.db.AppWorkoutSet
import org.openstrap.core.db.HealthDao
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.HeartZones
import org.openstrap.core.scores.Route
import org.openstrap.core.scores.WorkoutPlan
import org.openstrap.core.scores.WorkoutRecorder
import org.openstrap.core.scores.nowSeconds
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.today
import org.openstrap.core.workout.LiveWorkout
import org.openstrap.core.workout.WorkoutState
import org.openstrap.core.scores.minusDays
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A run with its route, a treadmill session, strength with sets and a yoga session, in the days before today. */
// Made up readings, each number its own.
@Suppress("MagicNumber")
internal suspend fun loadWorkouts(dao: HealthDao) {
    suspend fun add(daysAgo: Long, hour: Int, minutes: Int, sport: Int, bpm: Int, edit: (AppWorkout) -> AppWorkout = { it }): AppWorkout {
        val start = Days.start(today().minusDays(daysAgo), phoneZone()) + hour * 3600L
        val beats = (0 until minutes * 60 step 5).map { s ->
            AppWorkoutHeartRate(start, start + s, (bpm - 40 * (1 - minOf(s / 300f, 1f)) + 12 * sin(s / 240f)).toInt())
        }
        val w = edit(
            AppWorkout(
                start = start, end = start + minutes * 60L, sportType = sport, averageHeartRate = beats.map { it.bpm }.average().toInt(),
                maxHeartRate = beats.maxOf { it.bpm }, activeKcal = minutes * 7.5f, totalKcal = minutes * 9f, epoc = 42f,
                aerobicTrainingEffect = 2.8f, recoveryMinutes = 18 * 60, ownRecoveryMinutes = 18 * 60,
            ),
        )
        dao.upsertAppWorkout(w)
        dao.insertAppWorkoutHeartRate(beats)
        return w
    }
    val run = add(1, 18, 32, 1, 148) { it.copy(useGps = true, keepRoute = true, distanceMeters = 5_240f, vo2max = 46f) }
    // A lap around a park, not a place anyone ran.
    dao.insertRoutePoints((0..32 * 12).map { i ->
        val turn = 2 * PI * i / (32 * 12)
        AppWorkoutRoutePoint(
            run.start, run.start + i * 5L, 40.0 + 0.0075 * sin(turn), -30.0 + 0.0098 * cos(turn) * (1 + 0.2 * sin(3 * turn)),
            accuracy = 5f, speed = 2.7f, altitude = 20 + 8 * sin(turn),
        )
    })
    add(3, 7, 40, 2, 138) { it.copy(distanceMeters = 6_100f, distanceFromSteps = true) }
    val lift = add(5, 17, 45, 50, 118)
    dao.upsertSets((0 until 9).map { i ->
        val at = lift.start + 120 + i * 270L
        val exercise = listOf("Bench press", "Row", "Squat")[i / 3]
        AppWorkoutSet(lift.start, i, at, at + 45, at + 165, exercise, reps = 10, weightKg = 40f + 5 * (i % 3))
    })
    add(8, 20, 30, 60, 78)
}

/** A workout recorded from the pretend strap's beats, so the live screens run as they would. */
internal class SampleSession(private val dao: HealthDao, private val strap: SampleStrap) : LiveWorkout {
    override val state = MutableStateFlow<WorkoutState>(WorkoutState.Idle)
    override val route = MutableStateFlow<List<Route.Point>>(emptyList())
    override val kcal = MutableStateFlow<WorkoutRecorder.Kcal?>(null)
    override val stats = MutableStateFlow<WorkoutRecorder.Stats?>(null)
    override val history = MutableStateFlow<List<Pair<Long, Int>>>(emptyList())
    override val recent = MutableStateFlow<List<Pair<Long, Int>>>(emptyList())
    override val zoneSeconds = MutableStateFlow(List(ZONES) { 0 })
    private val recording get() = state.value as? WorkoutState.Recording

    fun start(plan: WorkoutPlan) {
        val now = nowSeconds()
        listOf(history, recent).forEach { it.value = emptyList() }
        zoneSeconds.value = List(ZONES) { 0 }
        val workout = AppWorkout(
            start = now, end = null, sportType = plan.sportType, target = plan.target?.code, useGps = plan.useGps,
            structure = plan.structure, setsTarget = plan.setsTarget, rest = plan.rest?.code,
        )
        val rounds = if (plan.structure != null) listOf(AppWorkoutRound(now, 0, now)) else emptyList()
        state.value = WorkoutState.Recording(workout, MAX_HR, trackSets = plan.trackSets, logSets = plan.logSets, rounds = rounds)
    }

    /** A reading a second while recording. */
    suspend fun run() {
        while (true) {
            delay(A_SECOND_MS)
            val r = recording?.takeIf { !it.paused }
            val beat = strap.liveHeartRate.value
            if (r != null && beat != null) read(r, nowSeconds(), beat)
        }
    }

    private fun read(r: WorkoutState.Recording, now: Long, beat: Int) {
        val beats = history.value + (now to beat)
        val bpm = beats.map { it.second }
        history.value = beats
        recent.value = beats.takeLast(RECENT)
        stats.value = WorkoutRecorder.Stats(bpm.average().toInt(), bpm.max(), bpm.min())
        zoneSeconds.value = WorkoutRecorder.liveZoneSeconds(beats, MAX_HR, HeartZones.STANDARD).toList()
        val minutes = WorkoutRecorder.activeSeconds(r.workout, now) / SECONDS_A_MINUTE
        kcal.value = WorkoutRecorder.Kcal(minutes * KCAL_A_MINUTE, minutes * (KCAL_A_MINUTE + 1))
    }

    fun pause() = change { it.copy(workout = it.workout.copy(pausedAt = nowSeconds())) }

    fun resume() = change {
        val from = it.workout.pausedAt ?: return@change it
        val pauses = listOf(it.workout.pauses, "$from-${nowSeconds()}").filter(String::isNotEmpty).joinToString(",")
        it.copy(workout = it.workout.copy(pausedAt = null, pauses = pauses))
    }

    fun startSet() = change { it.copy(sets = it.sets + AppWorkoutSet(it.workout.start, it.sets.size, nowSeconds()), restUntil = null) }

    fun setDone() = change { r ->
        val now = nowSeconds()
        val last = r.sets.lastOrNull() ?: return@change r
        r.copy(sets = r.sets.dropLast(1) + last.copy(end = now, restEnd = now + REST_S), restUntil = now + REST_S)
    }

    fun lap() = change {
        val laps = listOf(it.workout.laps, "${nowSeconds()}").filter(String::isNotEmpty).joinToString(",")
        it.copy(workout = it.workout.copy(laps = laps))
    }

    suspend fun end() {
        if (recording?.paused == true) resume()
        val r = recording ?: return
        val beats = history.value.map { (t, bpm) -> AppWorkoutHeartRate(r.workout.start, t, bpm) }
        dao.upsertAppWorkout(WorkoutRecorder.withStats(r.workout.copy(end = nowSeconds()), beats))
        dao.insertAppWorkoutHeartRate(beats)
        dao.upsertSets(r.sets)
        state.value = WorkoutState.Ended(r.workout.start)
    }

    fun dismiss() { state.value = WorkoutState.Idle }

    private fun change(edit: (WorkoutState.Recording) -> WorkoutState.Recording) { recording?.let { state.value = edit(it) } }

    private companion object {
        const val ZONES = 5
        const val MAX_HR = 186
        const val RECENT = 300
        const val REST_S = 90L
        const val A_SECOND_MS = 1_000L
        const val SECONDS_A_MINUTE = 60f
        const val KCAL_A_MINUTE = 8f
    }
}
