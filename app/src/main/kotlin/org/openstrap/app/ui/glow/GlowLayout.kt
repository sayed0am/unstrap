package org.openstrap.app.ui.glow

import org.openstrap.app.ui.theme.Space
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * One set of shape and spacing rules for every card (spec 2.4), so their contents line up down the screen: one
 * corner, one inset from the edge on every tier, the same rhythm from title to number to chart. Cards take their
 * corners and padding from here, never a literal of their own.
 */
object GlowLayout {
    /** Space between the screen edge and a card. */
    val Gutter = Space.S16

    /**
     * Corners follow Airofit's rule, measured from its Behance screens on 15 Nov 2026 and made a step rounder by the user:
     * a squircle whose radius is [CORNER_PERCENT] of the shape's shorter side, at [SMOOTHING] (the library's 0 to 100,
     * how far the curve reaches into the straight edge), and never more than a cap so a tall list stays a card. A
     * 170 dp hero gets 60 dp, a half-width tile 63 dp, anything taller than about 183 dp gets 64 dp.
     */
    const val CORNER_PERCENT = 36
    const val SMOOTHING = 65
    private const val PERCENT = 100f

    /** A card's corner in px for a card of [size], for code that draws the outline itself. */
    fun cornerPx(size: Size, density: Density): Float =
        minOf(size.minDimension * CardTuning.corner / PERCENT, with(density) { CardTuning.cornerCap.dp.toPx() })

    /**
     * A fixed corner for what has no card of its own to measure: home screen widgets and strips drawn piece by piece.
     * Cards themselves use [CardShape].
     */
    val CardCorner = 36.dp
    val CardShape: Shape get() = CardTuning.shape
    /** Sport tiles, chart pills, text fields and panels inside a card: the same rule as a card. */
    val TileCorner = 27.dp
    val TileShape: Shape get() = CardShape
    /** The other corners (sheet, inner, chip, pip, pill) are in ui/theme/Scale.kt (`Corner`). Only cards are squircles. */

    /** From a card's edge to its content, on every side and every tier. */
    val CardInset = Space.S20
    /** Above and below each list row; the panel adds the rest of [CardInset] at its top and bottom. */
    val RowPadding = Space.S12

    /** A chart's grid and other hairlines inside a card: white at 8% (spec 2.2, 2.7). */
    const val HairlineAlpha = 0.08f
    /**
     * The 1 dp edge round a card or list panel: white at 12%, a little over [HairlineAlpha] so a dark card still
     * reads against the black page on an OLED screen. What's inside the card (grid, dividers) stays fainter than it.
     */
    const val CardEdgeAlpha = 0.12f
    /** The divider between a list's rows: white at 6%. */
    const val DividerAlpha = 0.06f

    /** Title row to the hero number. */
    val TitleGap = Space.S12
    /** Every chart in a card has the same height, axis labels included. */
    val ChartHeight = 116.dp
    /** From this width (an unfolded foldable, a tablet, a phone on its side) the dashboards use two columns. */
    val TwoColumnWidth = 600.dp
    /** The widest a tab's two columns get together (spec 2.4 Unfolded); past it the content is centred. */
    val MaxContentWidth = 960.dp
    /** The side gutter on two columns (spec 2.4 Unfolded). */
    val UnfoldedGutter = Space.S24
    /**
     * The widest a page over a tab gets (spec 2.4 Unfolded): You, the Strap page and what they open, Ready, the sport
     * picker, Add a workout, a detail that isn't beside its tab. One centred column; a sheet is no wider either.
     */
    val PageMaxWidth = 600.dp
    /** Space between the two columns: the same as between cards in a column. */
    val ColumnGap = Space.S12
    /**
     * A dashboard's side gutter at [width]: on two columns [UnfoldedGutter], growing past it so the content is at most
     * [MaxContentWidth] and centred; on a phone [Gutter], 16 dp at every phone width.
     */
    fun dashboardGutter(width: Dp): Dp = when {
        width >= TwoColumnWidth -> maxOf(UnfoldedGutter, (width - MaxContentWidth) / 2)
        else -> Gutter
    }

    /**
     * The narrowest a Small gets (spec 2.4): about its width two across on a folded phone, (411 - 40 - 12) / 2, so
     * its title ("Active minutes") stays on one line and its note on two at most.
     */
    val SmallMinWidth = 176.dp

    /**
     * Whether each column of a two-column dashboard [width] wide holds a row of Smalls (two across, or a Tall beside
     * two) with each Small at least [SmallMinWidth]. When it doesn't (the Fold's inner screen), a row of Smalls spans
     * both columns instead of being squeezed into one.
     */
    fun smallsFitColumn(width: Dp): Boolean {
        val column = (width - dashboardGutter(width) * 2 - ColumnGap) / 2
        return GlowGrid.unitWidthIn(column) >= SmallMinWidth
    }

    /** Whether a dashboard [width] wide spans its rows of Smalls across both columns ([smallsFitColumn]). */
    fun smallsAcross(width: Dp): Boolean = width >= TwoColumnWidth && !smallsFitColumn(width)

    /**
     * The side padding that keeps a page's content in one centred column [column] wide at most (spec 2.4 Unfolded),
     * [gutter] inside it: just [gutter] on a phone, more on a wider screen.
     */
    fun pageSide(width: Dp, column: Dp, gutter: Dp): Dp =
        if (column == Dp.Unspecified) gutter else maxOf(gutter, (width - column) / 2 + gutter)

    /**
     * Which column each block of a two-column run goes in, by the blocks' measured heights (spec 2.4 Unfolded):
     * [left] and [right] as given, except that when one column ends well below the other, its last block moves to
     * the foot of the shorter one if that brings their ends closer. One move only, so the order stays close to the
     * phone's; a block is a whole grid row, so a pair is never split. Returns the blocks' indices per column, left
     * then right, counting [left]'s first and then [right]'s.
     */
    fun balanceColumns(left: List<Int>, right: List<Int>, gap: Int): Pair<List<Int>, List<Int>> {
        val l = left.indices.toMutableList()
        val r = right.indices.map { it + left.size }.toMutableList()
        val heights = left + right
        fun height(col: List<Int>) = col.sumOf { heights[it] } + gap * (col.size - 1).coerceAtLeast(0)
        val diff = height(l) - height(r)
        val (tall, short) = if (diff > 0) l to r else r to l
        if (tall.size > 1) {
            val moved = tall.last()
            val after = (height(tall) - heights[moved] - gap) - (height(short) + heights[moved] + gap)
            if (kotlin.math.abs(after) < kotlin.math.abs(diff)) { tall.removeAt(tall.lastIndex); short += moved }
        }
        return l to r
    }
}

