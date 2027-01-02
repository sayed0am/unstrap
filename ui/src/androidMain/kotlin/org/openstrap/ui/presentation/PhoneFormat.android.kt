@file:Suppress("TooManyFunctions") // As the shared side.

package org.openstrap.ui.presentation

import java.text.Collator
import java.text.DateFormatSymbols
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toKotlinDayOfWeek

actual typealias PhoneLocale = Locale

actual fun phoneLocale(): PhoneLocale = Locale.getDefault()

actual val PLAIN_LOCALE: PhoneLocale = Locale.ROOT

actual fun wholeNumber(n: Long, locale: PhoneLocale, digits: Int): String =
    String.format(locale, if (digits > 1) "%0${digits}d" else "%d", n)

actual fun groupedNumber(n: Long, locale: PhoneLocale): String = String.format(locale, "%,d", n)

actual fun decimalNumber(v: Double, places: Int, locale: PhoneLocale): String = String.format(locale, "%.${places}f", v)

actual fun LocalDate.written(pattern: String, locale: PhoneLocale): String = toJavaLocalDate().format(Formatters.of(pattern, locale))

actual fun LocalTime.written(pattern: String, locale: PhoneLocale): String = toJavaLocalTime().format(Formatters.of(pattern, locale))

actual fun DayOfWeek.written(length: NameLength, locale: PhoneLocale): String = toJavaDayOfWeek().getDisplayName(
    when (length) {
        NameLength.Full -> TextStyle.FULL
        NameLength.Short -> TextStyle.SHORT
        NameLength.Narrow -> TextStyle.NARROW
    },
    locale,
)

actual fun String.startUpper(locale: PhoneLocale): String = replaceFirstChar { it.titlecase(locale) }

actual fun String.lower(locale: PhoneLocale): String = lowercase(locale)

private val MARKS = Regex("\\p{Mn}+")

actual fun String.searchable(): String = Normalizer.normalize(this, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

actual fun PhoneLocale.firstDay(): DayOfWeek = WeekFields.of(this).firstDayOfWeek.toKotlinDayOfWeek()

actual fun decimalMark(locale: PhoneLocale): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

actual fun amPmNames(locale: PhoneLocale): List<String> = DateFormatSymbols.getInstance(locale).amPmStrings.toList()

actual fun nameOrder(): Comparator<String> = Collator.getInstance().let { c -> Comparator { a, b -> c.compare(a, b) } }

/**
 * Date and time formatters by pattern and locale, built once each. They write the locale's own digits
 * ([DecimalStyle.of]), so an Arabic phone's clocks and dates match its other numbers: a plain pattern would keep ASCII.
 */
private object Formatters {
    private val cache = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

    fun of(pattern: String, locale: Locale): DateTimeFormatter =
        cache.getOrPut(pattern to locale) { DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.of(locale)) }
}
