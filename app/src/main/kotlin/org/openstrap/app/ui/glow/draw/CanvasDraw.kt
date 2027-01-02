package org.openstrap.app.ui.glow.draw

import org.openstrap.core.scores.rounded
import org.openstrap.ui.drawing.DotLayout
import org.openstrap.ui.drawing.DotSize
import org.openstrap.ui.drawing.GhostLineGeometry
import org.openstrap.ui.drawing.GhostLineLook
import org.openstrap.ui.drawing.PathOp
import org.openstrap.ui.drawing.StageBarLook
import org.openstrap.ui.drawing.dotLayout
import org.openstrap.ui.drawing.polylineOps
import org.openstrap.ui.drawing.stageBarSegments
import org.openstrap.ui.drawing.stageColor
import org.openstrap.ui.drawing.stageStripSegments
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.graphics.toArgb
import kotlin.math.ceil
/*
 * The shared drawing on an android.graphics.Canvas: the same dots, charts and icons the app's cards draw, for places
 * Compose can't draw, the home screen widgets (widgets spec 6.2). The light itself is drawn by drawGlow for both.
 * Everything is in px.
 */

/* ------------------------------------------------------------------------------------------------ */
/* Dots                                                                                              */
/* ------------------------------------------------------------------------------------------------ */

/** [layout]'s dots on [canvas] in [color], its top left at ([left], [top]) px. */
fun drawDots(canvas: Canvas, layout: DotLayout, color: Color, left: Float = 0f, top: Float = 0f) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
    layout.centers.forEach { c -> canvas.drawCircle(left + c.x, top + c.y, layout.radius, p) }
}

/** [text] in [dot] dots at [density] as a bitmap just big enough for it. */
fun renderDots(text: String, dot: DotSize, density: Float, color: Color = Color.White): Bitmap = renderDots(text, dot.dot.value, density, color)

/** [text] in dots [dot] dp across (a [DotSize]'s, or one shrunk to fit) at [density], as a bitmap just big enough for it. */
fun renderDots(text: String, dot: Float, density: Float, color: Color = Color.White): Bitmap {
    val layout = dotLayout(text, dot, density)
    return renderToBitmap(layout.width * density, layout.height * density) { drawDots(it, layout, color) }
}

/* ------------------------------------------------------------------------------------------------ */
/* Charts                                                                                            */
/* ------------------------------------------------------------------------------------------------ */

/** The Android path for [ops]. */
fun androidPath(ops: List<PathOp>): Path = Path().apply {
    ops.forEach { op ->
        when (op) {
            is PathOp.Move -> moveTo(op.x, op.y)
            is PathOp.Line -> lineTo(op.x, op.y)
            is PathOp.Cubic -> cubicTo(op.x1, op.y1, op.x2, op.y2, op.x3, op.y3)
        }
    }
}

/** The ghost line (steps or Energy so far): your usual by now in white at 35%, today in [color] ending in a dot. */
fun drawGhostLine(canvas: Canvas, g: GhostLineGeometry, color: Color, density: Float) {
    g.usual?.let { canvas.drawPath(androidPath(polylineOps(it)), roundStroke(Color.White.copy(alpha = GhostLineLook.USUAL_ALPHA), GhostLineLook.USUAL_DP * density)) }
    if (g.today.isEmpty()) return
    if (g.today.size >= 2) canvas.drawPath(androidPath(polylineOps(g.today)), roundStroke(color, GhostLineLook.LINE_DP * density))
    val end = g.today.last()
    canvas.drawCircle(end.x, end.y, g.endDot, fill(color))
}

/**
 * The stage bar (chart kit) across [width] px from ([left], [top]): [totals] (from [stageTotals]) as segments in the
 * stage colours, [heightDp] high with 2 dp gaps and 3 dp corners.
 */
fun drawStageBar(canvas: Canvas, totals: List<Pair<Int, Long>>, left: Float, top: Float, width: Float, density: Float, heightDp: Float = StageBarLook.HEIGHT_DP) {
    val h = rounded(heightDp * density).toFloat()
    val corner = StageBarLook.CORNER_DP * density
    stageBarSegments(totals, width.toInt(), rounded(StageBarLook.GAP_DP * density)).forEach { s ->
        canvas.drawRoundRect(left + s.left, top, left + s.left + s.width, top + h, corner, corner, fill(stageColor(s.stage)))
    }
}

/** The stage strip ([stageStripSegments]) [height] px thick across the canvas's top, [width] px wide. */
fun drawStageStrip(canvas: Canvas, spans: List<org.openstrap.ui.presentation.StageSpan>, width: Float, height: Float) {
    stageStripSegments(spans, width, height).forEach { s ->
        canvas.drawLine(s.x0, height / 2, s.x1, height / 2, roundStroke(stageColor(s.stage), height).apply { strokeJoin = Paint.Join.ROUND })
    }
}

/**
 * A week of dots through your band, as the app's Recovery card draws it (spec 2.7), for the widgets: [values] oldest
 * first, one per [column] px wide column with [gap] px between, in [height] px. [usual] is a band of the ink at 12%;
 * dots inside it are dimmer, outside it full ink, the latest larger. The scale spans the values and the band with 15%
 * room, the dots a radius clear of top and foot.
 */
