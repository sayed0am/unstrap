@file:Suppress("TooManyFunctions") // Each is one way to write a number or a date, and they belong together.

package org.openstrap.ui.presentation

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * The language and region a number or a date is written in: Android's own Locale, so its tests can hand one in, and the
 * iPhone's NSLocale.
 */
expect class PhoneLocale

/** The phone's own. */
expect fun phoneLocale(): PhoneLocale

/** No language: ASCII digits and a dot decimal mark, for text drawn in the dot font and text read back as written. */
expect val PLAIN_LOCALE: PhoneLocale

/** [n] in [locale]'s digits with at least [digits] of them, zeros in front: "7", or "07" with two. */
expect fun wholeNumber(n: Long, locale: PhoneLocale = phoneLocale(), digits: Int = 1): String

fun wholeNumber(n: Int, locale: PhoneLocale = phoneLocale(), digits: Int = 1): String = wholeNumber(n.toLong(), locale, digits)

/** [n] with [locale]'s thousands marks: "23,410", "23.410" in German. */
expect fun groupedNumber(n: Long, locale: PhoneLocale = phoneLocale()): String

/** [v] with exactly [places] decimals, a half rounded up, and no thousands marks: "1.4", "1,4" in German. */
expect fun decimalNumber(v: Double, places: Int, locale: PhoneLocale = phoneLocale()): String

fun decimalNumber(v: Float, places: Int, locale: PhoneLocale = phoneLocale()): String = decimalNumber(v.toDouble(), places, locale)

/** [parts], whole numbers, as a clock: the first as it is, the others in two digits: "5:07", "1:02:03". */
fun clockNumber(locale: PhoneLocale, vararg parts: Number): String =
    parts.withIndex().joinToString(":") { (i, n) -> wholeNumber(n.toLong(), locale, if (i == 0) 1 else 2) }

/** This date by a [pattern] of Unicode's letters, which both phones read the same way: "EEE d MMM" is "Tue 21 Oct". */
expect fun LocalDate.written(pattern: String, locale: PhoneLocale = phoneLocale()): String

/** This time by a [pattern]: "HH:mm", "h:mm a". */
expect fun LocalTime.written(pattern: String, locale: PhoneLocale = phoneLocale()): String

/** How long a weekday's name is written: "Tuesday", "Tue" or "T". */
enum class NameLength { Full, Short, Narrow }

expect fun DayOfWeek.written(length: NameLength, locale: PhoneLocale = phoneLocale()): String

/** This with its first letter as a title in [locale] has it. */
expect fun String.startUpper(locale: PhoneLocale = phoneLocale()): String

/** This in lowercase with accents and other marks taken off, so "Résting" and "resting" are found as the same word. */
expect fun String.searchable(): String

/** The first day of the week where [this] is from: Monday in most of the world, Sunday in the US. */
expect fun PhoneLocale.firstDay(): DayOfWeek

/** All of it in small letters, as [locale] writes them. */
expect fun String.lower(locale: PhoneLocale = phoneLocale()): String

/** What goes before the tenths in [locale]: "." or ",". */
expect fun decimalMark(locale: PhoneLocale = phoneLocale()): Char

/** What [locale] writes for the morning and the afternoon on a 12 hour clock: "AM" and "PM". */
expect fun amPmNames(locale: PhoneLocale = phoneLocale()): List<String>

/** Names as the phone's language sorts them, É next to E. */
expect fun nameOrder(): Comparator<String>
