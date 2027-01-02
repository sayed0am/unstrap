package org.openstrap.app.device

import org.openstrap.app.i18n.PhoneStrings
import org.openstrap.core.scores.phoneZone
import kotlinx.coroutines.flow.MutableStateFlow
import org.openstrap.app.R
import org.openstrap.core.catching
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.Workout
import org.openstrap.core.scores.SleepSource
import org.openstrap.core.scores.WorkoutEffectEngine
import org.openstrap.core.strap.HistoryKind
import org.openstrap.core.strap.HistoryResult
import org.openstrap.core.strap.HistoryStep
import org.openstrap.core.strap.LinkException
import org.openstrap.core.strap.Strap
import org.openstrap.core.strap.SyncState

/**
 * Pulls a strap's history into Room: the strap fetches and names its places, [RoomHistoryKeeper] stores. Around it, what
 * the app does to its own data at every sync.
 */
class HistorySync internal constructor(
    private val strap: Strap,
    private val dao: HealthDao,
    cursors: SyncCursors,
    private val state: MutableStateFlow<SyncState>,
    private val log: (String) -> Unit,
    /** Called for a newly synced workout the strap auto-detected, to notify about it (codemap 05 §8). */
    onAutoDetected: (Workout) -> Unit = {},
) {
    private val store = HistoryStore(dao, phoneZone(), log)
    private val keeper = RoomHistoryKeeper(dao, cursors, store, log, onAutoDetected)

    /** Syncs everything, or only the strap's own codes in [only] (an on-demand sync after a data-available push). */
    suspend fun run(only: Set<Int>? = null) {
        state.value = SyncState.Running(PhoneStrings.app.get(R.string.system_sync_preparing))
        // catching gives back a CancellationException only once the sync is cancelled: a timeout is one too, and fails it.
        try {
            catching { sync(only) }.onFailure { e ->
                log("history failed: $e")
                // A wrapped system error's message is just its class name (android.os.DeadObjectException), not for
                // the card. Whatever a call on a dropped link threw (a missing characteristic, a closed op), the cause
                // is the link.
                val reason = if (!strap.connected.value) PhoneStrings.app.get(R.string.system_sync_link_dropped)
                else e.message?.takeUnless { e.cause != null && it == e.cause.toString() }
                state.value = SyncState.Failed(reason ?: PhoneStrings.app.get(R.string.system_sync_failed))
            }
        } finally {
            // A cancelled sync, or anything else that got past the catches, must not stay Running: auto sync skips
            // while it is, and the notification would show progress for good.
            if (state.value is SyncState.Running) state.value = SyncState.Failed(PhoneStrings.app.get(R.string.system_sync_stopped))
        }
    }

    /** The sync itself, for [run], which turns what it throws into a Failed state. */
    private suspend fun sync(only: Set<Int>?) {
        val history = strap.history ?: throw LinkException("This strap keeps no history")
        // Inside [run]'s catch: a database error here ends the sync as Failed instead of escaping the app's scope.
        repairEarlierSyncs()
        val result = history.sync(keeper, only) { state.value = running(it) }
        // A session the strap ran alongside a phone workout has just come in: its figures replace the model's.
        catching {
            WorkoutEffectEngine(dao).takeStrapEffects(System.currentTimeMillis() / 1000 - WORKOUT_LOOKBACK, WorkoutSession.LOCK)
        }
            .onFailure { log("strap effect: $it") }
        // Sleep deleted over a week ago goes for good, and a copy the strap just sent again with it.
        catching { SleepSource(dao).purgeExpired(System.currentTimeMillis() / 1000) }
            .onSuccess { if (it > 0) log("history: removed $it sleep sessions deleted over a week ago") }
            .onFailure { log("deleted sleep: $it") }
        state.value = when (result) {
            HistoryResult.Complete -> SyncState.Done(System.currentTimeMillis() / 1000)
            is HistoryResult.Partial -> SyncState.Failed(PhoneStrings.app.get(R.string.system_sync_failed))
            HistoryResult.FastCharging -> SyncState.Failed(PhoneStrings.app.get(R.string.system_sync_fast_charge))
        }
    }

    private fun running(step: HistoryStep) = SyncState.Running(
        PhoneStrings.app.format(R.string.system_sync_step, syncKindName(step.kind), step.number, step.of),
        (step.number - 1).toFloat() / step.of,
    )

    /**
     * Undo damage from earlier builds: 0xFF padding stored as 255-step minutes, minutes dated before any strap clock
     * was set, and sport effects left with no workout to own them. Cursors are left alone: Zepp corrects them as
     * they are read (`ZeppCursors.onRead`).
     *
     * Activity dated after now is kept. The stale slots dated weeks ahead that builds before 16 Oct stored are gone,
     * and the sync keeps new ones out, so a minute after now means the phone's clock went back, and deleting it
     * lost that day's activity.
     */
    private suspend fun repairEarlierSyncs() {
        val now = System.currentTimeMillis() / 1000
        val padding = dao.deletePaddingActivity()
        val outside = dao.deleteActivityOutside(MIN_VALID_EPOCH, Long.MAX_VALUE)
        if (padding + outside > 0) log("history: removed $padding padding and $outside misdated activity rows")
        // Earlier builds stored the whole mode byte; the mode is its low nibble.
        val modes = dao.fixActivityModeNibble()
        if (modes > 0) log("history: fixed the mode of $modes activity rows")
        val gaps = dao.closeSleepStageGaps()
        if (gaps > 0) log("history: closed $gaps one-minute gaps after sleep stages")
        dao.deleteNapStagesInsideMainSleep()
        val naps = dao.deleteNapsInsideMainSleep()
        if (naps > 0) log("history: removed $naps naps inside a main sleep")
        removeUnownedEffects(now)
    }

    /** Effects stored before a sync left them out ([HistoryStore.unownedEffects]) go, remembered as a sync would. */
    private suspend fun removeUnownedEffects(now: Long) {
        val leftover = store.unownedEffects(dao.sportEffectsOnce(MIN_VALID_EPOCH, Long.MAX_VALUE).map { it.end }, now)
        if (leftover.isEmpty()) return
        dao.inTransaction {
            leftover.forEach { dao.deleteSportEffect(it) }
            dao.insertDeletedWorkouts(leftover.map { effectMarker(it, now) })
        }
        log("history: removed ${leftover.size} sport effects over no workout")
    }

    internal companion object {
        /** How far back a strap session's effects may replace a phone workout's model figures. */
        private const val WORKOUT_LOOKBACK = 30L * 24 * 3600

        /** 2024-01-01: anything older comes from a strap whose clock was never set. */
        const val MIN_VALID_EPOCH = 1_704_067_200L
    }
}

