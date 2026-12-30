package org.openstrap.protocol.sync

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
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
import org.openstrap.core.strap.SleepStageSpan
import org.openstrap.core.strap.StrapRecord
import org.openstrap.protocol.history.ActivitySample
import org.openstrap.protocol.history.HeartRateSentinel
import org.openstrap.protocol.history.HistoryRecord
import org.openstrap.protocol.history.HrvRmssd
import org.openstrap.protocol.history.HrvSdnn
import org.openstrap.protocol.history.RestingHeartRate
import org.openstrap.protocol.history.SecondHeartRate
import org.openstrap.protocol.history.SkinTemperatureSample
import org.openstrap.protocol.history.SleepBreathRate
import org.openstrap.protocol.history.SleepResult
import org.openstrap.protocol.history.SleepStage
import org.openstrap.protocol.history.SleepStageCodes
import org.openstrap.protocol.history.SleepStageType
import org.openstrap.protocol.history.SpO2Reading
import org.openstrap.protocol.history.SpotHeartRate
import kotlin.time.Instant

/**
 * Turns the Helio's records into the ones any strap hands over, leaving out what it marks as no reading. Those only it
 * has (its stress, PAI, workouts, sleep breathing and raw records) go on as they are, under the Helio's own types.
 */
internal class HelioRecords(private val zone: TimeZone, private val log: (String) -> Unit) {
    fun plain(records: List<HistoryRecord>): List<StrapRecord> = records.mapNotNull(::plain)

    @Suppress("CyclomaticComplexMethod")
    private fun plain(r: HistoryRecord): StrapRecord? = when (r) {
        is ActivitySample -> if (r.isBlank) null else MinuteRecord(r.timestamp, r.steps, r.intensity, r.mode, r.heartRate)
        is SecondHeartRate -> r.heartRate?.let { HeartRateRecord(r.timestamp, it) }
        is SpotHeartRate -> r.heartRate?.let { HeartRateRecord(r.timestamp, it, spot = true) }
        is SpO2Reading -> if (r.isPlausible) BloodOxygenRecord(r.timestamp, r.spo2) else null
        is HrvRmssd -> if (r.rmssd > 0) HrvRecord(r.timestamp, r.rmssd.toDouble(), HrvMeasure.RMSSD) else null
        is HrvSdnn -> if (r.sdnnMs in SDNN_MS) HrvRecord(r.timestamp, r.sdnnMs, HrvMeasure.SDNN) else null
        is RestingHeartRate -> if (r.heartRate in RESTING_BPM) RestingHeartRateRecord(r.timestamp, r.heartRate) else null
        is SkinTemperatureSample -> r.skinCelsius?.let { SkinTemperatureRecord(r.timestamp, it) }
        is SleepBreathRate -> if (r.breathRate in BREATHS) BreathingRateRecord(r.timestamp, r.breathRate) else null
        is SleepResult -> sleep(r)
        else -> r
    }

    /** A day's sleep result (02 §3.3): the main sleep with the strap's own score and totals, and each nap. */
    private fun sleep(r: SleepResult): SleepDayRecord? {
        // The strap's day for the result (02 §3.3). Its times stay moments from r.day.
        val day = Instant.fromEpochSeconds(r.day(zone)).toLocalDateTime(zone).date
        val night = night(r)
        // The empty record the strap writes at midnight doesn't claim nap support, so it says nothing about naps.
        val naps = if (r.isShortSleepSupported) naps(r, night) else null
        return if (night == null && naps == null) null else SleepDayRecord(day, night, naps)
    }

    // No stages, or a window nobody sleeps, is no night.
    @Suppress("ReturnCount")
    private fun night(r: SleepResult): Sleep? {
        // Every stage the count covers is real; Zepp shows one with an unknown code as light sleep (04 §3.5).
        val main = r.mainStages.filter { it.stop >= it.start }
        main.filter { it.rawType !in SleepStageCodes.VALID }.takeIf { it.isNotEmpty() }
            ?.let { log("history: ${it.size} sleep stages with unknown codes ${it.map { s -> s.rawType }.toSet()}, counted as light") }
        if (main.isEmpty()) return null
        val start = r.resolveTime(main.first().start, zone)
        val end = r.resolveTime(r.mainSleepEndFixed.takeIf { it > main.first().start } ?: (main.last().stop + 1), zone)
        if (end <= start || end - start > LONGEST_SLEEP_S) {
            log("history: implausible sleep window of ${end - start} s, skipped")
            return null
        }
        return Sleep(
            start, end, main.map { span(it, r) },
            score = r.sleepScore.takeIf { it in SCORES },
            averageHeartRate = HeartRateSentinel.valid(r.averageHeartRate),
            deepMinutes = r.deepSleepLength, lightMinutes = r.lightSleepLength,
            remMinutes = r.remSleepLength.takeIf { r.isRemSupported }, awakeMinutes = r.wakeLength,
            wakeCount = r.wakeCount,
        )
    }

    /**
     * All the day's naps, none included: the strap can report a stretch of broken night sleep as a nap and later fold it
     * into the main sleep.
     */
    private fun naps(r: SleepResult, night: Sleep?): List<Sleep> {
        val stages = r.shortStages.map { span(it, r) }.filter { it.end > it.start }.sortedBy { it.start }
        return napWindows(r, stages)
            .filterNot { (start, end) -> night != null && start < night.end && end > night.start }
            .map { (start, end) -> Sleep(start, end, stages.filter { it.start >= start && it.end <= end }) }
    }

    /** One window per nap: the strap's nap list when it gives one, otherwise runs of back-to-back nap stages. */
    private fun napWindows(r: SleepResult, stages: List<SleepStageSpan>): List<Pair<Long, Long>> {
        val listed = r.shortSleeps.map { r.resolveTime(it.start, zone) to r.resolveTime(it.stop + 1, zone) }.filter { it.second > it.first }
        if (listed.isNotEmpty()) return listed
        val runs = mutableListOf<Pair<Long, Long>>()
        for (s in stages) {
            val last = runs.lastOrNull()
            if (last != null && s.start <= last.second) {
                runs[runs.size - 1] = last.first to maxOf(last.second, s.end)
            } else {
                runs += s.start to s.end
            }
        }
        return runs
    }

    /** A stage's stop is the last minute it covers (the next stage starts at stop + 1), so the end is a minute later. */
    private fun span(s: SleepStage, r: SleepResult) = SleepStageSpan(
        start = r.resolveTime(s.start, zone),
        end = r.resolveTime(s.stop + 1, zone),
        kind = when (s.type) {
            SleepStageType.AWAKE -> SleepStageKind.AWAKE
            SleepStageType.DEEP -> SleepStageKind.DEEP
            SleepStageType.REM -> SleepStageKind.REM
            SleepStageType.LIGHT, SleepStageType.UNKNOWN -> SleepStageKind.LIGHT
        },
    )

    private companion object {
        val SDNN_MS = 1.0..400.0
        val RESTING_BPM = 30..120
        val BREATHS = 4..40
        val SCORES = 1..100
        const val LONGEST_SLEEP_S = 20 * 3600
    }
}
