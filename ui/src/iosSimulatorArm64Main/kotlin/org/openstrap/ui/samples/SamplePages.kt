package org.openstrap.ui.samples

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.max
import org.openstrap.core.phone.BackupFolder
import org.openstrap.core.scores.HeartZones
import org.openstrap.core.scores.MaxHeartRates
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.minusWeeks
import org.openstrap.core.scores.phoneZone
import org.openstrap.core.scores.sleepNeed
import org.openstrap.core.scores.today
import org.openstrap.core.scores.view
import org.openstrap.core.settings.AppShortcuts
import org.openstrap.core.settings.ZeppAccount
import org.openstrap.core.settings.age
import org.openstrap.core.settings.setHeartZones
import org.openstrap.core.strap.MoveReminder
import org.openstrap.core.strap.Strap
import org.openstrap.ui.alarms.AlarmsScreen
import org.openstrap.ui.alarms.AlarmsViewModel
import org.openstrap.ui.alarms.BedtimeBuzzScreen
import org.openstrap.ui.alarms.BedtimeBuzzViewModel
import org.openstrap.ui.alarms.HealthAlertsScreen
import org.openstrap.ui.alarms.MoveReminderPage
import org.openstrap.ui.alarms.bedtimeSummary
import org.openstrap.ui.device.AppShortcutsPage
import org.openstrap.ui.device.AppearancePage
import org.openstrap.ui.device.BackupPage
import org.openstrap.ui.device.DeviceScreen
import org.openstrap.ui.device.DeviceViewModel
import org.openstrap.ui.device.DiagnosticsScreen
import org.openstrap.ui.device.GoalsSheet
import org.openstrap.ui.device.ProfileScreen
import org.openstrap.ui.device.ShortcutList
import org.openstrap.ui.device.ShortcutLook
import org.openstrap.ui.device.SleepGoalSheet
import org.openstrap.ui.device.WorkoutSettingsScreen
import org.openstrap.ui.device.YouPage
import org.openstrap.ui.firmware.FirmwareScreen
import org.openstrap.ui.firmware.FirmwareViewModel
import org.openstrap.ui.firmware.ZeppAccountScreen
import org.openstrap.ui.presentation.StartSport
import org.openstrap.ui.presentation.WeightCopy
import org.openstrap.ui.rewards.AllBadgesPage
import org.openstrap.ui.rewards.GoalsAndBestsPage
import org.openstrap.ui.rewards.WeeklyRecapPage
import org.openstrap.ui.root.AppRootViewModel
import org.openstrap.ui.theme.AppIcons
import org.openstrap.ui.theme.SportIcons
import org.openstrap.ui.weight.WeightActions
import org.openstrap.ui.weight.WeightPage
import org.openstrap.ui.words.Res
import org.openstrap.ui.words.Strings
import org.openstrap.ui.workout.HeartZonesScreen
import org.openstrap.ui.workout.sportFamilyColor
import org.openstrap.ui.words.*

/** The pages over the tabs: You, the strap, and what they open. */
internal enum class Page {
    You, Profile, Weight, HeartZones, GoalsAndBests, AllBadges, WeeklyRecap, WorkoutSettings, Appearance, AppShortcuts, Backup,
    Diagnostics, Strap, Alarms, BedtimeBuzz, HealthAlerts, MoveReminder, Firmware, ZeppAccount,
}

/** The view models behind the pages, made once. */
internal class PageModels(
    val root: AppRootViewModel, val device: DeviceViewModel, val alarms: AlarmsViewModel, val firmware: FirmwareViewModel,
    val bedtime: BedtimeBuzzViewModel, val strap: SampleStrap, val maxHeartRates: MaxHeartRates,
)

@Composable
internal fun SamplePage(page: Page, models: PageModels, padding: PaddingValues, open: (Page) -> Unit, close: () -> Unit) {
    when (page) {
        Page.You -> You(models, padding, open, close)
        Page.Strap, Page.Alarms, Page.BedtimeBuzz, Page.HealthAlerts, Page.MoveReminder, Page.Firmware, Page.ZeppAccount ->
            StrapPages(page, models, padding, open, close)
        Page.GoalsAndBests, Page.AllBadges, Page.WeeklyRecap -> Rewards(page, models.root, padding, open, close)
        else -> YouPages(page, models, padding, open, close)
    }
}

