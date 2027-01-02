package org.openstrap.app.device

import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.openstrap.core.catching
import org.openstrap.core.db.DeletedWorkout
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.Workout
import org.openstrap.core.scores.WorkoutMatch
import org.openstrap.core.scores.Workouts
import org.openstrap.core.strap.HistoryKeeper
import org.openstrap.core.strap.StrapRecord
import org.openstrap.protocol.history.WorkoutDetail
import org.openstrap.protocol.history.WorkoutSummary

/** Keeps a strap's history in the app's database, and its places in the settings. */
internal class RoomHistoryKeeper(
    private val dao: HealthDao,
    private val cursors: SyncCursors,
    private val store: HistoryStore,
    private val log: (String) -> Unit,
    private val onAutoDetected: (Workout) -> Unit,
) : HistoryKeeper {
    override suspend fun store(records: List<StrapRecord>, partialMinute: Long?) {
        val summary = records.firstNotNullOfOrNull { it as? WorkoutSummary }
        if (summary != null) storeWorkout(summary, records.firstNotNullOfOrNull { it as? WorkoutDetail })
        else dao.inTransaction { store.store(records, partialMinute) }
    }

    override suspend fun place(key: String): Long? = cursors.get(key)

    override suspend fun setPlace(key: String, time: Long) = cursors.set(key, time)

    override suspend fun firstMinuteAfter(time: Long): Long? = dao.firstActivityAfter(time)

    /**
     * Whether the strap workout [row] is the strap's copy ([WorkoutMatch.sameWorkout]) of a time marked as no workout: a
     * phone workout discarded or ended under a minute, a strap workout deleted, or a suggestion turned down.
     */
    private suspend fun discardedPhoneWorkout(row: Workout): Boolean =
        dao.dismissedWorkoutsAll().any { WorkoutMatch.sameWorkout(row.start..row.end, it.start..it.end) }

    /** A strap workout, its summary and detail together: left out when it was deleted or discarded here. */
    private suspend fun storeWorkout(summary: WorkoutSummary, detail: WorkoutDetail?) {
        val now = System.currentTimeMillis() / 1000
        val deleted = dao.deletedWorkoutsAll().any { it.start == summary.trackId }
        val discarded = !deleted && discardedPhoneWorkout(workoutRow(summary))
        if (deleted) {
            log("history workout ${Instant.fromEpochSeconds(summary.trackId)}: deleted in OpenStrap, skipped")
        } else if (discarded) {
            // The strap's copy of a phone workout discarded before it synced: deleted like one deleted here.
            log("history workout ${Instant.fromEpochSeconds(summary.trackId)}: over a discarded workout, skipped")
            dao.insertDeletedWorkouts(listOf(DeletedWorkout(summary.trackId, null, now)))
        } else if (summary.timestamp in MIN_VALID_EPOCH..now + FUTURE_SLACK) {
            log(
                "history workout ${Instant.fromEpochSeconds(summary.trackId)}: type ${summary.sportType}, " +
                    "subtype ${summary.subtype}, ${detail?.heartRate?.size ?: 0} HR samples",
            )
            val storedBefore = dao.workout(summary.trackId).first() != null
            dao.inTransaction { store.store(listOfNotNull(summary, detail)) }
            val row = workoutRow(summary)
            // One you started on the phone over the same time is the same workout: nothing new to tell.
            val yours = WorkoutMatch.phoneTwin(row, dao.appWorkoutsOnce(row.start, row.end), now) != null
            if (!yours && Workouts.notifyAutoDetected(row, storedBefore, now)) {
                catching { onAutoDetected(row) }.onFailure { log("auto-detect notification: $it") }
            }
        } else {
            log("history workout with impossible time ${summary.timestamp} dropped")
        }
    }

    private companion object {
        const val MIN_VALID_EPOCH = HistorySync.MIN_VALID_EPOCH
        const val FUTURE_SLACK = 120L
    }
}
