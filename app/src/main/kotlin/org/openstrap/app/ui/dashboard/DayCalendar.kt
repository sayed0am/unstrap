package org.openstrap.app.ui.dashboard

import androidx.compose.runtime.saveable.Saver
import kotlinx.datetime.onDay
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plusMonth
import kotlinx.datetime.minusMonth
import kotlinx.datetime.yearMonth
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.stringResource
import org.openstrap.core.scores.today
import org.openstrap.ui.presentation.NameLength
import org.openstrap.ui.presentation.written
import org.openstrap.ui.theme.Corner
import org.openstrap.ui.theme.Space
import org.openstrap.ui.theme.Greys
import org.openstrap.ui.theme.OnSurface
import org.openstrap.ui.parts.ChipSpec
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.fillMaxSize
import org.openstrap.ui.parts.Motion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloButtonSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.openstrap.ui.theme.AppType
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.parts.HaloIconButton
import org.openstrap.ui.theme.AppIcons
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.openstrap.core.scores.Weeks
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.words.*

/**
 * What the date header's calendar needs: the days that have data, and where a picked day goes. Immutable, so a header
 * given an equal picker skips (audit K11).
 */
@androidx.compose.runtime.Immutable
data class DayPicker(val available: Set<LocalDate> = emptySet(), val onPick: (LocalDate) -> Unit = {})

/** The red full stop from the wordmark marks today. */
private val TodayDot = MetricColors.heart

/**
 * Month calendar in a bottom sheet. Days with data are lit and tappable; the rest are dimmed and can't be
 * picked. Today is always pickable and carries the wordmark's red dot. With [since], every day from it to today can be
 * picked, data or none, for something that gets a date rather than has one (a weigh-in).
 */
@Composable
fun DayCalendarSheet(
    selected: LocalDate, available: Set<LocalDate>, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, since: LocalDate? = null,
) {
    val today = today()
    val first = ((since ?: available.minOrNull())?.coerceAtMost(today) ?: today).yearMonth
    val last = today.yearMonth
    // Opened on another day, the calendar opens on that day's month (audit K8).
    var month by rememberSaveable(selected, stateSaver = MonthSaver) { mutableStateOf(selected.yearMonth) }

    // Glass over the blurred page, in the app's overlay. The month heads the sheet, between its arrows.
    HaloSheet(onDismiss) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S8)) {
                Text(
                    month.firstDay.written("MMMM yyyy"), color = Color.White, style = AppType.cardTitle,
                    maxLines = 1, modifier = Modifier.weight(1f),
                )
                HaloIconButton(
                    AppIcons.CaretLeft, stringResource(Res.string.day_calendar_previous_month), { month = month.minusMonth() },
                    enabled = month > first,
                )
                HaloIconButton(
                    AppIcons.CaretRight, stringResource(Res.string.day_calendar_next_month), { month = month.plusMonth() },
                    enabled = month < last,
                )
            }
            Spacer(Modifier.height(Space.S16))

            val firstDay = Weeks.firstDay()
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    Text(
                        DayOfWeek((firstDay.isoDayNumber - 1 + i) % 7 + 1).written(NameLength.Short).take(2).uppercase(),
                        Modifier.weight(1f).wrapContentWidth(Alignment.CenterHorizontally),
                        color = Ink.Secondary,
                        style = AppType.caption,
                    )
                }
            }
            Spacer(Modifier.height(Space.S8))

            AnimatedContent(
                targetState = month,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(Motion.SWIFT)) { it * dir / 4 } + fadeIn(tween(Motion.SWIFT)))
                        .togetherWith(slideOutHorizontally(tween(Motion.SWIFT)) { -it * dir / 4 } + fadeOut(tween(Motion.QUICK)))
                },
                label = "month",
            ) { m ->
                MonthGrid(m, firstDay, selected, today, { it in available || since != null && it >= since }) { onPick(it); onDismiss() }
            }

            Row(Modifier.fillMaxWidth().padding(top = Space.S8), verticalAlignment = Alignment.CenterVertically) {
                if (since == null) {
                    Box(Modifier.size(12.dp).background(Greys.Control, CircleShape))
                    Spacer(Modifier.width(Space.S8))
                    Text(stringResource(Res.string.day_calendar_has_data), style = AppType.secondary, color = LegendInk)
                    Spacer(Modifier.width(Space.S12))
                }
                Box(Modifier.size(6.dp).background(TodayDot, CircleShape))
                Spacer(Modifier.width(Space.S8))
                Text(stringResource(Res.string.day_calendar_today), style = AppType.secondary, color = LegendInk)
                Spacer(Modifier.weight(1f))
                if (selected != today) {
                    HaloButton(
                        stringResource(Res.string.day_calendar_go_to_today), { onPick(today); onDismiss() }, icon = AppIcons.CalendarBlank,
                        size = HaloButtonSize.Small,
                    )
                }
            }
        }
    }
}


/** The legend's words, quieter than the days. */
private val LegendInk = Ink.Secondary

/** A month kept as the number of its first day. */
private val MonthSaver = Saver<YearMonth, Long>({ it.firstDay.toEpochDays() }, { LocalDate.fromEpochDays(it).yearMonth })

@Composable
private fun MonthGrid(
    month: YearMonth,
    firstDay: DayOfWeek,
    selected: LocalDate,
    today: LocalDate,
    open: (LocalDate) -> Boolean,
    onPick: (LocalDate) -> Unit,
) {
    val lead = (month.firstDay.dayOfWeek.isoDayNumber - firstDay.isoDayNumber + 7) % 7
    val cells = lead + month.numberOfDays
    Column(verticalArrangement = Arrangement.spacedBy(Space.S4)) {
        for (week in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNumber = week * 7 + col - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (dayNumber in 1..month.numberOfDays) {
                            val date = month.onDay(dayNumber)
                            DayCell(date, date == selected, date == today, date <= today && (open(date) || date == today), onPick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, selected: Boolean, today: Boolean, enabled: Boolean, onPick: (LocalDate) -> Unit) {
    val text = when {
        enabled -> Color.White
        else -> Ink.Line
    }
    Box(
        Modifier
            // 54 across (section 5 row 18), or the column's width on a narrow screen.
            .sizeIn(maxWidth = ChipSpec.DayCalendar, maxHeight = ChipSpec.DayCalendar).fillMaxSize()
            .clip(Corner.Pill)
            .then(
                when {
                    // A squircle like the day pills (board HaloDayCalendar). The picked day is lifted dark with a white
                    // ring, not a second white tap.
                    selected -> Modifier.background(OnSurface.picked).border(ChipSpec.Ring, Color.White, Corner.Pill)
                    enabled -> Modifier.background(OnSurface.control)
                    else -> Modifier
                },
            )
            .then(if (enabled) Modifier.clickable { onPick(date) } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.day.toString(),
            style = AppType.body.copy(fontFeatureSettings = "tnum"),
            color = text,
            textAlign = TextAlign.Center,
        )
        if (today) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = Space.S4).size(5.dp)
                    .background(TodayDot, CircleShape),
            )
        }
    }
}
