package org.openstrap.app.testing

import org.openstrap.core.scores.epochSeconds
import org.openstrap.core.today.PhoneClock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.junit.rules.ExternalResource
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import java.util.Locale
import java.util.TimeZone as JavaTimeZone

/**
 * A clock that stays where it is put. Production code reads time as epoch seconds passed in (`now: Long`) or from
 * `Clock.System.now()`, so this hands out both: [now] for the first and [phoneClock] for what asks the phone's clock.
 */
class FixedClock(var instant: Instant = Instant.parse("2026-01-15T12:00:00Z"), val zone: TimeZone = TimeZone.UTC) {
    /** Epoch seconds. */
    val now: Long get() = instant.epochSeconds
    val today: LocalDate get() = instant.toLocalDateTime(zone).date
    val phoneClock: PhoneClock get() = PhoneClock({ instant }, { zone })

    fun advance(by: Duration) {
        instant += by
    }
}

/** Runs each test in [locale], then puts the JVM's default locale back, so copy tests pass on any machine. */
class LocaleRule(private val locale: Locale = Locale.US) : ExternalResource() {
    private lateinit var saved: Triple<Locale, Locale, Locale>

    override fun before() {
        saved = Triple(Locale.getDefault(), Locale.getDefault(Locale.Category.FORMAT), Locale.getDefault(Locale.Category.DISPLAY))
        Locale.setDefault(locale)
    }

    override fun after() {
        Locale.setDefault(saved.first)
        Locale.setDefault(Locale.Category.FORMAT, saved.second)
        Locale.setDefault(Locale.Category.DISPLAY, saved.third)
    }
}

/** Runs each test in [zone], then puts the JVM's default time zone back. */
class ZoneRule(private val zone: TimeZone = TimeZone.UTC) : ExternalResource() {
    private lateinit var saved: JavaTimeZone

    override fun before() {
        saved = JavaTimeZone.getDefault()
        JavaTimeZone.setDefault(JavaTimeZone.getTimeZone(zone.id))
    }

    override fun after() = JavaTimeZone.setDefault(saved)
}
