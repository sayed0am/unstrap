package org.openstrap.app.presentation

import org.openstrap.core.scores.SportGroups
import org.openstrap.core.scores.SportSection
import org.openstrap.core.scores.SportTypes
import org.openstrap.core.scores.WorkoutAnalysis
import org.openstrap.core.scores.Workouts
import org.openstrap.ui.words.*

// The sports' names, and what depends on them: a list from A to Z, and search.

/** Each of [Workouts.SPORT_IDS] by its own name. */
private val SPORT_NAMES = mapOf(
    1 to Res.string.core_workouts_sport_outdoor_run, 2 to Res.string.core_workouts_sport_treadmill,
    3 to Res.string.core_workouts_sport_walk, 4 to Res.string.core_workouts_sport_outdoor_cycling,
    5 to Res.string.core_workouts_sport_free_training, 6 to Res.string.core_workouts_sport_pool_swim,
    7 to Res.string.core_workouts_sport_open_water_swim, 8 to Res.string.core_workouts_sport_indoor_cycling,
    9 to Res.string.core_workouts_sport_elliptical, 10 to Res.string.core_workouts_sport_climbing,
    11 to Res.string.core_workouts_sport_trail_run, 12 to Res.string.core_workouts_sport_skiing,
    15 to Res.string.core_workouts_sport_hiking, 16 to Res.string.core_workouts_sport_free_training,
    17 to Res.string.core_workouts_sport_tennis, 18 to Res.string.core_workouts_sport_soccer,
    21 to Res.string.core_workouts_sport_jump_rope, 23 to Res.string.core_workouts_sport_rowing_machine,
    24 to Res.string.core_workouts_sport_indoor_fitness, 40 to Res.string.core_workouts_sport_indoor_walk,
    49 to Res.string.core_workouts_sport_hiit, 50 to Res.string.core_workouts_sport_core_training,
    51 to Res.string.core_workouts_sport_mixed_aerobic, 52 to Res.string.core_workouts_sport_strength_training,
    53 to Res.string.core_workouts_sport_stretching, 55 to Res.string.core_workouts_sport_flexibility,
    57 to Res.string.core_workouts_sport_step_training, 58 to Res.string.core_workouts_sport_stair_stepper,
    60 to Res.string.core_workouts_sport_yoga, 61 to Res.string.core_workouts_sport_pilates,
    70 to Res.string.core_workouts_sport_rock_climbing, 76 to Res.string.core_workouts_sport_dance,
    83 to Res.string.core_workouts_sport_golf, 85 to Res.string.core_workouts_sport_basketball,
    88 to Res.string.core_workouts_sport_volleyball, 89 to Res.string.core_workouts_sport_table_tennis,
    92 to Res.string.core_workouts_sport_badminton, 97 to Res.string.core_workouts_sport_boxing,
    108 to Res.string.core_workouts_sport_stair_climbing, 109 to Res.string.core_workouts_sport_aerobics,
    130 to Res.string.core_workouts_sport_cross_training, 143 to Res.string.core_workouts_sport_spinning,
    204 to Res.string.core_workouts_sport_pickleball, 205 to Res.string.core_workouts_sport_padel,
    191 to Res.string.core_workouts_sport_soccer, 216 to Res.string.core_workouts_sport_padel,
    227 to Res.string.core_workouts_sport_pickleball,
    215 to Res.string.core_workouts_sport_dog_walking, 222 to Res.string.core_workouts_sport_hyrox_training,
    223 to Res.string.core_workouts_sport_activity, 224 to Res.string.core_workouts_sport_mountain_hike,
    225 to Res.string.core_workouts_sport_rucking, 226 to Res.string.core_workouts_sport_hybrid_training,
)

