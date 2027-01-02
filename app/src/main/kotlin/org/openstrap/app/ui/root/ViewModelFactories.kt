package org.openstrap.app.ui.root

import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import org.openstrap.app.AppContainer
import org.openstrap.app.data.SampleData
import org.openstrap.app.data.Today
import org.openstrap.app.device.HelioAlarms
import org.openstrap.app.device.HelioFirmware
import org.openstrap.app.device.HelioHealthSettings
import org.openstrap.app.device.HelioLink
import org.openstrap.app.device.PhoneInstalledApps
import org.openstrap.app.device.StrapController
import org.openstrap.app.device.StrapManager
import org.openstrap.core.workout.WorkoutState
import org.openstrap.app.export.AutoBackup
import org.openstrap.app.export.PhoneBackups
import org.openstrap.app.firmware.FirmwareCloud
import org.openstrap.app.health.HealthConnectStore
import org.openstrap.app.ui.alarms.InstalledAppIcons
import org.openstrap.app.ui.workout.LiveGlanceViewModel
import org.openstrap.core.scores.WorkoutAnalysis
import org.openstrap.ui.alarms.AlarmsViewModel
import org.openstrap.ui.alarms.AppBuzzViewModel
import org.openstrap.ui.alarms.BedtimeBuzzViewModel
import org.openstrap.ui.alarms.PhoneAlertsViewModel
import org.openstrap.ui.dashboard.DayViewModel
import org.openstrap.ui.device.DeviceViewModel
import org.openstrap.ui.firmware.FirmwareViewModel
import org.openstrap.ui.root.AppRootViewModel
import org.openstrap.ui.workout.WorkoutsViewModel

/**
 * How each of the app's view models is made from the container, in one place, so the app root and the pages that
 * share a view model with it can't build it two ways.
 */
internal object ViewModelFactories {
    /** The day shown, which moves on to the new day as soon as the phone's date, time or time zone changes. */
    fun day(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            DayViewModel(
                c.days, c.settings.profile, c.autoHealthConnect::sleepEdited, dateChanges = Today.changes(c.app),
                saved = createSavedStateHandle(),
            )
        }
    }

    fun workouts(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { WorkoutsViewModel(c.workouts, dateChanges = Today.changes(c.app)) }
    }

    /** [workouts] is the workouts view model's list: both live as long as the activity, so the list is worked out once. */
    fun root(c: AppContainer, workouts: StateFlow<List<WorkoutAnalysis>>): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            AppRootViewModel(
                c.settings, c.health, c.database.healthDao(), HelioLink(c.strap),
                recording = c.workout.state.map { (it as? WorkoutState.Recording)?.workout?.start },
                c.rewards, c.updater.waiting, c.weightLog, workouts,
                log = { what, e -> Log.w("unstrap", what, e) },
            )
        }
    }

    fun liveGlance(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { LiveGlanceViewModel(c.workout, c.strap, c.settings) }
    }

    fun device(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            DeviceViewModel(
                c.settings, HelioLink(c.strap), c.companion, c.scanner::scan,
                PhoneBackups(
                    c.app.contentResolver, c.backups, AutoBackup(c.app, c.settings, c.workout.restored, c.workout.state, c.backups),
                ),
                HealthConnectStore(c.healthConnect, c.autoHealthConnect, c.healthConnectWeight),
                { SampleData.load(c.database.healthDao()) }, log = { warn(c.strap, it) },
            )
        }
    }

    fun firmware(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            val log = { line: String -> warn(c.strap, line) }
            val firmware = HelioFirmware(c.strap, FirmwareCloud(c.app.cacheDir), c.settings, log) {
                c.app.contentResolver.openInputStream(it)
            }
            FirmwareViewModel(HelioLink(c.strap), firmware, c.settings, log)
        }
    }

    fun phoneAlerts(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { PhoneAlertsViewModel(c.settings, c.phoneAlerts) }
    }

    fun appBuzz(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { AppBuzzViewModel(c.settings, c.phoneAlerts, PhoneInstalledApps(c.app)) }
    }

    fun appIcons(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { InstalledAppIcons(PhoneInstalledApps(c.app)) }
    }

    fun bedtimeBuzz(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { BedtimeBuzzViewModel(c.settings, c.bedtimeBuzz.plan, c.phoneAlerts::preview) }
    }

    fun alarms(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { AlarmsViewModel(HelioAlarms(c.strap), HelioHealthSettings(c.strap), log = { (c.strap as? StrapManager)?.log(it) }) }
    }
}

/** A failure, for the phone's log and Diagnostics. */
private fun warn(strap: StrapController, line: String) {
    Log.w("unstrap", line)
    (strap as? StrapManager)?.log(line)
}
