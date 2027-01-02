package org.openstrap.app.ui.glow

import androidx.compose.ui.unit.dp
import org.openstrap.app.ui.theme.IconSize
import org.openstrap.app.ui.theme.Space

/** The frame's and the header's measurements. */
internal object PageSpec {
    /** Screen edge to content, on every page at every phone width. */
    val Gutter = Space.S16

    /** Above the first block, under the status bar, and past the last one, over the tab bar. */
    val Top = Space.S4
    val Bottom = Space.S24

    /** A workout page starts a little lower, and ends this far above the screen's foot without pinned buttons. */
    val WorkoutTop = Space.S8
    val WorkoutEnd = Space.S16

    /** The header: 48 high (60 on a tab, which carries the strap pill and the day's peeks), 96 / 1fr / 96 columns. */
    val HeaderHeight = 48.dp
    val TabHeaderHeight = 60.dp
    val HeaderSide = 96.dp

    /** A detail's side columns: its back and (i), 44 dp each, and a gap, so a long metric name keeps its room. */
    val HeaderSideDetail = 52.dp

    /** The header's side buttons, 44 across. */
    val HeaderButton = IconSize.TileM

    /** The caret after a title that switches the page, and its gap. */
    val Caret = 12.dp
    val CaretGap = Space.S8
}
