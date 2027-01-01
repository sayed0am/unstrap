package org.openstrap.core.scores

import org.openstrap.core.db.AppWorkoutRoutePoint

val AppWorkoutRoutePoint.point: Route.Point
    get() = Route.Point(timestamp, lat, lon, accuracy, speed, bearing, altitude, speedAccuracy, bearingAccuracy)

fun Route.Point.toRow(workoutStart: Long) =
    AppWorkoutRoutePoint(workoutStart, t, lat, lon, accuracy, speed, bearing, altitude, speedAccuracy, bearingAccuracy)
