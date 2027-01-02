package org.openstrap.app.presentation

import org.openstrap.ui.presentation.BodySignalsCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.openstrap.core.scores.BodySignals

class BodySignalsCopyTest {
    @Test
    fun bodySignalsPushFollowsTheWellnessCopy() {
        assertEquals(
            "Several of your overnight signals (resting heart rate, skin temperature) have been outside your normal range for two nights or more. " +
                "This can happen with heavy training, alcohol, travel, poor sleep, or when your body is fighting something off. " +
                "An easier day may help. If you feel unwell, checking in with a healthcare professional may be helpful. " +
                "This is a wellness estimate, not a medical assessment.",
            BodySignalsCopy.pushText(listOf(BodySignals.Family.Cardiac, BodySignals.Family.Thermal), nights = 2),
        )
        val banned = listOf("illness", "infection", "fever", "covid", "abnormal", "diagnos")
        val texts = listOf(BodySignalsCopy.TITLE, BodySignalsCopy.SHORT, BodySignalsCopy.pushText(listOf(BodySignals.Family.Thermal), 1))
        texts.forEach { t -> banned.forEach { assertFalse("$it in $t", it in t.lowercase()) } }
    }
}
