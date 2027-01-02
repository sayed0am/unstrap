package org.openstrap.app.ui.alarms

import org.jetbrains.compose.resources.stringResource
import org.openstrap.app.ui.glow.HaloNote
import org.openstrap.app.ui.glow.HaloChip
import org.openstrap.app.ui.glow.ChipVariant
import org.openstrap.app.ui.glow.ChipSize
import org.openstrap.app.ui.glow.ButtonPair
import org.openstrap.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import org.openstrap.app.ui.glow.HaloButton
import org.openstrap.app.ui.glow.HaloButtonVariant
import org.openstrap.app.ui.glow.HaloSheet
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.ui.words.*

/**
 * A new alarm or one being changed, in a sheet (HaloAlarmSheet board): the time on two wheels, the days as 44 squircle chips,
 * then Cancel and Save, with Delete under them when it already exists. A picked day is the picked state of the settings
 * rules (#34363E with a white ring), since Save is the sheet's white tap.
 */
@Composable
internal fun AlarmSheet(
    alarm: StrapAlarm,
    isNew: Boolean,
    busy: Boolean,
    onSave: (StrapAlarm) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableIntStateOf(alarm.hour * 60 + alarm.minute) }
    var days by remember { mutableIntStateOf(alarm.days) }
    HaloSheet(onDismiss, stringResource(if (isNew) Res.string.you_alarms_new else Res.string.you_alarms_edit)) {
        TimeWheels(minutes, { minutes = it })
        Column(verticalArrangement = Arrangement.spacedBy(Space.S8)) {
            HaloNote(stringResource(Res.string.you_alarms_repeat, daysLabel(days)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
                DAY_LETTERS.forEachIndexed { i, d ->
                    val bit = 1 shl i
                    // Picking a day replaces the strap's own "workdays" calendar with a plain day set.
                    HaloChip(
                        stringResource(d), { days = (if (days == StrapAlarm.WORKDAYS) 0 else days) xor bit }, Modifier.weight(1f),
                        ChipVariant.Choice, ChipSize.Main, selected = days != StrapAlarm.WORKDAYS && days and bit != 0,
                        description = stringResource(DAY_NAMES[i]),
                    )
                }
            }
        }
        ButtonPair(
            stringResource(Res.string.you_action_cancel), onDismiss, stringResource(Res.string.you_action_save),
            { onSave(alarm.copy(hour = minutes / 60, minute = minutes % 60, days = days, enabled = true)) },
            rightEnabled = !busy,
        )
        if (!isNew) {
            HaloButton(
                stringResource(Res.string.you_alarms_delete), onDelete, Modifier.fillMaxWidth(),
                enabled = !busy, variant = HaloButtonVariant.Destructive,
            )
        }
    }
}

