package org.openstrap.app.ui.dashboard

import org.openstrap.core.scores.plusDays
import kotlinx.datetime.LocalDate
import org.openstrap.ui.theme.CardSize
import org.openstrap.core.today.Moment
import org.openstrap.core.today.TodayCard
import org.openstrap.core.today.TodayEdits

/*
 * Which cards Today shows for a moment, in what order and at what size (spec 4.2), and how Edit Today changes that.
 * Plain functions, so every moment's layout and the pin and hide rules are tested without a screen.
 */

/**
 * A card in Today's list: its [size] on the grid, whether it's the screen's [secondGlow] (spec 2.4), whether Edit
 * Today [pinned] it, and the [look] [varyLooks] gave it (null until then).
 */
data class TodaySlot(
    val card: TodayCard, val size: CardSize, val secondGlow: Boolean = false, val pinned: Boolean = false, val look: CardLook? = null,
)

/** What Today has to show beyond the moment's own cards; each false leaves its card out. */
data class TodayFacts(
    val isToday: Boolean = true,
    val suggestion: Boolean = false,
    val alerts: Boolean = false,
    /** A finished workout to show after it (the after-workout moment). */
    val workout: Boolean = false,
    /**
     * A new Habit Age estimate: from the day it updates until it has been seen or the next day ends. Edit Today can pin
     * it to keep it every day, but never before there's a first estimate ([applyEdits]' unavailable).
     */
    val healthspan: Boolean = false,
    /** Edit Today shows the Weight card ([TodayEdits.hides]), which it doesn't until it's switched on. */
    val weight: Boolean = false,
    /**
     * Before there is anything to plan with: no strap paired, the first sync, the first day. Today then ends with its
     * body list, with no week, Start a workout or Edit Today (boards HaloTodayNoStrap, HaloTodayLoading, HaloTodayFirstDay).
     */
    val bare: Boolean = false,
)

/**
 * Whether Today offers Habit Age without a pin: a new estimate, for the Sunday [asOf], from that day until the end of
 * the next, unless it has been [seen] (opened). Never before there's an estimate (null [asOf]), and only on [today].
 */
fun habitAgeNew(asOf: LocalDate?, seen: Boolean, date: LocalDate, today: LocalDate): Boolean =
    asOf != null && !seen && date == today && today in asOf..asOf.plusDays(1)

/** The moment Today is laid out for: a past day always shows how it began (spec 4.1). */
fun layoutMoment(moment: Moment?, isToday: Boolean): Moment? = if (!isToday) Moment.Waking else moment

/**
 * Today's cards for [moment], in order (spec 4.2): a grid one size down from the tabs, Smalls in pairs and a pair never
 * right after a pair. A null moment (today's recovery still loading) lays out like waking before noon and like midday
 * after, as Today did before moments, so nothing flashes when it arrives. [morning] picks between those two.
 */
fun todayCards(moment: Moment?, facts: TodayFacts, morning: Boolean = true): List<TodaySlot> {
    val m = moment ?: if (morning) Moment.Waking else Moment.Midday
    val wide = { c: TodayCard -> TodaySlot(c, CardSize.Wide) }
    val strip = { c: TodayCard -> TodaySlot(c, CardSize.Strip) }
    val list = { c: TodayCard -> TodaySlot(c, CardSize.List) }
    fun pair(a: TodayCard, b: TodayCard) = listOf(TodaySlot(a, CardSize.Small), TodaySlot(b, CardSize.Small))
    // Energy, where the hero isn't, is always the screen's second glow: a level glow filling across to its value.
    val energy = TodaySlot(TodayCard.Charge, CardSize.Wide, secondGlow = true)
    val plainEnergy = TodaySlot(TodayCard.Charge, CardSize.Wide)
    val own = when (m) {
        // Last night is the Wide the morning is about; heart rate and steps shrink to a pair.
        Moment.Waking -> listOfNotNull(strip(TodayCard.CheckIn).takeIf { facts.isToday }, list(TodayCard.BodyMorning), wide(TodayCard.LastNight)) +
            pair(TodayCard.HeartRate, TodayCard.Activity)
        // Energy is the hero; the body list closes the day's cards (board HaloTodayMidday).
        Moment.Midday -> pair(TodayCard.Recovery, TodayCard.LastNight) + wide(TodayCard.Activity) + list(TodayCard.BodyMorning)
        // Load and To recover as a pair in place of the "Before you start" list.
        Moment.WorkoutWindow -> listOf(energy) + pair(TodayCard.LoadToday, TodayCard.Recover) + wide(TodayCard.Activity) + strip(TodayCard.LastNight)
        // The hero is the workout and its live heart rate, so Heart rate and Stress leave.
        Moment.During -> listOf(wide(TodayCard.Activity)) + pair(TodayCard.Recovery, TodayCard.LastNight)
        // The hero is the run itself (board HaloTodayAfter), so no card of it under it; Energy is a plain card.
        Moment.After -> pair(TodayCard.LoadToday, TodayCard.Recover) + plainEnergy + pair(TodayCard.Activity, TodayCard.LastNight)
        Moment.Evening -> listOf(plainEnergy) + pair(TodayCard.Activity, TodayCard.HeartRate) + strip(TodayCard.LastNight)
        // Energy and Heart rate as a pair, Steps wide under them (board HaloTodayNight).
        Moment.Night -> pair(TodayCard.Charge, TodayCard.HeartRate) + wide(TodayCard.Activity) + strip(TodayCard.LastNight)
    }
    // Things that need an answer come straight under the hero; weight, the week and Habit Age close the list, then Start a
    // workout, except where the hero is the workout or has Start of its own, and at night (spec 4.2).
    return fitRows(
        listOfNotNull(
            TodaySlot(TodayCard.Hero, CardSize.Large),
            strip(TodayCard.Suggestion).takeIf { facts.suggestion && facts.isToday },
            strip(TodayCard.Alerts).takeIf { facts.alerts },
        ) + own + listOfNotNull(
            wide(TodayCard.Weight).takeIf { facts.weight && !facts.bare },
            wide(TodayCard.Week).takeIf { !facts.bare },
            wide(TodayCard.HabitAge).takeIf { facts.healthspan && !facts.bare },
            strip(TodayCard.StartWorkout).takeIf {
                !facts.bare && facts.isToday && m != Moment.During && m != Moment.WorkoutWindow && m != Moment.Night
            },
            strip(TodayCard.EditToday).takeIf { !facts.bare },
        ),
    )
}