fun drawWeekDots(canvas: Canvas, values: List<Float?>, usual: ClosedFloatingPointRange<Float>?, ink: Color, column: Float, gap: Float, height: Float) {
    val known = values.filterNotNull() + listOfNotNull(usual?.start, usual?.endInclusive)
    if (known.isEmpty()) return
    var lo = known.min()
    var hi = known.max()
    if (hi - lo < 1e-3f) {
        lo -= 1f
        hi += 1f
    }
    val room = (hi - lo) * WEEK_DOTS_ROOM
    lo -= room
    hi += room
    val big = WEEK_DOTS_LATEST_R * height
    fun y(v: Float) = big + (1f - ((v - lo) / (hi - lo)).coerceIn(0f, 1f)) * (height - 2 * big)
    val width = values.size * column + (values.size - 1).coerceAtLeast(0) * gap
    if (usual != null) {
        val top = y(usual.endInclusive)
        val bottom = maxOf(y(usual.start), top + 2f)
        canvas.drawRoundRect(0f, top, width, bottom, column / 6, column / 6, fill(ink.copy(alpha = WEEK_DOTS_BAND_ALPHA)))
    }
    val last = values.lastIndex
    values.forEachIndexed { i, v ->
        v ?: return@forEachIndexed
        val inBand = usual == null || v in usual
        val alpha = if (i == last || !inBand) 1f else WEEK_DOTS_DIM_ALPHA
        canvas.drawCircle(i * (column + gap) + column / 2, y(v), if (i == last) big else WEEK_DOTS_R * height, fill(ink.copy(alpha = alpha)))
    }
}

/** As the app's week of dots, 3.5 and 5 dp across a 28 dp row: a dot's radius and the latest's as shares of the height. */
private const val WEEK_DOTS_R = 3.5f / 28f
private const val WEEK_DOTS_LATEST_R = 5f / 28f
private const val WEEK_DOTS_BAND_ALPHA = 0.12f
private const val WEEK_DOTS_DIM_ALPHA = 0.55f
private const val WEEK_DOTS_ROOM = 0.15f

/* ------------------------------------------------------------------------------------------------ */
/* Icons                                                                                             */
/* ------------------------------------------------------------------------------------------------ */

/**
 * [icon] (the app's own line icons, `AppIcons` and `SportIcons`) tinted [color] as Icon() tints it, [size] px square
 * with its top left at [left], [top]: every path stroked and filled as the vector says, its groups' transforms and
 * clips applied.
 */
fun drawIcon(canvas: Canvas, icon: ImageVector, color: Color, left: Float, top: Float, size: Float) {
    canvas.save()
    canvas.translate(left, top)
    canvas.scale(size / icon.viewportWidth, size / icon.viewportHeight)
    drawVectorGroup(canvas, icon.root, color)
    canvas.restore()
}

private fun drawVectorGroup(canvas: Canvas, group: VectorGroup, color: Color) {
    canvas.save()
    canvas.translate(group.translationX + group.pivotX, group.translationY + group.pivotY)
    canvas.rotate(group.rotation)
    canvas.scale(group.scaleX, group.scaleY)
    canvas.translate(-group.pivotX, -group.pivotY)
    if (group.clipPathData.isNotEmpty()) canvas.clipPath(group.clipPathData.toPath().asAndroidPath())
    for (node in group) when (node) {
        is VectorGroup -> drawVectorGroup(canvas, node, color)
        is VectorPath -> drawVectorPath(canvas, node, color)
    }
    canvas.restore()
}

private fun drawVectorPath(canvas: Canvas, node: VectorPath, color: Color) {
    val path = node.pathData.toPath().asAndroidPath()
    path.fillType = if (node.pathFillType == PathFillType.EvenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
    if (node.fill != null) canvas.drawPath(path, fill(color.copy(alpha = color.alpha * node.fillAlpha)))
    if (node.stroke != null && node.strokeLineWidth > 0f) {
        canvas.drawPath(path, stroke(color.copy(alpha = color.alpha * node.strokeAlpha), node.strokeLineWidth).apply {
            strokeCap = when (node.strokeLineCap) {
                StrokeCap.Round -> Paint.Cap.ROUND
                StrokeCap.Square -> Paint.Cap.SQUARE
                else -> Paint.Cap.BUTT
            }
            strokeJoin = when (node.strokeLineJoin) {
                StrokeJoin.Round -> Paint.Join.ROUND
                StrokeJoin.Bevel -> Paint.Join.BEVEL
                else -> Paint.Join.MITER
            }
            strokeMiter = node.strokeLineMiter
        })
    }
}

/* ------------------------------------------------------------------------------------------------ */
/* Bitmaps                                                                                           */
/* ------------------------------------------------------------------------------------------------ */

/**
 * A software ARGB bitmap [width] by [height] px (rounded up, at least 1), drawn by [draw]: what a widget hands to
 * RemoteViews. Transparent where [draw] leaves it.
 */
fun renderToBitmap(width: Float, height: Float, draw: (Canvas) -> Unit): Bitmap {
    val bmp = Bitmap.createBitmap(ceil(width).toInt().coerceAtLeast(1), ceil(height).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    draw(Canvas(bmp))
    return bmp
}

private fun fill(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }

private fun stroke(color: Color, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb()
    style = Paint.Style.STROKE
    strokeWidth = width
}

private fun roundStroke(color: Color, width: Float) = stroke(color, width).apply {
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}
