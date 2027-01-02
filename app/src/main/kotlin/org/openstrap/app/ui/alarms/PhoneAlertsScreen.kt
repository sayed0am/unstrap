package org.openstrap.app.ui.alarms

import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.alarms.BuzzLengthSheet
import org.openstrap.ui.alarms.TimeWheels
import org.openstrap.ui.alarms.text
import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import org.openstrap.ui.parts.OnBack
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openstrap.ui.presentation.label
import org.openstrap.app.device.BlePermissions
import org.openstrap.app.device.StrapNotificationListener
import org.openstrap.ui.presentation.Ranges
import org.openstrap.ui.presentation.TimeOfDay
import org.openstrap.ui.device.SegmentSheet
import org.openstrap.ui.parts.ButtonPair
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloNote
import org.openstrap.ui.parts.HaloPageHeader
import org.openstrap.ui.parts.HaloPageList
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.parts.NavRow
import org.openstrap.ui.parts.PageGroup
import org.openstrap.ui.parts.PageVariant
import org.openstrap.ui.parts.SwitchRow
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.Space
import org.openstrap.core.settings.AppBuzzes
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.CallBuzz
import org.openstrap.core.settings.QuietHours
import org.openstrap.ui.alarms.PhoneAlertsViewModel
import org.openstrap.ui.words.*

/** What the Strap page's Phone alerts row says: "Calls and notifications", "Calls", "Notifications" or "Off". */
fun phoneAlertsSummary(calls: Boolean, notifications: Boolean, strings: Strings = Strings.app): String = strings.get(
    when {
        calls && notifications -> Res.string.you_phone_summary_both
        calls -> Res.string.you_phone_summary_calls
        notifications -> Res.string.you_phone_summary_notifications
        else -> Res.string.you_value_off
    },
)

/** The Apps that buzz row's value: "All", or "Only 7" while only the listed ones do. */
internal fun appBuzzSummary(apps: AppBuzzes, strings: Strings = Strings.app): String = when {
    !apps.only || apps.apps.isEmpty() -> strings.get(Res.string.you_apps_summary_all)
    apps.buzzing == 0 -> strings.get(Res.string.you_apps_summary_none)
    else -> strings.format(Res.string.you_apps_summary_only, apps.buzzing)
}

/** Minutes after midnight on the phone's clock: "22:00", or "10:00 PM". */
internal fun quietClock(minutes: Int): String = TimeOfDay.minutes(minutes)

/** Under the Quiet hours switch: what it holds back, and when. */
internal fun quietHoursSummary(q: QuietHours, callsOn: Boolean, strings: Strings = Strings.app): String = when {
    !q.on -> strings.get(Res.string.you_phone_quiet_off)
    q.from == q.to -> strings.get(Res.string.you_phone_quiet_same)
    q.calls && callsOn -> strings.format(Res.string.you_phone_quiet_with_calls, Ranges.of(quietClock(q.from), quietClock(q.to)))
    else -> strings.format(Res.string.you_phone_quiet_notifications, Ranges.of(quietClock(q.from), quietClock(q.to)))
}

/**
 * Buzzing the strap on calls and notifications, opened from the Strap page. These are phone settings, so they work
 * offline too. (The off-body reminder is a row of its own on the Strap page.)
 */
