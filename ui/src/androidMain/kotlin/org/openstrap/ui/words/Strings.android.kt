package org.openstrap.ui.words

import java.util.Locale
import java.util.ServiceLoader

internal actual fun testStrings(): Strings? =
    ServiceLoader.load(Strings::class.java, Strings::class.java.classLoader).firstOrNull()

internal actual fun decimalNumber(value: Double, decimals: Int): String =
    String.format(Locale.getDefault(), "%,.${decimals}f", value)
