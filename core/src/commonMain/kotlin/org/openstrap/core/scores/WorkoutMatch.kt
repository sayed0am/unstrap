package org.openstrap.core.scores

import org.openstrap.core.db.AppWorkout
import org.openstrap.core.db.SportEffectRow
import org.openstrap.core.db.Workout

/**
 * Which records are one workout: the strap's own of a workout the phone recorded, the sport effect the strap sent for
 * one, and where a workout really ended. The lists, the exports and the deletes in the database all go by these.
 */
object WorkoutMatch {
    /** The strap keeps recording HR this long after a workout, for recovery heart rate. */
    const val RECOVERY_TAIL_S = 180L
    /** A sport effect belongs to a workout when it ends within this long of the workout's start. */
    const val EFFECT_WINDOW_S = 12 * 3600L

    /** The most of a strap record that may lie outside a phone workout for the two to be one: 10 min, or a quarter. */
    const val SAME_WORKOUT_OUTSIDE_S = 600L
    const val SAME_WORKOUT_OUTSIDE_SHARE = 0.25f

    /**
     * A phone workout's time as [sameWorkout] reads it: as recorded, from its start to where recording stopped ([now]
     * while it records). The strap's session runs over that time, so a trim or an End at, which change only what is
     * shown, don't turn the strap's copy into a second workout.
     */
    fun phoneRange(p: AppWorkout, now: Long): LongRange = p.start..(p.recordedEnd ?: p.end ?: now)

    /**
     * Whether the strap workout over [strap] is the strap's own record of the phone workout over [phone], so the two
     * are one workout: the strap auto-detects a walk minutes into it, and mirrors one started on the phone. They
     * overlap, and little of the strap's lies outside: at most [SAME_WORKOUT_OUTSIDE_S], or [SAME_WORKOUT_OUTSIDE_SHARE]
     * of it when longer. So a walk the strap noticed a few minutes before you tapped Start merges, and a gym session
     * that began as your walk ended stays its own, both ways round.
     */
    fun sameWorkout(strap: LongRange, phone: LongRange): Boolean {
        val overlap = minOf(strap.last, phone.last) - maxOf(strap.first, phone.first)
        if (overlap <= 0) return false
        val length = strap.last - strap.first
        return length - overlap <= maxOf(SAME_WORKOUT_OUTSIDE_S, (length * SAME_WORKOUT_OUTSIDE_SHARE).toLong())
    }

    /** The share of a phone workout a strap record must cover for its figures to stand for the phone workout's. */
    const val STRAP_EFFECT_COVER = 0.9f

    /**
     * Whether the strap record over [strap] covers nearly all of the phone workout over [phone] ([STRAP_EFFECT_COVER]),
     * as a session it ran alongside does, so its own EPOC and training effect describe the whole workout. One the strap
     * only noticed partway through doesn't: its figures are for part of it.
     */
    fun strapCovers(strap: LongRange, phone: LongRange): Boolean {
        val length = phone.last - phone.first
        val overlap = minOf(strap.last, phone.last) - maxOf(strap.first, phone.first)
        return length > 0 && overlap >= length * STRAP_EFFECT_COVER && sameWorkout(strap, phone)
    }

    /** The phone workout of [phone] that [w] is the strap's record of ([sameWorkout]), if any. */
    fun phoneTwin(w: Workout, phone: List<AppWorkout>, now: Long): AppWorkout? =
        phone.firstOrNull { sameWorkout(w.start..w.end, phoneRange(it, now)) }

    /** Every strap record of [strap] that is the strap's own of the phone workout over [phone] ([sameWorkout]), by start. */
    fun strapTwins(strap: List<Workout>, phone: LongRange): List<Workout> =
        strap.filter { sameWorkout(it.start..it.end, phone) }.sortedBy { it.start }

    /** The sport effect shown with [w]: the first that ends after its start, within [EFFECT_WINDOW_S]. */
    fun effectOf(w: Workout, effects: List<SportEffectRow>): SportEffectRow? =
        effects.filter { it.end > w.start && it.end <= w.start + EFFECT_WINDOW_S }.minByOrNull { it.end }

    /** [w]'s real end: its sport effect's, else three minutes before its last HR sample ([lastSample]), else its stored end. */
    fun endOf(w: Workout, lastSample: Long?, effect: SportEffectRow?): Long = effect?.end
        ?: lastSample?.let { it - RECOVERY_TAIL_S }?.takeIf { it > w.start }?.let { maxOf(it, w.end) }
        ?: w.end

    /**
     * The sport effect deleted along with [w]: the one shown with it, unless another workout starts ([otherStarts])
     * before that effect ends. A strap workout with no effect of its own would otherwise take the next one's.
     */
    fun ownEffect(w: Workout, effects: List<SportEffectRow>, otherStarts: List<Long>): SportEffectRow? {
        val e = effectOf(w, effects) ?: return null
        return e.takeIf { otherStarts.none { s -> s > w.start && s < e.end } }
    }
}