/**
 * [slots] with Today's row rules kept (spec 2.4, 2.5): a lone Small becomes a Wide, and a pair never follows a pair:
 * the later pair's two become Wides. Each Small pairs with the Small right after it. A slot whose size changes loses
 * the look it had.
 */
fun fitRows(slots: List<TodaySlot>): List<TodaySlot> {
    val out = slots.toMutableList()
    var afterPair = false
    var i = 0
    while (i < out.size) {
        if (out[i].size == CardSize.Small) {
            if (!afterPair && out.getOrNull(i + 1)?.size == CardSize.Small) {
                afterPair = true
                i += 2
                continue
            }
            out[i] = out[i].copy(size = CardSize.Wide, look = null)
        }
        afterPair = false
        i++
    }
    return out
}

/** The card the hero of [moment] already is, so pinning it there would show it twice. */
fun heroSubject(moment: Moment?): TodayCard? = when (moment) {
    Moment.Waking -> TodayCard.Recovery
    Moment.Midday -> TodayCard.Charge
    else -> null
}

/**
 * The slots a pinned card brings in a moment that doesn't have it: Load and To recover as Smalls (they pair when both come), Energy as
 * the second glow, any other as a Wide.
 */
private fun pinnedSlots(card: TodayCard): List<TodaySlot> = when (card) {
    TodayCard.LoadToday, TodayCard.Recover -> listOf(TodaySlot(card, CardSize.Small))
    TodayCard.Charge -> listOf(TodaySlot(card, CardSize.Wide, secondGlow = true))
    else -> listOf(TodaySlot(card, CardSize.Wide))
}

/**
 * [slots] with the edits applied: hidden cards gone, pinned ones moved under the hero (after anything that needs an
 * answer), in pin order, never splitting a pair. A pinned card the moment doesn't have is added, unless it's
 * [unavailable] (Habit Age before its first estimate); one the hero already shows is left where it is. A card's
 * partner ([TodayCard.Recover] with Load) goes where it goes. Then the row rules hold again ([fitRows]): a pinned Small
 * pairs with its own partner, or with the other pin when that is a lone Small too, and one left alone, pinned or not,
 * becomes a Wide.
 */
fun applyEdits(slots: List<TodaySlot>, edits: TodayEdits, moment: Moment?, unavailable: Set<TodayCard> = emptySet()): List<TodaySlot> {
    val pins = edits.pinned.filter { it != heroSubject(moment) && it !in unavailable }
    // Load's pin brings To recover along unless it's hidden; a pin of To recover under Load's is that same pair.
    fun group(card: TodayCard) =
        if (card == TodayCard.LoadToday && !edits.hides(TodayCard.Recover)) listOf(card, TodayCard.Recover) else listOf(card)
    val units = pins.filter { !(it == TodayCard.Recover && TodayCard.LoadToday in pins) }.map(::group)
    val taken = units.flatten().toSet()
    val pieces = units.map { cards ->
        cards.flatMap { c -> slots.filter { it.card == c } }.ifEmpty { cards.flatMap(::pinnedSlots) }.map { it.copy(pinned = true) }
    }
    // Two pins that are each a lone Small here share a row, so they stay square; any other pin keeps to itself.
    fun lone(piece: List<TodaySlot>?) = piece?.singleOrNull()?.size == CardSize.Small
    val pinned = mutableListOf<TodaySlot>()
    var i = 0
    while (i < pieces.size) {
        if (lone(pieces[i]) && lone(pieces.getOrNull(i + 1))) {
            pinned += pieces[i] + pieces[i + 1]
            i += 2
        } else {
            pinned += fitRows(pieces[i])
            i++
        }
    }
    val rest = slots.filter { !edits.hides(it.card) && it.card !in taken }
    val urgent = setOf(TodayCard.Hero, TodayCard.Suggestion, TodayCard.Alerts)
    val at = rest.indexOfFirst { it.card !in urgent }.let { if (it < 0) rest.size else it }
    return fitRows(rest.take(at) + pinned + fitRows(rest.drop(at)))
}
