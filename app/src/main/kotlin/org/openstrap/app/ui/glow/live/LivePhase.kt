package org.openstrap.app.ui.glow.live

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openstrap.app.presentation.WorkoutColors
import org.openstrap.app.ui.workout.IntervalMoment
import org.openstrap.app.ui.workout.StartCopy
import org.openstrap.core.scores.Phase
import org.openstrap.ui.words.*

/* The words of HIIT's phase hero (boards HaloLiveHiitWork and HaloLiveHiitRest), apart from the screen that lays them out. */

/** Rest between sets and intervals, the lilac the hero and its text take on (workout-rules.md, Colour). */
internal val RestColor = Color(WorkoutColors.REST)

/** The title and its note on the hero's first row. */
@Composable
internal fun phaseTitle(m: IntervalMoment): Pair<String, String> = when (m.phase) {
    is Phase.Work -> stringResource(Res.string.workout_live_phase_work) to
        stringResource(Res.string.workout_live_round_of, m.round, m.rounds)
    is Phase.Rest -> stringResource(Res.string.workout_live_phase_rest) to
        stringResource(Res.string.workout_live_round_next, m.round)
    Phase.WarmUp -> stringResource(Res.string.workout_live_warm_up) to
        pluralStringResource(Res.plurals.workout_live_rounds_after, m.rounds, m.rounds)
    Phase.Done -> stringResource(Res.string.workout_live_phase_done) to
        pluralStringResource(Res.plurals.workout_live_all_rounds_done, m.rounds, m.rounds)
}

/** The hero's line: the rest to come, the heart rate coming down, or the next step. */
@Composable
internal fun phaseLine(m: IntervalMoment, bpm: Int?): String = when (m.phase) {
    is Phase.Work -> m.nextRest?.let { stringResource(Res.string.workout_live_then_rest, StartCopy.restText(it)) }
        ?: stringResource(Res.string.workout_live_last_round)
    is Phase.Rest -> bpm?.let { b ->
        m.drop?.takeIf { it > 0 }?.let { stringResource(Res.string.workout_live_heart_rate_down, b, it) }
            ?: stringResource(Res.string.workout_live_heart_rate, b)
    } ?: stringResource(Res.string.workout_live_seconds_left)
    Phase.WarmUp -> stringResource(Res.string.workout_live_rounds_start_hint)
    Phase.Done -> stringResource(Res.string.workout_live_end_or_keep)
}

/** The unit after the seconds left: rest left, seconds left, or seconds left in the minute. */
internal fun secondsUnit(m: IntervalMoment): StringResource = when {
    m.phase is Phase.Rest -> Res.string.workout_live_unit_rest_left
    m.everyMinute -> Res.string.workout_live_seconds_left_minute
    else -> Res.string.workout_live_seconds_left
}

