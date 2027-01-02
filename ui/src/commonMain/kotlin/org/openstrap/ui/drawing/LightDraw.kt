package org.openstrap.ui.drawing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.TileMode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/*
 * A card's light, painted from its [GlowPaint] on a Compose canvas. The cards on both phones and the widgets draw it
 * with these very functions. Everything is in px.
 */

/** The card's base on [canvas], in card coordinates: the fill, then the rim light and bevel. */
fun drawGlowBase(canvas: Canvas, paint: GlowPaint) {
    canvas.drawRect(0f, 0f, paint.width, paint.height, cleanPaint().apply { shader = paint.fill.shader() })
    if (paint.rims.isEmpty()) return
    paint.rimClip?.let { canvas.clipRect(it.left, it.top, it.right, it.bottom) }
    paint.rims.forEach { rim -> canvas.drawPath(shadowPath(paint.width, paint.height, paint.radius, rim), shadowPaint(rim)) }
}

/**
 * The card's dark core and its second-tone band on [canvas], in card coordinates; the layer reaches
 * [GlowPaint.coreMargin] past the card. Drawn at rest: the heartbeat's motion is the card's own.
 */
fun drawGlowCore(canvas: Canvas, paint: GlowPaint) {
    when (val core = paint.core) {
        is GlowCore.Level -> {
            val m = paint.coreMargin
            canvas.drawRect(-m, -m, paint.width + m, paint.height + m, cleanPaint().apply { shader = core.gradient.shader() })
        }
        is GlowCore.Shapes -> {
            core.tone?.let { canvas.drawCoreShape(core.shape, it, core.toneRadius, blurred(core.toneColor, core.blur)) }
            canvas.drawCoreShape(core.shape, core.core, core.coreRadius, blurred(core.coreColor, core.blur))
        }
    }
}

private fun Canvas.drawCoreShape(shape: CoreShape, box: Rect, radius: Float, paint: Paint) = when (shape) {
    CoreShape.Rounded -> drawRoundRect(box.left, box.top, box.right, box.bottom, radius, radius, paint)
    CoreShape.Radial -> drawOval(box.left, box.top, box.right, box.bottom, paint)
}

/**
 * The card's top layer on [canvas]: film grain from [grainSeed]'s spot in the tile, the hairline and its gloss; on hold
 * only the outline. The card's clip is the caller's.
 */
private fun drawGlowEdge(canvas: Canvas, paint: GlowPaint, grainSeed: Int) {
    paint.outline?.let { color ->
        canvas.drawEdge(paint, line(paint.outlineWidth).also { it.color = color })
        return
    }
    drawGrain(canvas, grainSeed, paint.grainAlpha, paint.width, paint.height)
    canvas.drawEdge(paint, line(paint.hairlineWidth).also { it.color = paint.hairline })
    val g = paint.gloss
    val end = if (g.across) Offset(paint.width, 0f) else Offset(0f, paint.height)
    val gloss = LinearGradientShader(Offset.Zero, end, g.stops.map { it.second }, g.stops.map { it.first }, TileMode.Clamp)
    canvas.drawEdge(paint, line(paint.hairlineWidth).apply { shader = gloss })
}

private fun Canvas.drawEdge(card: GlowPaint, paint: Paint) =
    drawRoundRect(0f, 0f, card.width, card.height, card.radius, card.radius, paint)

/**
 * A whole card's background, [style] on a card [width] by [height] px at [density], clipped to its corners: what a card
 * shows behind its content, the core at rest. The style's mood must be set.
 */
fun drawGlow(canvas: Canvas, style: GlowStyle, width: Float, height: Float, density: Float, grainSeed: Int = 0) {
    val paint = glowPaint(style, width, height, density)
    val box = Rect(0f, 0f, width, height)
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, width, height, paint.radius, paint.radius)) })
    if (paint.outline != null) {
        canvas.drawRect(box, cleanPaint().apply { color = Color.Black })
    } else {
        canvas.save()
        drawGlowBase(canvas, paint)
        canvas.restore()
        val layered = paint.coreOpacity < 1f
        if (layered) canvas.saveLayer(box, Paint().apply { alpha = paint.coreOpacity.coerceIn(0f, 1f) })
        drawGlowCore(canvas, paint)
        if (layered) canvas.restore()
    }
    drawGlowEdge(canvas, paint, grainSeed)
    canvas.restore()
}

/* ------------------------------------------------------------------------------------------------ */
/* A card's layers, made once                                                                         */
/* ------------------------------------------------------------------------------------------------ */

/** A card's base and core drawn ahead, and where they go (card coordinates). */
internal class GlowLayers(val base: ImageBitmap, val core: ImageBitmap, private val baseBox: Rect, private val coreBox: Rect) {
    /** Where the base goes on a card [w] by [h]: its own place, or stretched over a card of another size. */
    fun baseIn(w: Float, h: Float): Rect = if (fits(w, h)) baseBox else Rect(0f, 0f, w, h)

    /** Where the core goes on a card [w] by [h], its margin stretched with the card. */
    fun coreIn(w: Float, h: Float): Rect {
        if (fits(w, h)) return coreBox
        val sx = w / baseBox.width
        val sy = h / baseBox.height
        return Rect(coreBox.left * sx, coreBox.top * sy, coreBox.right * sx, coreBox.bottom * sy)
    }

