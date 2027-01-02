package org.openstrap.core.scores

import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.todayIn
import org.openstrap.core.db.BadgeRow
import org.openstrap.core.db.PersonalBest
import org.openstrap.core.db.WeekResult

/** What the Goals and bests page and the weekly recap show, worked out from everything ([RewardsKeeper.facts]). */
data class RewardsView(
    val goal: Int,
    /** Every week against its goal, this one last. */
    val weeks: List<WeekResult>,
    val thisWeek: LocalDate,
    val firstDay: DayOfWeek,
    val inARow: Int,
    val bestRun: Int,
    val bests: List<PersonalBest>,
    val earned: List<BadgeRow>,
    /** How far toward each locked badge with a count. */
    val progress: Map<String, Pair<Long, Long>>,
    /** Workouts that count, for the week's days. */
    val counted: List<Rewards.Done>,
    val all: List<Rewards.Done>,
) {
    fun week(first: LocalDate): WeekResult? = weeks.firstOrNull { it.weekStart == first.toEpochDays() }

    /** The locked badge closest to done, for "next". */
    val next: Rewards.Badge? get() = Rewards.BADGES.filter { b -> earned.none { it.id == b.id } }
        .mapNotNull { b -> progress[b.id]?.let { (have, need) -> b to have.toDouble() / need } }
        .maxByOrNull { (_, done) -> done }?.first
}

/** The Goals and bests page's view, against the weekly [goal]. */
suspend fun RewardsKeeper.view(
    workouts: List<WorkoutAnalysis>,
    goal: Int,
    bests: List<PersonalBest>,
    earned: List<BadgeRow>,
    work: CoroutineDispatcher = Dispatchers.Default,
): RewardsView {
    val f = facts(workouts)
    val (kept, _) = stored()
    return withContext(work) {
        val today = Clock.System.todayIn(f.zone)
        val thisWeek = Rewards.weekStart(today, f.firstDay)
        val weeks = Rewards.weeks(f.workouts, kept, goal, today, f.firstDay, f.zone)
        val progress = Rewards.BADGES.mapNotNull { b ->
            Rewards.progress(b, f.workouts, f.days, weeks, thisWeek)?.let { b.id to it }
        }.toMap()
        RewardsView(
            goal, weeks, thisWeek, f.firstDay, Rewards.inARow(weeks, thisWeek),
            Rewards.bestRun(weeks), bests, earned, progress,
            Rewards.counted(f.workouts, f.firstDay, f.zone).map { it.second }, f.workouts,
        )
    }
}
