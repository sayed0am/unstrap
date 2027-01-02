package org.openstrap.app.ui.alarms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.datetime.toJavaLocalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openstrap.app.presentation.TimeOfDay
import org.openstrap.app.ui.device.SegmentSheet
import org.openstrap.app.ui.glow.ButtonPair
import org.openstrap.app.ui.glow.GlowSegments
import org.openstrap.app.ui.glow.HaloNote
import org.openstrap.app.ui.glow.HaloPageHeader
import org.openstrap.app.ui.glow.HaloPageList
import org.openstrap.app.ui.glow.HaloSheet
import org.openstrap.app.ui.glow.NavRow
import org.openstrap.app.ui.glow.PageGroup
import org.openstrap.app.ui.glow.PageVariant
import org.openstrap.app.ui.glow.SwitchRow
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.Space
import org.openstrap.core.scores.SleepHistory
import org.openstrap.core.settings.BedtimeBuzzSettings
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.today.BedtimePlan
import org.openstrap.ui.alarms.BedtimeBuzzViewModel
import org.openstrap.ui.alarms.ShownBuzz
import org.openstrap.ui.words.*

/** The wheels turn by 5 minutes, and a night without a usual bedtime starts them at 23:00. */
private const val WHEEL_STEP = 5
private const val WHEEL_START = 23 * 60

/** How the page says a buzz on [this] day, with its time to fill in. */
internal val ShownBuzz.Day.line: StringResource
    get() = when (this) {
        ShownBuzz.Day.Tonight -> Res.string.you_bedtime_tonight
        ShownBuzz.Day.Today -> Res.string.you_bedtime_today
        ShownBuzz.Day.Tomorrow -> Res.string.you_bedtime_tomorrow
    }

/** What the Alarms page's Bedtime buzz row says: "22:39, 30 min before bed", "Off", or that it still needs a bedtime. */
internal fun bedtimeSummary(chosen: BedtimeBuzzSettings, plan: BedtimePlan, strings: Strings = Strings.app): String {
    val bedtime = chosen.time ?: plan.usual
    return when {
        !chosen.on -> strings.get(Res.string.you_value_off)
        bedtime == null -> strings.get(Res.string.you_bedtime_none)
        else -> strings.format(
            Res.string.you_bedtime_summary, TimeOfDay.minutes(SleepHistory.clockMinutes(bedtime - chosen.before)), chosen.before,
        )
    }
}

/**
 * The bedtime buzz (issue #87, board HaloBedtimeBuzz), opened from Alarms: the switch, the bedtime, how long before it
 * the strap buzzes, and how. Switched on without a usual bedtime to go by, it asks for one first.
 */
