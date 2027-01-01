package org.openstrap.core.scores

import kotlin.math.ln
import kotlin.math.sqrt

/** java.util.Random's numbers, for the tests whose limits were set with them, on both phones. */
internal class JavaRandom(seed: Long) {
    private var state = (seed xor MULTIPLIER) and MASK
    private var kept: Double? = null

    private fun next(bits: Int): Int {
        state = (state * MULTIPLIER + 0xB) and MASK
        return (state ushr (48 - bits)).toInt()
    }

    /** As java.util.Random.nextInt([bound]). */
    fun nextInt(bound: Int): Int {
        if (bound and -bound == bound) return ((bound * next(31).toLong()) shr 31).toInt()
        while (true) {
            val bits = next(31)
            val value = bits % bound
            if (bits - value + (bound - 1) >= 0) return value
        }
    }

    fun nextDouble(): Double = ((next(26).toLong() shl 27) + next(27)) / (1L shl 53).toDouble()

    fun nextGaussian(): Double {
        kept?.let { kept = null; return it }
        while (true) {
            val a = 2 * nextDouble() - 1
            val b = 2 * nextDouble() - 1
            val s = a * a + b * b
            if (s >= 1 || s == 0.0) continue
            val m = sqrt(-2 * ln(s) / s)
            kept = b * m
            return a * m
        }
    }

    private companion object {
        const val MULTIPLIER = 0x5DEECE66DL
        const val MASK = (1L shl 48) - 1
    }
}
