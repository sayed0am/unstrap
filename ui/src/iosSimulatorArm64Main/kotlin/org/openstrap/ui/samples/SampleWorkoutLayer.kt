// A sample passes its view models down, where an app keeps them at its root.
@file:Suppress("ViewModelForwarding", "ComposeViewModelForwarding", "MatchingDeclarationName")

package org.openstrap.ui.samples

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import org.openstrap.core.scores.RecentChip
import org.openstrap.core.scores.SportSettings
import org.openstrap.core.scores.WorkoutPlan
import org.openstrap.core.scores.Workouts
import org.openstrap.core.scores.view
import org.openstrap.core.settings.setWorkoutSide
import org.openstrap.core.strap.ConnectionState
import org.openstrap.core.workout.WorkoutState
import org.openstrap.ui.parts.FixedList
import org.openstrap.ui.parts.nothing
import org.openstrap.ui.presentation.summary
import org.openstrap.ui.workout.ChooseScreen
import org.openstrap.ui.workout.ChooseSport
import org.openstrap.ui.workout.WorkoutDetailScreen
import org.openstrap.ui.workout.WorkoutReadyScreen
import org.openstrap.ui.workout.WorkoutSummaryScreen
import org.openstrap.ui.workout.WorkoutsViewModel
import org.openstrap.ui.workout.ZoneSeconds
import org.openstrap.ui.workout.live.WorkoutLiveScreen

/** Where starting a workout is: nothing open, the sports, or one sport made ready. */
internal sealed interface Starting {
    data object No : Starting
    data object Choosing : Starting
    data class Ready(val sport: Int) : Starting
}

/** A workout from choosing its sport to its summary, over the tabs. */
@Composable
internal fun WorkoutLayer(
    starting: Starting, onStarting: (Starting) -> Unit, session: SampleSession, models: PageModels, workoutsVm: WorkoutsViewModel,
    padding: PaddingValues,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val beat by models.strap.liveHeartRate.collectAsStateWithLifecycle()
    val connection by models.strap.connection.collectAsStateWithLifecycle()
    val workouts by workoutsVm.workouts.collectAsStateWithLifecycle()
    when (val now = state) {
        is WorkoutState.Recording -> Live(now, session, beat, connection, padding)
        is WorkoutState.Ended -> Summary(now.start, session, workoutsVm, padding)
        else -> when (starting) {
            Starting.No -> Unit
            Starting.Choosing -> ChooseScreen(
                ChooseSport(SAMPLE_SPORT, ""), workouts.map { RecentChip.Sport(Workouts.tileType(it.workout.sportType)) }.distinct(),
                connection, beat, padding, onStartUsual = { session.start(WorkoutPlan(it)) },
                onReady = { onStarting(Starting.Ready(it)) }, onBack = { onStarting(Starting.No) },
            )
            is Starting.Ready -> {
                val settings by models.root.sportSettings.collectAsStateWithLifecycle()
                val sides by models.root.workoutSides.collectAsStateWithLifecycle()
                WorkoutReadyScreen(
                    starting.sport, pickSport = false, connection, beat, padding, onSport = { onStarting(Starting.Ready(it)) },
                    onStart = { plan, saved ->
                        models.root.saveSportSettings(Workouts.tileType(plan.sportType), saved)
                        onStarting(Starting.No)
                        session.start(plan)
                    },
                    onBack = { onStarting(Starting.Choosing) },
                    settings = settings[Workouts.tileType(starting.sport)] ?: SportSettings(), sides = sides,
                    onSide = models.root::setWorkoutSide, maxHeartRate = 186,
                )
            }
        }
    }
}

/** What Choose offers first: indoor running. */
private const val SAMPLE_SPORT = 2

@Composable
private fun Live(r: WorkoutState.Recording, session: SampleSession, beat: Int?, connection: ConnectionState, padding: PaddingValues) {
    val recent by session.recent.collectAsStateWithLifecycle()
    val stats by session.stats.collectAsStateWithLifecycle()
    val zones by session.zoneSeconds.collectAsStateWithLifecycle()
    val history by session.history.collectAsStateWithLifecycle()
    val kcal by session.kcal.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<Int?>(null) }
    WorkoutLiveScreen(
        r, beat, recent, stats, ZoneSeconds(zones), connection, padding, onPause = session::pause, onResume = session::resume,
        onEnd = { scope.launch { session.end() } }, onMinimize = {}, onEndAtPrompt = {}, onKeepGoing = {}, history = history,
        onStartSet = session::startSet, onSetDone = session::setDone, onLap = session::lap, liveView = view, onLiveView = { view = it },
        kcal = kcal, heartLine = FixedList(history),
    )
}

@Composable
private fun Summary(start: Long, session: SampleSession, workoutsVm: WorkoutsViewModel, padding: PaddingValues) {
    val summary by remember(start) { workoutsVm.phoneSummary(start, backfill = false) }.collectAsStateWithLifecycle(null)
    val workouts by workoutsVm.workouts.collectAsStateWithLifecycle()
    WorkoutSummaryScreen(
        summary, calmDown = null, liveRoute = emptyList(), workouts, usualDrop = null, padding, onDone = session::dismiss,
        onDelete = session::dismiss, onTrim = { _, _ -> }, onUndoTrim = {},
    )
}

/** One workout's page. */
@Composable
internal fun WorkoutPage(start: Long, workoutsVm: WorkoutsViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val workouts by workoutsVm.workouts.collectAsStateWithLifecycle()
    val summary by remember(start) { workoutsVm.phoneSummary(start, backfill = false) }.collectAsStateWithLifecycle(null)
    WorkoutDetailScreen(
        workouts.firstOrNull { it.workout.start == start }, summary, workouts, usualDrop = null, padding, onBack, onDelete = onBack,
    )
}
