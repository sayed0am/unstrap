package org.openstrap.app.device

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.app.data.DayKey
import org.openstrap.core.db.ActivityExtendedMinute
import org.openstrap.core.db.ActivityMinute
import org.openstrap.core.db.BreathRate
import org.openstrap.core.db.DailyMaxHr
import org.openstrap.core.db.DeletedWorkout
import org.openstrap.core.db.DismissedWorkout
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.HeartRateSample
import org.openstrap.core.db.HrvSample
import org.openstrap.core.db.HrvSdnnSample
import org.openstrap.core.db.OsaEventRow
import org.openstrap.core.db.OsaResultRow
import org.openstrap.core.db.PaiSample
import org.openstrap.core.db.RawRecord
import org.openstrap.core.db.RecoveryHeartRateRow
import org.openstrap.core.db.RestingHeartRate
import org.openstrap.core.db.SkinTemperature
import org.openstrap.core.db.SleepSession
import org.openstrap.core.db.SleepSpo2Sample
import org.openstrap.core.db.SleepStage
import org.openstrap.core.db.Spo2Sample
import org.openstrap.core.db.SportEffectRow
import org.openstrap.core.db.StrapReadinessRow
import org.openstrap.core.db.Workout
import org.openstrap.core.db.WorkoutHeartRate
import org.openstrap.core.scores.Recovery
import org.openstrap.core.scores.WorkoutMatch
import org.openstrap.core.strap.BloodOxygenRecord
import org.openstrap.core.strap.BreathingRateRecord
import org.openstrap.core.strap.HeartRateRecord
import org.openstrap.core.strap.HrvMeasure
import org.openstrap.core.strap.HrvRecord
import org.openstrap.core.strap.MinuteRecord
import org.openstrap.core.strap.RestingHeartRateRecord
import org.openstrap.core.strap.SkinTemperatureRecord
import org.openstrap.core.strap.Sleep
import org.openstrap.core.strap.SleepDayRecord
import org.openstrap.core.strap.SleepStageKind
import org.openstrap.core.strap.StrapRecord
import org.openstrap.protocol.history.DailyMaxHeartRate
import org.openstrap.protocol.history.HeartRateSentinel
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.history.OsaResult
import org.openstrap.protocol.history.PaiRecord
import org.openstrap.protocol.history.RawHistoryRecord
import org.openstrap.protocol.history.RecoveryHeartRate
import org.openstrap.protocol.history.RestHrRealtime
import org.openstrap.protocol.history.SleepRespiratoryEvent
import org.openstrap.protocol.history.SleepSpO2Sample
import org.openstrap.protocol.history.SpO2OsaEvent
import org.openstrap.protocol.history.SportEffect
import org.openstrap.protocol.history.TodayActivityExtended
import org.openstrap.protocol.history.WorkoutDetail
import org.openstrap.protocol.history.WorkoutSummary
import org.openstrap.protocol.services.StrapReadiness
import org.openstrap.core.db.StressSample as DbStress
import org.openstrap.protocol.history.StressSample as StrapStress

/**
 * Turns the records a strap handed over into rows and writes them. It holds no sync state: the caller runs
 * [store] inside the transaction it wants.
 */