    private fun fits(w: Float, h: Float) = w == baseBox.width && h == baseBox.height
}

/** [style]'s layers for a card [w] by [h] px, at half its resolution (the blur hides it). */
internal fun glowLayers(style: GlowStyle, w: Float, h: Float, density: Float): GlowLayers {
    val paint = glowPaint(style, w, h, density)
    val margin = paint.coreMargin
    return GlowLayers(
        base = halfSize(w, h, 0f) { drawGlowBase(it, paint) },
        core = halfSize(w, h, margin) { drawGlowCore(it, paint) },
        baseBox = Rect(0f, 0f, w, h),
        coreBox = Rect(-margin, -margin, w + margin, h + margin),
    )
}

/** An image at half the card's resolution covering the card plus [margin] on every side; [draw] gets card coordinates. */
private fun halfSize(w: Float, h: Float, margin: Float, draw: (Canvas) -> Unit): ImageBitmap {
    val image = ImageBitmap(
        ((w + margin * 2) * HALF).roundToInt().coerceAtLeast(1),
        ((h + margin * 2) * HALF).roundToInt().coerceAtLeast(1),
    )
    val canvas = Canvas(image)
    canvas.scale(HALF, HALF)
    canvas.translate(margin, margin)
    draw(canvas)
    return image.ready()
}

private const val HALF = 0.5f

/** [image] stretched over [box], smoothed. */
internal fun Canvas.drawImageOver(image: ImageBitmap, box: Rect, paint: Paint) {
    save()
    translate(box.left, box.top)
    scale(box.width / image.width, box.height / image.height)
    drawImage(image, Offset.Zero, paint)
    restore()
}

/* ------------------------------------------------------------------------------------------------ */
/* Shadows and gradients                                                                              */
/* ------------------------------------------------------------------------------------------------ */

/** Everything outside the hole an [InsetShadow] leaves on a card [w] by [h] px with corners [radius]. */
private fun shadowPath(w: Float, h: Float, radius: Float, s: InsetShadow): Path {
    val pad = s.blur * 2 + abs(s.dx) + abs(s.dy) + abs(s.spread) + SHADOW_ROOM
    val hole = (radius - s.spread).coerceAtLeast(0f)
    return Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(-pad, -pad, w + pad, h + pad))
        addRoundRect(RoundRect(s.spread + s.dx, s.spread + s.dy, w - s.spread + s.dx, h - s.spread + s.dy, hole, hole))
    }
}

// CSS shadow blur is twice the standard deviation.
private fun shadowPaint(s: InsetShadow) = blurred(s.color, s.blur / 2f)

private const val SHADOW_ROOM = 4f

private fun blurred(color: Color, sigma: Float) = cleanPaint().apply {
    this.color = color
    if (sigma > MIN_SIGMA) blurEdges(sigma)
}

/** A blur smaller than this, px, doesn't show. */
private const val MIN_SIGMA = 0.5f

private fun line(width: Float) = cleanPaint().apply {
    style = PaintingStyle.Stroke
    strokeWidth = width
}

/** The Compose shader for a gradient. */
private fun LinearGradientSpec.shader(): Shader = LinearGradientShader(Offset(x0, y0), Offset(x1, y1), colors, stops, TileMode.Clamp)

/* ------------------------------------------------------------------------------------------------ */
/* Grain                                                                                              */
/* ------------------------------------------------------------------------------------------------ */

private const val GRAIN_TILE = 512

/** Where a card starts in the grain tile, so neighbouring cards never share a pattern. */
fun randomGrainSeed(random: Random = Random): Int = random.nextInt(GRAIN_TILE * GRAIN_TILE)

/**
 * Film grain over a card [w] by [h] px, [alpha] of 255 strong: a large tile of sparse specks, one device pixel each, so it
 * reads as texture rather than dots. [seed] shifts where the card starts in the tile, which hides the repeat.
 */
internal fun drawGrain(canvas: Canvas, seed: Int, alpha: Int, w: Float, h: Float) {
    if (alpha <= 0) return
    val x = (seed % GRAIN_TILE).toFloat()
    val y = (seed / GRAIN_TILE).toFloat()
    val paint = cleanPaint().apply {
        shader = ImageShader(grain, TileMode.Repeated, TileMode.Repeated)
        this.alpha = alpha / FULL
    }
    canvas.save()
    canvas.translate(x, y)
    canvas.drawRect(-x, -y, w - x, h - y, paint)
    canvas.restore()
}

// How the specks are spread: most pixels stay clear, the rest get a random strength, and some darken instead of lighten.
@Suppress("MagicNumber")
private val grain: ImageBitmap by lazy {
    val random = Random(7)
    val pixels = IntArray(GRAIN_TILE * GRAIN_TILE) {
        val v = random.nextFloat()
        if (v < 0.55f) 0 else {
            val strength = (((v - 0.55f) / 0.45f) * 255).toInt().coerceIn(0, 255)
            (strength shl 24) or (if (random.nextFloat() < 0.35f) 0x000000 else 0xFFFFFF)
        }
    }
    imageOf(pixels, GRAIN_TILE, GRAIN_TILE)
}

private const val FULL = 255f
