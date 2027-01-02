package org.openstrap.app.ui.glow

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import org.openstrap.app.ui.glow.draw.DotSize

/**
 * The sizes of the one big number the boards draw in Doto 700 (workout rules section 3, detail rules, boards HaloRecovery,
 * HaloTodayMidday, HaloDetailSteps, HaloLiveRun, HaloSummaryRun, HaloGoalMoment). [doto] is the board's font size in px.
 * [dot] is the DotSpec dot that stands in for it: the 5 by 7 matrix is 9.28 dots tall, and Doto's digits are about 0.7 em
 * tall, so dot = 0.7 * doto / 9.28. Widgets share DotSpec, so the number can't drift from them.
 */
@Suppress("MagicNumber") // each size is the board's Doto size, named by its entry
enum class BigNumber(val doto: Int) {
    /** Doto 120: the heart rate on the Fold half open, read from across a room (no board, the size it had before Halo). */
    Tabletop(120),

    /** Doto 76: the live workout's number (board HaloLiveRun). */
    Live(76),

    /** Doto 72: a detail's header number and a summary's (boards HaloDetailSteps, HaloSummaryRun). */
    Detail(72),

    /** Doto 68: the Today hero (board HaloTodayMidday). */
    Hero(68),

    /** Doto 64: a hero on Recovery, a ready screen's goal, a moment's figure (boards HaloRecovery, HaloGoalMoment). */
    Feature(64),

    /** Doto 52: a detail's score in its arc, a second card (boards HaloDetailRecovery, HaloRecovery). */
    Second(52),

    /** Doto 44: a lit tile's number (board HaloTodayMidday), "3 of 4" beside a ring. */
    Tile(44),

    /** Doto 40: a small card's number (board HaloRecovery). */
    Small(40),

    /** Doto 36: a grey Small's number (boards HaloActivity, HaloTodayWaking). A lit Small keeps [Tile]. */
    GreySmall(36),
    ;

    /** The DotSpec dot, in dp, that matches the board's Doto size. */
    val dot: Float get() = doto * DIGIT_EM / DotSize.ROWS_IN_DOTS

    companion object {
        /** A Doto digit's height as a share of its font size. An estimate: no Doto file is in the repo. */
        const val DIGIT_EM = 0.7f
    }
}

/**
 * The one big number of a screen, drawn in DotSpec dots at the boards' Doto size for [size]. Use this, not DotMatrixText
 * with a DotSize, on every Halo screen. One per screen: the Today hero, a detail's header, a live workout's hero, a
 * summary's, a goal moment's. Everything else is [GlowType.figure] or plain text. With a [fitWidth] a number wider than
 * it shrinks to fit, never grows past [size].
 */
@Composable
fun BigNumberText(text: String, size: BigNumber, modifier: Modifier = Modifier, color: Color = Color.White, fitWidth: Dp = Dp.Unspecified) {
    val base = size.dot / DotSize.Detail.dot.value
    val scale = if (fitWidth == Dp.Unspecified) base else minOf(base, fitWidth / dotTextWidth(text, DotSize.Detail))
    DotMatrixText(text, modifier, dot = DotSize.Detail, color = color, scale = scale)
}
