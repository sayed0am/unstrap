package org.openstrap.app.data.settings

import org.openstrap.app.R
import org.openstrap.app.i18n.Strings
import org.openstrap.core.settings.UserProfile.Companion.CM_PER_INCH
import org.openstrap.core.settings.UserProfile.Companion.KG_PER_LB
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt

/** Body measurement conversions. The profile is stored metric; imperial is only for entry and display. */
object Units {
    private const val TENTHS = 10

    fun kgToLb(kg: Float): Float = kg / KG_PER_LB
    fun lbToKg(lb: Float): Float = lb * KG_PER_LB

    /** 178 cm -> 5 ft 10 in (rounded to the nearest inch, never "5 ft 12 in"). */
    fun cmToFeetInches(cm: Int): Pair<Int, Int> {
        val inches = (cm / CM_PER_INCH).roundToInt()
        return inches / 12 to inches % 12
    }

    fun feetInchesToCm(feet: Int, inches: Int): Int = ((feet * 12 + inches) * CM_PER_INCH).roundToInt()

    /** A weight in whole tenths, as it is shown and picked: 78.44 is 784. */
    fun tenths(weight: Float): Int = (weight * TENTHS).roundToInt()

    /** What goes before the tenths in the phone's language: "." or ",". */
    fun decimalMark(locale: Locale = Locale.getDefault()): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

    /** "78.4 kg" or "172.8 lb", and "78 kg" when there are no tenths. */
    fun formatWeight(kg: Float, imperial: Boolean, strings: Strings = Strings.app): String {
        val t = tenths(if (imperial) kgToLb(kg) else kg)
        val number = if (t % TENTHS == 0) "${t / TENTHS}" else "${t / TENTHS}${decimalMark()}${t % TENTHS}"
        return strings.format(if (imperial) R.string.core_unit_lb else R.string.core_unit_kg, number)
    }

    fun formatHeight(cm: Int, imperial: Boolean, strings: Strings = Strings.app): String =
        if (imperial) {
            cmToFeetInches(cm).let { (ft, inch) -> strings.format(R.string.core_unit_feet_inches, ft, inch) }
        } else {
            strings.format(R.string.core_unit_cm, cm)
        }
}
