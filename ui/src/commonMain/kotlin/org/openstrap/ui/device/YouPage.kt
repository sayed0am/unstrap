package org.openstrap.ui.device

import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.words.*
import org.openstrap.ui.workout.HeartZonesCopy
import org.openstrap.core.scores.nowSeconds
import org.openstrap.core.scores.phoneZone
import org.openstrap.ui.presentation.PhoneLocale
import org.openstrap.ui.presentation.phoneLocale
import org.openstrap.ui.parts.OnBack
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.openstrap.ui.presentation.Units
import org.openstrap.ui.parts.HaloPageHeader
import org.openstrap.ui.parts.HaloPageList
import org.openstrap.ui.parts.NavRow
import org.openstrap.ui.parts.PageGroup
import org.openstrap.ui.parts.PageVariant
import org.openstrap.ui.theme.AppIcons
import org.openstrap.core.settings.AppShortcuts
import org.openstrap.core.settings.BackupState
import org.openstrap.core.settings.Goals
import org.openstrap.core.settings.UserProfile

/** The Goals row's value: "8,000 steps, 300 active kcal, 8 active hours". */
fun goalsLine(goals: Goals, locale: PhoneLocale = phoneLocale(), strings: Strings = Strings.app): String =
    strings.format(
        Res.string.you_goals_line,
        strings.plural(Res.plurals.you_goals_steps, goals.steps, Units.count(goals.steps.toLong(), locale)),
        strings.format(Res.string.you_goals_active_kcal, Units.count(goals.calories.toLong(), locale)),
        strings.plural(Res.plurals.you_goals_active_hours, goals.activeHours, goals.activeHours),
    )

/** The Sleep goal row's value, with the sleep need Recovery uses beside it: "7 h 30, sleep need 8 h". */
fun sleepGoalLine(goals: Goals, needMinutes: Int, strings: Strings = Strings.app): String =
    strings.format(
        Res.string.you_sleep_goal_line,
        Units.duration(goals.sleepMinutes * Units.MINUTE_S),
        Units.duration(needMinutes * Units.MINUTE_S),
    )

/**
 * The You page (spec 3.4), from the avatar on any tab: who you are and what happens to your data, things visited
 * monthly. A page like the Strap page rather than a sheet, because most rows open pages of their own and Back from
 * those should come back here. Every row shows its current value under its name, with an icon on its left.
 */
