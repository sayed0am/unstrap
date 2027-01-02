package org.openstrap.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openstrap.core.scores.Route
import org.openstrap.ui.theme.Greys
import org.openstrap.ui.theme.Space

/**
 * A workout's route on a map, each stretch in its heart-rate zone's colour ([Route.byZone]), with a white dot where
 * you are (or ended): [here] when given, so it shows before there's a line (standing still makes none), else the
 * line's end, ringed in [hereColor] when given; the start is a hollow dot. [routeOnly] loads no map tiles: the tile
 * server never learns where the map is. While [follow], the camera fits the whole route as it grows inside
 * [fitPadding] (clear of what's drawn over the map), or centres on the dot until then; a drag on the map calls
 * [onPan], so the caller can stop following. [kmMarkers] puts a numbered circle at each kilometre's end; a
 * [highlight] of two or more points is drawn with a white casing under the line, and fitted instead of the route.
 * Bottom to top: the dark casing, the highlight, the route line, the kilometre markers, then the dots.
 */
@Composable
fun WorkoutMap(
    stretches: List<Pair<List<Route.Point>, Int>>, routeOnly: Boolean, modifier: Modifier = Modifier, here: Route.Point? = null,
    fitPadding: PaddingValues = PaddingValues(horizontal = Space.S24, vertical = Space.S24),
    /** How far up from the map's bottom edge the OpenStreetMap credit sits, clear of a panel drawn over it. */
    creditBottom: Dp = CreditBottom,
    hereColor: Color? = null,
    follow: Boolean = true,
    onPan: () -> Unit = {},
    kmMarkers: List<Pair<Int, Route.Point>> = emptyList(),
    highlight: List<Route.Point> = emptyList(),
) {
    val map = LocalWorkoutMap.current
    // A preview or a layout test has no native map library, and neither has the iPhone yet: the route only map's black
    // stands in for it.
    if (map == null || LocalInspectionMode.current) Box(modifier.background(Greys.Tint))
    else map.Draw(
        WorkoutMapLook(stretches, routeOnly, here, fitPadding, creditBottom, hereColor, follow, kmMarkers, highlight), onPan, modifier,
    )
}

private val CreditBottom = 18.dp

/** What [WorkoutMap] shows. */
data class WorkoutMapLook(
    val stretches: List<Pair<List<Route.Point>, Int>>,
    val routeOnly: Boolean,
    val here: Route.Point?,
    val fitPadding: PaddingValues,
    val creditBottom: Dp,
    val hereColor: Color?,
    val follow: Boolean,
    val kmMarkers: List<Pair<Int, Route.Point>>,
    val highlight: List<Route.Point>,
)

/** The phone's own map, which [WorkoutMap] draws with. */
fun interface PhoneMap {
    @Composable
    fun Draw(look: WorkoutMapLook, onPan: () -> Unit, modifier: Modifier)
}

val LocalWorkoutMap = staticCompositionLocalOf<PhoneMap?> { null }
