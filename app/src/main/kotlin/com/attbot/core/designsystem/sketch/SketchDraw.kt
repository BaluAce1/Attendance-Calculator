package com.attbot.core.designsystem.sketch

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.theme.AttBotColors
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws a rounded rectangle whose outline has a gentle, deterministic "hand-drawn" wobble.
 *
 * The wobble is a smooth function of the distance along the outline, so the shape reads as one
 * pencil stroke (not random noise). It is fully deterministic for a given [seed], which keeps
 * screenshots stable and makes recomposition flicker-free.
 *
 * @param cornerRadius full pill radius is fine; it is clamped to half the smaller side.
 * @param jitter maximum displacement in pixels (use ~1.dp–1.5.dp).
 */
fun sketchyRoundRectPath(
    width: Float,
    height: Float,
    cornerRadius: Float,
    seed: Int,
    jitter: Float,
): Path {
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val r = cornerRadius.coerceIn(0f, minOf(w, h) / 2f)
    val points = ArrayList<Offset>(40)

    fun addEdge(x0: Float, y0: Float, x1: Float, y1: Float) {
        val length = hypot(x1 - x0, y1 - y0)
        val steps = max(1, ceil(length / 38f).toInt())
        for (i in 0 until steps) {
            val t = i / steps.toFloat()
            points += Offset(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
        }
    }

    fun addArc(cx: Float, cy: Float, startDeg: Float, sweepDeg: Float) {
        val steps = 5
        for (i in 0 until steps) {
            val a = Math.toRadians((startDeg + sweepDeg * i / steps).toDouble())
            points += Offset(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat())
        }
    }

    // Clockwise from the end of the top-left corner.
    addEdge(r, 0f, w - r, 0f)
    if (r > 0f) addArc(w - r, r, -90f, 90f) else points += Offset(w, 0f)
    addEdge(w, r, w, h - r)
    if (r > 0f) addArc(w - r, h - r, 0f, 90f) else points += Offset(w, h)
    addEdge(w - r, h, r, h)
    if (r > 0f) addArc(r, h - r, 90f, 90f) else points += Offset(0f, h)
    addEdge(0f, h - r, 0f, r)
    if (r > 0f) addArc(r, r, 180f, 90f) else points += Offset(0f, 0f)

    val s0 = seed * 0.731f + 0.37f
    val s1 = seed * 1.937f + 1.11f
    val s2 = seed * 2.713f + 2.29f
    val path = Path()
    var distance = 0f
    points.forEachIndexed { index, p ->
        if (index > 0) {
            val prev = points[index - 1]
            distance += hypot(p.x - prev.x, p.y - prev.y)
        }
        val u = distance / 44f
        val dx = jitter * (sin(u + s0) * 0.65f + sin(u * 2.3f + s1) * 0.35f)
        val dy = jitter * (cos(u * 1.1f + s2) * 0.65f + cos(u * 2.7f + s0) * 0.35f)
        if (index == 0) path.moveTo(p.x + dx, p.y + dy) else path.lineTo(p.x + dx, p.y + dy)
    }
    path.close()
    return path
}

/** A gently wobbly horizontal line, used by the sketchy divider and underline doodles. */
fun sketchyLinePath(width: Float, seed: Int, amplitude: Float = 1.6f): Path {
    val path = Path()
    val steps = max(2, ceil(width / 26f).toInt())
    val s = seed * 0.613f + 0.2f
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val x = width * t
        val y = sin(t * steps * 1.3f + s) * amplitude * (0.4f + 0.6f * sin(t * Math.PI.toFloat()))
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

/**
 * Fills and outlines the current bounds with a hand-drawn rounded rectangle and a hard offset
 * comic shadow. The shadow is the same wobbled path translated by ([shadowX], [shadowY]); the
 * shape itself is inset by the shadow offset so nothing is drawn outside the layout bounds.
 */
fun Modifier.sketchyBackground(
    fill: Color,
    outline: Color,
    shadow: Color,
    cornerRadius: Dp,
    outlineWidth: Dp = 2.dp,
    shadowX: Dp = 3.dp,
    shadowY: Dp = 4.dp,
    jitter: Dp = 1.dp,
    seed: Int = 0,
    /** Optional second pencil pass that makes the outline look drawn twice. */
    doubleStroke: Boolean = true,
): Modifier = drawWithCache {
    val sx = if (shadow.alpha > 0f) shadowX.toPx() else 0f
    val sy = if (shadow.alpha > 0f) shadowY.toPx() else 0f
    val figureW = (size.width - sx).coerceAtLeast(1f)
    val figureH = (size.height - sy).coerceAtLeast(1f)
    val radiusPx = cornerRadius.toPx()
    val jitterPx = jitter.toPx()
    val strokePx = outlineWidth.toPx()
    val mainPath = sketchyRoundRectPath(figureW, figureH, radiusPx, seed, jitterPx)
    val ghostPath = if (doubleStroke) {
        sketchyRoundRectPath(figureW, figureH, radiusPx, seed + 17, jitterPx * 1.35f)
    } else {
        null
    }
    onDrawBehind {
        if (sx > 0f || sy > 0f) {
            translate(sx, sy) { drawPath(mainPath, shadow) }
        }
        drawPath(mainPath, fill)
        if (outline.alpha > 0f && strokePx > 0f) {
            // Second, fainter pass: slightly offset & rotated wobble for a pencil-over-ink feel.
            if (ghostPath != null) {
                translate(strokePx * 0.35f, -strokePx * 0.2f) {
                    drawPath(
                        ghostPath,
                        outline.copy(alpha = outline.alpha * 0.32f),
                        style = Stroke(width = strokePx * 0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            drawPath(
                mainPath,
                outline,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/**
 * Notebook-paper page background: warm paper, faint ruled lines every [lineSpacing], and a
 * pink-red margin rule near the start edge.
 */
fun Modifier.notebookPaper(colors: AttBotColors, lineSpacing: Dp = 32.dp, marginFromStart: Dp = 26.dp): Modifier =
    drawBehind {
        drawRect(colors.paper)
        val spacing = lineSpacing.toPx()
        val marginX = marginFromStart.toPx()
        var y = spacing
        while (y < size.height) {
            drawLine(
                color = colors.ruleLine,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
            )
            y += spacing
        }
        drawLine(
            color = colors.marginLine,
            start = Offset(marginX, 0f),
            end = Offset(marginX, size.height),
            strokeWidth = 1.5.dp.toPx(),
        )
    }

/** Faint notebook lines without the margin rule — used behind bottom bars and hero panels. */
fun Modifier.ruledLines(colors: AttBotColors, lineSpacing: Dp = 28.dp, lineAlpha: Float = 1f): Modifier = drawBehind {
    val spacing = lineSpacing.toPx()
    var y = spacing
    while (y < size.height) {
        drawLine(
            color = colors.ruleLine.copy(alpha = colors.ruleLine.alpha * lineAlpha),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1.5.dp.toPx(),
        )
        y += spacing
    }
}


