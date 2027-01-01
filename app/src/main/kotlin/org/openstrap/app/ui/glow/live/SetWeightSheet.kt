package org.openstrap.app.ui.glow.live

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import org.openstrap.app.R
import org.openstrap.app.data.Strength
import org.openstrap.app.data.settings.Units
import org.openstrap.app.ui.alarms.NumberWheels
import org.openstrap.app.ui.alarms.Wheel
import org.openstrap.app.ui.glow.ButtonPair
import org.openstrap.app.ui.glow.GlowType
import org.openstrap.app.ui.glow.HaloSheet
import org.openstrap.app.ui.theme.Space
import kotlin.math.roundToInt

/** The second wheel's steps: a quarter of a kilo, so 1.25 and 0.25 plates add up. */
private const val QUARTERS = 4
private const val HUNDREDTHS_A_QUARTER = 25

/** A wheel's width in its number's own size, so three digits, and two, still fit with large text. */
private val WholeWheelWidth = 88.sp
private val FractionWheelWidth = 56.sp

/**
 * A set's weight on two wheels, whole kilos and quarters, opening on [initial]. Done without a turn gives [initial]
 * back as it was, even when it isn't a whole quarter.
 */
@Composable
internal fun SetWeightSheet(initial: Float, onDone: (Float) -> Unit, onDismiss: () -> Unit) {
    val most = Strength.KG_MAX.toInt() * QUARTERS
    val opened = (initial * QUARTERS).roundToInt().coerceIn(0, most)
    var whole by rememberSaveable { mutableIntStateOf(opened / QUARTERS) }
    var quarter by rememberSaveable { mutableIntStateOf(opened % QUARTERS) }
    // The last whole kilo has quarters beside it too: they are dropped.
    val picked = (whole * QUARTERS + quarter).coerceAtMost(most)
    val wholeName = stringResource(R.string.you_profile_weight_whole)
    val fractionName = stringResource(R.string.workout_live_log_weight_fraction)
    HaloSheet(
        onDismiss, stringResource(R.string.workout_live_log_weight_title),
        footer = {
            ButtonPair(
                stringResource(R.string.you_action_cancel), onDismiss, stringResource(R.string.glow_done),
                { onDone(if (picked == opened) initial else picked / QUARTERS.toFloat()) },
            )
        },
    ) {
        NumberWheels(stringResource(R.string.you_profile_unit_kg)) {
            val (wholeWidth, fractionWidth) = with(LocalDensity.current) { WholeWheelWidth.toDp() to FractionWheelWidth.toDp() }
            Wheel(
                (0..Strength.KG_MAX.toInt()).toList(), whole, { whole = it }, { it.toString() },
                Modifier.width(wholeWidth).semantics { contentDescription = wholeName }, Alignment.End,
            )
            Text(Units.decimalMark().toString(), Modifier.padding(horizontal = Space.S4), color = Color.White, style = GlowType.wheelChosen)
            Wheel(
                (0 until QUARTERS).toList(), quarter, { quarter = it },
                { (it * HUNDREDTHS_A_QUARTER).toString().padStart(2, '0') },
                Modifier.width(fractionWidth).semantics { contentDescription = fractionName }, Alignment.Start,
            )
        }
    }
}