@Composable
private fun You(models: PageModels, padding: PaddingValues, open: (Page) -> Unit, close: () -> Unit) {
    val profile by models.device.profile.collectAsStateWithLifecycle()
    val goals by models.root.goals.collectAsStateWithLifecycle()
    val weighIns by models.root.weighIns.collectAsStateWithLifecycle()
    val max by models.maxHeartRates.current.collectAsStateWithLifecycle()
    val askToEnd by models.root.askToEnd.collectAsStateWithLifecycle()
    val plainNumbers by models.root.plainNumbers.collectAsStateWithLifecycle()
    val shortcuts by models.root.appShortcuts.collectAsStateWithLifecycle()
    val backup by models.device.backup.collectAsStateWithLifecycle()
    val need = Recovery.sleepNeed(profile.age(), profile.sleepNeedMinutes)
    var editing by remember { mutableStateOf<Page?>(null) }
    YouPage(
        profile, goals, need, logLines = 2, padding, onProfile = { open(Page.Profile) },
        weightLine = weighIns?.let { WeightCopy(it.imperial, it.today, phoneZone()).youLine(it.entries.firstOrNull()) },
        onWeight = { open(Page.Weight) }, maxHeartRate = max?.bpm, onHeartZones = { open(Page.HeartZones) },
        onGoals = { editing = Page.GoalsAndBests }, onSleepGoal = { editing = Page.Profile },
        onGoalsAndBests = { open(Page.GoalsAndBests) }, askToEnd = askToEnd, onWorkouts = { open(Page.WorkoutSettings) },
        plainNumbers = plainNumbers, onAppearance = { open(Page.Appearance) },
        appShortcutCount = shortcuts.size, onAppShortcuts = { open(Page.AppShortcuts) },
        healthConnect = null, onHealthConnect = {}, backup = backup, onBackup = { open(Page.Backup) },
        deletedSleep = 0, onDeletedSleep = {}, updates = null, version = "0.1", updateWaiting = false, onUpdates = {},
        onDiagnostics = { open(Page.Diagnostics) }, onSampleData = null, onBack = close,
    )
    when (editing) {
        Page.GoalsAndBests -> GoalsSheet(goals, onSave = { models.root.saveGoals(it); editing = null }, onDismiss = { editing = null })
        Page.Profile -> SleepGoalSheet(
            goals.sleepMinutes, need, fromProfile = false, ageKnown = true,
            onSave = { models.root.saveGoals(goals.copy(sleepMinutes = it)); editing = null }, onDismiss = { editing = null },
        )
        else -> Unit
    }
}

@Composable
private fun YouPages(page: Page, models: PageModels, padding: PaddingValues, open: (Page) -> Unit, close: () -> Unit) {
    val root = models.root
    val weighIns by root.weighIns.collectAsStateWithLifecycle()
    val max by models.maxHeartRates.current.collectAsStateWithLifecycle()
    when (page) {
        Page.Profile -> {
            val profile by models.device.profile.collectAsStateWithLifecycle()
            ProfileScreen(
                profile, padding, onSave = { models.device.saveProfile(it); close() }, onBack = close,
                onHeartZones = { open(Page.HeartZones) }, onWeight = { open(Page.Weight) },
                weighIn = weighIns?.entries?.firstOrNull(), today = weighIns?.today,
            )
        }
        Page.Weight -> WeightPage(
            weighIns, padding, WeightActions(root::logWeight, root::editWeighIn, root::deleteWeighIn),
            appName = { null }, onHealthConnect = {}, onBack = close,
        )
        Page.HeartZones -> {
            val zones by root.heartZones.collectAsStateWithLifecycle()
            HeartZonesScreen(max, zones, padding, onMax = root::setMaxHeartRate, onZones = root::setHeartZones, onBack = close)
        }
        Page.WorkoutSettings -> {
            val askToEnd by root.askToEnd.collectAsStateWithLifecycle()
            WorkoutSettingsScreen(
                askToEnd, max?.bpm, padding, onAskToEnd = root::setAskToEnd, onHeartZones = { open(Page.HeartZones) }, onBack = close,
            )
        }
        Page.Appearance -> {
            val plainNumbers by root.plainNumbers.collectAsStateWithLifecycle()
            AppearancePage(plainNumbers, padding, onPlainNumbers = root::setPlainNumbers, onBack = close)
        }
        Page.AppShortcuts -> {
            val shortcuts by root.appShortcuts.collectAsStateWithLifecycle()
            AppShortcutsPage(ShortcutList(shortcuts), ::shortcutLook, padding, onChange = root::setAppShortcuts, onBack = close)
        }
        Page.Backup -> {
            val backup by models.device.backup.collectAsStateWithLifecycle()
            BackupPage(
                backup, backingUp = false, BackupFolder(), padding, onTurnOn = {}, onTurnOff = {}, onFolder = {}, onBackUpNow = {},
                onEvery = {}, onKeep = {}, onPickKeep = {}, onRestore = {}, onSaveCopy = {}, onBack = close,
            )
        }
        else -> DiagnosticsScreen(listOf("Made up readings", "No strap"), padding, onBack = close)
    }
}

