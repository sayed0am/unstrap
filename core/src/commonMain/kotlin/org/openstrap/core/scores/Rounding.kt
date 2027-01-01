package org.openstrap.core.scores

import kotlin.math.roundToInt
import kotlin.math.roundToLong

// What the scores took from java.lang.Math, worked out the same way, so they come out the same on both phones.

/** To the nearest whole number, a half up. Not a number is 0, where [roundToInt] would throw. */
internal fun Float.rounded(): Int = if (isNaN()) 0 else roundToInt()
internal fun Double.rounded(): Int = if (isNaN()) 0 else roundToLong().toInt()

private const val RADIANS_A_DEGREE = 0.017453292519943295

internal fun radians(degrees: Double): Double = degrees * RADIANS_A_DEGREE
