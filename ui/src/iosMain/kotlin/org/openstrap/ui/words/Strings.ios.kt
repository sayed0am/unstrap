package org.openstrap.ui.words

import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterRoundHalfUp

internal actual fun testStrings(): Strings? = null

internal actual fun decimalNumber(value: Double, decimals: Int): String {
    val format = NSNumberFormatter()
    format.numberStyle = NSNumberFormatterDecimalStyle
    format.minimumFractionDigits = decimals.toULong()
    format.maximumFractionDigits = decimals.toULong()
    format.roundingMode = NSNumberFormatterRoundHalfUp
    return checkNotNull(format.stringFromNumber(NSNumber(double = value)))
}
