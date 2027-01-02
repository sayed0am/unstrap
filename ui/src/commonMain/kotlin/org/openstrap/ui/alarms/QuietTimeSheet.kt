package org.openstrap.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.parts.ButtonPair
import org.openstrap.ui.parts.HaloNote
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.presentation.TimeOfDay
import org.openstrap.ui.words.*

/** Minutes after midnight on the phone's clock: "22:00", or "10:00 PM". */
fun quietClock(minutes: Int): String = TimeOfDay.minutes(minutes)

/** One end of the quiet hours on two wheels (HaloQuietHoursSheet board), then Cancel and Save. */
@Composable
fun QuietTimeSheet(title: String, minutes: Int, note: String, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableIntStateOf(minutes) }
    HaloSheet(
        onDismiss, title,
        footer = {
            ButtonPair(
                stringResource(Res.string.you_action_cancel), onDismiss, stringResource(Res.string.you_action_save), { onSave(picked) },
            )
        },
    ) {
        TimeWheels(minutes, { picked = it })
        HaloNote(note)
    }
}
