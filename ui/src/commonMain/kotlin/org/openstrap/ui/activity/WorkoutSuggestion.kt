package org.openstrap.ui.activity

import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.detail.dayName
import org.openstrap.ui.detail.series
import org.openstrap.ui.parts.clock
import org.openstrap.ui.words.*
import org.openstrap.ui.workout.RangeChart
import org.openstrap.ui.workout.RangeChartHeight
import org.openstrap.ui.workout.SportPicker
import org.openstrap.ui.workout.pickedType
import org.openstrap.ui.workout.rangeScale
import org.openstrap.ui.workout.workoutClock
import org.openstrap.core.scores.rounded
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.today
import org.openstrap.ui.parts.ButtonPair
import org.openstrap.ui.parts.ButtonSpec
import org.openstrap.ui.parts.CardFill
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloButtonSize
import org.openstrap.ui.parts.HaloButtonVariant
import org.openstrap.ui.parts.HaloCard
import org.openstrap.ui.parts.HaloNote
import org.openstrap.ui.parts.HaloRow
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.parts.NavRow
import org.openstrap.ui.parts.RowLead
import org.openstrap.ui.parts.RowLine
import org.openstrap.ui.parts.RowTrail
import org.openstrap.ui.parts.ZoneBar
import org.openstrap.ui.parts.drawZoneLine
import org.openstrap.ui.theme.AppType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.openstrap.ui.presentation.Ranges
import org.openstrap.ui.presentation.sportName
import org.openstrap.ui.parts.FixedList
import org.openstrap.ui.dashboard.LocalHeartZones
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.Space
import org.openstrap.ui.workout.ZONE_COLORS
import org.openstrap.ui.workout.ZoneSeconds
import org.openstrap.core.scores.HeartZones
import org.openstrap.core.scores.WorkoutRecorder
import org.openstrap.core.scores.WorkoutSuggestions
import org.openstrap.core.scores.Workouts

/*
 * A stretch nobody started that looks like a workout: its row on the Activity tab and on Today (board
 * HaloSuggestionCard), and the sheet that shows it before it is saved (board HaloSuggestionPreview).
 */

/** The day [epoch] was on, "Yesterday" or a weekday; null for today, which goes without saying. */
// Read as the offer is drawn: it is only made on today's page, which starts over when the day changes.
@Suppress("ForbiddenMethodCall/uiClock")
private fun dayBefore(epoch: Long): String? =
    Days.date(epoch, phoneZone()).takeIf { it != today() }?.let(::dayName)

/** The suggestion on a card of its own, as Today shows it. */
@Composable
fun SuggestionPanel(s: WorkoutSuggestions.Suggestion, onSee: () -> Unit, onDismiss: () -> Unit) =
    HaloCard(fill = CardFill.Rows) { SuggestionRow(s, onSee, onDismiss, divider = false) }

/**
 * "Looks like a workout": when it was (with its day, unless that is today) and the zone it was mostly in, then its heart
 * rate and the two answers. [onSee] opens the sheet that saves it.
 */
