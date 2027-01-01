package org.openstrap.app.ui.glow

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.testing.ComposeRules
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A time between a row stepper's buttons stays whole, on one line, with large text too. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h900dp", fontScale = 1.3f)
class StepperTimeFitsTest {
    @get:Rule val rules = ComposeRules()
    private val compose get() = rules.compose

    @Test fun `the longest rest is one line with nothing cut`() {
        compose.setContent {
            HaloStepper("Less", "More", {}, {}, size = StepperSize.Row) { StepperNumber("4 min 45", null, size = StepperSize.Row) }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("4 min 45").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertEquals(1, text.lineCount)
        assertFalse(text.hasVisualOverflow)
    }
}
