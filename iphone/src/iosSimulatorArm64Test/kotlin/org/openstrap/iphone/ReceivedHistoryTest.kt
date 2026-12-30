package org.openstrap.iphone

import kotlinx.coroutines.test.runTest
import org.openstrap.core.strap.MinuteRecord
import kotlin.test.Test
import kotlin.test.assertEquals

class ReceivedHistoryTest {
    private val all = mutableMapOf<String, String>()
    private val saved = object : Saved {
        override fun get(name: String) = all[name]
        override fun set(name: String, value: String?) { if (value == null) all.remove(name) else all[name] = value }
    }

    private fun minutes(range: IntRange) = range.map { MinuteRecord(BASE + it * 60L, steps = 0, movement = 0, state = 0, heartRate = 60) }

    @Test
    fun aHoleInTheNightIsSeen() = runTest {
        val history = ReceivedHistory(saved)
        history.store(minutes(0..99))
        // The same minutes again, then a gap of 20.
        history.store(minutes(90..99) + minutes(120..179))
        for (read in listOf(history, ReceivedHistory(saved))) {
            assertEquals(160, read.minutesBetween(BASE, BASE + 180 * 60))
            assertEquals(listOf(BASE + 100 * 60 to 20), read.gaps(BASE, BASE + 180 * 60))
            assertEquals(BASE + 179 * 60, read.lastMinute)
        }
    }

    /** The last minute of an hour is the sign bit's neighbour in what is kept. */
    @Test
    fun everyMinuteOfAnHourCounts() = runTest {
        val history = ReceivedHistory(saved)
        for (minute in 0..59) {
            history.store(minutes(minute..minute))
            assertEquals(minute + 1, history.minutesBetween(BASE, BASE + 3600))
        }
    }

    @Test
    fun placesAreForgottenToo() = runTest {
        val history = ReceivedHistory(saved)
        history.setPlace("gdsp_1", 5)
        history.setPlace("gdsp_73", 6)
        assertEquals(6, ReceivedHistory(saved).place("gdsp_73"))
        history.clear()
        assertEquals(emptyMap(), all)
    }

    private companion object {
        /** On a whole hour. */
        const val BASE = 1_798_000_000L / 3600 * 3600
    }
}
