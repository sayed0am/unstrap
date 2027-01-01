package org.openstrap.core.scores

import kotlin.test.Test

class PhoneLogTest {
    /** A wrong format for the text would stop the app here. */
    @Test
    fun aWarningWithAnySignsInItIsWritten() = logWarning("100% of %@ and %s, caf\u00e9")
}
