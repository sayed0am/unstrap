package org.openstrap.ui.words

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The iPhone finds and reads the same words as Android. The simulator the tests run on is in English. */
class StringsTest {
    @Test
    fun theIphoneReadsEveryText() {
        assertTrue(Res.allStringResources.size > ENOUGH)
        Res.allStringResources.forEach { (name, text) -> assertTrue(Strings.app.get(text).isNotEmpty(), name) }
        Res.allPluralStringResources.forEach { (name, text) -> assertTrue(Strings.app.plural(text, 2).isNotEmpty(), name) }
    }

    @Test
    fun valuesGoWhereTheTextSays() {
        assertEquals("5′10″", Strings.app.format(Res.string.core_unit_feet_inches, 5, 10))
        assertEquals("1 year", Strings.app.plural(Res.plurals.you_profile_age, 1, 1))
        assertEquals("34 years", Strings.app.plural(Res.plurals.you_profile_age, 34, 34))
    }

    @Test
    fun numbersAreGroupedAndRounded() {
        assertEquals("2.5", Strings.app.number(2.45, 1))
        assertEquals("12,345", Strings.app.number(12_345.0, 0))
    }

    private companion object {
        const val ENOUGH = 3_000
    }
}
