@file:Suppress("TooManyFunctions", "MatchingDeclarationName") // As the shared side.

package org.openstrap.ui.presentation

import platform.Foundation.lowercaseStringWithLocale
import kotlin.concurrent.AtomicReference
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDiacriticInsensitiveSearch
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterRoundHalfUp
import platform.Foundation.NSString
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.decimalSeparator
import platform.Foundation.localeIdentifier
import platform.Foundation.localizedStandardCompare
import platform.Foundation.stringByFoldingWithOptions
import platform.Foundation.timeZoneForSecondsFromGMT
import platform.Foundation.uppercaseStringWithLocale

/** [id] is Apple's name for the language and region, such as "en_GB". Two of the same name are the same. */
actual class PhoneLocale internal constructor(internal val id: String) {
    internal val ns: NSLocale by lazy { NSLocale(localeIdentifier = id) }

    override fun equals(other: Any?): Boolean = other is PhoneLocale && other.id == id

    override fun hashCode(): Int = id.hashCode()
}

actual fun phoneLocale(): PhoneLocale = PhoneLocale(NSLocale.currentLocale.localeIdentifier)

/** The locale Apple keeps the same on every phone, for text a machine reads back. */
actual val PLAIN_LOCALE: PhoneLocale = PhoneLocale("en_US_POSIX")

actual fun wholeNumber(n: Long, locale: PhoneLocale, digits: Int): String =
    numbers(NumberLook(locale, minDigits = digits)).stringFromNumber(NSNumber(longLong = n)).orEmpty()

actual fun groupedNumber(n: Long, locale: PhoneLocale): String =
    numbers(NumberLook(locale, grouped = true)).stringFromNumber(NSNumber(longLong = n)).orEmpty()

actual fun decimalNumber(v: Double, places: Int, locale: PhoneLocale): String =
    numbers(NumberLook(locale, places = places)).stringFromNumber(NSNumber(double = v)).orEmpty()

actual fun LocalDate.written(pattern: String, locale: PhoneLocale): String =
    dates(pattern, locale).stringFromDate(moment { c ->
        c.year = year.toLong()
        c.month = month.number.toLong()
        c.day = day.toLong()
    })

actual fun LocalTime.written(pattern: String, locale: PhoneLocale): String =
    dates(pattern, locale).stringFromDate(moment { c ->
        c.year = ANY_YEAR
        c.hour = hour.toLong()
        c.minute = minute.toLong()
        c.second = second.toLong()
    })

actual fun DayOfWeek.written(length: NameLength, locale: PhoneLocale): String {
    val names = dates("", locale).run {
        when (length) {
            NameLength.Full -> weekdaySymbols
            NameLength.Short -> shortWeekdaySymbols
            NameLength.Narrow -> veryShortWeekdaySymbols
        }
    }
    // Apple's week starts on Sunday.
    return names[isoDayNumber % names.size] as String
}

@Suppress("CAST_NEVER_SUCCEEDS") // A Kotlin String is an NSString on the iPhone.
actual fun String.startUpper(locale: PhoneLocale): String =
    if (isEmpty()) this else (take(1) as NSString).uppercaseStringWithLocale(locale.ns) + drop(1)

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun String.lower(locale: PhoneLocale): String = (this as NSString).lowercaseStringWithLocale(locale.ns)

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun String.searchable(): String =
    (this as NSString).stringByFoldingWithOptions(NSDiacriticInsensitiveSearch, null).lowercase()

actual fun PhoneLocale.firstDay(): DayOfWeek {
    val calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    calendar.locale = ns
    // Apple counts from Sunday, which is 1.
    return DayOfWeek((calendar.firstWeekday.toInt() + DAYS_A_WEEK - 2) % DAYS_A_WEEK + 1)
}

actual fun decimalMark(locale: PhoneLocale): Char = locale.ns.decimalSeparator.single()

actual fun amPmNames(locale: PhoneLocale): List<String> = dates("", locale).run { listOf(AMSymbol, PMSymbol) }

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun nameOrder(): Comparator<String> = Comparator { a, b -> (a as NSString).localizedStandardCompare(b).toInt() }

private const val DAYS_A_WEEK = 7

private const val ANY_YEAR = 2001L

private val GMT = NSTimeZone.timeZoneForSecondsFromGMT(0)

/** A moment in GMT, which [dates] writes in GMT too, so no clock change can move it. */
private fun moment(fill: (NSDateComponents) -> Unit): NSDate {
    val calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    calendar.timeZone = GMT
    return checkNotNull(calendar.dateFromComponents(NSDateComponents().also(fill)))
}

private data class NumberLook(val locale: PhoneLocale, val places: Int = 0, val minDigits: Int = 1, val grouped: Boolean = false)

// Making a formatter is slow and a screen writes dozens of numbers, so each is built once. Apple's may be used from any
// thread. A map is swapped whole, never changed: two threads may build the same one, and either will do.
private val numberFormats = AtomicReference<Map<NumberLook, NSNumberFormatter>>(emptyMap())
private val dateFormats = AtomicReference<Map<Pair<String, PhoneLocale>, NSDateFormatter>>(emptyMap())

private fun numbers(look: NumberLook): NSNumberFormatter = numberFormats.value[look] ?: NSNumberFormatter().apply {
    locale = look.locale.ns
    numberStyle = NSNumberFormatterDecimalStyle
    usesGroupingSeparator = look.grouped
    minimumIntegerDigits = look.minDigits.toULong()
    minimumFractionDigits = look.places.toULong()
    maximumFractionDigits = look.places.toULong()
    roundingMode = NSNumberFormatterRoundHalfUp
}.also { numberFormats.value = numberFormats.value + (look to it) }

private fun dates(pattern: String, locale: PhoneLocale): NSDateFormatter = dateFormats.value[pattern to locale] ?: NSDateFormatter().apply {
    this.locale = locale.ns
    calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    timeZone = GMT
    dateFormat = pattern
}.also { dateFormats.value = dateFormats.value + (pattern to locale to it) }
