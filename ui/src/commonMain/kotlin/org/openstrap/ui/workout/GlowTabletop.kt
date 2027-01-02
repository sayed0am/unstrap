package org.openstrap.ui.workout

import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.parts.bucket
import org.openstrap.ui.parts.BigNumber
import org.openstrap.ui.parts.CardTone
import org.openstrap.ui.parts.LineChart
import org.openstrap.ui.parts.HaloBigNumber
import org.openstrap.ui.parts.HaloCard
import org.openstrap.ui.parts.HaloTitle
import org.openstrap.ui.theme.AppLayout
import org.openstrap.ui.theme.AppType
import org.openstrap.ui.presentation.DayClock
import org.openstrap.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.openstrap.ui.dashboard.DayUiState
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.drawing.GlowMotion
import org.openstrap.ui.drawing.GlowStyle
import org.openstrap.ui.drawing.chart
import org.openstrap.ui.words.*

/**
 * The top half of a foldable standing half-open on a table: your heart rate, big enough to read from across
 * the room, beating at the latest reading, with the day's trace under it. The app carries on in the bottom half.
 * [live] null (no reading, or no strap connected) shows the latest stored reading, labelled as such.
 */
@Composable
fun GlowTabletopHeart(
    state: DayUiState,
    live: Int?,
    modifier: Modifier = Modifier,
) {
    val now = live ?: state.latestHeartRate
    val style = GlowStyle.chart(MetricColors.heart).copy(motion = GlowMotion.Heartbeat(now ?: 62))
    Column(modifier.statusBarsPadding().padding(horizontal = AppLayout.Gutter, vertical = Space.S12)) {
        HaloCard(Modifier.fillMaxSize(), tone = CardTone.lit(style)) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                HaloTitle(
                    stringResource(Res.string.glow_tabletop_heart_rate),
                    note = stringResource(if (live == null) Res.string.glow_tabletop_latest else Res.string.glow_tabletop_live),
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    HaloBigNumber(now?.toString() ?: "-", BigNumber.Tabletop)
                    Column(Modifier.padding(start = Space.S12).weight(1f)) {
                        Text(
                            stringResource(Res.string.glow_unit_bpm), color = Ink.Secondary, style = AppType.cardTitle,
                            maxLines = 1,
                        )
                    }
                    state.restingHeartRate?.let {
                        Text(
                            stringResource(Res.string.glow_tabletop_resting, it), color = Ink.Strong,
                            style = AppType.body,
                        )
                    }
                }
                if (state.heartRate.isNotEmpty()) {
                    val values = remember(state.heartRate, state.dayStart, state.dayEnd) {
                        bucket(state.heartRate, state.dayStart..state.dayEnd, 5 * 60)
                    }
                    LineChart(values, height = AppLayout.ChartHeight, labels = DayClock.HOUR_LABELS) { _, v ->
                        Strings.app.format(Res.string.glow_tabletop_bpm, v.toInt())
                    }
                }
            }
        }
    }
}
