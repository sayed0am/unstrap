package org.openstrap.app.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import org.openstrap.app.device.StrapController
import org.openstrap.app.device.WorkoutSession
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.settings.heartZones

/**
 * The workout at a glance, for the Today hero and the floating bar (workouts spec 2.10). Here and not in :ui, as what
 * it gives is already in the app's words.
 */
class LiveGlanceViewModel(workout: WorkoutSession, strap: StrapController, settings: SettingsStore) : ViewModel() {
    val glance: StateFlow<LiveGlance?> = liveGlance(workout, strap.liveHeartRate, strap.connection, settings.heartZones)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    private companion object {
        const val STOP_MS = 5_000L
    }
}
