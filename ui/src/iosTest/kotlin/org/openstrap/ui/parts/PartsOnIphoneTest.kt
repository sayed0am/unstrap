package org.openstrap.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import org.openstrap.ui.drawing.GlowStyle
import org.openstrap.ui.drawing.LocalPlainNumbers
import org.openstrap.ui.drawing.chart
import org.openstrap.ui.theme.MetricColors
import org.openstrap.ui.theme.OpenStrapTheme
import platform.posix.usleep
import kotlin.test.Test
import kotlin.test.assertTrue

/** What only an iPhone draws its own way: a card's light, the plain digits and the moving border, by their pixels. */
class PartsOnIphoneTest {
    /** [content] on black, [WIDTH] by [HEIGHT] px at 3 px a dp, once [done] or after a few seconds. */
    private fun draw(done: (PixelMap) -> Boolean, content: @Composable () -> Unit): PixelMap {
        val scene = ImageComposeScene(WIDTH, HEIGHT, Density(3f)) {
            OpenStrapTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { content() } }
        }
        var frame = 0L
        while (true) {
            val pixels = scene.render(frame * FRAME_NANOS).toComposeImageBitmap().toPixelMap()
            if (done(pixels) || frame > FRAMES) return pixels.also { scene.close() }
            frame++
            // The light is drawn on another thread, in real time.
            usleep(FRAME_MICROS)
        }
    }

    private fun PixelMap.count(test: (Color) -> Boolean): Int = (0 until height step 3).sumOf { y -> (0 until width step 3).count { test(this[it, y]) } }

    @Test
    fun aLitCardGlowsAtItsEdgeRoundADarkCore() {
        fun glows(p: PixelMap) = p[WIDTH / 2, 8].red > 0.5f && p[WIDTH / 2, p.height / 2].red < 0.35f
        val pixels = draw(::glows) { HaloCard(Modifier.fillMaxSize(), CardTone.Lit(GlowStyle.chart(MetricColors.heart))) {} }
        assertTrue(glows(pixels), "edge ${pixels[WIDTH / 2, 8]}, core ${pixels[WIDTH / 2, pixels.height / 2]}")
    }

    @Test
    fun plainDigitsShow() {
        fun shown(p: PixelMap) = p.count { it == Color.White } > 50
        val pixels = draw(::shown) { CompositionLocalProvider(LocalPlainNumbers provides true) { HeroValue("72", "") } }
        assertTrue(shown(pixels), "no digits")
    }

    @Test
    fun theMovingBorderHasItsColours() {
        fun coloured(p: PixelMap) = p.count { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) > 0.15f } > 5
        val pixels = draw(::coloured) { HaloCard(Modifier.fillMaxSize().movingBorder()) {} }
        assertTrue(coloured(pixels), "no colour round the card")
    }

    private companion object {
        const val WIDTH = 900
        const val HEIGHT = 480
        const val FRAMES = 150L
        const val FRAME_NANOS = 33_000_000L
        const val FRAME_MICROS = 33_000u
    }
}
