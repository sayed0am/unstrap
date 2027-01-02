package org.openstrap.ui.drawing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

/** [path] as one blurred stroke [width] px wide, so a glow fades smoothly instead of in steps. [blur] is its reach in px. */
fun DrawScope.drawSoftLine(path: Path, color: Color, width: Float, blur: Float) = drawIntoCanvas { canvas ->
    val paint = cleanPaint().apply {
        style = PaintingStyle.Stroke
        strokeWidth = width
        strokeCap = StrokeCap.Round
        strokeJoin = StrokeJoin.Round
        this.color = color
        blurEdges(blur * REACH_TO_SIGMA + SIGMA_LEAST)
    }
    canvas.drawPath(path, paint)
}

/** A blur's reach as Android counts it, in standard deviations. */
private const val REACH_TO_SIGMA = 0.57735f
private const val SIGMA_LEAST = 0.5f
