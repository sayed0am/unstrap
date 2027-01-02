package org.openstrap.ui.drawing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.openstrap.ui.theme.FunnelFace
import org.openstrap.ui.theme.funnelFont

private val PlainDigits = FontFamily(funnelFont(FunnelFace.Display, PLAIN_WEIGHT))

@Composable
internal actual fun PlainNumber(text: String, box: DotLayout, color: Color, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val line = remember(measurer, density, text, box.width, box.height, color) { plainLine(measurer, density, plainText(text), box, color) }
    Canvas(
        modifier
            .size(with(density) { line.size.width.toDp() }, box.height.dp)
            .semantics { contentDescription = text },
    ) {
        val overshoot = line.layoutInput.style.fontSize.toPx() * OVERSHOOT_EM
        drawText(line, topLeft = Offset(0f, size.height - overshoot - line.firstBaseline))
    }
}

/** [text] on one line with digits [box]'s height, shrunk where wider than it. */
private fun plainLine(measurer: TextMeasurer, density: Density, text: String, box: DotLayout, color: Color): TextLayoutResult =
    with(density) {
        fun line(px: Float) = measurer.measure(
            text,
            TextStyle(
                color = color, fontSize = px.toSp(), fontFamily = PlainDigits, fontWeight = FontWeight(PLAIN_WEIGHT),
                fontFeatureSettings = TABULAR,
            ),
            softWrap = false, maxLines = 1, density = density,
        )
        val px = box.height.dp.toPx() / (DIGIT_TOP_EM + OVERSHOOT_EM)
        val full = line(px)
        val room = box.width.dp.toPx()
        if (full.size.width <= room) full else line(px * room / full.size.width)
    }
