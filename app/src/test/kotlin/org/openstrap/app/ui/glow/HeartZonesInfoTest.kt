package org.openstrap.app.ui.glow

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.data.HeartZones
import org.openstrap.app.data.MaxHeartRate
import org.openstrap.app.data.Recovery
import org.openstrap.app.data.maxHeartRate
import org.openstrap.app.testing.ComposeRules
import org.openstrap.app.ui.components.GlassHost
import org.openstrap.app.ui.components.LocalGlassHost
import org.openstrap.app.ui.theme.OpenStrapTheme
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Heart rate zones page's (i): what it says about the zones and the max, and when it can be opened. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h1600dp")
class HeartZonesInfoTest {
    @get:Rule val rules = ComposeRules()
    private val compose get() = rules.compose

    private fun open(max: MaxHeartRate?, zones: HeartZones = HeartZones.STANDARD) {
        val host = GlassHost()
        compose.setContent {
            OpenStrapTheme {
                CompositionLocalProvider(LocalGlassHost provides host) {
                    Box {
                        HeartZonesScreen(max, zones, PaddingValues(), {}, {}, {})
                        host.layers.forEach { layer -> key(layer) { layer.content.value() } }
                    }
                }
            }
        }
    }

    private fun tapInfo() = compose.onNodeWithContentDescription("About heart rate zones").performClick()

    @Test fun `it opens from the (i) and says how the zones and the max are worked out`() {
        open(MaxHeartRate(187, MaxHeartRate.Source.Age))
        compose.onNodeWithText("How zones work").assertDoesNotExist()
        tapInfo()
        compose.onNodeWithText("The usual ones start at 50, 60, 70, 80 and 90%.", substring = true).assertExists()
        compose.onNodeWithText("such as Karvonen's, which also counts in resting heart rate", substring = true).assertExists()
        compose.onNodeWithText("with Tanaka's formula, $FORMULA.", substring = true).assertExists()
        compose.onNodeWithText("it uses the max heart rate the strap has saved", substring = true).assertExists()
        compose.onNodeWithText("its zones are worked out with the strap's max heart rate", substring = true).assertExists()
    }

    @Test fun `only the formula stands out from the words around it`() {
        open(MaxHeartRate(187, MaxHeartRate.Source.Age))
        tapInfo()
        val text = compose.onNodeWithText(FORMULA, substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(listOf(FORMULA), text.spanStyles.map { text.text.substring(it.start, it.end) })
    }

    @Test fun `Close puts it away`() {
        open(MaxHeartRate(187, MaxHeartRate.Source.Age))
        tapInfo()
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("How zones work").assertCountEquals(0)
    }

    @Test fun `it opens before a max is worked out`() {
        open(null)
        tapInfo()
        compose.onNodeWithText("How zones work").assertExists()
    }

    @Test fun `moved zones don't change what it calls the usual ones`() {
        open(MaxHeartRate(192, MaxHeartRate.Source.Set), HeartZones.STANDARD.withStart(1, 120, 192))
        tapInfo()
        compose.onNodeWithText("start at 50, 60, 70, 80 and 90%.", substring = true).assertExists()
    }

    /** The sheet writes the formula out, so a change to it has to reach the words. */
    @Test fun `the formula it gives is the one in use`() {
        for (age in listOf(20, 30, 60)) assertEquals(208f - 0.7f * age, Recovery.maxHeartRate(age), 0.01f)
    }

    private companion object {
        /** Its no-break spaces keep it on one line. */
        const val FORMULA = "208\u00A0−\u00A00.7\u00A0×\u00A0age"
    }
}
