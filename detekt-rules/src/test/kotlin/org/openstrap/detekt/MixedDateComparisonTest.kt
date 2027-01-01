package org.openstrap.detekt

import dev.detekt.api.Config
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import org.junit.Assert.assertEquals
import org.junit.Test

class MixedDateComparisonTest {
    private fun findings(body: String): Int = MixedDateComparison(Config.empty).lintWithContext(
        ENVIRONMENT,
        """
        import kotlinx.datetime.toJavaLocalDate

        class Row(val day: kotlinx.datetime.LocalDate, val bpm: Int)

        fun check(rows: List<Row>, row: Row, d: java.time.LocalDate, maybe: java.time.LocalDate?): Any? = $body
        """.trimIndent(),
    ).size

    @Test fun `the line that hid the resting heart rate is found, and its fix isn't`() {
        assertEquals(1, findings("rows.firstOrNull { it.day == d }?.bpm"))
        assertEquals(0, findings("rows.firstOrNull { it.day.toJavaLocalDate() == d }?.bpm"))
    }

    @Test fun `every way of comparing is found, either way round`() {
        assertEquals(1, findings("d == row.day"))
        assertEquals(1, findings("row.day != maybe"))
        assertEquals(1, findings("row.day.equals(d)"))
        assertEquals(1, findings("maybe?.equals(row.day)"))
        assertEquals(1, findings("when (d) { row.day -> 1; else -> 2 }"))
    }

    /** What a Java method returns may be null as far as Kotlin knows, a type of its own. The resting heart rate's line had one. */
    @Test fun `a date from a Java call is found`() {
        assertEquals(1, findings("rows.firstOrNull { it.day == d.minusDays(1) }"))
        assertEquals(1, findings("rows.map { it.day } == (0L..6L).map { d.minusDays(it) }"))
        assertEquals(0, findings("rows.firstOrNull { it.day.toJavaLocalDate() == d.minusDays(1) }"))
    }

    @Test fun `dates inside lists and pairs are found`() {
        assertEquals(1, findings("rows.map { it.day } == listOf(d)"))
        assertEquals(1, findings("(row.day to 1) == (d to 1)"))
    }

    /** The replay of past days looked its strap rows up with the last of these, and found none. */
    @Test fun `looking a date up among dates of the other kind is found`() {
        assertEquals(1, findings("rows.associateBy { it.day as Any? }[row.day] ?: row.day.let { maybe ?: row.day }"))
        assertEquals(1, findings("rows.associateBy { it.day.toJavaLocalDate() }[maybe?.let { row.day } ?: d]"))
        assertEquals(0, findings("rows.associateBy { it.day.toJavaLocalDate() }[maybe ?: d]"))
        assertEquals(0, findings("rows.associateBy { it.day }[row.day]?.bpm ?: 0"))
        assertEquals(0, findings("d in rows.map { it.day.toJavaLocalDate() }"))
    }

    @Test fun `dates of one kind, null and other types are left alone`() {
        assertEquals(0, findings("row.day == rows.first().day"))
        assertEquals(0, findings("d == maybe"))
        assertEquals(0, findings("maybe == null"))
        assertEquals(0, findings("rows == listOf(row)"))
        assertEquals(0, findings("row.bpm == 60"))
        assertEquals(0, findings("when (row.bpm) { 60 -> d; else -> null }"))
    }

    private companion object {
        val ENVIRONMENT = createEnvironment()
    }
}
