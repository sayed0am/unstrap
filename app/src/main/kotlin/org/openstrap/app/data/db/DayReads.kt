package org.openstrap.app.data.db

import kotlinx.datetime.toKotlinLocalDate
import org.openstrap.app.data.DayKey
import org.openstrap.core.db.DailyMaxHr
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.RestingHeartRate
import org.openstrap.core.db.StrapReadinessRow
import java.time.ZoneId

// Reads of the day tables by a span of moments, for the callers that work in moments: the days whose local midnight in
// the zone falls in [from, to] (DayKey.datesIn), the rows a read of local-midnight keys gave before day keys became dates.

suspend fun HealthDao.restingHrIn(from: Long, to: Long, zone: ZoneId): List<RestingHeartRate> =
    DayKey.datesIn(from, to, zone).let { restingHrOnce(it.start.toKotlinLocalDate(), it.endInclusive.toKotlinLocalDate()) }

suspend fun HealthDao.dailyMaxHrIn(from: Long, to: Long, zone: ZoneId): List<DailyMaxHr> =
    DayKey.datesIn(from, to, zone).let { dailyMaxHrOnce(it.start.toKotlinLocalDate(), it.endInclusive.toKotlinLocalDate()) }

suspend fun HealthDao.strapReadinessIn(from: Long, to: Long, zone: ZoneId): List<StrapReadinessRow> =
    DayKey.datesIn(from, to, zone).let { strapReadinessOnce(it.start.toKotlinLocalDate(), it.endInclusive.toKotlinLocalDate()) }
