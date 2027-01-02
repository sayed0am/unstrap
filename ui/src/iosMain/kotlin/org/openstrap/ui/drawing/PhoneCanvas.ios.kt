package org.openstrap.ui.drawing

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.skiaPaint
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Matrix33

internal actual fun cleanPaint(): Paint = Paint()

internal actual fun Paint.blurEdges(sigma: Float) {
    skiaPaint.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, sigma)
}

internal actual fun ImageBitmap.ready(): ImageBitmap = this

internal actual fun imageOf(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(pixels.size * PIXEL_BYTES)
    for (i in bytes.indices) bytes[i] = (pixels[i / PIXEL_BYTES] shr (i % PIXEL_BYTES * Byte.SIZE_BITS)).toByte()
    return Bitmap().apply {
        allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
        installPixels(bytes)
        setImmutable()
    }.asComposeImageBitmap()
}

private const val PIXEL_BYTES = 4

internal actual fun ringShader(cx: Float, cy: Float, colors: IntArray, stops: FloatArray): Shader {
    val sweep = Gradient.Colors(Array(colors.size) { Color4f(colors[it]) }, stops, FilterTileMode.CLAMP)
    return org.jetbrains.skia.Shader.makeSweepGradient(
        cx, cy, Gradient(sweep, Gradient.Interpolation(inPremul = Gradient.Interpolation.InPremul.YES)),
        Matrix33.makeRotate(TOP_DEGREES, cx, cy),
    ).asComposeShader()
}

/** From three o'clock, where a sweep starts, back to the top. */
private const val TOP_DEGREES = -90f