internal class HistoryStore(
    private val dao: HealthDao,
    private val zone: ZoneId,
    private val log: (String) -> Unit,
) {
    /** The rows one [store] call collects from its records, written together once the loop is done. */
    private class Batch {
        val activity = mutableListOf<ActivityMinute>()
        val hr = mutableListOf<HeartRateSample>()
        val perSecond = mutableMapOf<Long, MutableList<Int>>()
        val spo2 = mutableListOf<Spo2Sample>()
        val stress = mutableListOf<DbStress>()
        val hrv = mutableListOf<HrvSample>()
        val resting = mutableListOf<RestingHeartRate>()
        val restingIfMissing = mutableListOf<RestingHeartRate>()
        val skin = mutableListOf<SkinTemperature>()
        val breath = mutableListOf<BreathRate>()
        val pai = mutableListOf<PaiSample>()
        val sdnn = mutableListOf<HrvSdnnSample>()
        val workouts = mutableListOf<Workout>()
        val effects = mutableListOf<SportEffectRow>()
        val sleepSpo2 = mutableListOf<SleepSpo2Sample>()
        val osaEvents = mutableListOf<OsaEventRow>()
        val osaResults = mutableListOf<OsaResultRow>()
        val maxHr = mutableMapOf<LocalDate, Int>()
        val recoveryHr = mutableListOf<RecoveryHeartRateRow>()
        val extended = mutableListOf<ActivityExtendedMinute>()
        val raw = mutableListOf<RawRecord>()
        val readiness = mutableListOf<StrapReadinessRow>()
    }

    /**
     * The ends of the sport effects in [ends] that no workout owns. The strap sends an effect for a phone workout ended
     * under a minute, or one discarded, but no workout record, and the phone has already deleted that workout and
     * remembered its time ([DismissedWorkout]). Kept, the effect waits for a later strap workout with none of its own
     * to adopt it, which takes its end and recovery time. So an effect that ends inside a dismissed time, or up to
     * [EFFECT_GRACE] after it, goes, unless a strap workout or a phone workout runs to it.
     */
    internal suspend fun unownedEffects(ends: List<Long>, now: Long): Set<Long> {
        if (ends.isEmpty()) return emptySet()
        val dismissed = dao.dismissedWorkoutsAll()
        return ends.filter { inDismissedTime(it, dismissed) }.filterTo(HashSet()) { !ownedEffect(it, workoutsBefore(it, now)) }
    }

    /** The times of the strap and phone workouts that could own an effect ending at [end], each to its real end. */
    private suspend fun workoutsBefore(end: Long, now: Long): List<LongRange> {
        val from = end - WorkoutMatch.EFFECT_WINDOW_S
        val strap = dao.workoutsOnce(from, end).map { w ->
            w.start..WorkoutMatch.endOf(w, dao.workoutHeartRateOnce(w.start).lastOrNull()?.timestamp, null)
        }
        return strap + dao.appWorkoutsOnce(from, end).map { WorkoutMatch.phoneRange(it, now) }
    }

    internal suspend fun store(received: List<StrapRecord>, partMinute: Long? = null) {
        val deleted = if (received.any { it is WorkoutSummary || it is WorkoutDetail || it is SportEffect || it is RecoveryHeartRate }) {
            dao.deletedWorkoutsAll()
        } else emptyList()
        val kept = withoutDeletedWorkouts(received, deleted)
        if (kept.size < received.size) log("history: skipped ${received.size - kept.size} records of workouts deleted in OpenStrap")
        val now = System.currentTimeMillis() / 1000
        val unowned = unownedEffects(kept.filterIsInstance<SportEffect>().map { it.timestamp }, now)
        if (unowned.isNotEmpty()) {
            log("history: skipped ${unowned.size} sport effects over no workout")
            dao.insertDeletedWorkouts(unowned.map { effectMarker(it, now) })
        }
        val records = if (unowned.isEmpty()) kept else kept.filter { it !is SportEffect || it.timestamp !in unowned }
        val b = Batch()
        for (r in records) when (r) {
            is MinuteRecord -> b.activity += ActivityMinute(r.time, r.steps, r.movement, r.state, r.heartRate)
            is HeartRateRecord -> collectHeartRate(r, b)
            is BloodOxygenRecord -> b.spo2 += Spo2Sample(r.time, r.percent)
            is HrvRecord -> collectHrv(r, b)
            is RestingHeartRateRecord -> b.resting += RestingHeartRate(dayOf(r.time).toKotlinLocalDate(), r.bpm)
            is SleepDayRecord -> storeSleep(r)
            is SkinTemperatureRecord -> b.skin += SkinTemperature(r.time, r.celsius)
            is BreathingRateRecord -> b.breath += BreathRate(r.time, r.perMinute)
            // The Helio's own, kept under its name.
            is StrapStress -> collectStress(r, b)
            is WorkoutSummary -> b.workouts += workoutRow(r)
            is WorkoutDetail -> replaceWorkoutDetail(r)
            is SportEffect -> collectSportEffect(r, b)
            is RestHrRealtime -> collectRestHrRealtime(r, b)
            is PaiRecord -> collectPai(r, b)
            is SleepSpO2Sample -> collectSleepSpo2(r, b)
            is SpO2OsaEvent -> collectOsaEvent(r, b)
            is OsaResult -> collectOsaResult(r, b)
            is DailyMaxHeartRate -> collectDailyMaxHr(r, b)
            is RecoveryHeartRate -> collectRecoveryHr(r, b)
            is TodayActivityExtended -> collectActivityExtended(r, b)
            is StrapReadiness -> collectReadiness(r, b)
            is SleepRespiratoryEvent -> b.raw += RawRecord(HistoryDataType.SLEEP_RESPIRATORY_RATE_EVENT.code, r.timestamp, r.raw)
            is RawHistoryRecord -> b.raw += RawRecord(r.code, r.timestamp, r.raw)
            else -> Unit
        }
        write(b, partMinute)
    }

    // Per-second HR is averaged per minute to keep the database small.
    private fun collectHeartRate(r: HeartRateRecord, b: Batch) {
        if (r.spot) b.hr += HeartRateSample(r.time, r.bpm)
        else b.perSecond.getOrPut(r.time / 60 * 60) { mutableListOf() } += r.bpm
    }

    private fun collectHrv(r: HrvRecord, b: Batch) {
        when (r.measure) {
            HrvMeasure.RMSSD -> b.hrv += HrvSample(r.time, r.ms.toInt())
            HrvMeasure.SDNN -> b.sdnn += HrvSdnnSample(r.time, r.ms.toFloat())
        }
    }

    private fun collectStress(r: StrapStress, b: Batch) {
        if (!r.isLikelyGap) b.stress += DbStress(r.timestamp, r.stress)
    }

    private suspend fun replaceWorkoutDetail(r: WorkoutDetail) {
        // One sample per second; the strap re-sends a workout whole, so replace it.
        val samples = r.heartRate.associate { (ms, bpm) -> ms / 1000 to bpm }
            .map { (t, bpm) -> WorkoutHeartRate(r.timestamp, t, bpm) }
        dao.replaceWorkoutDetail(r.timestamp, samples)
    }

    private fun collectSportEffect(r: SportEffect, b: Batch) {
        b.effects += SportEffectRow(
            r.timestamp, r.recoveryTimeMinutes, r.vo2max, r.epoc, r.trainingLoadWeekly, r.trainingLoadMonthly,
            r.optimalLoadMin, r.optimalLoadMax, r.maximalHeartRate,
        )
    }

    // A realtime value (86) must not replace the strap's daily resting HR (58) for the same day.
    private fun collectRestHrRealtime(r: RestHrRealtime, b: Batch) {
        if (r.realtimeRestHr in 30..120) b.restingIfMissing += RestingHeartRate(dayOf(r.timestamp).toKotlinLocalDate(), r.realtimeRestHr)
    }

    private fun collectPai(r: PaiRecord, b: Batch) {
        b.pai += PaiSample(r.timestamp, r.dailyPai, r.totalPai, r.restHr, r.maxHr, r.nextActivityScores?.getOrNull(1))
        // The strap's resting-HR profile; used only for days without a real resting value.
        if (r.restHr in 30..120) b.restingIfMissing += RestingHeartRate(dayOf(r.timestamp).toKotlinLocalDate(), r.restHr)
    }

    // Every record as sent, extras and all, so they can be decoded later ([SleepSpo2Sample]).
    private fun collectSleepSpo2(r: SleepSpO2Sample, b: Batch) {
        b.sleepSpo2 += SleepSpo2Sample(
            r.timestamp, r.spo2, r.time, r.v2?.high, r.v2?.low, r.v2?.signalQuality, r.v2?.extend,
        )
    }

    private fun collectOsaEvent(r: SpO2OsaEvent, b: Batch) {
        b.osaEvents += OsaEventRow(
            r.timestamp, r.spo2Decrease, r.spo2?.map { it.toByte() }?.toByteArray(), r.heartRate?.map { it.toByte() }?.toByteArray(),
        )
    }

    private fun collectOsaResult(r: OsaResult, b: Batch) {
        b.osaResults += OsaResultRow(r.timestamp, r.odiValidTime, r.odiRefined, r.odiScore, r.odiDispCode, r.odNumRefined, r.version)
    }

    // The strap updates the day's value as it rises; keep the highest seen.
    private fun collectDailyMaxHr(r: DailyMaxHeartRate, b: Batch) {
        HeartRateSentinel.valid(r.maxHeartRate)?.let { bpm ->
            b.maxHr.merge(dayOf(r.timestamp), bpm, ::maxOf)
        }
    }

    private fun collectRecoveryHr(r: RecoveryHeartRate, b: Batch) {
        if (r.samples.isNotEmpty()) b.recoveryHr += RecoveryHeartRateRow(r.trackId, r.samples.map { it.toByte() }.toByteArray())
    }

    // A record of 0xFF bytes is buffer padding, not a minute (the sync drops it already).
    private fun collectActivityExtended(r: TodayActivityExtended, b: Batch) {
        if (!r.isBlank) b.extended += ActivityExtendedMinute(
            r.timestamp, r.floorCount, r.runDuration, r.fatBurnDuration, r.standDuration, r.walkDuration, r.sitDuration,
            r.steps, r.calories, r.distanceCm,
        )
    }

    // The strap's day is its local midnight, taken as its date in the phone's zone, as the strap keeps the phone's.
    private fun collectReadiness(r: StrapReadiness, b: Batch) {
        if (r.score != null) b.readiness += StrapReadinessRow(
            DayKey.fromLegacy(r.day, zone).toKotlinLocalDate(), r.updatedAt, r.score, r.hrvScore, r.restingHrScore,
            r.skinTemperatureScore, r.breathingScore, r.sleepHrv, r.sleepRestingHr, r.algorithmVersion,
        )
    }

    /**
     * [rows] without the days whose saved score is the strap's own and whose new one is from Zepp's phone code. Zepp
     * writes its score over the strap's, and the two combine the parts differently ([Recovery.softMinK]), so the
     * strap's stays (#120).
     */
    private suspend fun withoutZeppRewrites(rows: List<StrapReadinessRow>): List<StrapReadinessRow> {
        val zepp = rows.filter { it.algorithmVersion == Recovery.ZEPP_ALGORITHM_VERSION }
        if (zepp.isEmpty()) return rows
        val own = dao.strapReadinessOnce(zepp.minOf { it.day }, zepp.maxOf { it.day })
            .filter { it.score != null && it.algorithmVersion != Recovery.ZEPP_ALGORITHM_VERSION }
            .mapTo(HashSet()) { it.day }
        return rows.filterNot { it.algorithmVersion == Recovery.ZEPP_ALGORITHM_VERSION && it.day in own }
    }

    /** Writes the collected rows, one insert per kind, in a fixed order. */
    private suspend fun write(b: Batch, partMinute: Long?) {
        val partial = mutableListOf<HeartRateSample>()
        b.perSecond.forEach { (minute, values) ->
            val sample = HeartRateSample(minute, values.average().toInt())
            if (minute == partMinute) partial += sample else b.hr += sample
        }
        if (b.activity.isNotEmpty()) dao.insertActivity(b.activity)
        if (b.hr.isNotEmpty()) dao.insertHeartRate(b.hr)
        if (partial.isNotEmpty()) dao.insertHeartRateIfMissing(partial)
        if (b.spo2.isNotEmpty()) dao.insertSpo2(b.spo2)
        if (b.stress.isNotEmpty()) dao.insertStress(b.stress)
        if (b.hrv.isNotEmpty()) dao.insertHrv(b.hrv)
        if (b.resting.isNotEmpty()) dao.insertRestingHr(b.resting)
        if (b.restingIfMissing.isNotEmpty()) dao.insertRestingHrIfMissing(b.restingIfMissing)
        if (b.skin.isNotEmpty()) dao.insertSkinTemperature(b.skin)
        if (b.breath.isNotEmpty()) dao.insertBreathRate(b.breath)
        if (b.pai.isNotEmpty()) dao.insertPai(b.pai)
        if (b.sdnn.isNotEmpty()) dao.insertHrvSdnn(b.sdnn)
        if (b.workouts.isNotEmpty()) dao.insertWorkouts(b.workouts)
        if (b.effects.isNotEmpty()) dao.insertSportEffects(b.effects)
        if (b.sleepSpo2.isNotEmpty()) dao.insertSleepSpo2(b.sleepSpo2)
        if (b.osaEvents.isNotEmpty()) dao.insertOsaEvents(b.osaEvents)
        if (b.osaResults.isNotEmpty()) dao.insertOsaResults(b.osaResults)
        if (b.maxHr.isNotEmpty()) dao.insertDailyMaxHr(b.maxHr.map { (day, bpm) -> DailyMaxHr(day.toKotlinLocalDate(), bpm) })
        if (b.recoveryHr.isNotEmpty()) dao.insertRecoveryHeartRate(b.recoveryHr)
        if (b.extended.isNotEmpty()) dao.insertActivityExtended(b.extended)
        if (b.raw.isNotEmpty()) dao.insertRawRecords(b.raw)
        withoutZeppRewrites(b.readiness).takeIf { it.isNotEmpty() }?.let { dao.insertStrapReadiness(it) }
    }

    /**
     * Stores a day's sleep: the night, and each nap. The strap re-sends a day as it updates it, so the day's earlier
     * version is replaced. The newest copy of a day replaces its naps, including when it has none.
     */
    private suspend fun storeSleep(r: SleepDayRecord) {
        val day = r.day.toJavaLocalDate()
        val rowDay = day.toKotlinLocalDate()
        r.night?.let { dao.replaceSleepDay(rowDay, nap = false, listOf(session(it, day, nap = false)), stages(it)) }
        r.naps?.let { naps -> dao.replaceSleepDay(rowDay, nap = true, naps.map { session(it, day, nap = true) }, naps.flatMap(::stages)) }
    }

    private fun session(s: Sleep, day: LocalDate, nap: Boolean) = SleepSession(
        s.start, s.end, DayKey.of(day), nap,
        score = s.score, averageHeartRate = s.averageHeartRate,
        deepMinutes = s.deepMinutes, lightMinutes = s.lightMinutes, remMinutes = s.remMinutes, awakeMinutes = s.awakeMinutes,
        wakeCount = s.wakeCount,
    )

    private fun stages(s: Sleep): List<SleepStage> = s.stages.map {
        SleepStage(
            start = it.start, end = it.end, sessionStart = s.start,
            stage = when (it.kind) {
                SleepStageKind.AWAKE -> SleepStage.AWAKE
                SleepStageKind.DEEP -> SleepStage.DEEP
                SleepStageKind.REM -> SleepStage.REM
                SleepStageKind.LIGHT -> SleepStage.LIGHT
            },
        )
    }

    /** The day a record's moment falls on in the phone's zone, the day its row is stored under. */
    private fun dayOf(epoch: Long) = DayKey.dayOf(epoch, zone)
}

