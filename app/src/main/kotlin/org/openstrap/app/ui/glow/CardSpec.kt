package org.openstrap.app.ui.glow

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openstrap.app.ui.theme.Inset
import org.openstrap.app.ui.theme.Space

/** The card's measurements. The corner and the padding follow the card rule in [CardTuning]. */
internal object CardSpec {
    /** The corner: 36% of the card's shorter side, at most 64 ([CardTuning]). */
    const val CORNER_PERCENT = CardTuning.CORNER
    val CornerCap = CardTuning.CORNER_CAP.dp

    /** One smoothing for every card (it was 55 on grey and lit cards and 65 on [GlowLayout.CardShape]). */
    const val SMOOTHING = GlowLayout.SMOOTHING

    /** Between the blocks of a free card. */
    val Gap = Space.S12

    /** The fixed sizes' least heights. */
    val SmallHeight = 200.dp
    val WideHeight = 160.dp
    val StripHeight = 64.dp

    /** An outline card's ring. */
    val OutlineWidth = 1.5.dp

    /** From the card's edge to its content: 16 plus 15% of the card's own corner, so 22 to 26 ([Inset.card]). */
    fun inset(cornerDp: Float): Dp = Inset.card(cornerDp)

    /** A strip's sides: the inset of a card as high as a strip. Above and below its words it keeps [StripPad]. */
    val StripInset: Dp get() = inset(StripHeight.value * CORNER_PERCENT / PERCENT)
    val StripPad = Space.S12

    private const val PERCENT = 100f
}
