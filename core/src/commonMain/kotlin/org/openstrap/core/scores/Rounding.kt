package org.openstrap.core.scores

import kotlin.jvm.JvmName
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// What the scores took from java.lang.Math, worked out the same way, so they come out the same on both phones.

/** To the nearest whole number, a half up. Not a number is 0, where [roundToInt] would throw. */
internal fun Float.rounded(): Int = if (isNaN()) 0 else roundToInt()
internal fun Double.rounded(): Int = if (isNaN()) 0 else roundToLong().toInt()

/** [v] to the nearest whole number, a half up and not a number as 0, for the screens: what java.lang.Math's round gives. */
@JvmName("roundedOf")
fun rounded(v: Float): Int = v.rounded()

@JvmName("roundedOf")
fun rounded(v: Double): Long = if (v.isNaN()) 0 else v.roundToLong()

private const val TENTHS = 10
private const val RADIANS_A_DEGREE = 0.017453292519943295

fun radians(degrees: Double): Double = degrees * RADIANS_A_DEGREE

/** [value] to one decimal, as `String.format(Locale.ROOT, "%.1f", value)`: from the digits it prints with, a half up. */
internal fun oneDecimal(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return value.toString()
    val (mantissa, exponent) = value.absoluteValue.toString().split('E').let { it[0] to (it.getOrNull(1)?.toInt() ?: 0) }
    val digits = mantissa.replace(".", "")
    val kept = mantissa.indexOf('.') + exponent + 1
    val tenths = digits.take(kept.coerceAtLeast(0)).padEnd(kept.coerceAtLeast(0), '0').ifEmpty { "0" }.toLong()
    val next = if (kept < 0) '0' else digits.getOrElse(kept) { '0' }
    val rounded = if (next >= '5') tenths + 1 else tenths
    return (if (value.toRawBits() < 0) "-" else "") + "${rounded / TENTHS}.${rounded % TENTHS}"
}
