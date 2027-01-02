package org.openstrap.app.ui.glow

import org.jetbrains.compose.resources.stringResource
import org.openstrap.ui.parts.HaloButton
import org.openstrap.ui.parts.HaloProgress
import org.openstrap.ui.parts.HaloSheet
import org.openstrap.ui.parts.HaloSheetVariant
import org.openstrap.ui.parts.HaloTag
import org.openstrap.ui.parts.Medal
import org.openstrap.ui.parts.SheetTokenLine
import org.openstrap.ui.parts.TagVariant
import org.openstrap.ui.parts.TokenSize
import org.openstrap.ui.parts.rememberLightRise
import org.openstrap.ui.theme.GlowType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.openstrap.app.presentation.RewardsCopy
import org.openstrap.app.presentation.Units
import org.openstrap.app.presentation.sportName
import org.openstrap.app.presentation.title
import org.openstrap.ui.theme.Ink
import org.openstrap.ui.theme.Space
import org.openstrap.core.db.PersonalBest
import org.openstrap.core.scores.Rewards
import org.openstrap.core.scores.RewardsView
import org.openstrap.core.scores.Workouts
import org.openstrap.ui.words.*

/*
 * A badge or a personal best on its own, in a sheet over Goals and bests or All badges (rules A4, boards HaloBadgeSheet
 * and HaloBestSheet): the token at 96, lighting up as the sheet opens when it's earned, its group, its name, how it's
 * earned, and when it was or how far along, then a dark Close. The pages show only the token and its name, so the words
 * are here (spec 2.5: an explanation behind a tap, never on the page).
 */

/**
 * A badge on its own: its token, its group and name, how it's earned, then when it was in a pill of its colour, or how
 * far along with a bar, or that it's still to earn. Badges counted from workouts say which workouts count.
 */
@Composable
internal fun BadgeSheet(badge: Rewards.Badge, view: RewardsView, onDismiss: () -> Unit) {
    val row = view.earned.firstOrNull { it.id == badge.id }
    val progress = view.progress[badge.id]
    val lit = rememberLightRise(row != null)
    val ink = badgeInk(badge)
    HaloSheet(
        onDismiss, badge.title, variant = HaloSheetVariant.Token,
        lead = {
            Medal(badgeLook(badge, view.face(badge)), TokenSize.Sheet.size, locked = row == null, lit = lit)
            SheetTokenLine(groupName(badge.group))
        },
        footer = { HaloButton(stringResource(Res.string.glow_close), onDismiss, Modifier.fillMaxWidth()) },
    ) {
        howToEarn(badge)?.let { SheetTokenLine(it, Ink.Strong, GlowType.body) }
        when {
            row != null -> HaloTag(
                stringResource(Res.string.glow_goals_earned_on, RewardsCopy.dayLong(row.earnedAt)), variant =
                    TagVariant.Status, color = ink,
            )
            progress != null -> Column(
                Modifier.fillMaxWidth().padding(horizontal = Space.S24),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S8),
            ) {
                HaloProgress(progress.first.toFloat() / progress.second, Modifier.fillMaxWidth(), ink)
                SheetTokenLine(RewardsCopy.progressLine(progress.first, progress.second, badge.unit), Color.White)
            }
            else -> SheetTokenLine(stringResource(Res.string.glow_goals_not_earned))
        }
        if (countsWorkouts(badge)) {
            SheetTokenLine(stringResource(Res.string.glow_goals_counts_rule), GlowType.footnoteColor, GlowType.footnote)
        }
    }
}

/**
 * A personal best on its own: its rosette, its name and figure, when it was set and in what in a pill of its colour, and
 * what it measures. One not set yet says so, with what it will measure.
 */
