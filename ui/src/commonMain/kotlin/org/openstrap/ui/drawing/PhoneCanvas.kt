package org.openstrap.ui.drawing

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shader

/*
 * The few things the drawing needs from the phone itself, since Compose has no shared way to ask for them.
 */

/** A smooth-edged paint with nothing else set. */
internal expect fun cleanPaint(): Paint

/** Softens what this paint fills with a Gaussian blur of standard deviation [sigma] px. */
internal expect fun Paint.blurEdges(sigma: Float)

/** This image as the phone draws it fastest, sent to its graphics chip here rather than on the first frame that shows it. */
internal expect fun ImageBitmap.ready(): ImageBitmap

/** An image [width] by [height] px from [pixels], each 0xAARRGGBB, row by row. */
internal expect fun imageOf(pixels: IntArray, width: Int, height: Int): ImageBitmap

/** [colors], each 0xAARRGGBB, swept once round ([cx], [cy]) clockwise from the top, at their [stops]. */
internal expect fun ringShader(cx: Float, cy: Float, colors: IntArray, stops: FloatArray): Shader