/** The tiles' short names; a sport with two kinds has one name for both. */
private val SHORT_NAMES = mapOf(
    1 to Res.string.core_workouts_short_run, 2 to Res.string.core_workouts_short_run, 3 to Res.string.core_workouts_short_walk,
    40 to Res.string.core_workouts_short_walk, 15 to Res.string.core_workouts_short_hike, 4 to Res.string.core_workouts_short_cycling,
    8 to Res.string.core_workouts_short_cycling, 7 to Res.string.core_workouts_short_swim, 6 to Res.string.core_workouts_short_swim,
    52 to Res.string.core_workouts_short_strength, 49 to Res.string.core_workouts_short_hiit, 60 to Res.string.core_workouts_short_yoga,
    61 to Res.string.core_workouts_short_pilates, 23 to Res.string.core_workouts_short_rowing,
    9 to Res.string.core_workouts_short_elliptical,
    5 to Res.string.core_workouts_short_other,
)

/**
 * The name people read for Zepp's sport type [type] (Type.type in the summary): a sport with an outdoor and an
 * indoor side has one name for both ("Run" for an outdoor run and a treadmill), and [Workouts.isIndoorSide] puts the
 * Indoor tag beside it where it shows. Every other sport by its own name.
 */
fun Workouts.sportName(type: Int, strings: Strings = Strings.app): String =
    strings.get(sidesOf(type)?.let { SHORT_NAMES[it.outdoor] } ?: SPORT_NAMES[type] ?: Res.string.core_workouts_sport_workout)

/**
 * The sport type's exact name ("Treadmill", "Indoor cycling"), for what leaves the app (Health Connect) and for
 * search words. What people read in the app is [sportName].
 */
fun Workouts.exactName(type: Int, strings: Strings = Strings.app): String =
    strings.get(SPORT_NAMES[type] ?: Res.string.core_workouts_sport_workout)

/** "Run" for an outdoor run or a treadmill, "Strength" for strength training: the picker's name, else [sportName]. */
fun Workouts.shortName(type: Int, strings: Strings = Strings.app): String = SHORT_NAMES[type]?.let(strings::get) ?: sportName(type, strings)

/** What every screen calls it: your name for it, else its sport's. */
val WorkoutAnalysis.sportName: String get() = name ?: Workouts.sportName(workout.sportType)

/** The switch's words for each side: "Outdoor", "Treadmill". */
val Workouts.Sides.outdoorName: String get() = Strings.app.get(Res.string.core_workouts_side_outdoor)
val Workouts.Sides.indoorName: String
    get() = Strings.app.get(
        if (indoor == SportTypes.TREADMILL) Res.string.core_workouts_side_treadmill else Res.string.core_workouts_side_indoor,
    )

/** Every sport a workout can be started as, by name, one id per name (Zepp has two "Free training"). */
val Workouts.sports: List<Pair<Int, String>>
    get() = SPORT_NAMES.entries.filter { it.key !in HIDDEN && it.key !in NOT_ON_STRAP }.distinctBy { it.value }
        .map { it.key to Strings.app.get(it.value) }.sortedBy { it.second }

/** More sports: every sport offered that isn't an everyday tile or behind one's switch, A to Z. */
val Workouts.moreSports: List<Int>
    get() {
        val behindTiles = EVERYDAY.toSet() + SIDES.flatMap { listOf(it.outdoor, it.indoor) }
        return sports.map { it.first }.filter { it !in behindTiles }
    }

/**
 * What a search for [query] finds, as tiles: everyday sports by their short name, then every other sport, both
 * kinds of a two-kind sport included ("Treadmill" finds the run's indoor side), by its exact name. Each once; empty
 * for a blank query.
 */
fun Workouts.search(query: String): List<Int> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val everyday = EVERYDAY.filter { shortName(it).contains(q, ignoreCase = true) || exactName(it).contains(q, ignoreCase = true) }
    val others = sports.map { it.first }.filter { it !in everyday && exactName(it).contains(q, ignoreCase = true) }
    return everyday + others
}

/** Every sport a tile is offered for: the everyday ones first, then the rest A to Z. */
val SportGroups.offered: List<Int> get() = (Workouts.EVERYDAY + Workouts.moreSports).distinct()

/** Choose's and Change sport's sections: every offered sport. */
fun SportGroups.chooseSections(): List<SportSection> = sections(offered)