@Composable
internal fun BestSheet(kind: String, view: RewardsView, onDismiss: () -> Unit) {
    val best = view.bests.firstOrNull { it.kind == kind }
    val lit = rememberLightRise(best != null)
    HaloSheet(
        onDismiss, RewardsCopy.bestTitle(kind), variant = HaloSheetVariant.Token,
        lead = {
            Medal(bestLook(kind), TokenSize.Sheet.size, locked = best == null, lit = lit)
            SheetTokenLine(stringResource(Res.string.glow_goals_personal_bests))
        },
        footer = { HaloButton(stringResource(Res.string.glow_close), onDismiss, Modifier.fillMaxWidth()) },
    ) {
        if (best != null) {
            Text(RewardsCopy.bestValue(kind, best.value), color = Color.White, style = GlowType.goalValue, maxLines = 1)
            HaloTag(whenSet(best, view), variant = TagVariant.Status, color = bestInk(kind))
        } else {
            SheetTokenLine(stringResource(Res.string.glow_goals_not_set))
        }
        Column(Modifier.fillMaxWidth().padding(top = Space.S8), verticalArrangement = Arrangement.spacedBy(Space.S4)) {
            Text(stringResource(Res.string.glow_goals_what_it_measures), color = GlowType.noteColor, style = GlowType.secondary)
            Text(bestHow(kind), color = Ink.Strong, style = GlowType.body)
        }
    }
}

/** A badge group's name: Firsts, Milestones, Weekly goal, Something new. */
@Composable
internal fun groupName(group: Rewards.Group): String = stringResource(
    when (group) {
        Rewards.Group.Firsts -> Res.string.glow_goals_group_firsts
        Rewards.Group.Milestones -> Res.string.glow_goals_group_milestones
        Rewards.Group.Weekly -> Res.string.glow_goals_weekly_goal
        Rewards.Group.Kinds -> Res.string.glow_goals_group_kinds
    },
)

/**
 * How [b] is earned, in a sentence, with its count for the milestones and the weeks in a row. Null for a badge with
 * no sentence in [BadgeArt] yet: its sheet shows without one rather than crash.
 */
@Composable
private fun howToEarn(b: Rewards.Badge): String? {
    val need = b.needs?.let { Units.count(it) }.orEmpty()
    return when {
        b.id.startsWith(WORKOUTS_PREFIX) -> stringResource(Res.string.core_badge_how_workouts, need)
        b.id.startsWith(KM_PREFIX) -> stringResource(Res.string.core_badge_how_km, need)
        b.id.startsWith(GOAL_PREFIX) && b.id != GOAL_FIRST -> stringResource(Res.string.core_badge_how_goal_run, need)
        else -> badgeArt(b.id)?.how?.let { stringResource(it) }
    }
}

/** A best of [kind]'s measure, in a sentence. */
@Composable
private fun bestHow(kind: String): String {
    Rewards.Kind.fastestMeters(kind)?.let { return stringResource(Res.string.glow_goals_best_fastest_how, RewardsCopy.distanceName(it)) }
    return stringResource(
        when {
            Rewards.Kind.liftName(kind) != null -> Res.string.glow_goals_best_lift_how
            kind == Rewards.Kind.LONGEST_RUN -> Res.string.glow_goals_best_longest_run_how
            kind == Rewards.Kind.MOST_STEPS -> Res.string.glow_goals_best_steps_how
            else -> Res.string.glow_goals_best_longest_workout_how
        },
    )
}

/** When [best] was set, with the workout it was set in ("Thursday, 30 October 2026, morning run"), or its day alone. */
private fun whenSet(best: PersonalBest, view: RewardsView): String {
    val sport = best.workoutStart?.let { start -> view.all.firstOrNull { it.start == start } }?.sport
    return if (sport != null) RewardsCopy.whenSet(best.date, Workouts.sportName(sport)) else RewardsCopy.dayLong(best.date)
}

/** Whether [b] is counted from workouts, which count from 10 minutes when you start or keep them; not the steps or distance. */
private fun countsWorkouts(b: Rewards.Badge): Boolean = !b.id.startsWith(KM_PREFIX) && badgeArt(b.id)?.steps != true

private const val WORKOUTS_PREFIX = "workouts_"
private const val KM_PREFIX = "km_"
private const val GOAL_PREFIX = "goal_"
