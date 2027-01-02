package org.openstrap.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.coroutines.runBlocking
import org.openstrap.ui.words.Res

internal actual fun funnelFont(face: FunnelFace, weight: Int): Font {
    val file = when (face) {
        FunnelFace.Display -> "font/funnel_display.ttf"
        FunnelFace.Sans -> "font/funnel_sans.ttf"
    }
    return Font(
        identity = "$file $weight",
        getData = { runBlocking { Res.readBytes(file) } },
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )
}
