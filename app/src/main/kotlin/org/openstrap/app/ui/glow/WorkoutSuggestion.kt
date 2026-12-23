package org.openstrap.app.ui.glow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.openstrap.app.R
import org.openstrap.app.data.HeartZones
import org.openstrap.app.data.WorkoutRecorder
import org.openstrap.app.data.WorkoutSuggestions
import org.openstrap.app.data.Workouts
import org.openstrap.app.presentation.Ranges
import org.openstrap.app.ui.dashboard.LocalHeartZones
import org.openstrap.app.ui.theme.AppIcons
import org.openstrap.app.ui.theme.Ink
import org.openstrap.app.ui.theme.Space
import org.openstrap.app.ui.workout.ZONE_COLORS
import org.openstrap.app.ui.workout.ZoneSeconds
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * A stretch nobody started that looks like a workout: its row on the Activity tab and on Today (board
 * HaloSuggestionCard), and the sheet that shows it before it is saved (board HaloSuggestionPreview).
 */

/** The day [epoch] is on, in the phone's zone. */
private fun dayOf(epoch: Long): LocalDate = Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault()).toLocalDate()

/** The suggestion on a card of its own, as Today shows it. */
@Composable
internal fun SuggestionPanel(s: WorkoutSuggestions.Suggestion, onSee: () -> Unit, onDismiss: () -> Unit) =
    HaloCard(fill = CardFill.Rows) { SuggestionRow(s, onSee, onDismiss, divider = false) }

/**
 * "Looks like a workout": when it was (with its day, unless that is today) and the zone it was mostly in, then its heart
 * rate and the two answers. [onSee] opens the sheet that saves it.
 */
@Composable
internal fun SuggestionRow(s: WorkoutSuggestions.Suggestion, onSee: () -> Unit, onDismiss: () -> Unit, divider: Boolean) {
    val times = Ranges.times(s.start, s.end)
    val day = dayOf(s.start).takeIf { it != LocalDate.now() }
    HaloRow(
        stringResource(R.string.glow_workout_suggestion_title),
        lead = RowLead.tile(AppIcons.Heartbeat, ZONE_COLORS[s.zone]),
        line = {
            RowLine(
                if (day == null) stringResource(R.string.glow_workout_suggestion_text, times, s.zone + 1)
                else stringResource(R.string.glow_workout_suggestion_text_day, dayName(day), times, s.zone + 1),
            )
        },
        below = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.S12)) {
                SuggestionLine(s.heart)
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonSpec.PairGap)) {
                    HaloButton(
                        stringResource(R.string.glow_workout_suggestion_see), onSee, variant = HaloButtonVariant.Primary,
                        size = HaloButtonSize.Small,
                    )
                    HaloButton(
                        stringResource(R.string.glow_workout_suggestion_dismiss), onDismiss, variant = HaloButtonVariant.Glass,
                        size = HaloButtonSize.Small,
                    )
                }
            }
        },
        trail = { RowTrail.Chevron() },
        onClick = onSee, divider = divider,
    )
}

/** The stretch's heart rate, each minute in its zone's colour. The row's words say what it shows. */
@Composable
private fun SuggestionLine(readings: List<WorkoutSuggestions.Minute>) {
    if (readings.size < 2) return
    val lo = readings.minOf { it.bpm }
    val span = (readings.maxOf { it.bpm } - lo).coerceAtLeast(1)
    val first = readings.first().start
    val length = (readings.last().start - first).coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(32.dp)) {
        val pad = 2.dp.toPx()
        drawZoneLine(
            readings.size, 2.5.dp.toPx(),
            at = { i ->
                val m = readings[i]
                Offset(
                    pad + (m.start - first).toFloat() / length * (size.width - 2 * pad),
                    size.height - pad - (m.bpm - lo).toFloat() / span * (size.height - 2 * pad),
                )
            },
        ) { i -> ZONE_COLORS[readings[i].zone] }
    }
}

/** How much of the heart rate around a stretch its sheet shows at each side, in seconds. */
internal const val STRETCH_ROOM_S = 30 * 60L

/** Seconds in each zone over the minutes of [series] from [from] until [to]. */
internal fun zoneSecondsIn(series: List<Pair<Long, Int>>, from: Long, to: Long, maxHr: Int, zones: HeartZones): List<Int> {
    val out = IntArray(ZONE_COLORS.size)
    for ((t, bpm) in series) if (t in from until to) out[WorkoutRecorder.liveZoneOf(bpm, maxHr, zones)] += minOf(60L, to - t).toInt()
    return out.toList()
}

/** Whether [from] to [to] runs into one of the workouts already saved over [taken]: then it can't be saved. */
internal fun runsInto(taken: List<LongRange>, from: Long, to: Long): Boolean = taken.any { it.last >= from && it.first <= to }

/** Which way the sport picker was opened: from the Sport row, or by Save, which saves once a sport is picked. */
private const val NOT_PICKING = 0
private const val PICKING = 1
private const val PICKING_TO_SAVE = 2

/**
 * The stretch before it is saved: when it was and how hard, its heart rate with [STRETCH_ROOM_S] either side and two
 * handles on where it began and ended, the time in each zone, and its sport. [minuteHr] is that heart rate, null while
 * it is read, and [taken] the times of the workouts already saved. Save without a sport asks for one first.
 * [onNotWorkout] stops the stretch being offered.
 */
