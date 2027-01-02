package org.openstrap.core.today

/**
 * A card on Today. Only [editable] cards can be
 * hidden, only [pinnable] ones pinned under the hero: those that make sense at any time of day. An [optIn] one is off
 * until its switch is turned on, or it's pinned.
 */
enum class TodayCard(val editable: Boolean = true, val pinnable: Boolean = false, val optIn: Boolean = false) {
    Hero(editable = false),
    Suggestion(editable = false),
    Alerts(editable = false),
    CheckIn,
    BodyMorning,
    /**
     * The Right now list, gone from Today (spec 4.2: Stress has its card, HRV lives on Recovery). No moment has it and
     * Edit Today no longer offers it, so a pin of it saved before drops out ([TodayEdits.parse]).
     */
    LastNight(pinnable = true),
    HeartRate(pinnable = true),
    /** Stress as a day strip, calm to high: a Small beside Heart rate at midday (spec 4.2). */
    Stress(pinnable = true),
    Activity(pinnable = true),
    Recovery(pinnable = true),
    Charge(pinnable = true),
    LoadToday(pinnable = true),
    /**
     * Time to recover as a Small beside Load's, in the workout window and after a workout. Edit Today lists it on its
     * own (board HaloEditToday); pinning Load brings it along, unless it's hidden.
     */
    Recover(pinnable = true),
    Workout,
    Week(pinnable = true),
    HabitAge(pinnable = true),
    /** Start a workout (spec 4.2): a strip above Edit Today, opening Ready with your usual sport. */
    StartWorkout,
    /** Your weight and how it moved over 30 days (board HaloTodayWeight), above Your week. */
    Weight(pinnable = true, optIn = true),
    EditToday(editable = false),
}

/**
 * What Edit Today changed: cards [hidden], up to [MAX_PINS] [pinned] under the hero, first pinned first, and the ones
 * off to begin with ([TodayCard.optIn]) that were switched on ([shown]).
 */
data class TodayEdits(
    val hidden: Set<TodayCard> = emptySet(), val pinned: List<TodayCard> = emptyList(), val shown: Set<TodayCard> = emptySet(),
) {
    /** Whether [card]'s switch is off. */
    fun hides(card: TodayCard): Boolean = if (card.optIn) card !in shown && card !in pinned else card in hidden

    /** Pins [card], or unpins it. A third pin does nothing, and a pinned card is never hidden. */
    fun togglePin(card: TodayCard): TodayEdits = when {
        card in pinned -> copy(pinned = pinned - card)
        !card.pinnable || pinned.size >= MAX_PINS -> this
        // Unpinned again, a card that was off stays on Today.
        else -> TodayEdits(hidden - card, pinned + card, if (card.optIn) shown + card else shown)
    }

    /** Hides [card], or shows it again. Hiding a pinned card unpins it. */
    fun toggleHidden(card: TodayCard): TodayEdits = when {
        !card.editable -> this
        card.optIn -> if (hides(card)) copy(shown = shown + card) else copy(pinned = pinned - card, shown = shown - card)
        card in hidden -> copy(hidden = hidden - card)
        else -> copy(hidden = hidden + card, pinned = pinned - card)
    }

    fun canPin(card: TodayCard) = card.pinnable && (card in pinned || pinned.size < MAX_PINS)

    /** Moves the pin at [from] to [to] (Edit Today's drag), so it comes that far down under the hero. */
    fun movePin(from: Int, to: Int): TodayEdits {
        if (from !in pinned.indices || from == to) return this
        val order = pinned.toMutableList()
        order.add(to.coerceIn(0, pinned.lastIndex), order.removeAt(from))
        return copy(pinned = order)
    }

    companion object {
        const val MAX_PINS = 2

        /** From the names the settings store keeps; unknown names (a card since renamed) drop out. */
        fun parse(hidden: List<String>?, pinned: List<String>?, shown: List<String>? = null): TodayEdits {
            fun cards(names: List<String>?) = names.orEmpty().mapNotNull { n -> TodayCard.entries.firstOrNull { it.name == n } }
            val pins = cards(pinned).filter { it.pinnable }.distinct().take(MAX_PINS)
            return TodayEdits(
                cards(hidden).filter { it.editable && !it.optIn && it !in pins }.toSet(), pins, cards(shown).filter { it.optIn }.toSet(),
            )
        }
    }
}
