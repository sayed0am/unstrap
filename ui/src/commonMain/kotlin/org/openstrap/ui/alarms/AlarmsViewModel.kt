package org.openstrap.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openstrap.core.catching
import org.openstrap.core.strap.HealthChange
import org.openstrap.core.strap.HealthSettings
import org.openstrap.core.strap.MoveReminder
import org.openstrap.core.strap.StrapAlarm
import org.openstrap.core.strap.StrapAlarms
import org.openstrap.core.strap.StrapHealthSettings
import org.openstrap.core.strap.StrapRefusal

/** Why something asked of the strap didn't work. The screen has the words. */
sealed interface StrapProblem {
    /** The strap's own [reason], null when it gave none. */
    data class Refused(val reason: String?) : StrapProblem

    /** The strap's settings haven't been read yet. */
    data object NotLoaded : StrapProblem

    /** A setting on the Strap page that the strap didn't take. */
    data object SettingNotTaken : StrapProblem
}

/** What the screen knows about the strap's alarms: not yet read, never read (the first read failed), or read. */
sealed interface AlarmsRead {
    data object Loading : AlarmsRead
    data class Failed(val problem: StrapProblem) : AlarmsRead
    data object Loaded : AlarmsRead
}

data class AlarmsUiState(
    /**
     * Loading until the first read ends. Failed means no read has ever worked, so [most] and [alarms] are unknown and the
     * screen must not show them as "no alarms". Once Loaded it stays Loaded: a later failed read only sets [alarmsError].
     */
    val read: AlarmsRead = AlarmsRead.Loading,
    /** A write is in flight; controls are disabled meanwhile. */
    val busy: Boolean = false,
    /** Why a write failed. */
    val error: StrapProblem? = null,
    /** Why the alarms read failed, if it did; shown on the Alarms page only. */
    val alarmsError: StrapProblem? = null,
    /** Why the health settings read failed, if it did; shown on the Health page only. */
    val healthError: StrapProblem? = null,
    /** The most alarms the strap can hold, null until they are read. */
    val most: Int? = null,
    val alarms: List<StrapAlarm> = emptyList(),
    val health: HealthSettings? = null,
) {
    val loading: Boolean get() = read is AlarmsRead.Loading

    val canAdd: Boolean get() = most != null && alarms.size < most

    /** The strap only raises HR alerts while it measures often enough; Zepp allows continuous or every minute. */
    val alertsAvailable: Boolean get() = health?.heartRateEvery?.value.let { it == HealthSettings.CONTINUOUS || it == 1 }

    /**
     * The low blood oxygen alert works only with auto blood oxygen on, as Zepp gates its row (`zas`). A strap that
     * doesn't report the switch keeps the alert open.
     */
    val oxygenAlertAvailable: Boolean get() = health?.autoBloodOxygen != false
}

