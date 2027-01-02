package org.openstrap.app.ui.glow.draw

import org.openstrap.ui.drawing.plainText
import org.openstrap.ui.drawing.plainNumberPaint
import org.openstrap.ui.drawing.plainBaseline
import org.openstrap.ui.drawing.DotLayout
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect

/**
 * [text] as plain digits on a bitmap no wider than [layout]'s dots and as high. A bitmap cuts off what hangs under the
 * baseline, so a number with a comma is drawn smaller, with room for its tail.
 */
fun renderPlainNumber(context: Context, text: String, layout: DotLayout, density: Float): android.graphics.Bitmap {
    val shown = plainText(text)
    val height = layout.height * density
    val maxWidth = layout.width * density
    var paint = plainNumberPaint(context, shown, height, maxWidth)
    val bounds = Rect().also { paint.getTextBounds(shown, 0, shown.length, it) }
    // Round figures overshoot the baseline by a hair; only a real tail needs the room.
    val tail = bounds.bottom.takeIf { it > height * TAIL_SHARE } ?: 0
    val digits = if (tail > 0) height * height / (height + tail) else height
    if (tail > 0) paint = plainNumberPaint(context, shown, digits, maxWidth)
    val baseline = if (tail > 0) digits else plainBaseline(paint, height)
    return renderToBitmap(paint.measureText(shown), height) { c: Canvas -> c.drawText(shown, 0f, baseline, paint) }
}

/** The most a figure may reach under the baseline, as a share of its height, before it counts as a tail. */
private const val TAIL_SHARE = 0.05f
