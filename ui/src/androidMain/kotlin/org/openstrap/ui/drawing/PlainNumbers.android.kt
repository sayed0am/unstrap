package org.openstrap.ui.drawing

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.openstrap.ui.R

/** The baseline that puts [paint]'s digits, round ones too, inside a box [height] px high. */
fun plainBaseline(paint: Paint, height: Float): Float = height - paint.textSize * OVERSHOOT_EM

/** The paint that draws [text] ([plainText]) with digits [height] px high, shrunk where wider than [maxWidth] px. */
fun plainNumberPaint(context: Context, text: String, height: Float, maxWidth: Float, color: Color = Color.White): Paint =
    // Linear and subpixel, so the width follows the size exactly and shrinking to [maxWidth] lands inside it.
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = context.resources.getFont(R.font.funnel_display)
        fontVariationSettings = "'wght' $PLAIN_WEIGHT"
        fontFeatureSettings = TABULAR
        this.color = color.toArgb()
        textSize = height / (DIGIT_TOP_EM + OVERSHOOT_EM)
        val width = measureText(text)
        if (width > maxWidth) textSize *= maxWidth / width
    }

@Composable
internal actual fun PlainNumber(text: String, box: DotLayout, color: Color, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val shown = plainText(text)
    val paint = remember(context, shown, box.width, box.height, color, density) {
        plainNumberPaint(context, shown, box.height * density, box.width * density, color)
    }
    Canvas(
        modifier
            .size((paint.measureText(shown) / density).dp, box.height.dp)
            .semantics { contentDescription = text },
    ) {
        drawIntoCanvas { it.nativeCanvas.drawText(shown, 0f, plainBaseline(paint, size.height), paint) }
    }
}