/** The kind of data a sync step fetches, as "Syncing heart rate (3/12)" names it. */
@Suppress("CyclomaticComplexMethod")
internal fun syncKindName(kind: HistoryKind, strings: PhoneStrings = PhoneStrings.app): String = strings.get(
    when (kind) {
        HistoryKind.ACTIVITY -> R.string.system_sync_kind_activity
        HistoryKind.SLEEP -> R.string.system_sync_kind_sleep
        HistoryKind.HRV -> R.string.system_sync_kind_hrv
        HistoryKind.RESTING_HEART_RATE -> R.string.system_sync_kind_resting_hr
        HistoryKind.HEART_RATE -> R.string.system_sync_kind_heart_rate
        HistoryKind.PEAK_HEART_RATE -> R.string.system_sync_kind_peak_hr
        HistoryKind.RECOVERY_HEART_RATE -> R.string.system_sync_kind_recovery_hr
        HistoryKind.BLOOD_OXYGEN -> R.string.system_sync_kind_blood_oxygen
        HistoryKind.SLEEP_BREATHING -> R.string.system_sync_kind_sleep_breathing
        HistoryKind.BREATHING_RATE -> R.string.system_sync_kind_breathing_rate
        HistoryKind.STRESS -> R.string.system_sync_kind_stress
        HistoryKind.HEART_POINTS -> R.string.system_sync_kind_heart_points
        HistoryKind.SKIN_TEMPERATURE -> R.string.system_sync_kind_skin_temperature
        HistoryKind.STRAP_STATISTICS -> R.string.system_sync_kind_strap_stats
        HistoryKind.WORKOUTS -> R.string.system_sync_kind_workouts
        HistoryKind.OTHER -> R.string.system_sync_kind_other
    },
)