@Composable
fun BedtimeBuzzScreen(vm: BedtimeBuzzViewModel, contentPadding: PaddingValues, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val stored by vm.chosen.collectAsStateWithLifecycle()
    val planned by vm.plan.collectAsStateWithLifecycle()
    val next by vm.next.collectAsStateWithLifecycle()
    val playError by vm.playError.collectAsStateWithLifecycle()
    DisposableEffect(vm) { onDispose { vm.clearPlayError() } }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = stored
    val plan = planned
    HaloPageList(contentPadding, variant = PageVariant.Settings) {
        item { HaloPageHeader(stringResource(Res.string.you_bedtime_title), onBack) }
        if (chosen == null || plan == null) return@HaloPageList
        item {
            PageGroup(footnote = stringResource(Res.string.you_bedtime_note)) {
                val line = next?.takeIf { chosen.on }?.let { stringResource(it.day.line, TimeOfDay.format(it.time.toJavaLocalTime())) }
                // The next buzz is worked out a moment after the switch, so only a missing bedtime says so.
                val needsBedtime = chosen.on && chosen.time == null && plan.usual == null
                SwitchRow(
                    stringResource(Res.string.you_bedtime_title),
                    line ?: stringResource(if (needsBedtime) Res.string.you_bedtime_none else Res.string.you_bedtime_off), chosen.on,
                    { on -> if (on && chosen.time == null && plan.usual == null) picking = "time" else vm.setOn(on) },
                    divider = false,
                )
                if (chosen.on) {
                    NavRow(
                        stringResource(Res.string.you_bedtime_time), bedtimeValue(chosen.time, plan.usual), onClick = { picking = "time" },
                    )
                    NavRow(
                        stringResource(Res.string.you_bedtime_before),
                        stringResource(Res.string.core_unit_minutes, chosen.before.toString()),
                        onClick = { picking = "before" },
                    )
                    NavRow(
                        stringResource(Res.string.you_bedtime_pattern), choiceName(chosen.pattern.asChoice()),
                        onClick = { picking = "pattern" },
                    )
                }
            }
        }
        playError?.let { failed -> item { HaloNote(failed.text(), color = MetricColors.warn) } }
    }
    if (chosen == null || plan == null) return
    val close = { picking = null }
    when (picking) {
        "time" -> BedtimeSheet(chosen.time, plan.usual, onSave = { vm.setTime(it); close() }, onDismiss = close)
        "before" -> SegmentSheet(
            stringResource(Res.string.you_bedtime_before),
            BedtimeBuzzSettings.BEFORE.map { stringResource(Res.string.core_unit_minutes, it.toString()) },
            BedtimeBuzzSettings.BEFORE.indexOf(chosen.before),
            onSave = { vm.setBefore(BedtimeBuzzSettings.BEFORE[it]); close() }, onDismiss = close,
        )
        "pattern" -> SegmentSheet(
            stringResource(Res.string.you_bedtime_pattern), BuzzPattern.entries.map { choiceName(it.asChoice()) }, chosen.pattern.ordinal,
            onSave = { vm.setPattern(BuzzPattern.entries[it]); close() }, onDismiss = close,
        )
    }
}

/** The Bedtime row's value: "Usual, 23:09", "Usual" while there isn't one, or the time that was set. */
@Composable
private fun bedtimeValue(time: Int?, usual: Int?): String = when {
    time != null -> TimeOfDay.minutes(time)
    usual != null -> stringResource(Res.string.you_bedtime_usual, TimeOfDay.minutes(usual))
    else -> stringResource(Res.string.you_bedtime_usual_none)
}

/**
 * The bedtime to go by (HaloBedtimeSheet board): the usual one, which moves with the nights, or a time on two wheels.
 * [time] is the one set, null for the usual. Without a [usual] yet its side is dimmed.
 */
@Composable
internal fun BedtimeSheet(time: Int?, usual: Int?, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    var own by rememberSaveable { mutableStateOf(time != null || usual == null) }
    val start = time ?: usual?.let { SleepHistory.clockMinutes((it / WHEEL_STEP.toFloat()).roundToInt() * WHEEL_STEP) } ?: WHEEL_START
    var picked by rememberSaveable { mutableIntStateOf(start) }
    HaloSheet(
        onDismiss, stringResource(Res.string.you_bedtime_time),
        footer = {
            ButtonPair(
                stringResource(Res.string.you_action_cancel), onDismiss, stringResource(Res.string.you_action_save),
                { onSave(if (own) picked else null) },
            )
        },
    ) {
        Box(Modifier.padding(vertical = Space.S8)) {
            GlowSegments(
                listOf(stringResource(Res.string.you_bedtime_my_usual), stringResource(Res.string.you_bedtime_set_time)),
                if (own) 1 else 0, { own = it == 1 }, dimmed = if (usual == null) 0 else -1,
            )
        }
        if (own) TimeWheels(picked, { picked = it })
        HaloNote(
            when {
                usual == null -> stringResource(Res.string.you_bedtime_no_usual_note)
                own -> stringResource(Res.string.you_bedtime_set_note, TimeOfDay.minutes(usual))
                else -> stringResource(Res.string.you_bedtime_usual_note, TimeOfDay.minutes(usual))
            },
        )
    }
}