@Composable
fun PhoneAlertsScreen(vm: PhoneAlertsViewModel, contentPadding: PaddingValues, onApps: () -> Unit, onBack: () -> Unit) {
    OnBack(back = onBack)
    val context = LocalContext.current
    val calls by vm.calls.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val callPermission by vm.callPermission.collectAsStateWithLifecycle()
    val notificationAccess by vm.notificationAccess.collectAsStateWithLifecycle()
    val pattern by vm.pattern.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val callStyle by vm.callStyle.collectAsStateWithLifecycle()
    val callLength by vm.callLength.collectAsStateWithLifecycle()
    val previewError by vm.previewError.collectAsStateWithLifecycle()
    val callPreviewError by vm.callPreviewError.collectAsStateWithLifecycle()
    DisposableEffect(vm) { onDispose { vm.clearPreviewErrors() } }
    val quiet by vm.quiet.collectAsStateWithLifecycle()
    // Which end of the quiet hours is being picked: true for From, false for To.
    var pickingFrom by remember { mutableStateOf<Boolean?>(null) }


    // Phone access turned down for good: Android shows no dialog any more, so the switch offers settings instead (audit E5).
    val activity = androidx.activity.compose.LocalActivity.current
    var phoneBlocked by rememberSaveable { mutableStateOf(false) }
    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refresh()
        if (granted) vm.setBuzzOnCalls(true)
        phoneBlocked = !granted && activity != null &&
            BlePermissions.turnedDownForGood(activity, listOf(Manifest.permission.READ_PHONE_STATE))
    }
    val openAppSettings = { context.startActivity(BlePermissions.settingsIntent(context)) }
    // The user may grant access in system settings and come back. Phone access turned on there counts afresh, so a
    // later turn-down asks again before it counts as for good.
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        if (vm.hasCallPermission()) phoneBlocked = false
        onPauseOrDispose { }
    }
    val openNotificationAccess = {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, StrapNotificationListener::class.java).flattenToString())
        runCatching { context.startActivity(intent) }
            .onFailure { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        Unit
    }

    // Which picker sheet is open: the call buzz, how long it runs, or the notification pattern.
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val callsOn = calls && callPermission
    val notificationsOn = notifications && notificationAccess

    HaloPageList(contentPadding, variant = PageVariant.Settings) {
        item { HaloPageHeader(stringResource(Res.string.you_phone_title), onBack) }
        // Rows as the HaloPhoneAlerts board draws them: switches, and value rows that open a picker sheet.
        item {
            PageGroup(heading = stringResource(Res.string.you_phone_group_calls)) {
                SwitchRow(
                    stringResource(Res.string.you_phone_calls), stringResource(Res.string.you_phone_calls_note),
                    callsOn,
                    { on ->
                        when {
                            !on -> vm.setBuzzOnCalls(false)
                            callPermission -> vm.setBuzzOnCalls(true)
                            phoneBlocked -> openAppSettings()
                            else -> askPhone.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                    },
                    divider = false,
                )
                if (callsOn) {
                    NavRow(stringResource(Res.string.you_phone_call_buzz), callStyle.label, onClick = { picking = "callBuzz" })
                    NavRow(stringResource(Res.string.you_phone_call_length), callLength.label, onClick = { picking = "callLength" })
                }
            }
        }
        if (phoneBlocked && !callPermission) item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S8)) {
                HaloNote(stringResource(Res.string.you_phone_calls_blocked), color = MetricColors.warn)
                HaloButton(stringResource(Res.string.you_phone_open_settings), openAppSettings, Modifier.fillMaxWidth())
            }
        }
        callPreviewError?.let { failed -> item { HaloNote(failed.text(), color = MetricColors.warn) } }
        item {
            // Do Not Disturb is said once, here, for calls and notifications both.
            PageGroup(heading = stringResource(Res.string.you_phone_group_notifications),
                footnote = stringResource(Res.string.you_phone_note)) {
                SwitchRow(
                    stringResource(Res.string.you_phone_notifications), stringResource(Res.string.you_phone_notifications_note),
                    notificationsOn,
                    { on ->
                        vm.setBuzzOnNotifications(on)
                        if (on && !notificationAccess) openNotificationAccess()
                    },
                    divider = false,
                )
                if (notificationsOn) {
                    NavRow(stringResource(Res.string.you_phone_pattern), pattern.label, onClick = { picking = "pattern" })
                    NavRow(stringResource(Res.string.you_phone_apps), appBuzzSummary(apps), onClick = onApps)
                }
            }
        }
        if (notifications && !notificationAccess) item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S8)) {
                HaloNote(stringResource(Res.string.you_phone_notifications_access), color = MetricColors.warn)
                HaloButton(stringResource(Res.string.you_phone_open_settings), openNotificationAccess, Modifier.fillMaxWidth())
            }
        }
        previewError?.let { failed -> item { HaloNote(failed.text(), color = MetricColors.warn) } }
        // For calls alone too: someone who only has those on wants the night quiet as well (#121).
        if (callsOn || notificationsOn) item {
            PageGroup(heading = stringResource(Res.string.you_phone_quiet)) {
                SwitchRow(
                    stringResource(Res.string.you_phone_quiet),
                    // The summary is only needed here when it warns (the same start and end).
                    if (quiet.on && quiet.from == quiet.to) quietHoursSummary(quiet, callsOn) else null, quiet.on,
                    { on -> vm.setQuietHours(on, notificationsOn) },
                    divider = false,
                )
                if (quiet.on) {
                    NavRow(stringResource(Res.string.you_phone_quiet_from), quietClock(quiet.from), onClick = { pickingFrom = true })
                    NavRow(stringResource(Res.string.you_phone_quiet_to), quietClock(quiet.to), onClick = { pickingFrom = false })
                    if (callsOn) {
                        SwitchRow(
                            stringResource(Res.string.you_phone_quiet_calls), stringResource(Res.string.you_phone_quiet_calls_note),
                            quiet.calls,
                            { on -> vm.updateQuietHours { it.copy(calls = on) } },
                        )
                    }
                }
            }
        }
    }

    // A sheet's Save is what writes the choice (and plays it, as picking did before); Cancel leaves it as it was.
    when (picking) {
        "callBuzz" -> SegmentSheet(
            stringResource(Res.string.you_phone_call_buzz), CallBuzz.entries.map { it.label }, callStyle.ordinal,
            onSave = { vm.pickCallBuzz(CallBuzz.entries[it]); picking = null }, onDismiss = { picking = null },
        )
        "callLength" -> BuzzLengthSheet(
            callLength, onSave = { vm.pickCallLength(it); picking = null }, onDismiss = { picking = null },
        )
        "pattern" -> SegmentSheet(
            stringResource(Res.string.you_phone_pattern), BuzzPattern.entries.map { it.label }, pattern.ordinal,
            onSave = { vm.pickPattern(BuzzPattern.entries[it]); picking = null }, onDismiss = { picking = null },
        )
    }

    pickingFrom?.let { from ->
        QuietTimeSheet(
            stringResource(if (from) Res.string.you_phone_quiet_from_title else Res.string.you_phone_quiet_until_title),
            if (from) quiet.from else quiet.to,
            note = quietHoursSummary(quiet, callsOn),
            onSave = { m ->
                pickingFrom = null
                vm.updateQuietHours { if (from) it.copy(from = m) else it.copy(to = m) }
            },
            onDismiss = { pickingFrom = null },
        )
    }
}

/** One end of the quiet hours on two wheels (HaloQuietHoursSheet board), then Cancel and Save. */
@Composable
internal fun QuietTimeSheet(title: String, minutes: Int, note: String, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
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
