package org.openstrap.app.ui.dashboard

import org.jetbrains.compose.resources.stringResource
import org.openstrap.core.scores.minusDays
import org.openstrap.core.scores.plusDays
import org.openstrap.core.scores.today
import org.openstrap.ui.theme.Space
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.openstrap.ui.parts.growClick
import org.openstrap.ui.theme.AppType
import org.openstrap.ui.parts.HaloIconButton
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.words.*

/** How far a swipe on the header has to travel to change the day. */
private val SwipeDistance = 56.dp

/**
 * The header on every tab (spec 3.1): the avatar on the left opens You, the [title] over the day in the middle, the
 * All metrics button and the strap chip on the right open the sheet and the Strap page. Swipe it sideways to change
 * the day (on every tab at once), or tap the day for the calendar. The day before peeks in dimmed on the left, the day
 * after on the right while there is one. Pull to sync opens its gap underneath.
 */
@Composable
fun MomentHeader(
    title: String,
    date: LocalDate,
    chip: StrapChip,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    picker: DayPicker,
    onOpenYou: () -> Unit,
    onOpenStrap: () -> Unit,
    /** Shows the All metrics button when set. */
    onOpenAllMetrics: (() -> Unit)?,
    /** A new version waits: a dot on the avatar until the Updates page is opened. */
    updateWaiting: Boolean = false,
) {
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    if (calendarOpen) DayCalendarSheet(date, picker.available, picker.onPick, onDismiss = { calendarOpen = false })
    val today = today()
    val hasNext = date < today
    Column(Modifier.fillMaxWidth()) {
        // With no day after this one, the room kept for its peek is empty and may tuck under the right side.
        CentredRow(
            overhang = if (hasNext) 0.dp else PeekWidth + 16.dp,
            // You and the Strap page grow out of the button tapped (spec 3.5).
            start = {
                growClick(onOpenYou).let { g ->
                    HaloIconButton(
                        AppIcons.User,
                        stringResource(if (updateWaiting) Res.string.day_header_you_update else Res.string.day_header_you),
                        g.onClick, g.modifier,
                        clickLabel = stringResource(Res.string.day_header_open_you), dot = updateWaiting,
                    )
                }
            },
            centre = { DaySwitcher(title, date, hasNext, onPrev, onNext, { calendarOpen = true }, Modifier) },
            end = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenAllMetrics != null) {
                        HaloIconButton(
                            AppIcons.ChartBar, stringResource(Res.string.day_header_all_metrics), onOpenAllMetrics,
                            clickLabel = stringResource(Res.string.day_header_open_all_metrics),
                        )
                        Spacer(Modifier.width(Space.S8))
                    }
                    growClick(onOpenStrap).let { g -> StrapPill(chip, g.onClick, g.modifier) }
                }
            },
        )
        // Pull to sync opens here and pushes everything below it down.
        org.openstrap.app.ui.components.PullSyncReveal()
    }
}

/**
 * [start] and [end] at the edges, [centre] in the middle of the screen rather than of the room between them, so the day
 * sits under the status bar's centre whatever the sides hold. Only when the strap chip grows wide enough to reach it does
 * the centre slide over, just far enough to clear it. The last [overhang] of the centre is empty and may pass under [end].
 */
@Composable
private fun CentredRow(
    overhang: androidx.compose.ui.unit.Dp, start: @Composable () -> Unit, centre: @Composable () -> Unit, end: @Composable () -> Unit,
) {
    Layout(
        listOf(start, centre, end), Modifier.fillMaxWidth().height(org.openstrap.ui.theme.PageSpec.TabHeaderHeight),
    ) { (s, c, e), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val sp = s.first().measure(loose)
        val ep = e.first().measure(loose)
        val over = overhang.roundToPx()
        val room = (constraints.maxWidth - sp.width - ep.width + over).coerceAtLeast(0)
        val cp = c.first().measure(loose.copy(maxWidth = room))
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        layout(w, h) {
            sp.place(0, (h - sp.height) / 2)
            ep.place(w - ep.width, (h - ep.height) / 2)
            val x = ((w - cp.width) / 2).coerceIn(sp.width, (w - ep.width - cp.width + over).coerceAtLeast(sp.width))
            cp.place(x, (h - cp.height) / 2)
        }
    }
}

/** The title over the day, with its neighbours peeking in either side; it follows a sideways drag and springs back. */
@Composable
private fun DaySwitcher(
    title: String, date: LocalDate, hasNext: Boolean, onPrev: () -> Unit, onNext: () -> Unit, onPick: () -> Unit, modifier: Modifier,
) {
    val threshold = with(LocalDensity.current) { SwipeDistance.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val shift by animateFloatAsState(drag, if (dragging) snap() else spring(dampingRatio = 1f), label = "header drag")
    val prev by rememberUpdatedState(onPrev)
    val next by rememberUpdatedState(onNext)
    val canNext by rememberUpdatedState(hasNext)
    val description = stringResource(Res.string.day_header_day_description, title, dateLine(date))
    Row(
        modifier.height(org.openstrap.ui.theme.PageSpec.TabHeaderHeight)
            .pointerInput(threshold) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        // Pulling the day to the right brings the day before, as a page would.
                        if (drag > threshold) prev() else if (drag < -threshold && canNext) next()
                        dragging = false; drag = 0f
                    },
                    onDragCancel = { dragging = false; drag = 0f },
                ) { change, amount ->
                    change.consume()
                    // No day after today: the drag that way only gives a little.
                    drag = (drag + amount).let { if (it < 0 && !canNext) it.coerceAtLeast(-threshold / 3) else it }
                }
            }
            .graphicsLayer { translationX = shift * 0.4f },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Peek(peekDay(date.minusDays(1)))
        Column(
            Modifier.padding(horizontal = Space.S16).widthIn(max = 200.dp).clip(CircleShape)
                .clickable(onClickLabel = stringResource(Res.string.day_header_pick_day), onClick = onPick)
                .padding(horizontal = Space.S8, vertical = Space.S4)
                .semantics { contentDescription = description },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                title, color = Ink.Secondary, style = AppType.moment,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            )
            Text(
                dateLine(date), color = Color.White, style = AppType.headerDate,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasNext) Peek(peekDay(date.plusDays(1))) else Spacer(Modifier.width(PeekWidth))
    }
}

@Composable
private fun Peek(text: String) {
    Text(text, Modifier.width(PeekWidth), color = Ink.Tertiary, style = AppType.body, maxLines = 1, softWrap = false)
}

// The avatar's surface when not glass; the header's buttons are the tab bar's glass ([RoundIconButton] glass).
private val PeekWidth = 34.dp
