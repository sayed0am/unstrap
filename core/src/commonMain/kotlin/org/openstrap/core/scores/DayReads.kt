package org.openstrap.core.scores

import kotlinx.datetime.TimeZone
import org.openstrap.core.db.DailyMaxHr
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.RestingHeartRate
import org.openstrap.core.db.StrapReadinessRow

// Reads of the day tables by a span of moments, for the callers that work in moments: the days whose local midnight in
// the zone falls in [from, to] (DayKey.datesIn), the rows a read of local-midnight keys gave before day keys became dates.

suspend fun HealthDao.restingHrIn(from: Long, to: Long, zone: TimeZone): List<RestingHeartRate> =
    DayKey.datesIn(from, to, zone).let { restingHrOnce(it.start, it.endInclusive) }

suspend fun HealthDao.dailyMaxHrIn(from: Long, to: Long, zone: TimeZone): List<DailyMaxHr> =
    DayKey.datesIn(from, to, zone).let { dailyMaxHrOnce(it.start, it.endInclusive) }

suspend fun HealthDao.strapReadinessIn(from: Long, to: Long, zone: TimeZone): List<StrapReadinessRow> =
    DayKey.datesIn(from, to, zone).let { strapReadinessOnce(it.start, it.endInclusive) }
