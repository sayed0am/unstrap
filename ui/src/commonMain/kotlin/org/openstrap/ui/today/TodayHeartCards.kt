package org.openstrap.ui.today

import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.parts.bucket
import org.openstrap.ui.parts.clock
import org.openstrap.core.scores.History
import kotlin.time.Clock
import org.openstrap.ui.parts.TodayPictureCard
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import org.openstrap.ui.presentation.StressLevel
import org.openstrap.ui.presentation.TodayCopy
import org.openstrap.ui.dashboard.DayUiState
import org.openstrap.ui.pictures.DayLine
import org.openstrap.ui.pictures.DayStrip
import org.openstrap.ui.pictures.PictureSize
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.words.*

/*
 * Today's heart cards: the heart day and stress.
 */

/**
 * Heart rate on Today (spec 4.2): the day's line through your resting range ([restingRange], your normal resting
 * heart rate) as a dim band, the latest reading or the [live] one in dots. A reading moves all day, so the card has no
 * tag; resting heart rate carries its own. No scrub here: that lives on Activity's Wide and in the detail.
 */
@Composable
fun HeartDayCard(
    state: DayUiState, live: Int?, size: PictureSize, onClick: () -> Unit, modifier: Modifier = Modifier,
    restingRange: History.Normal? = null, upTo: String? = null,
) {
    val values = remember(state.heartRate, state.dayStart, state.dayEnd) { bucket(state.heartRate, state.dayStart..state.dayEnd, HEART_STEP) }
    val now = live ?: state.latestHeartRate
    val at = TodayCopy.heartAt(live != null, state.heartRate.lastOrNull()?.x?.let(::clock))
    TodayPictureCard(
        stringResource(Res.string.glow_today_heart_rate), size, now?.toString(), stringResource(Res.string.glow_unit_bpm),
        // The "Up to" marker already says when the line ends.
        null, at.takeIf { upTo == null && now != null },
        modifier, note = restingNote(state),
        onClick = onClick, marker = upTo,
        word = if (now == null) stringResource(Res.string.glow_today_word_no_reading) else null,
        picture = if (state.heartRate.size < 2) null else { m -> DayLine(values, restingRange?.let { it.low..it.high }, MetricColors.heart, size, m) },
    )
}

/** The heart rate cards' note on the title row: the day's resting heart rate, marked as an estimate when the strap sent none. */
@Composable
fun restingNote(state: DayUiState): String? = state.restingHeartRate?.let {
    stringResource(if (state.restingEstimated) Res.string.glow_today_resting_estimated else Res.string.glow_today_resting, it)
}

/** Heart rate's line on Today: a point every ten minutes. */
private const val HEART_STEP = 10 * 60L

/**
 * Stress on Today (spec 4.2): the day as one strip, calm to high ([DayStrip], [DayUiState.stressStrip]), the latest
 * reading in dots with its level under it ([StressLevel]). Only a High latest reading tags the card "High"; the
 * other levels carry no tag.
 */
@Composable
fun StressDayCard(
    state: DayUiState, size: PictureSize, waiting: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, now: Long = Clock.System.now().epochSeconds,
) {
    val levels = state.stressStrip
    val latest = org.openstrap.ui.dashboard.LatestReading.stress(state)
    val tag = latest?.let { org.openstrap.ui.dashboard.LatestReading.stressTag(StressLevel.of(it.y)) }
    TodayPictureCard(
        stringResource(Res.string.glow_today_stress), size, latest?.y?.roundToInt()?.toString(), null,
        tag,
        when {
            latest == null -> waiting
            // The number is the latest reading, whenever it was taken: its level, with the time once it is an hour old.
            else -> org.openstrap.ui.dashboard.LatestReading.stressLine(latest.x, latest.y, now, tagged = tag != null, time = ::clock)
        },
        modifier, onClick = onClick,
        picture = if (levels.none { it != null }) null else { m -> DayStrip(levels, MetricColors.stress, size, m) },
    )
}
