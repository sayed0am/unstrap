package org.openstrap.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openstrap.core.settings.BedtimeBuzzSettings
import org.openstrap.core.settings.BuzzPattern
import org.openstrap.core.settings.SettingsStore
import org.openstrap.core.today.BedtimePlan
import org.openstrap.core.today.PhoneClock

/** The Bedtime buzz page (issue #87): its settings, and the plan the phone makes of them. */
class BedtimeBuzzViewModel(
    private val settings: SettingsStore,
    val plan: StateFlow<BedtimePlan?>,
    /** Plays a pattern once on the strap. */
    private val play: suspend (BuzzPattern) -> Unit,
    clock: PhoneClock = PhoneClock(),
) : ViewModel() {
    /** The settings as stored, null until they are read, so the switch doesn't flip as the page opens. */
    val chosen: StateFlow<BedtimeBuzzSettings?> = settings.bedtimeBuzz.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The next buzz as the page says it, worked out again at midnight and each time the page comes back. */
    val next: StateFlow<ShownBuzz?> = combine(plan, clock.dates()) { p, _ ->
        p?.next?.let { ShownBuzz.of(it, clock.now(), clock.zone()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val _playError = MutableStateFlow<BuzzFailed?>(null)
    /** Why the picked buzz didn't play on the strap, or null. */
    val playError = _playError.asStateFlow()

    fun setOn(on: Boolean) = change { it.copy(on = on) }

    /** Keeps [time] as the bedtime, null for the usual one, and turns the buzz on: the page asks for one before it can be. */
    fun setTime(time: Int?) = change { it.copy(on = true, time = time) }

    fun setBefore(minutes: Int) = change { it.copy(before = minutes) }

    /** Keeps [pattern] and plays it once, as Buzz pattern does. */
    fun setPattern(pattern: BuzzPattern) = viewModelScope.launch {
        settings.updateBedtimeBuzz { it.copy(pattern = pattern) }
        _playError.value = buzzFailure { play(pattern) }
    }

    /** The page closed: a buzz that failed isn't said again next time. */
    fun clearPlayError() {
        _playError.value = null
    }

    private fun change(change: (BedtimeBuzzSettings) -> BedtimeBuzzSettings) =
        viewModelScope.launch { settings.updateBedtimeBuzz(change) }
}
