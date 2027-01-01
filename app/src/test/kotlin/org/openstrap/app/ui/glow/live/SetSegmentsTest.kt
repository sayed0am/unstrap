package org.openstrap.app.ui.glow.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.testing.ComposeRules
import org.openstrap.app.ui.theme.OpenStrapTheme
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A segment for each set while they fit side by side, then one unbroken bar. Read from the pixels drawn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SetSegmentsTest {
    @get:Rule val rules = ComposeRules()
    private val compose get() = rules.compose

    /** The separate drawn stretches along the middle of the bar for a plan of [target] sets. */
    private fun pieces(target: Int): Int {
        compose.setContent {
            OpenStrapTheme { Box(Modifier.testTag("bar").background(Color.Black).padding(vertical = 8.dp)) { SetSegments(3, target) } }
        }
        val pixels = compose.onNodeWithTag("bar").captureToImage().toPixelMap()
        val drawn = (0 until pixels.width).map { pixels[it, pixels.height / 2] != Color.Black }
        return drawn.indices.count { drawn[it] && (it == 0 || !drawn[it - 1]) }
    }

    @Test fun `up to 30 sets each has its own segment`() = assertEquals(30, pieces(30))

    @Test fun `31 sets are one bar`() = assertEquals(1, pieces(31))

    @Test fun `100 sets are one bar`() = assertEquals(1, pieces(100))
}
