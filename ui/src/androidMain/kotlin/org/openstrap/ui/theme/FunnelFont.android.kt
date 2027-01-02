package org.openstrap.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import org.openstrap.ui.R

internal actual fun funnelFont(face: FunnelFace, weight: Int): Font = Font(
    when (face) {
        FunnelFace.Display -> R.font.funnel_display
        FunnelFace.Sans -> R.font.funnel_sans
    },
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)
