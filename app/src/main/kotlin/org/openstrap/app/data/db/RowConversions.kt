package org.openstrap.app.data.db

import java.time.LocalDate
import org.openstrap.app.data.DayKey
import org.openstrap.core.db.AppWorkoutRoutePoint
import org.openstrap.core.db.SleepSession
import org.openstrap.core.scores.Route

// What the row types in :core can't hold themselves, because it uses types that are still in the app.

/** The strap's day for this sleep, null for a row from before v2. */
val SleepSession.strapDate: LocalDate? get() = day.takeIf { it != 0L }?.let(DayKey::date)

val AppWorkoutRoutePoint.point: Route.Point
    get() = Route.Point(timestamp, lat, lon, accuracy, speed, bearing, altitude, speedAccuracy, bearingAccuracy)

fun Route.Point.toRow(workoutStart: Long) =
    AppWorkoutRoutePoint(workoutStart, t, lat, lon, accuracy, speed, bearing, altitude, speedAccuracy, bearingAccuracy)
