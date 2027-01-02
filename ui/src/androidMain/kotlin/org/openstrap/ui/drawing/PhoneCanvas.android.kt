package org.openstrap.ui.drawing

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposePaint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativePaint

internal actual fun cleanPaint(): Paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).asComposePaint()

internal actual fun Paint.blurEdges(sigma: Float) {
    nativePaint.maskFilter = BlurMaskFilter((sigma - RADIUS_OFFSET) / RADIUS_TO_SIGMA, BlurMaskFilter.Blur.NORMAL)
}

/** Android's blur takes a radius, which it turns into a standard deviation with these. */
private const val RADIUS_TO_SIGMA = 0.57735f
private const val RADIUS_OFFSET = 0.5f

internal actual fun ImageBitmap.ready(): ImageBitmap {
    val made = asAndroidBitmap()
    return made.copy(Bitmap.Config.HARDWARE, false)?.also { made.recycle() }?.asImageBitmap() ?: this
}

internal actual fun imageOf(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

internal actual fun ringShader(cx: Float, cy: Float, colors: IntArray, stops: FloatArray): Shader =
    SweepGradient(cx, cy, colors, stops).apply { setLocalMatrix(Matrix().apply { setRotate(TOP_DEGREES, cx, cy) }) }

/** From three o'clock, where a sweep starts, back to the top. */
private const val TOP_DEGREES = -90f
