package org.openstrap.app.ui.glow.live

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.data.WorkoutRecorder
import org.openstrap.app.data.db.AppWorkout
import org.openstrap.app.data.db.AppWorkoutSet
import org.openstrap.app.device.ConnectionState
import org.openstrap.app.device.WorkoutState
import org.openstrap.app.testing.ComposeRules
import org.openstrap.app.ui.components.GlassHost
import org.openstrap.app.ui.components.LocalGlassHost
import org.openstrap.app.ui.theme.OpenStrapTheme
import org.openstrap.app.ui.workout.ZoneSeconds
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The log card's weight: tapped, it opens wheels, and what they give is what gets saved. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h900dp", fontScale = 1.3f)
class SetWeightTest {
    @get:Rule val rules = ComposeRules()
    private val compose get() = rules.compose
    private var saved: Float? = null

    private fun logCard(kg: Float) {
        val sets = listOf(
            AppWorkoutSet(0, 0, 10, end = 50, restEnd = 90, exercise = "Squat", reps = 8, weightKg = kg),
            AppWorkoutSet(0, 1, 100, end = 140, exercise = "Squat"),
        )
        val workout = AppWorkout(start = 0, end = null, sportType = 52, rest = "90:0")
        val r = WorkoutState.Recording(workout, 186, sets = sets, exercise = "Squat", logSets = true)
        val host = GlassHost()
        compose.setContent {
            OpenStrapTheme {
                CompositionLocalProvider(LocalGlassHost provides host, LocalInspectionMode provides true) {
                    Box(Modifier.fillMaxSize()) {
                        GlowWorkoutLiveScreen(
                            r, null, emptyList(), WorkoutRecorder.Stats(0, 0, 0), ZoneSeconds(listOf(0, 0, 0, 0, 0)),
                            ConnectionState.Disconnected, PaddingValues(), {}, {}, {}, {}, {}, {},
                            onLogSet = { _, _, _, picked -> saved = picked },
                        )
                        host.layers.forEach { layer -> key(layer) { layer.content.value() } }
                    }
                }
            }
        }
    }

    @Test fun `the wheels set a weight the steps can't reach`() {
        logCard(70f)
        compose.onNodeWithText("70").performClick()
        compose.onNode(hasScrollToIndexAction() and hasContentDescription("Whole number")).performScrollToIndex(61)
        compose.onNode(hasScrollToIndexAction() and hasContentDescription("Fraction")).performScrollToIndex(1)
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(61.25f, saved)
    }

    @Test fun `wheels left alone keep the weight as it was`() {
        logCard(62.3f)
        compose.onNodeWithText("62.3").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(62.3f, saved)
    }

    @Test fun `a long weight stays whole with large text`() {
        logCard(122.75f)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("122.75", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }
}
