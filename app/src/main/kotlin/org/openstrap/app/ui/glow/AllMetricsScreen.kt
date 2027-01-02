package org.openstrap.app.ui.glow

import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.parts.HaloSearchField
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.parts.HaloSheetVariant
import org.openstrap.ui.parts.MetricRow
import org.openstrap.ui.theme.GlowType
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import kotlin.math.roundToInt
import org.openstrap.app.presentation.DetailCopy
import org.openstrap.app.presentation.Metric
import org.openstrap.app.presentation.Units
import org.openstrap.app.presentation.chargeShown
import org.openstrap.app.ui.dashboard.Detail
import org.openstrap.app.ui.dashboard.LatestReading
import org.openstrap.app.ui.dashboard.Score
import org.openstrap.app.ui.dashboard.SleepCopy
import org.openstrap.app.ui.dashboard.javaDate
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.Space
import org.openstrap.core.scores.Healthspan
import org.openstrap.core.scores.RecoveryResult
import org.openstrap.core.scores.WorkoutAnalysis
import org.openstrap.ui.dashboard.DayUiState
import org.openstrap.ui.words.*

/*
 * All metrics (decision 3): a map of every number and screen the app already has, grouped by what it's about, so
 * nothing is only reachable from one card. Not a new feature: each row opens a screen that already exists.
 */

/**
 * Where an index row goes. All metrics is a map, not a card: a row whose home is a tab goes to that tab ([Home]),
 * one with a detail of its own opens it on the current tab's stack ([Open]).
 */
sealed interface IndexTarget {
    data class Open(val detail: Detail) : IndexTarget

    /** The tab, at its root and top; [charge] scrolls the Recovery tab to its Charge card. */
    data class Home(val tab: HomeTab, val charge: Boolean = false) : IndexTarget
}

/** The tabs an index row can go to. */
enum class HomeTab { Recovery, Sleep }

/** The row icon for where an index row goes (spec 2.5): its metric's, or the tab's own for a tab. */
internal fun IndexTarget.rowIcon(): androidx.compose.ui.graphics.vector.ImageVector? = when (this) {
    is IndexTarget.Open -> detail.rowIcon()
    is IndexTarget.Home -> when {
        charge -> org.openstrap.app.ui.dashboard.Score.Energy.rowIcon()
        tab == HomeTab.Sleep -> org.openstrap.app.ui.dashboard.Score.Sleep.rowIcon()
        else -> org.openstrap.app.ui.dashboard.Score.Recovery.rowIcon()
    }
}

/** One row of the index: the metric's [name] and [color], the day's [value] (null when there's none) and where it goes. */
data class IndexRow(val name: String, val color: Color, val value: String?, val status: String, val target: IndexTarget)

data class IndexGroup(val title: String, val rows: List<IndexRow>)

/**
 * What the Recovery row says under its name: the learning state while the baselines fill, as on the Recovery card
 * ("Learning, 5 of 7 nights"); otherwise that it's the day's score, or null when there's nothing to say.
 */
internal fun recoveryStatus(r: org.openstrap.core.scores.Recovery.Readiness?, strings: Strings = Strings.app): String? = when {
    r == null -> null
    r.score != null && r.phase == org.openstrap.core.scores.Recovery.Phase.Learning ->
        strings.plural(
            Res.plurals.glow_metrics_learning_nights, org.openstrap.core.scores.Recovery.SETTLED_NIGHTS,
            r.baselineNights, org.openstrap.core.scores.Recovery.SETTLED_NIGHTS,
        )
    r.score != null -> strings.get(Res.string.glow_metrics_score_for_day)
    r.withheld && r.phase == org.openstrap.core.scores.Recovery.Phase.Withheld ->
        strings.plural(
            Res.plurals.glow_metrics_learning_nights, org.openstrap.core.scores.Recovery.SCORED_NIGHTS,
            r.baselineNights, org.openstrap.core.scores.Recovery.SCORED_NIGHTS,
        )
    else -> null
}

/**
 * The Habit Age row's value and status, the same as its page shows: the estimate once there is one, your age as
 * the starting point while it learns, otherwise no value and why.
 */
internal fun habitAgeRow(outcome: Healthspan.Outcome?, strings: Strings = Strings.app): Pair<String?, String> {
    val r = outcome?.result
    return when {
        r != null -> "${r.estimate.roundToInt()}" to strings.get(Res.string.glow_metrics_updated_weekly)
        outcome?.withheld?.learning == true && outcome.age != null ->
            "${outcome.age}" to strings.get(Res.string.glow_metrics_starting_point)
        outcome?.withheld?.profile == true -> null to strings.get(Res.string.glow_metrics_needs_profile)
        else -> null to strings.get(Res.string.glow_metrics_not_worked_out)
    }
}

