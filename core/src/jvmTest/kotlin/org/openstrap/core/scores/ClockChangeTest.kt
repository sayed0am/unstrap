package org.openstrap.core.scores

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.datetime.toKotlinTimeZone

/** A clock time is the same moment as java.time says, on the days the clocks change too. */
class ClockChangeTest {
    @Test
    fun aClockTimeIsTheMomentJavaSaysItIs() {
        for (name in listOf("Europe/Berlin", "America/New_York", "Asia/Dubai", "Africa/Cairo", "Australia/Lord_Howe")) {
            val zone = ZoneId.of(name)
            var t = java.time.LocalDate.of(2026, 1, 1).atStartOfDay()
            while (t.year == 2026) {
                assertEquals(t.atZone(zone).toEpochSecond(), t.toKotlinLocalDateTime().epochSeconds(zone.toKotlinTimeZone()), "$name $t")
                t = t.plusMinutes(30)
            }
        }
    }
}
