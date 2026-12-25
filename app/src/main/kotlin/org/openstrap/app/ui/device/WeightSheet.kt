package org.openstrap.app.ui.device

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
import org.openstrap.app.data.settings.Units
import org.openstrap.app.ui.alarms.NumberWheels
import org.openstrap.app.ui.alarms.Wheel
import org.openstrap.app.ui.glow.ButtonPair
import org.openstrap.app.ui.glow.GlowType
import org.openstrap.app.ui.glow.HaloSheet
import org.openstrap.app.ui.theme.Space

/** The weights to pick from, both ends inside the 25 to 300 kg a profile takes (55 lb is just under). */
private val WEIGHT_KG = 25..300
private val WEIGHT_LB = 56..660
private const val DEFAULT_WEIGHT_KG = 70
private const val DEFAULT_WEIGHT_LB = 155
private const val TENTHS = 10

/** A wheel's width in its number's own size, so three digits, and one, still fit with large text. */
private val WholeWheelWidth = 88.sp
private val TenthsWheelWidth = 32.sp

/**
 * The profile's weight on two wheels, whole kilos or pounds and tenths (HaloWeightSheet board). It opens on [kg], the
 * weight kept, or on a middling one when there is none. Saving the number it opened with keeps [kg] as it was,
 * unrounded. Nothing is typed (the user's choice, 2026-12-25).
 */
@Composable
internal fun WeightSheet(kg: Float?, imperial: Boolean, onSave: (Float) -> Unit, onDismiss: () -> Unit, onClear: () -> Unit) {
    val range = if (imperial) WEIGHT_LB else WEIGHT_KG
    val shown = kg?.let { Units.tenths(if (imperial) Units.kgToLb(it) else it) }
    val default = (if (imperial) DEFAULT_WEIGHT_LB else DEFAULT_WEIGHT_KG) * TENTHS
    val initial = (shown ?: default).coerceIn(range.first * TENTHS, range.last * TENTHS)
    var whole by rememberSaveable { mutableIntStateOf(initial / TENTHS) }
    var tenths by rememberSaveable { mutableIntStateOf(initial % TENTHS) }
    HaloSheet(
        onDismiss, stringResource(R.string.you_profile_weight),
        footer = {
            ButtonPair(
                stringResource(R.string.you_action_cancel), onDismiss, stringResource(R.string.you_action_save),
                {
                    // The last whole number has tenths beside it too: 300.4 is kept as 300.
                    val picked = (whole * TENTHS + tenths).coerceAtMost(range.last * TENTHS)
                    val value = picked / TENTHS.toFloat()
                    onSave(if (kg != null && picked == shown) kg else if (imperial) Units.lbToKg(value) else value)
                },
            )
        },
    ) {
        val wholeName = stringResource(R.string.you_profile_weight_whole)
        val tenthsName = stringResource(R.string.you_profile_weight_tenths)
        NumberWheels(stringResource(if (imperial) R.string.you_profile_unit_lb else R.string.you_profile_unit_kg)) {
            val (wholeWidth, tenthsWidth) = with(LocalDensity.current) { WholeWheelWidth.toDp() to TenthsWheelWidth.toDp() }
            Wheel(
                range.toList(), whole, { whole = it }, { it.toString() },
                Modifier.width(wholeWidth).semantics { contentDescription = wholeName }, Alignment.End,
            )
            Text(Units.decimalMark().toString(), Modifier.padding(horizontal = Space.S4), color = Color.White, style = GlowType.wheelChosen)
            Wheel(
                (0 until TENTHS).toList(), tenths, { tenths = it }, { it.toString() },
                Modifier.width(tenthsWidth).semantics { contentDescription = tenthsName }, Alignment.Start,
            )
        }
        SheetClear(if (kg != null) stringResource(R.string.you_profile_clear) else null, onClear)
    }
}
