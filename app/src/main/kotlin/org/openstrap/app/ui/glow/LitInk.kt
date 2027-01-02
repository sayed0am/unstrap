package org.openstrap.app.ui.glow

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.openstrap.app.ui.glow.draw.GlowPalette
import org.openstrap.app.ui.theme.Ink

/**
 * The ink of secondary text (notes, units, labels, footnotes) on a lit card. The grey of a dark card ([Ink.Secondary],
 * 65% white) falls to 1.2 to 2.5:1 where the light is bright, so a lit card's secondary text is solid white: the most
 * contrast an ink can have on a light, and at least 4.5:1 on the card's body, which the luminance cap
 * ([GlowPalette.MID_MAX_LUMINANCE]) keeps dark enough for white. The very rim of a lime or mint light is brighter than
 * any white ink can meet, so text keeps off it. LitInkTest holds the numbers.
 */
internal object LitInk {
    val Secondary: Color = Ink.Primary

    /** The least contrast text needs against its backdrop (WCAG 1.4.3). */
    const val MIN_CONTRAST = 4.5f

    /** The contrast ratio of [ink] over the opaque [backdrop]. */
    fun contrast(ink: Color, backdrop: Color): Float {
        val a = ink.luminance()
        val b = backdrop.luminance()
        return (maxOf(a, b) + LUMINANCE_OFFSET) / (minOf(a, b) + LUMINANCE_OFFSET)
    }

    private const val LUMINANCE_OFFSET = 0.05f
}

/** The ink secondary text takes inside the card, or null on a grey card (then [GlowType.noteColor]). Set by a lit [HaloCard]. */
// Like LocalCardHero: every note, unit and label in the card reads it, and no caller could thread it through.
@Suppress("CompositionLocalAllowlist", "ComposeCompositionLocalUsage")
internal val LocalLitInk = compositionLocalOf<Color?> { null }
