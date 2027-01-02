package org.openstrap.app.presentation

import org.openstrap.core.settings.UserProfile.Companion.CM_PER_INCH
import org.openstrap.core.settings.UserProfile.Companion.KG_PER_LB
import org.openstrap.ui.presentation.decimalMark
import kotlin.math.roundToInt
import org.openstrap.ui.words.*

/** Body measurement conversions. The profile is stored metric; imperial is only for entry and display. */
object BodyUnits {
    private const val TENTHS = 10
    private const val INCHES_A_FOOT = 12

    fun kgToLb(kg: Float): Float = kg / KG_PER_LB
    fun lbToKg(lb: Float): Float = lb * KG_PER_LB

    /** 178 cm -> 5 ft 10 in (rounded to the nearest inch, never "5 ft 12 in"). */
    fun cmToFeetInches(cm: Int): Pair<Int, Int> {
        val inches = (cm / CM_PER_INCH).roundToInt()
        return inches / INCHES_A_FOOT to inches % INCHES_A_FOOT
    }

    fun feetInchesToCm(feet: Int, inches: Int): Int = ((feet * INCHES_A_FOOT + inches) * CM_PER_INCH).roundToInt()

    /** A weight in whole tenths, as it is shown and picked: 78.44 is 784. */
    fun tenths(weight: Float): Int = (weight * TENTHS).roundToInt()

    /** "78.4 kg" or "172.8 lb", and "78 kg" when there are no tenths. */
    fun formatWeight(kg: Float, imperial: Boolean, strings: Strings = Strings.app): String {
        val t = tenths(if (imperial) kgToLb(kg) else kg)
        val number = if (t % TENTHS == 0) "${t / TENTHS}" else "${t / TENTHS}${decimalMark()}${t % TENTHS}"
        return strings.format(if (imperial) Res.string.core_unit_lb else Res.string.core_unit_kg, number)
    }

    fun formatHeight(cm: Int, imperial: Boolean, strings: Strings = Strings.app): String =
        if (imperial) {
            cmToFeetInches(cm).let { (ft, inch) -> strings.format(Res.string.core_unit_feet_inches, ft, inch) }
        } else {
            strings.format(Res.string.core_unit_cm, cm)
        }
}