/** Reads alarms and health settings from the strap and writes changes back, re-reading after each write. */
// One function per thing the pages change, plus the read and the write queue.
@Suppress("TooManyFunctions")
class AlarmsViewModel(
    private val strapAlarms: StrapAlarms,
    private val strapHealth: StrapHealthSettings,
    /** Keeps what went wrong for Diagnostics, as the screen only says it in plain words. */
    private val log: (String) -> Unit = {},
) : ViewModel() {
    private val _state = MutableStateFlow(AlarmsUiState())
    val state = _state.asStateFlow()

    init {
        refresh()
        // A one-time alarm switches itself off after ringing; show what the strap now holds.
        viewModelScope.launch { strapAlarms.changes.collect { refresh() } }
        // A setting changed on the strap: shown as a fresh read would.
        viewModelScope.launch { strapHealth.changes.collect { health -> _state.update { it.copy(health = health) } } }
    }

    /** A refresh asked for while a write or read was running; it runs when that one ends, so it isn't lost. */
    private var refreshPending = false

    fun refresh() {
        // A retry after a failed first read goes back to "reading"; a refresh of a shown list keeps showing it.
        _state.update { if (it.read is AlarmsRead.Failed) it.copy(read = AlarmsRead.Loading) else it }
        run { null }
    }

    fun setEnabled(alarm: StrapAlarm, enabled: Boolean) = write { strapAlarms.save(alarm.copy(enabled = enabled), isNew = false) }

    /** Completes with true when the strap took the change, false when it failed or was busy (the screen keeps the sheet then). */
    fun save(alarm: StrapAlarm, isNew: Boolean): Deferred<Boolean> = write { strapAlarms.save(alarm, isNew) }

    fun delete(alarm: StrapAlarm): Deferred<Boolean> = write { strapAlarms.delete(alarm) }

    fun deleteAll() = write { strapAlarms.deleteAll() }

    /** The lowest slot the strap isn't using, as Zepp picks it. */
    fun freeSlot(): Int? {
        val s = _state.value
        val used = s.alarms.map { it.slot }.toSet()
        return (0 until (s.most ?: return null)).firstOrNull { it !in used }
    }

    /** A change from the Health alerts page. */
    fun change(change: HealthChange) = runWhenIdle {
        if (_state.value.health == null) StrapProblem.NotLoaded else attempt { strapHealth.change(change) }
    }

    fun setShareHeartRate(on: Boolean) = changeFromStrapPage { HealthChange.ShareHeartRate(on) }

    /** Writes the whole reminder with [change] applied to what the strap holds. */
    fun updateMoveReminder(change: (MoveReminder) -> MoveReminder) = changeFromStrapPage { health ->
        health.moveReminder?.let { HealthChange.Move(change(it)) }
    }

    /** A health write from the Strap page's rows: refused or unanswered, it says the one thing those rows say. */
    private fun changeFromStrapPage(build: (HealthSettings) -> HealthChange?) = runWhenIdle {
        val health = _state.value.health ?: return@runWhenIdle StrapProblem.NotLoaded
        val change = build(health) ?: return@runWhenIdle null
        attempt { strapHealth.change(change) }?.let {
            log("strap setting not taken: ${it.reason}")
            StrapProblem.SettingNotTaken
        }
    }

    /** Runs [ask], and gives the strap's reason when it says no. */
    private suspend fun attempt(ask: suspend () -> Unit): StrapProblem.Refused? = try {
        ask()
        null
    } catch (e: StrapRefusal) {
        StrapProblem.Refused(e.message)
    }

    private fun write(ask: suspend () -> Unit): Deferred<Boolean> = run { attempt(ask) }

    /**
     * [run] once nothing else is running. A health setting's sheet closes on Save, so a write that comes while the page is
     * read again waits its turn: it is worked out from what the strap holds by then.
     */
    private fun runWhenIdle(action: suspend () -> StrapProblem?): Deferred<Boolean> =
        if (!_state.value.busy) run(action)
        else viewModelScope.async {
            while (_state.value.busy) _state.first { !it.busy }
            run(action).await()
        }

    /**
     * Runs [action] against the strap, then re-reads everything so the screen shows what the strap holds. Completes with
     * whether [action] worked. While another run is going, a refresh (an [action] that does nothing) is queued to run
     * after it, and a write is refused (false) so the caller doesn't close its sheet as if it had been saved.
     */
    private fun run(action: suspend () -> StrapProblem?): Deferred<Boolean> {
        if (_state.value.busy) {
            // Only a plain refresh can wait: a write the user asked for is shown as not done, and the controls are disabled anyway.
            refreshPending = true
            return CompletableDeferred(false)
        }
        _state.update { it.copy(busy = true, error = null) }
        return viewModelScope.async {
            val error = action()
            readAll(error)
            val again = refreshPending
            refreshPending = false
            if (again) {
                _state.update { it.copy(busy = true) }
                // The write's reason stays up: the queued read isn't what the user is waiting to hear about.
                readAll(error)
            }
            error == null
        }
    }

    /**
     * Re-reads alarms and health from the strap, each on its own so one failing doesn't hide the other. [error] is why the
     * write failed, if it did; a read failure is kept apart from it ([AlarmsUiState.alarmsError], [AlarmsUiState.healthError]).
     */
    private suspend fun readAll(error: StrapProblem?) {
        val alarmsRead = catching { strapAlarms.read() }
            .onFailure { log("alarms: read from the strap failed: $it") }
        val healthRead = catching { strapHealth.read() }
            .onFailure { log("alarms: health settings read from the strap failed: $it") }
        _state.update { s ->
            val withAlarms = alarmsRead.fold(
                { (most, alarms) ->
                    val sorted = alarms.sortedWith(compareBy({ it.hour }, { it.minute }))
                    s.copy(read = AlarmsRead.Loaded, most = most, alarms = sorted, alarmsError = null)
                },
                { e ->
                    val failed = e.problem()
                    // Without an earlier good read there is nothing to show; with one, keep showing it beside the error.
                    s.copy(read = if (s.read is AlarmsRead.Loaded) s.read else AlarmsRead.Failed(failed), alarmsError = failed)
                },
            )
            // A failed re-read keeps the last good settings.
            healthRead.fold(
                { health -> withAlarms.copy(health = health, healthError = null) },
                { e -> withAlarms.copy(healthError = e.problem()) },
            ).copy(busy = false, error = error)
        }
    }

    /** Only a refusal's text is written for the screen: any other failure has no reason to show. */
    private fun Throwable.problem() = StrapProblem.Refused((this as? StrapRefusal)?.message)
}
