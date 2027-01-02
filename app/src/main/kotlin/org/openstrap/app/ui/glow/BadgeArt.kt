package org.openstrap.app.ui.glow

import org.jetbrains.compose.resources.StringResource
import org.openstrap.ui.parts.Emblem
import org.openstrap.ui.parts.Emblems
import org.openstrap.ui.parts.MedalLook
import org.openstrap.ui.parts.MedalShape
import org.openstrap.ui.parts.RewardLime
import androidx.compose.ui.graphics.Color
import org.openstrap.app.presentation.RewardsCopy
import org.openstrap.ui.theme.SportColors
import org.openstrap.core.scores.Rewards
import org.openstrap.ui.words.*

/** The first weekly goal's id: its art shows the goal it was met at ("3/3") in place of its tick when there is one. */
internal const val GOAL_FIRST = "goal_first"

private val IndoorInk = SportColors.indoorCardio
private val StrengthInk = SportColors.strength
private val IntervalInk = SportColors.intervals
private val MindInk = SportColors.mindBody
private val GamesInk = SportColors.games

/**
 * What a badge's art and sheet need beyond its definition in [Rewards.BADGES]: its line [emblem] (the weekly runs have
 * none, their number in the laurel is the picture), whether its art carries its number or distance under the picture
 * ([labelled]: "10", "1000", "5K"), its [ink], the sentence on [how] it is earned when it is one thing done (a string
 * resource, null when the sheet builds it from the count) and whether it counts the strap's [steps], not workouts.
 */
internal class BadgeArt(
    val emblem: Emblem?,
    val labelled: Boolean = false,
    val ink: Color = RewardLime,
    val how: StringResource? = null,
    val steps: Boolean = false,
)

/** Every badge's art, by id: the one place its picture, label, colour, how-text and steps flag are set. */
private val BADGE_ART: Map<String, BadgeArt> = mapOf(
    "first_workout" to BadgeArt(Emblems.Sunrise, how = Res.string.core_badge_how_first_workout),
    "first_10k_steps" to BadgeArt(Emblems.Steps, labelled = true, how = Res.string.core_badge_how_first_10k_steps, steps = true),
    "workouts_10" to BadgeArt(Emblems.RankOne, labelled = true),
    "workouts_50" to BadgeArt(Emblems.RankTwo, labelled = true),
    "workouts_100" to BadgeArt(Emblems.RankThree, labelled = true),
    "workouts_500" to BadgeArt(Emblems.Star, labelled = true),
    "km_100" to BadgeArt(Emblems.Road, labelled = true),
    "km_500" to BadgeArt(Emblems.Road, labelled = true),
    "km_1000" to BadgeArt(Emblems.Road, labelled = true),
    "steps_1m" to BadgeArt(Emblems.Steps, labelled = true, how = Res.string.core_badge_how_steps_1m, steps = true),
    GOAL_FIRST to BadgeArt(Emblems.Check, how = Res.string.core_badge_how_goal_first),
    "goal_4" to BadgeArt(null, labelled = true),
    "goal_12" to BadgeArt(null, labelled = true),
    "goal_26" to BadgeArt(null, labelled = true),
    "goal_52" to BadgeArt(null, labelled = true),
    "first_run" to BadgeArt(Emblems.Runner, how = Res.string.core_badge_how_first_run),
    "first_5k" to BadgeArt(Emblems.Finish, labelled = true, how = Res.string.core_badge_how_first_5k),
    "first_10k" to BadgeArt(Emblems.Finish, labelled = true, how = Res.string.core_badge_how_first_10k),
    "first_indoor" to BadgeArt(Emblems.Indoor, ink = IndoorInk, how = Res.string.core_badge_how_first_indoor),
    "first_log" to BadgeArt(Emblems.Barbell, ink = StrengthInk, how = Res.string.core_badge_how_first_log),
    "first_tabata" to BadgeArt(Emblems.Interval, ink = IntervalInk, how = Res.string.core_badge_how_first_tabata),
    "first_reps" to BadgeArt(Emblems.Track, how = Res.string.core_badge_how_first_reps),
    "first_mind" to BadgeArt(Emblems.Lotus, ink = MindInk, how = Res.string.core_badge_how_first_mind),
    "first_game" to BadgeArt(Emblems.Ball, ink = GamesInk, how = Res.string.core_badge_how_first_game),
)

/** [id]'s art row, or null for an id the table doesn't know. */
internal fun badgeArt(id: String): BadgeArt? = BADGE_ART[id]

/** A badge's colour: lime for counts, distance and goals, the sport's colour for a sport's first (rules A1). */
internal fun badgeInk(b: Rewards.Badge): Color = BADGE_ART[b.id]?.ink ?: RewardLime

/** A personal best's colour: the sport colour of what it measures (rules A1), lime for distance, time and steps. */
internal fun bestInk(kind: String): Color = when {
    Rewards.Kind.liftName(kind) != null -> StrengthInk
    kind == Rewards.Kind.MOST_ROUNDS -> IntervalInk
    else -> RewardLime
}

/**
 * [b]'s medal, its art reading [face] ([RewardsCopy.face]). The first weekly goal shows the goal it was met at ("3/3")
 * in place of its tick when there is one.
 */
internal fun badgeLook(b: Rewards.Badge, face: String): MedalLook {
    val goalShown = b.id == GOAL_FIRST && '/' in face
    val art = BADGE_ART[b.id]
    val emblem = if (goalShown) null else art?.emblem
    val label = face.takeIf { goalShown || art?.labelled == true }
    return MedalLook(MedalShape.Tile, badgeInk(b), emblem, label)
}

/** A personal best of [kind] as a rosette in its colour, a fastest stretch with its distance under ("5K", "HM"). */
internal fun bestLook(kind: String): MedalLook {
    val fastest = Rewards.Kind.fastestMeters(kind) != null
    val emblem = when {
        fastest -> Emblems.Stopwatch
        Rewards.Kind.liftName(kind) != null -> Emblems.Barbell
        kind == Rewards.Kind.LONGEST_RUN -> Emblems.Road
        kind == Rewards.Kind.MOST_STEPS -> Emblems.Steps
        kind == Rewards.Kind.MOST_ROUNDS -> Emblems.Interval
        else -> Emblems.Hourglass
    }
    return MedalLook(MedalShape.Rosette, bestInk(kind), emblem, RewardsCopy.bestShort(kind).takeIf { fastest })
}