@Composable
fun SuggestionRow(s: WorkoutSuggestions.Suggestion, onSee: () -> Unit, onDismiss: () -> Unit, divider: Boolean) {
    val times = Ranges.times(s.start, s.end)
    val day = dayBefore(s.start)
    HaloRow(
        stringResource(Res.string.glow_workout_suggestion_title),
        lead = RowLead.tile(AppIcons.Heartbeat, ZONE_COLORS[s.zone]),
        line = {
            RowLine(
                if (day == null) stringResource(Res.string.glow_workout_suggestion_text, times, s.zone + 1)
                else stringResource(Res.string.glow_workout_suggestion_text_day, day, times, s.zone + 1),
            )
        },
        below = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.S12)) {
                SuggestionLine(s)
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonSpec.PairGap)) {
                    HaloButton(
                        stringResource(Res.string.glow_workout_suggestion_see), onSee, variant = HaloButtonVariant.Primary,
                        size = HaloButtonSize.Small,
                    )
                    HaloButton(
                        stringResource(Res.string.glow_workout_suggestion_dismiss), onDismiss, variant = HaloButtonVariant.Glass,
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
private fun SuggestionLine(s: WorkoutSuggestions.Suggestion) {
    val readings = s.heart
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
const val STRETCH_ROOM_S = 30 * 60L

private const val MINUTE_S = 60L

/** The bpm between two of the chart's lines. */
private const val MARK_STEP = 30

/** Seconds in each zone over the minutes of [series] from [from] until [to]. */
fun zoneSecondsIn(series: List<Pair<Long, Int>>, from: Long, to: Long, maxHr: Int, zones: HeartZones): List<Int> {
    val out = IntArray(ZONE_COLORS.size)
    for ((t, bpm) in series) if (t in from until to) out[WorkoutRecorder.liveZoneOf(bpm, maxHr, zones)] += minOf(MINUTE_S, to - t).toInt()
    return out.toList()
}

/**
 * Whether [from] to [to] runs into one of the workouts already saved over [taken]: then it can't be saved. Starting as
 * one ends, or ending as one starts, doesn't.
 */
fun runsInto(taken: List<LongRange>, from: Long, to: Long): Boolean = taken.any { it.last > from && it.first < to }

/** What the sport picker opens with: the sports you did last, newest first, and the side (outdoor or not) last chosen for each. */
@Immutable
class PickerSports(val recent: List<Int> = emptyList(), val sides: Map<Int, Boolean> = emptyMap())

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
fun GlowStretchScreen(
    stretch: LongRange,
    minuteHr: FixedList<Pair<Long, Int>>?,
    maxHr: Int,
    taken: FixedList<LongRange>,
    contentPadding: PaddingValues,
    onSave: (from: Long, to: Long, sportType: Int) -> Unit,
    onNotWorkout: () -> Unit,
    onBack: () -> Unit,
    sports: PickerSports = PickerSports(),
) {
    val heartZones = LocalHeartZones.current
    var from by rememberSaveable(stretch.first, stretch.last) { mutableLongStateOf(stretch.first) }
    var to by rememberSaveable(stretch.first, stretch.last) { mutableLongStateOf(stretch.last) }
    var sport by rememberSaveable { mutableStateOf<Int?>(null) }
    var picking by rememberSaveable { mutableIntStateOf(NOT_PICKING) }
    if (picking != NOT_PICKING) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            SportPicker(
                sport ?: -1, sports.recent, contentPadding,
                onPick = {
                    val type = pickedType(it, sports.sides)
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
    val series = minuteHr ?: FixedList()
    val overlaps = runsInto(taken, from, to)
    HaloSheet(
        onBack, stringResource(Res.string.glow_workout_suggestion_title), note = dayBefore(stretch.first),
        footer = {
            ButtonPair(
                stringResource(Res.string.glow_cancel), onBack, stringResource(Res.string.glow_save),
                { sport?.let { onSave(from, to, it) } ?: run { picking = PICKING_TO_SAVE } },
                rightEnabled = minuteHr != null && !overlaps,
            )
        },
    ) {
        val inside = series.filter { it.first in from until to }.map { it.second }
        Column(verticalArrangement = Arrangement.spacedBy(Space.S4)) {
            Text(Ranges.times(from, to), color = Color.White, style = AppType.figure, maxLines = 1)
            val minutes = ((to - from) / 60).toInt()
            HaloNote(
                if (inside.isEmpty()) stringResource(Res.string.glow_workout_add_range_length, minutes)
                else stringResource(
                    Res.string.glow_workout_suggestion_figures, minutes, rounded(inside.average()).toInt(), inside.max(),
                ),
            )
        }
        if (minuteHr == null) HaloNote(stringResource(Res.string.glow_workout_loading))
        if (series.size >= 2) {
            val first = minOf(series.first().first, stretch.first)
            val last = maxOf(series.last().first + 60, stretch.last)
            val marks = remember(series) { FixedList(rangeMarks(series)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S12)) {
                RangeChart(series, first, last, from, to, maxHr, { f, t -> from = f; to = t }, Modifier.weight(1f), marks, band = true)
                RangeMarks(series, marks)
            }
            Row(Modifier.fillMaxWidth()) {
                HaloNote(clock(first))
                Spacer(Modifier.weight(1f))
                HaloNote(clock(last))
            }
            Text(
                stringResource(if (overlaps) Res.string.glow_workout_add_taken else Res.string.glow_workout_suggestion_hint),
                color = if (overlaps) Ink.Strong else AppType.noteColor, style = AppType.secondary,
            )
            ZoneShare(remember(series, from, to, maxHr, heartZones) { ZoneSeconds(zoneSecondsIn(series, from, to, maxHr, heartZones)) })
        }
        HaloCard(fill = CardFill.Rows) {
            NavRow(
                stringResource(Res.string.glow_workout_add_sport),
                sport?.let { Workouts.sportName(it) } ?: stringResource(Res.string.glow_workout_suggestion_choose),
                onClick = { picking = PICKING }, divider = false,
            )
        }
        HaloButton(
            stringResource(Res.string.glow_workout_suggestion_dismiss), onNotWorkout, variant = HaloButtonVariant.Secondary,
            size = HaloButtonSize.Small, icon = AppIcons.X,
        )
    }
}

/** The bpm the chart of [series] draws a line at: every 30 that is inside it. */
fun rangeMarks(series: List<Pair<Long, Int>>): List<Int> {
    val scale = rangeScale(series)
    val from = ceil(scale.start / MARK_STEP).toInt() * MARK_STEP
    return (from..scale.endInclusive.toInt() step MARK_STEP).toList()
}

/** What each of the chart's [marks] is, at its right, each level with its line. */
@Composable
private fun RangeMarks(series: FixedList<Pair<Long, Int>>, marks: FixedList<Int>) {
    val scale = rangeScale(series)
    Box(Modifier.height(RangeChartHeight)) {
        marks.forEach { m ->
            val down = 1f - (m - scale.start) / (scale.endInclusive - scale.start)
            // Its middle on the line, whatever its own height.
            HaloNote("$m", Modifier.align(Alignment.TopEnd).layout { label, constraints ->
                val p = label.measure(constraints)
                layout(p.width, p.height) { p.place(0, (RangeChartHeight.toPx() * down - p.height / 2f).roundToInt()) }
            })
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
                if (s > 0) HaloNote(stringResource(Res.string.glow_workout_suggestion_zone, z + 1, workoutClock(s.toLong())))
            }
        }
    }
}
