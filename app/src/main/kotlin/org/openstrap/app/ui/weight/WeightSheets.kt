package org.openstrap.app.ui.weight

import kotlinx.datetime.atTime
import kotlin.time.Clock
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.openstrap.core.scores.Days
import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.scores.minusYears
import org.openstrap.core.scores.phoneZone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.openstrap.app.presentation.WeightCopy
import org.openstrap.app.ui.alarms.TimeWheels
import org.openstrap.app.ui.dashboard.DayCalendarSheet
import org.openstrap.ui.parts.ButtonPair
import org.openstrap.ui.parts.CardFill
import org.openstrap.ui.theme.AppType
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloCard
import org.openstrap.ui.parts.HaloConfirmSheet
import org.openstrap.ui.parts.HaloNote
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.parts.NavRow
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.Corner
import org.openstrap.ui.theme.IconSize
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.Space
import org.openstrap.core.db.WeighIn
import org.openstrap.ui.weight.WeighIns
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import org.openstrap.ui.words.*

private const val MINUTES_AN_HOUR = 60

/** How many years back a weigh-in can be logged. */
private const val YEARS_BACK = 10

/** Seconds of the day on [date] at [minutes] past midnight, in [zone]. */
private fun epochOf(date: LocalDate, minutes: Int, zone: TimeZone): Long =
    date.atTime(LocalTime(minutes / MINUTES_AN_HOUR, minutes % MINUTES_AN_HOUR)).epochSeconds(zone)

/**
 * Logs a weigh-in, or edits the typed one in [entry] (boards HaloWeightLog, HaloWeightEdit): the weight on its wheels,
 * opening on [lastKg], and the day and the time, each a row that opens its picker. A time left alone keeps its
 * seconds. One that hasn't come yet can't be saved. [clock] is the time now in epoch seconds.
 */
@Suppress("ForbiddenMethodCall/uiClock") // read as the sheet opens and again on each change, to turn down a time to come
@Composable
internal fun WeighInSheet(
    entry: WeighIn?,
    lastKg: Float?,
    imperial: Boolean,
    copy: WeightCopy,
    onSave: (time: Long, kg: Float) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    zone: TimeZone = phoneZone(),
    clock: () -> Long = { Clock.System.now().epochSeconds },
) {
    val pick = rememberWeightPick(entry?.kg ?: lastKg, imperial)
    val opened by rememberSaveable { mutableLongStateOf(entry?.time ?: clock()) }
    val openedAt = remember(opened, zone) { Instant.fromEpochSeconds(opened).toLocalDateTime(zone) }
    val openedDay = openedAt.date
    val openedMinutes = openedAt.hour * MINUTES_AN_HOUR + openedAt.minute
    var epochDay by rememberSaveable { mutableLongStateOf(openedDay.toEpochDays()) }
    var minutes by rememberSaveable { mutableIntStateOf(openedMinutes) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val day = LocalDate.fromEpochDays(epochDay)
    val time = if (day == openedDay && minutes == openedMinutes) opened else epochOf(day, minutes, zone)
    val future = time > clock()
    HaloSheet(
        onDismiss, stringResource(if (entry == null) Res.string.weight_log else Res.string.weight_edit),
        footer = {
            ButtonPair(
                stringResource(Res.string.you_action_cancel), onDismiss, stringResource(Res.string.you_action_save),
                { onSave(time, pick.kg) }, rightEnabled = !future,
            )
        },
    ) {
        WeightWheels(pick, imperial)
        HaloCard(fill = CardFill.Rows) {
            NavRow(stringResource(Res.string.weight_day), copy.day(day), onClick = { picking = "day" }, divider = false)
            NavRow(stringResource(Res.string.weight_time), copy.clock(time), onClick = { picking = "time" })
        }
        when {
            future -> HaloNote(stringResource(Res.string.weight_log_future), color = MetricColors.heartLight)
            entry == null -> HaloNote(stringResource(Res.string.weight_log_note))
        }
        if (onDelete != null) RemoveRow(stringResource(Res.string.weight_delete_row), onDelete)
    }
    when (picking) {
        "day" -> {
            val today = Days.date(clock(), zone)
            DayCalendarSheet(
                day, emptySet(), onPick = { epochDay = it.toEpochDays() }, onDismiss = { picking = null },
                since = minOf(today.minusYears(YEARS_BACK), openedDay),
            )
        }
        "time" -> TimeSheet(minutes, onSave = { minutes = it; picking = null }, onDismiss = { picking = null })
    }
}

/** The time of day, over the weigh-in's sheet. */
@Composable
private fun TimeSheet(minutes: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableIntStateOf(minutes) }
    HaloSheet(
        onDismiss, stringResource(Res.string.weight_time),
        footer = {
            ButtonPair(
                stringResource(Res.string.you_action_cancel), onDismiss, stringResource(Res.string.you_action_save), { onSave(picked) },
            )
        },
    ) { TimeWheels(minutes, { picked = it }) }
}

/** The quiet red action under a sheet's rows, a bin before it: Delete weigh-in, Remove from unstrap. */
@Composable
private fun ColumnScope.RemoveRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.align(Alignment.CenterHorizontally).heightIn(min = 44.dp).clip(Corner.Pill)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.S16),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S8),
    ) {
        Icon(AppIcons.Trash, null, Modifier.size(IconSize.GlyphM), tint = MetricColors.heartLight)
        Text(label, color = MetricColors.heartLight, style = AppType.body)
    }
}

/** Asks before deleting [entry], and says which days' calories take another weight (board HaloWeightDelete). */
@Composable
internal fun DeleteWeighInSheet(entry: WeighIn, data: WeighIns, copy: WeightCopy, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val effect = remember(entry, data, copy) { copy.deleteEffect(data.entries, entry) }
    HaloConfirmSheet(
        stringResource(Res.string.weight_delete_title), copy.deleteText(entry),
        confirm = stringResource(Res.string.weight_delete_confirm), onConfirm = onDelete, onDismiss = onDismiss, destructive = true,
    ) { if (effect != null) HaloNote(effect) }
}

/**
 * A weigh-in another app wrote (board HaloWeightImported): the weight, the [app] it came from, null once that app has
 * left the phone, and the one thing that can be done here, removing it from unstrap.
 */
@Composable
internal fun ImportedWeighInSheet(entry: WeighIn, app: String?, copy: WeightCopy, onRemove: () -> Unit, onDismiss: () -> Unit) {
    HaloSheet(
        onDismiss, copy.taken(entry),
        footer = { HaloButton(stringResource(Res.string.glow_close), onDismiss, Modifier.fillMaxWidth()) },
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
            Text(copy.number(entry.kg), color = Color.White, style = AppType.wheelChosen, maxLines = 1)
            Text(copy.unit, Modifier.padding(bottom = Space.S8), color = AppType.noteColor, style = AppType.body, maxLines = 1)
        }
        Text(
            if (app != null) stringResource(Res.string.weight_imported_from, app)
            else stringResource(Res.string.weight_imported_from_unknown),
            color = Ink.Strong, style = AppType.body,
        )
        HaloNote(
            if (app != null) stringResource(Res.string.weight_imported_note, app)
            else stringResource(Res.string.weight_imported_note_unknown),
        )
        RemoveRow(stringResource(Res.string.weight_imported_remove), onRemove)
    }
}
