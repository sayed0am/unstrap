package org.openstrap.core.scores

import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** The scores' own rounding gives what java.lang.Math and String.format gave before they moved to both phones. */
class RoundingTest {
    private val rnd = Random(3)
    private val edges = listOf(0.0, -0.0, 0.5, -0.5, 1.5, 2.5, -2.5, 0.49999997, 0.05, 0.04999, 0.25, 62.5, 99.95, 1e-5, 1e7, 12_345_678.25)
    private val values = edges + List(200_000) { rnd.nextDouble(-4000.0, 4000.0) } + List(50_000) { rnd.nextInt(-9999, 9999) / 20.0 } +
        List(50_000) { rnd.nextDouble(-1e9, 1e9) }

    @Test fun roundedIsMathRound() {
        for (v in values + Double.NaN) {
            assertEquals(Math.round(v).toInt(), v.rounded(), "$v")
            assertEquals(Math.round(v.toFloat()), v.toFloat().rounded(), "$v")
        }
    }

    @Test fun oneDecimalIsStringFormat() {
        for (v in values) {
            assertEquals(String.format(Locale.ROOT, "%.1f", v), oneDecimal(v), "$v")
            assertEquals(String.format(Locale.ROOT, "%.1f", v.toFloat()), oneDecimal(v.toFloat().toDouble()), "$v as a float")
        }
    }

    @Test fun radiansAreMathToRadians() {
        for (v in values) assertEquals(Math.toRadians(v), radians(v))
    }
}
