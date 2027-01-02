package org.openstrap.core.phone

import org.openstrap.core.scores.Route

/** Matches a phone workout's route to the streets it took, for the route card's Roads line. */
interface RouteRoads {
    /** What came of matching a route. */
    sealed interface Outcome {
        /** The route along the roads, timed as the track is, so it colours by heart rate zone as the track does. */
        data class Snapped(val line: List<Route.Point>) : Outcome

        /** Too little of it lies along mapped roads (a field, a track), or it covers too large an area. */
        data object NotOnRoads : Outcome

        /** The roads couldn't be read: offline, say. Tried again the next time. */
        data object Failed : Outcome
    }

    /** [route], the stored fixes, along the roads. */
    suspend fun snap(route: List<Route.Point>): Outcome
}
