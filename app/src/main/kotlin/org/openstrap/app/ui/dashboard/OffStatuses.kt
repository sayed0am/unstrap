package org.openstrap.app.ui.dashboard

import java.time.ZoneId
import org.openstrap.app.data.minutesAfterNoon
import org.openstrap.app.data.normal
import org.openstrap.app.presentation.LoadBand
import org.openstrap.app.presentation.LoadBands
import org.openstrap.core.scores.Healthspan
import org.openstrap.core.scores.History
import org.openstrap.core.scores.RecoveryResult
import org.openstrap.core.scores.SleepHistory
import org.openstrap.ui.dashboard.DayUiState

/*
 * One off status per kind of value (spec 2.1 and 2.5): where a value sits against your normal or usual, as an
 * [OffStatus] the rim and the off tag ([offTag]) read. Every function here is pure, so the rules are tested without a
 * screen, and each says Usual when either side is missing: an unknown value is never news.
 */

/** [value] against [normal] ([History.status]): Above over its high, Below under its low, else Usual. */
fun offStatus(value: Float?, normal: History.Normal?): OffStatus = OffStatus.of(History.status(value, normal) ?: 0)

/** A body signal (resting heart rate, HRV, heart rate, blood oxygen, breathing rate, skin temperature) against your normal. */
fun bodyOffStatus(value: Float?, normal: History.Normal?): OffStatus = offStatus(value, normal)

/**
 * Today's [load] against your [usual] Load ([LoadBands.of]), Above and Below both. Before the evening ([endOfDay]
 * false) a low Load is only so far, so it stays Usual.
 */
fun loadOffStatus(load: Float?, usual: Float?, endOfDay: Boolean = true): OffStatus =
    when (load?.let { LoadBands.of(it, usual, endOfDay) }) {
        LoadBand.Above -> OffStatus.Above
        LoadBand.Below -> OffStatus.Below
        LoadBand.Usual, LoadBand.SoFar, null -> OffStatus.Usual
    }

/** The day's Recovery score against its usual ([RecoveryResult.readinessUsual]). */
fun recoveryOffStatus(r: RecoveryResult?): OffStatus = offStatus(r?.readiness?.score?.toFloat(), r?.readinessUsual)

/** Last night's bedtime against [DayUiState.bedtimeNormal]: Above is Later, Below is Earlier. */
fun bedtimeOffStatus(state: DayUiState, zone: ZoneId = ZoneId.systemDefault()): OffStatus =
    offStatus(state.sleep?.let { SleepHistory.minutesAfterNoon(it.start, zone).toFloat() }, state.bedtimeNormal)

/** Last night's breathing disturbances against their usual band ([RecoveryResult.disturbancesUsual]). Only Above is news. */
fun breathingOffStatus(r: RecoveryResult?): OffStatus = offStatus(r?.breathingDisturbances?.perHour, r?.disturbancesUsual)

/**
 * Habit Age against your own age: Above (Older) when even the low end of the estimate's range is past your age,
 * Below (Younger) when even its high end is under it, else Usual. Usual while the estimate is withheld.
 */
fun habitAgeOffStatus(outcome: Healthspan.Outcome?): OffStatus {
    val r = outcome?.result ?: return OffStatus.Usual
    return when {
        r.low > r.age -> OffStatus.Above
        r.high < r.age -> OffStatus.Below
        else -> OffStatus.Usual
    }
}
