@file:Suppress("TooManyFunctions") // One short overload for each question the screens still ask with java.time.

package org.openstrap.app.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import org.openstrap.core.db.HealthDao
import org.openstrap.core.db.WeighIn
import org.openstrap.core.scores.Activity
import org.openstrap.core.scores.ActivityDay
import org.openstrap.core.scores.DailyCaloriesHistory
import org.openstrap.core.scores.EnergyExpenditure
import org.openstrap.core.scores.Healthspan
import org.openstrap.core.scores.HealthspanEngine
import org.openstrap.core.scores.MaxHeartRate
import org.openstrap.core.scores.RecoveryEngine
import org.openstrap.core.scores.RecoveryResult
import org.openstrap.core.scores.Weights
import org.openstrap.core.scores.WorkoutEffectEngine
import org.openstrap.core.scores.on
import org.openstrap.core.settings.UserProfile

// The engines in :core with java.time dates and zones, for the code that still uses them. Each only converts.

private const val MILLIS_A_SECOND = 1000

private fun nowSeconds() = System.currentTimeMillis() / MILLIS_A_SECOND

/** [RecoveryResult.date]. */
val RecoveryResult.day: LocalDate get() = date.toJavaLocalDate()

/** [RecoveryResult.readinessTrend]. */
val RecoveryResult.trend: List<Pair<LocalDate, Int?>> get() = readinessTrend.map { it.first.toJavaLocalDate() to it.second }

/** [RecoveryResult.dailyLoads]. */
val RecoveryResult.loadsByDay: Map<LocalDate, Float> get() = dailyLoads.associate { it.first.toJavaLocalDate() to it.second }

/** [RecoveryResult.usualBedtime]. */
val RecoveryResult.bedtime: LocalTime? get() = usualBedtime?.toJavaLocalTime()

/** [ActivityDay.byDay]. */
val ActivityDay.mvpaByDay: Map<LocalDate, Activity.Mvpa> get() = byDay.mapKeys { it.key.toJavaLocalDate() }

suspend fun RecoveryEngine.usualBedtime(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): LocalTime? =
    usualBedtime(date.toKotlinLocalDate(), zone.toKotlinTimeZone())?.toJavaLocalTime()

suspend fun RecoveryEngine.compute(
    date: LocalDate, current: UserProfile, zone: ZoneId = ZoneId.systemDefault(), now: Long = nowSeconds(),
): RecoveryResult = compute(date.toKotlinLocalDate(), current, zone.toKotlinTimeZone(), now)

suspend fun RecoveryEngine.maxHeartRate(profile: UserProfile, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Float =
    maxHeartRate(profile, date.toKotlinLocalDate(), zone.toKotlinTimeZone())

suspend fun RecoveryEngine.maxHeartRateExplained(
    profile: UserProfile, date: LocalDate, zone: ZoneId = ZoneId.systemDefault(),
): MaxHeartRate = maxHeartRateExplained(profile, date.toKotlinLocalDate(), zone.toKotlinTimeZone())

@Suppress("LongParameterList") // As the engine's own.
suspend fun RecoveryEngine.calories(
    date: LocalDate, profile: UserProfile, restingHr: Float, maxHr: Float, vo2max: Float?,
    zone: ZoneId = ZoneId.systemDefault(), now: Long = nowSeconds(),
): EnergyExpenditure.Day? = calories(date.toKotlinLocalDate(), profile, restingHr, maxHr, vo2max, zone.toKotlinTimeZone(), now)

suspend fun RecoveryEngine.vo2max(profile: UserProfile, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Float? =
    vo2max(profile, date.toKotlinLocalDate(), zone.toKotlinTimeZone())

fun HealthspanEngine.sundayOf(date: LocalDate): LocalDate = sundayOf(date.toKotlinLocalDate()).toJavaLocalDate()

suspend fun HealthspanEngine.compute(
    date: LocalDate, profile: UserProfile, zone: ZoneId = ZoneId.systemDefault(),
): Healthspan.Outcome = compute(date.toKotlinLocalDate(), profile, zone.toKotlinTimeZone())

suspend fun WorkoutEffectEngine.restingHr(t: Long, zone: ZoneId): Float = restingHr(t, zone.toKotlinTimeZone())

suspend fun DailyCaloriesHistory.calories(
    d: LocalDate, profile: UserProfile, maxHr: Float, vo2max: Float?, zone: ZoneId = ZoneId.systemDefault(), now: Long = nowSeconds(),
): EnergyExpenditure.Day? = calories(d.toKotlinLocalDate(), profile, maxHr, vo2max, zone.toKotlinTimeZone(), now)

fun Weights.on(entries: List<WeighIn>, day: LocalDate, zone: ZoneId): WeighIn? =
    on(entries, day.toKotlinLocalDate(), zone.toKotlinTimeZone())

fun Weights.changedDays(before: List<WeighIn>, after: List<WeighIn>, zone: ZoneId): LongRange? =
    changedDays(before, after, zone.toKotlinTimeZone())

suspend fun UserProfile.on(day: LocalDate, dao: HealthDao, zone: ZoneId = ZoneId.systemDefault()): UserProfile =
    on(day.toKotlinLocalDate(), dao, zone.toKotlinTimeZone())