/** The index for the day in [state]: every [Metric] once, plus Recovery, Charge, Habit Age, Sleep and the workouts. */
fun metricIndex(
    state: DayUiState,
    recovery: RecoveryResult?,
    healthspan: Healthspan.Outcome?,
    workouts: List<WorkoutAnalysis>,
    today: LocalDate = LocalDate.now(),
    /** The strap's own Recovery for the day, shown as its estimate while OpenStrap's score is withheld, as on Today. */
    strapScore: Int? = null,
    /** The time as epoch seconds, which says whether a latest reading is old enough to show when it was taken. */
    now: Long = java.time.Instant.now().epochSecond,
    strings: Strings = Strings.app,
): List<IndexGroup> {
    val rec = recovery
    val (habitValue, habitStatus) = habitAgeRow(healthspan, strings)
    val lastWeek = state.javaDate.minusDays(6)..state.javaDate
    // The 7 days up to the day shown, not Your week's Monday to Sunday, so the row says so. The strap's own
    // "Activity" records aren't workouts, as on Today and Your week.
    val week = workouts.count { a ->
        a.workout.sportType != org.openstrap.core.scores.Workouts.GENERIC_ACTIVITY &&
            java.time.Instant.ofEpochSecond(a.workout.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate() in lastWeek
    }
    return listOf(
        IndexGroup(
            strings.get(Res.string.glow_metrics_recovery),
            listOf(
                recoveryStatus(rec?.readiness, strings).let { status ->
                    val shown = org.openstrap.app.presentation.TodayCopy.recoveryShown(rec?.readiness, strapScore, NO_VALUE)
                    row(
                        strings.get(Res.string.glow_metrics_recovery), MetricColors.readiness, shown.value?.toString(),
                        shown.word.takeIf { shown.estimate } ?: status ?: strings.get(Res.string.glow_metrics_score_for_day),
                        IndexTarget.Home(HomeTab.Recovery), waiting = status,
                    )
                },
                // Before the first night Charge is only the simulation's starting guess: a dash, as on the Recovery tab's battery.
                row(
                    strings.get(Res.string.glow_metrics_energy), MetricColors.charge,
                    rec?.charge?.takeIf { it.anchored }?.latest?.let(::chargeShown)?.toString(),
                    strings.get(if (state.javaDate == today) Res.string.glow_metrics_latest else Res.string.glow_metrics_end_of_day),
                    IndexTarget.Home(HomeTab.Recovery, charge = true),
                    waiting = org.openstrap.app.presentation.AFTER_FIRST_NIGHT.takeIf { rec?.charge?.anchored == false },
                ),
                row(
                    strings.get(Res.string.glow_metrics_habit_age), MetricColors.habitAge, habitValue, habitStatus,
                    IndexTarget.Open(Detail.Healthspan), waiting = habitStatus,
                ),
            ),
        ),
        IndexGroup(
            strings.get(Res.string.glow_metrics_sleep),
            listOf(
                row(
                    strings.get(Res.string.glow_metrics_sleep), MetricColors.sleepDeep, state.sleep?.score?.toString(),
                    strings.get(Res.string.glow_metrics_score_for_night), IndexTarget.Home(HomeTab.Sleep),
                ),
            ),
        ),
    ) + signalGroups(state, now, strings) + listOf(
        IndexGroup(
            strings.get(Res.string.glow_metrics_group_activity),
            listOf(
                metric(
                    strings, Metric.Steps, Res.string.glow_metrics_steps, MetricColors.steps, state.steps.toFloat(),
                    Res.string.glow_metrics_for_the_day,
                ),
                // Heart points is the 7 day total its Activity card shows; Active kcal is the day's estimate and opens Calories.
                row(
                    Score.HeartPoints.title(strings), MetricColors.heart, state.pai?.total?.let { Math.round(it).toString() },
                    strings.get(Res.string.glow_metrics_last_7_days), IndexTarget.Open(Detail.OfScore(Score.HeartPoints)),
                ),
                row(
                    strings.get(Res.string.glow_metrics_active_kcal), MetricColors.calories,
                    rec?.calories?.activeKcal?.let { Units.count(Math.round(it)) },
                    strings.get(Res.string.glow_metrics_for_the_day_estimated), IndexTarget.Open(Detail.OfScore(Score.Calories)),
                ),
                row(
                    Score.Load.title(strings), MetricColors.load, rec?.load?.let { Math.round(it).toString() },
                    strings.get(Res.string.glow_metrics_last_7_days), IndexTarget.Open(Detail.OfScore(Score.Load)),
                ),
            ),
        ),
        IndexGroup(
            strings.get(Res.string.glow_metrics_workouts),
            listOf(
                row(
                    strings.get(Res.string.glow_metrics_workouts), MetricColors.heart, week.toString(),
                    strings.get(Res.string.glow_metrics_last_7_days), IndexTarget.Open(Detail.AllWorkouts),
                ),
            ),
        ),
    )
}

// A row without a value says why when it knows ([waiting]), otherwise that the day has none.
private fun row(name: String, color: Color, value: String?, status: String, target: IndexTarget, waiting: String? = null) =
    IndexRow(name, color, value, if (value == null) waiting ?: NO_VALUE else status, target)

/** A metric's row by the ids of its name and status words. */
private fun metric(
    strings: Strings,
    m: Metric,
    name: StringResource,
    color: Color,
    value: Float?,
    status: StringResource = Res.string.glow_metrics_day_average,
    suffix: String = "",
    /** The status as already worded, for a latest reading whose line depends on its time. */
    line: String? = null,
) = row(strings.get(name), color, value?.let { m.format(it) + suffix }, line ?: strings.get(status), IndexTarget.Open(Detail.OfMetric(m, m in SleepCopy.NIGHT_SIGNALS)))

/**
 * Skin temperature's row: the night's average level, with its change from your normal in the status line once there's
 * a normal, as the Sleep tab says it; before that, "Average asleep".
 */
private fun skinTemperatureRow(state: DayUiState, strings: Strings): IndexRow {
    val m = Metric.SkinTemperature
    val v = SleepCopy.nightValue(state, m)
    val normal = SleepCopy.nightNormal(state, m)
    val name = strings.get(Res.string.glow_metrics_skin_temperature)
    val target = IndexTarget.Open(Detail.OfMetric(m, m in SleepCopy.NIGHT_SIGNALS))
    val status = if (v != null && normal != null) {
        DetailCopy.changeWithUnit(m, v - normal.mean)
    } else {
        strings.get(Res.string.glow_metrics_night_average)
    }
    return row(name, MetricColors.temperature, v?.let { m.format(it) }, status, target)
}

/** The index's Heart and Body signals groups, a row for each of their metrics. */
private fun signalGroups(state: DayUiState, now: Long, strings: Strings): List<IndexGroup> = listOf(
    IndexGroup(
        strings.get(Res.string.glow_metrics_group_heart),
        listOf(
            metric(
                strings, Metric.HeartRate, Res.string.glow_metrics_heart_rate, MetricColors.heart, state.latestHeartRate?.toFloat(),
                Res.string.glow_metrics_latest_reading,
            ),
            // Our own estimate says so when the strap sent none for the day.
            metric(
                strings, Metric.RestingHr, Res.string.glow_metrics_resting_heart_rate, MetricColors.heart,
                state.restingHeartRate?.toFloat(),
                if (state.restingEstimated) Res.string.glow_metrics_for_the_day_estimated else Res.string.glow_metrics_for_the_day,
            ),
            metric(
                strings, Metric.Hrv, Res.string.glow_metrics_hrv, MetricColors.hrv, SleepCopy.nightValue(state, Metric.Hrv),
                Res.string.glow_metrics_night_average,
            ),
        ),
    ),
    IndexGroup(
        strings.get(Res.string.glow_metrics_group_body),
        listOf(
            // Blood oxygen leads with the day's latest reading, as heart rate does, and opens the day's detail. The line says
            // whether it was taken awake or asleep, and when once it is an hour old.
            metric(
                strings, Metric.Spo2, Res.string.glow_metrics_blood_oxygen, MetricColors.spo2, LatestReading.spo2(state)?.y,
                suffix = "%", line = latestLine(Metric.Spo2, state, now, strings, time = ::clock),
            ),
            // Night signals: last night's, as every tab and detail shows them (SleepCopy.NIGHT_SIGNALS).
            skinTemperatureRow(state, strings),
            metric(
                strings, Metric.Breathing, Res.string.glow_metrics_breathing_rate, MetricColors.sleepLight,
                SleepCopy.nightValue(state, Metric.Breathing), Res.string.glow_metrics_night_average,
            ),
            // The latest reading, as on Today; its High tag and rim are on the Today and Recovery cards, so the line says the level.
            metric(
                strings, Metric.Stress, Res.string.glow_metrics_stress, MetricColors.stress, LatestReading.stress(state)?.y,
                line = latestLine(Metric.Stress, state, now, strings, time = ::clock),
            ),
        ),
    ),
)

/**
 * The index as a sheet over the tab (spec 3.2), from the grid button in the header: a search field, then one grouped
 * list per section. [onOpen] gets the tapped row's target; the caller closes the sheet and goes there.
 */
@Suppress("ModifierMissing", "ComposeModifierMissing")
@Composable
fun AllMetricsSheet(
    groups: List<IndexGroup>,
    date: LocalDate,
    onDismiss: () -> Unit,
    onOpen: (IndexTarget) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Back clears what's typed before it closes the sheet (this handler is the innermost, so it is asked first).
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    val shown = remember(groups, query) { filterIndex(groups, query) }
    HaloSheet(onDismiss, stringResource(Res.string.glow_metrics_all_metrics), dayName(date), variant = HaloSheetVariant.Grouped) {
        HaloSearchField(query, stringResource(Res.string.glow_metrics_search), { query = it })
        if (shown.isEmpty()) Text(
            stringResource(Res.string.glow_metrics_no_match, query.trim()), color = Ink.Secondary,
            style = GlowType.secondary, modifier = Modifier.padding(start = Space.S4, top = Space.S8),
        )
        shown.forEach { group ->
            DetailPanel(title = group.title, muted = true) {
                group.rows.forEachIndexed { i, r ->
                    MetricRow(
                        r.name, r.color, r.value, r.status, onClick = { onOpen(r.target) }, divider = i > 0,
                        icon = r.target.rowIcon(),
                    )
                }
            }
        }
    }
}