private fun shortcutLook(id: String): ShortcutLook {
    val sport = AppShortcuts.sportOf(id)?.let { StartSport.of(it, emptyMap()) }
        ?: return ShortcutLook(Strings.app.get(Res.string.you_strap_sync_now), AppIcons.Refresh04, null)
    return ShortcutLook(sport.name, SportIcons.of(sport.shownType), sportFamilyColor(sport.shownType))
}

@Composable
private fun Rewards(page: Page, root: AppRootViewModel, padding: PaddingValues, open: (Page) -> Unit, close: () -> Unit) {
    val view by root.rewardsView.collectAsStateWithLifecycle()
    when (page) {
        Page.GoalsAndBests -> GoalsAndBestsPage(
            view, padding, onGoal = {}, onAllBadges = { open(Page.AllBadges) }, onRecap = { open(Page.WeeklyRecap) },
            onCelebrations = {}, onBack = close,
        )
        Page.AllBadges -> AllBadgesPage(view, padding, onBack = close)
        else -> view?.let { WeeklyRecapPage(it, it.thisWeek.minusWeeks(1), padding, onGoal = {}, onBack = close) }
    }
}

@Composable
private fun StrapPages(page: Page, models: PageModels, padding: PaddingValues, open: (Page) -> Unit, close: () -> Unit) {
    val alarms by models.alarms.state.collectAsStateWithLifecycle()
    val chosen by models.bedtime.chosen.collectAsStateWithLifecycle()
    val plan by models.bedtime.plan.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { models.alarms.refresh() }
    when (page) {
        Page.Strap -> DeviceScreen(
            models.device, SampleSetup, padding, onRequestBluetooth = { it() }, alarms, zeppSignedIn = false, lastSeen = null,
            onAlarms = { open(Page.Alarms) }, onPhoneAlerts = null, onHealthAlerts = { open(Page.HealthAlerts) },
            onMoveReminder = { open(Page.MoveReminder) }, onShareHeartRate = { models.alarms.setShareHeartRate(it) },
            onFirmware = { open(Page.Firmware) }, onZeppAccount = { open(Page.ZeppAccount) }, onBack = close,
        )
        Page.Alarms -> AlarmsScreen(
            models.alarms, alarms, padding, chosen?.let { c -> plan?.let { bedtimeSummary(c, it) } },
            onBedtime = { open(Page.BedtimeBuzz) }, onBack = close,
        )
        Page.BedtimeBuzz -> BedtimeBuzzScreen(models.bedtime, padding, onBack = close)
        Page.HealthAlerts -> HealthAlertsScreen(models.alarms, alarms, padding, onBack = close)
        Page.MoveReminder -> MoveReminderPage(models.alarms, models.strap.connection, padding, close)
        Page.Firmware -> FirmwareScreen(
            models.firmware, { "It didn't work." }, padding, onBack = close, onZeppAccount = { open(Page.ZeppAccount) },
        )
        else -> ZeppAccountScreen(models.firmware, SampleSetup.signIn, padding, onBack = close)
    }
}