/**
 * [records] less those of strap workouts deleted in OpenStrap ([deleted]), which the strap keeps and re-sends: the
 * summary, HR stream and recovery HR by the workout's start (all keyed by its trackId), and the sport effect deleted
 * with it by its end.
 */
internal fun withoutDeletedWorkouts(records: List<StrapRecord>, deleted: Collection<DeletedWorkout>): List<StrapRecord> {
    if (deleted.isEmpty()) return records
    val starts = deleted.mapTo(HashSet()) { it.start }
    val effectEnds = deleted.mapNotNullTo(HashSet()) { it.effectEnd }
    return records.filter { r ->
        when (r) {
            is WorkoutSummary, is WorkoutDetail, is RecoveryHeartRate -> r.timestamp !in starts
            is SportEffect -> r.timestamp !in effectEnds
            else -> true
        }
    }
}

/** How long after a dismissed time the strap's effect for it may end: it writes the effect as the session closes. */
internal const val EFFECT_GRACE = 120L

/** Whether a sport effect ending at [end] falls inside one of the [dismissed] times, or up to [EFFECT_GRACE] after it. */
internal fun inDismissedTime(end: Long, dismissed: Collection<DismissedWorkout>): Boolean =
    dismissed.any { end >= it.start && end <= it.end + EFFECT_GRACE }

/** Whether one of the [workouts] (start to real end) runs to a sport effect ending at [end], so it owns it. */
internal fun ownedEffect(end: Long, workouts: Collection<LongRange>): Boolean =
    workouts.any { end > it.first && end <= it.last + EFFECT_GRACE }

/**
 * The deleted marker for a sport effect no workout owns, so a re-send is skipped ([withoutDeletedWorkouts]) and a
 * restore leaves it out. It has no workout, so its effect's end stands for the start: no strap workout starts the
 * second an effect ends.
 */
internal fun effectMarker(end: Long, now: Long) = DeletedWorkout(end, end, now)

/** A strap workout summary (type 5) as stored. The subtype is kept so auto-detected workouts can be told apart (codemap 05 §8). */
internal fun workoutRow(r: WorkoutSummary): Workout = Workout(
    r.trackId, r.trackId + (r.exerciseTime ?: r.totalTime ?: 0), r.sportType, r.exerciseTime ?: r.totalTime,
    r.calories, r.averageHeartRate, r.maxHeartRate, r.minHeartRate, r.aerobicTrainingEffect,
    r.anaerobicTrainingEffect, r.trainingLoad, r.vo2max, r.steps, subtype = r.subtype,
)