@Composable
fun YouPage(
    profile: UserProfile,
    goals: Goals,
    /** The sleep need Recovery uses, in minutes: the profile's own or the one for your age. */
    sleepNeedMinutes: Int,
    logLines: Int,
    contentPadding: PaddingValues,
    onProfile: () -> Unit,
    /** The newest weigh-in, said on the Weight row, which opens that page; null until read. */
    weightLine: String?,
    onWeight: () -> Unit,
    /** Your max heart rate once worked out, said on the Heart rate zones row, which opens that page. */
    maxHeartRate: Int?,
    onHeartZones: () -> Unit,
    onGoals: () -> Unit,
    onSleepGoal: () -> Unit,
    /** The weekly goal, personal bests and badges (workouts spec 3.5). */
    onGoalsAndBests: () -> Unit,
    /** "Ask to end when I stop", said on the Workouts row, which opens the Workouts settings page. */
    askToEnd: org.openstrap.core.settings.AskToEnd,
    onWorkouts: () -> Unit,
    /** The big numbers as plain digits rather than dots, said on the Appearance row, which opens that page. */
    plainNumbers: Boolean,
    onAppearance: () -> Unit,
    /** How many shortcuts the app icon's menu has, said on its row, which opens the App icon shortcuts page. */
    appShortcutCount: Int,
    onAppShortcuts: () -> Unit,
    /** What Auto sync to Health Connect is doing, said on its row, which opens the Health Connect page; null where there's none. */
    healthConnect: String?,
    onHealthConnect: () -> Unit,
    /** Automatic backup, said on its row; the row opens the Backup page. */
    backup: BackupState,
    onBackup: () -> Unit,
    /** Sleep and naps deleted in the last 7 days; the Deleted sleep row shows only when there are any. */
    deletedSleep: Int,
    onDeletedSleep: () -> Unit,
    /** New versions from GitHub, said on its row, which opens the Updates page; null where a store updates the app. */
    updates: String?,
    /** The app's own version. */
    version: String,
    /** A new version the Updates page hasn't shown yet: a dot after the row's name. */
    updateWaiting: Boolean,
    onUpdates: () -> Unit,
    onDiagnostics: () -> Unit,
    onSampleData: (() -> Unit)?,
    onBack: () -> Unit,
    /** The row whose page is open beside the list on a wide screen, by its key in [PageRowKeys], or null. */
    selected: String? = null,
) {
    OnBack(back = onBack)
    HaloPageList(contentPadding, variant = PageVariant.Settings) {
        item { HaloPageHeader(stringResource(Res.string.you_title), onBack) }
        item {
            PageGroup(heading = stringResource(Res.string.you_section_about_you)) {
                NavRow(
                    stringResource(Res.string.you_row_profile), profile.summary(), onClick = onProfile, below = true, divider = false,
                    icon = AppIcons.User,
                    selected = selected == PageRowKeys.PROFILE,
                )
                NavRow(
                    stringResource(Res.string.weight_title), weightLine.orEmpty(), onClick = onWeight, below = true, icon = AppIcons.Scale,
                    selected = selected == PageRowKeys.WEIGHT,
                )
                NavRow(
                    HeartZonesCopy.TITLE, HeartZonesCopy.youLine(maxHeartRate), onClick = onHeartZones,
                    below = true, icon = AppIcons.Heartbeat, selected = selected == PageRowKeys.HEART_ZONES,
                )
                NavRow(stringResource(Res.string.you_row_goals), goalsLine(goals), onClick = onGoals, below = true, icon = AppIcons.Target)
                NavRow(
                    stringResource(Res.string.you_row_sleep_goal), sleepGoalLine(goals, sleepNeedMinutes), onClick = onSleepGoal,
                    below = true, icon = AppIcons.Moon,
                )
                NavRow(
                    stringResource(Res.string.you_row_goals_and_bests),
                    pluralStringResource(Res.plurals.you_goals_and_bests_line, goals.workoutsPerWeek, goals.workoutsPerWeek),
                    onClick = onGoalsAndBests,
                    below = true, icon = AppIcons.FlagCheckered, selected = selected == PageRowKeys.GOALS_AND_BESTS,
                )
                NavRow(
                    stringResource(Res.string.ask_end_page_title), AskToEndCopy.youLine(askToEnd), onClick = onWorkouts,
                    below = true, icon = AppIcons.PersonSimpleRun, selected = selected == PageRowKeys.WORKOUTS,
                )
            }
        }
        item {
            PageGroup(heading = stringResource(Res.string.you_section_your_data), footnote = stringResource(Res.string.you_data_footnote)) {
                // Read again whenever it changes, so "today" and "yesterday" follow the last one.
                val now = remember(backup) { nowSeconds() }
                val zone = phoneZone()
                if (healthConnect != null) NavRow(
                    stringResource(Res.string.you_row_health_connect), healthConnect, onClick = onHealthConnect,
                    below = true, divider = false,
                    icon = AppIcons.Heartbeat, selected = selected == PageRowKeys.HEALTH_CONNECT,
                )
                NavRow(
                    stringResource(Res.string.you_row_backup), BackupCopy.summary(backup, now, zone), onClick = onBackup, below = true,
                    divider = healthConnect != null, icon = AppIcons.ShieldCheck, selected = selected == PageRowKeys.BACKUP,
                )
                if (deletedSleep > 0) NavRow(
                    stringResource(Res.string.you_row_deleted_sleep), org.openstrap.ui.dashboard.SleepCopy.deletedCount(deletedSleep),
                    onClick = onDeletedSleep, below = true,
                    icon = AppIcons.Trash, selected = selected == PageRowKeys.DELETED_SLEEP,
                )
            }
        }
        item {
            PageGroup(heading = stringResource(Res.string.you_section_app)) {
                NavRow(
                    stringResource(Res.string.you_row_appearance),
                    stringResource(if (plainNumbers) Res.string.you_row_plain_numbers else Res.string.you_appearance_dot_numbers),
                    onClick = onAppearance, below = true, divider = false,
                    icon = AppIcons.SlidersHorizontal, selected = selected == PageRowKeys.APPEARANCE,
                )
                NavRow(
                    stringResource(Res.string.app_shortcuts_title),
                    stringResource(Res.string.app_shortcuts_count, appShortcutCount, AppShortcuts.MAX), onClick = onAppShortcuts,
                    below = true, icon = AppIcons.Lightning, selected = selected == PageRowKeys.APP_SHORTCUTS,
                )
                if (updates != null) NavRow(
                    stringResource(Res.string.you_row_updates), updates, onClick = onUpdates, below = true,
                    icon = AppIcons.ArrowCircleUp, selected = selected == PageRowKeys.UPDATES, dot = updateWaiting,
                )
                NavRow(
                    stringResource(Res.string.you_row_diagnostics),
                    pluralStringResource(Res.plurals.you_diagnostics_line, logLines, logLines),
                    onClick = onDiagnostics, below = true, icon = AppIcons.Bug, selected = selected == PageRowKeys.DIAGNOSTICS,
                )
                if (onSampleData != null) NavRow(
                    stringResource(Res.string.you_row_sample_data), stringResource(Res.string.you_row_sample_data_note), onClick =
                        onSampleData,
                    below = true,
                    icon = AppIcons.Flask,
                )
            }
        }
        item {
            PageGroup(heading = stringResource(Res.string.you_section_about)) {
                NavRow(stringResource(Res.string.you_row_version), stringResource(Res.string.you_version_value, version),
                    divider = false)
            }
        }
    }
}