@Composable
internal fun GlowStretchScreen(
    stretch: LongRange,
    minuteHr: List<Pair<Long, Int>>?,
    maxHr: Int,
    taken: List<LongRange>,
    contentPadding: PaddingValues,
    onSave: (from: Long, to: Long, sportType: Int) -> Unit,
    onNotWorkout: () -> Unit,
    onBack: () -> Unit,
    recentSports: List<Int> = emptyList(),
    sides: Map<Int, Boolean> = emptyMap(),
) {
    val heartZones = LocalHeartZones.current
    var from by rememberSaveable(stretch.first, stretch.last) { mutableLongStateOf(stretch.first) }
    var to by rememberSaveable(stretch.first, stretch.last) { mutableLongStateOf(stretch.last) }
    var sport by rememberSaveable { mutableStateOf<Int?>(null) }
    var picking by rememberSaveable { mutableIntStateOf(NOT_PICKING) }
    if (picking != NOT_PICKING) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            SportPicker(
                sport ?: -1, recentSports, contentPadding,
                onPick = {
                    val type = pickedType(it, sides)
                    val save = picking == PICKING_TO_SAVE
                    sport = type
                    picking = NOT_PICKING
                    if (save) onSave(from, to, type)
                },
                onBack = { picking = NOT_PICKING },
            )
        }
        return
    }
    val series = minuteHr.orEmpty()
    val overlaps = runsInto(taken, from, to)
    val day = dayOf(stretch.first).takeIf { it != LocalDate.now() }
    HaloSheet(
        onBack, stringResource(R.string.glow_workout_suggestion_title), note = day?.let { dayName(it) },
        footer = {
            ButtonPair(
                stringResource(R.string.glow_cancel), onBack, stringResource(R.string.glow_save),
                { sport?.let { onSave(from, to, it) } ?: run { picking = PICKING_TO_SAVE } },
                rightEnabled = minuteHr != null && !overlaps,
            )
        },
    ) {
        val inside = series.filter { it.first in from until to }.map { it.second }
        Column(verticalArrangement = Arrangement.spacedBy(Space.S4)) {
            Text(Ranges.times(from, to), color = Color.White, style = GlowType.figure, maxLines = 1)
            val minutes = ((to - from) / 60).toInt()
            HaloNote(
                if (inside.isEmpty()) stringResource(R.string.glow_workout_add_range_length, minutes)
                else stringResource(R.string.glow_workout_suggestion_figures, minutes, Math.round(inside.average()).toInt(), inside.max()),
            )
        }
        if (minuteHr == null) HaloNote(stringResource(R.string.glow_workout_loading))
        if (series.size >= 2) {
            val first = minOf(series.first().first, stretch.first)
            val last = maxOf(series.last().first + 60, stretch.last)
            val marks = remember(series) { rangeMarks(series) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S12)) {
                RangeChart(series, first, last, from, to, maxHr, Modifier.weight(1f), marks, band = true) { f, t -> from = f; to = t }
                RangeMarks(series, marks)
            }
            Row(Modifier.fillMaxWidth()) {
                HaloNote(clock(first))
                Spacer(Modifier.weight(1f))
                HaloNote(clock(last))
            }
            Text(
                stringResource(if (overlaps) R.string.glow_workout_add_taken else R.string.glow_workout_suggestion_hint),
                color = if (overlaps) Ink.Strong else GlowType.noteColor, style = GlowType.secondary,
            )
            ZoneShare(remember(series, from, to, maxHr, heartZones) { ZoneSeconds(zoneSecondsIn(series, from, to, maxHr, heartZones)) })
        }
        HaloCard(fill = CardFill.Rows) {
            NavRow(
                stringResource(R.string.glow_workout_add_sport),
                sport?.let { Workouts.sportName(it) } ?: stringResource(R.string.glow_workout_suggestion_choose),
                onClick = { picking = PICKING }, divider = false,
            )
        }
        HaloButton(
            stringResource(R.string.glow_workout_suggestion_dismiss), onNotWorkout, variant = HaloButtonVariant.Secondary,
            size = HaloButtonSize.Small, icon = AppIcons.X,
        )
    }
}

/** The bpm the chart of [series] draws a line at: every 30 that is inside it. */
internal fun rangeMarks(series: List<Pair<Long, Int>>): List<Int> {
    val scale = rangeScale(series)
    val from = Math.ceil(scale.start / 30.0).toInt() * 30
    return (from..scale.endInclusive.toInt() step 30).toList()
}

/** What each of the chart's [marks] is, at its right, each level with its line. */
@Composable
private fun RangeMarks(series: List<Pair<Long, Int>>, marks: List<Int>) {
    val scale = rangeScale(series)
    Box(Modifier.height(RangeChartHeight)) {
        marks.forEach { m ->
            val down = 1f - (m - scale.start) / (scale.endInclusive - scale.start)
            HaloNote("$m", Modifier.align(BiasAlignment(1f, 2 * down - 1)))
        }
    }
}

/** The time in each zone as one bar, and under it the zones it was in with their times. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZoneShare(seconds: ZoneSeconds) {
    if (seconds.sum() <= 0) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.S8)) {
        ZoneBar(seconds, ZONE_COLORS, Modifier.fillMaxWidth(), height = Space.S8)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S16)) {
            seconds.forEachIndexed { z, s ->
                if (s > 0) HaloNote(stringResource(R.string.glow_workout_suggestion_zone, z + 1, workoutClock(s.toLong())))
            }
        }
    }
}
