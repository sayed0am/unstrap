package org.openstrap.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openstrap.core.catching
import org.openstrap.core.phone.BuzzAlerts
import org.openstrap.core.phone.PhoneApps
import org.openstrap.core.settings.AppBuzz
import org.openstrap.core.settings.AppBuzzes
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.SettingsStore

/** Apps that buzz: the apps the person added, how each one buzzes, and whether only those do (issue #77). */
class AppBuzzViewModel(
    private val settings: SettingsStore,
    private val alerts: BuzzAlerts,
    private val installed: PhoneApps,
) : ViewModel() {
    /** The apps as stored, null until they are read, so the page doesn't show itself empty first. */
    val apps: StateFlow<AppBuzzes?> = settings.appBuzzes.state(null)
    val pattern: StateFlow<BuzzPattern> = settings.notificationPattern.state(BuzzPattern.TWO_SHORT)
    val connected: StateFlow<Boolean> = alerts.connected.state(false)

    private val _names = MutableStateFlow<Map<String, String>?>(null)
    /** The phone's apps by package name, null until they are read. */
    val names = _names.asStateFlow()

    private val _tryError = MutableStateFlow<BuzzFailed?>(null)
    /** Why the last Try it didn't play on the strap, or null. */
    val tryError = _tryError.asStateFlow()

    private var reading: Job? = null

    init {
        readNames()
    }

    /** Reads the phone's apps, again each time the page is back in front: one may have been installed since. */
    fun readNames() {
        if (reading?.isActive == true) return
        reading = viewModelScope.launch { _names.value = catching { installed.names() }.getOrNull() ?: _names.value.orEmpty() }
    }

    fun setOnly(only: Boolean) = viewModelScope.launch { settings.updateAppBuzzes { it.copy(only = only) } }
    fun add(app: String) = viewModelScope.launch { settings.updateAppBuzzes { it.add(app) } }
    fun set(app: String, choice: AppBuzz) = viewModelScope.launch { settings.updateAppBuzzes { it.set(app, choice) } }
    fun remove(app: String) = viewModelScope.launch { settings.updateAppBuzzes { it.remove(app) } }

    /** Plays [choice] once on the strap, without keeping it. */
    fun tryOut(choice: AppBuzz) = viewModelScope.launch {
        val play = choice.pattern(pattern.value) ?: return@launch
        _tryError.value = buzzFailure { alerts.preview(play) }
    }

    /** The sheet closed: a failed Try it isn't said again on the next app's. */
    fun clearTryError() {
        _tryError.value = null
    }

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)
}
