package com.attbot.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.attbot.core.designsystem.theme.AttBotColors
import com.attbot.core.designsystem.theme.DarkAttBotColors
import com.attbot.core.designsystem.theme.LightAttBotColors
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal fun widgetColors(dark: Boolean): AttBotColors =
    if (dark) DarkAttBotColors else LightAttBotColors

/**
 * Canvas renderers for the hand-drawn parts of the home-screen widget (RemoteViews cannot draw
 * arcs, wobbling outlines or illustrations). Every renderer is deterministic so widget updates
 * and screenshots stay stable, and uses the same paper + ink palette as the app.
 */
internal object WidgetArtRenderer {

    /** Notebook page: warm paper, faint ruled lines, red margin rule and a sketchy ink border. */
    fun renderNotebookBackground(
        dark: Boolean,
        widthPx: Int,
        heightPx: Int,
        density: Float,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(1).toFloat()
        val h = heightPx.coerceAtLeast(1).toFloat()
        val colors = widgetColors(dark)
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val corner = 22f * density
        val clip = Path().apply {
            addRoundRect(RectF(0f, 0f, w, h), corner, corner, Path.Direction.CW)
        }
        val save = canvas.save()
        canvas.clipPath(clip)

        canvas.drawColor(colors.paper.toArgb())

        // Ruled notebook lines.
        val lineSpacing = 25f * density
        paint.style = Paint.Style.STROKE
        paint.color = colors.ruleLine.toArgb()
        paint.strokeWidth = 1.1f * density
        var y = lineSpacing
        while (y < h) {
            canvas.drawLine(0f, y, w, y, paint)
            y += lineSpacing
        }

        // Red margin rule near the start edge.
        paint.color = colors.marginLine.toArgb()
        paint.strokeWidth = 1.5f * density
        val marginX = 20f * density
        canvas.drawLine(marginX, 0f, marginX, h, paint)
        canvas.restoreToCount(save)

        // Hand-drawn ink border + faint second pencil pass, inset so it stays inside the page.
        val inset = 1.2f * density
        val borderW = (w - inset * 2f).coerceAtLeast(1f)
        val borderH = (h - inset * 2f).coerceAtLeast(1f)
        val radius = (corner - inset).coerceAtLeast(1f)
        val main = sketchyRoundRectPath(borderW, borderH, radius, seed = 5, jitter = 0.9f * density)
        val ghost = sketchyRoundRectPath(borderW, borderH, radius, seed = 22, jitter = 1.2f * density)

        canvas.save()
        canvas.translate(inset, inset)
        drawSketchOutline(canvas, ghost, colors, 1.7f * density, alpha = 70)
        drawSketchOutline(canvas, main, colors, 1.8f * density, alpha = 235)
        canvas.restore()
        return bitmap
    }

    /**
     * Sketch-card background (soft tinted fill, wobbling ink outline, hard comic shadow) used
     * behind the widget's buttons, locked stamp and pencil chip.
     */
    fun renderSketchCard(
        dark: Boolean,
        fill: Color,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        seed: Int,
        cornerRadiusDp: Float = 16f,
        outlineDp: Float = 2f,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(1).toFloat()
        val h = heightPx.coerceAtLeast(1).toFloat()
        val colors = widgetColors(dark)
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val shadowX = 2.2f * density
        val shadowY = 3f * density
        val figureW = (w - shadowX - 1f * density).coerceAtLeast(1f)
        val figureH = (h - shadowY - 1f * density).coerceAtLeast(1f)
        val radius = (cornerRadiusDp * density).coerceAtMost(minOf(figureW, figureH) / 2f)
        val jitter = 0.8f * density
        val main = sketchyRoundRectPath(figureW, figureH, radius, seed, jitter)
        val ghost = sketchyRoundRectPath(figureW, figureH, radius, seed + 17, jitter * 1.3f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Hard comic shadow, offset down-right.
        paint.style = Paint.Style.FILL
        paint.color = colors.shadow.toArgb()
        paint.alpha = if (dark) 230 else 235
        canvas.save()
        canvas.translate(shadowX, shadowY)
        canvas.drawPath(main, paint)
        canvas.restore()

        paint.alpha = 255
        paint.color = fill.toArgb()
        canvas.drawPath(main, paint)

        drawSketchOutline(canvas, ghost, colors, outlineDp * density * 0.8f, alpha = 80)
        drawSketchOutline(canvas, main, colors, outlineDp * density, alpha = 255)
        return bitmap
    }

    /** Small 2D AttBot robot raising one hand, drawn in the app's ink-and-teal style. */
    fun renderRobotRaisingHand(dark: Boolean, sizePx: Int, density: Float): Bitmap {
        val s = sizePx.coerceAtLeast(1).toFloat()
        val colors = widgetColors(dark)
        val ink = colors.ink.toArgb()
        val teal = colors.teal.toArgb()
        val bitmap = Bitmap.createBitmap(s.toInt(), s.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = s * 0.44f
        val gy = s * 0.95f
        val r = s * 0.86f
        val outline = max(1.3f * density, r * 0.042f)

        val torsoW = r * 0.33f
        val torsoH = r * 0.25f
        val hipY = gy - r * 0.255f
        val torsoTop = hipY - torsoH
        val torsoCenterY = (torsoTop + hipY) / 2f
        val headW = r * 0.44f
        val headH = r * 0.34f
        val headCy = torsoTop - r * 0.035f - headH / 2f
        val shoulderY = torsoTop + torsoH * 0.22f

        // Ground shadow.
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colors.shadow.toArgb()
            alpha = if (dark) 130 else 48
        }
        canvas.drawOval(RectF(cx - r * 0.30f, gy - r * 0.040f, cx + r * 0.30f, gy + r * 0.045f), shadow)

        val limbOuter = max(2.1f * density, r * 0.062f)
        val limbInner = limbOuter * 0.40f

        // Legs.
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(cx - torsoW * 0.24f, hipY),
                HorizontalPoint(cx - r * 0.095f, gy - r * 0.13f),
                HorizontalPoint(cx - r * 0.11f, gy - r * 0.045f),
            ),
            ink, teal, limbOuter, limbInner,
        )
        drawFoot(canvas, cx - r * 0.11f, gy - r * 0.036f, r, colors, ink, outline)
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(cx + torsoW * 0.24f, hipY),
                HorizontalPoint(cx + r * 0.095f, gy - r * 0.13f),
                HorizontalPoint(cx + r * 0.11f, gy - r * 0.045f),
            ),
            ink, teal, limbOuter, limbInner,
        )
        drawFoot(canvas, cx + r * 0.11f, gy - r * 0.036f, r, colors, ink, outline)

        // Torso with a little yellow power bolt on the chest.
        val torsoTl = OffsetF(cx - torsoW / 2f, torsoTop)
        drawRoundBox(
            canvas, torsoTl.x, torsoTl.y, torsoW, torsoH, torsoW * 0.30f,
            colors.tealSoft.toArgb(), ink, outline,
        )
        val emblemW = torsoW * 0.48f
        val emblemH = torsoH * 0.44f
        val emblemX = cx - emblemW / 2f
        val emblemY = torsoCenterY - emblemH / 2f
        drawRoundBox(
            canvas, emblemX, emblemY, emblemW, emblemH, emblemH * 0.42f,
            colors.paperRaised.toArgb(), ink, outline * 0.72f,
        )
        val boltSize = emblemH * 0.70f
        val bolt = Path().apply {
            moveTo(cx + boltSize * 0.08f, torsoCenterY - boltSize * 0.48f)
            lineTo(cx - boltSize * 0.31f, torsoCenterY + boltSize * 0.05f)
            lineTo(cx - boltSize * 0.02f, torsoCenterY + boltSize * 0.05f)
            lineTo(cx - boltSize * 0.12f, torsoCenterY + boltSize * 0.48f)
            lineTo(cx + boltSize * 0.31f, torsoCenterY - boltSize * 0.10f)
            lineTo(cx + boltSize * 0.02f, torsoCenterY - boltSize * 0.10f)
            close()
        }
        val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.yellow.toArgb()
            style = Paint.Style.FILL
        }
        canvas.drawPath(bolt, boltPaint)
        boltPaint.style = Paint.Style.STROKE
        boltPaint.color = ink
        boltPaint.strokeWidth = outline * 0.45f
        boltPaint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(bolt, boltPaint)

        // Head: neck, ears, antenna, shell and confident face.
        val neckW = headW * 0.26f
        val neckH = headH * 0.36f
        drawRoundBox(
            canvas, cx - neckW / 2f, headCy + headH * 0.30f, neckW, neckH, neckW * 0.30f,
            colors.paperSunken.toArgb(), ink, outline * 0.80f,
        )
        val earW = headW * 0.14f
        val earH = headH * 0.36f
        val earR = earW * 0.45f
        drawRoundBox(
            canvas, cx - headW / 2f - earW * 0.72f, headCy - earH * 0.38f, earW, earH, earR,
            teal, ink, outline * 0.9f,
        )
        drawRoundBox(
            canvas, cx + headW / 2f - earW * 0.28f, headCy - earH * 0.38f, earW, earH, earR,
            teal, ink, outline * 0.9f,
        )
        val ballX = cx
        val ballY = headCy - headH * 0.5f - headH * 0.30f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = outline * 0.9f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx, headCy - headH * 0.48f, ballX, ballY, linePaint)
        val ballFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val ballR = headH * 0.11f
        ballFill.color = ink
        canvas.drawCircle(ballX, ballY, ballR + outline * 0.35f, ballFill)
        ballFill.color = colors.green.toArgb()
        canvas.drawCircle(ballX, ballY, ballR, ballFill)

        drawRoundBox(
            canvas, cx - headW / 2f, headCy - headH / 2f, headW, headH, headH * 0.34f,
            colors.paperRaised.toArgb(), ink, outline,
        )

        // Confident face: bright eyes, raised brows and a lopsided smile.
        val eyeDx = headW * 0.205f
        val eyeY = headCy - headH * 0.05f
        val eyeR = headW * 0.074f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * eyeDx
            ballFill.color = ink
            canvas.drawCircle(ex, eyeY, eyeR, ballFill)
            ballFill.color = colors.paperRaised.toArgb()
            canvas.drawCircle(ex - eyeR * 0.32f, eyeY - eyeR * 0.34f, eyeR * 0.34f, ballFill)
        }
        canvas.drawLine(cx - eyeDx - headW * 0.09f, eyeY - headH * 0.13f, cx - eyeDx + headW * 0.08f, eyeY - headH * 0.09f, linePaint)
        canvas.drawLine(cx + eyeDx - headW * 0.08f, eyeY - headH * 0.09f, cx + eyeDx + headW * 0.09f, eyeY - headH * 0.13f, linePaint)
        val smile = Path().apply {
            moveTo(cx - headW * 0.14f, headCy + headH * 0.15f)
            quadTo(cx + headW * 0.015f, headCy + headH * 0.295f, cx + headW * 0.15f, headCy + headH * 0.14f)
            quadTo(cx + headW * 0.175f, headCy + headH * 0.11f, cx + headW * 0.185f, headCy + headH * 0.06f)
        }
        drawPathStroke(canvas, smile, ink, outline * 0.76f)

        // Left arm relaxed at the side.
        val leftHand = OffsetF(cx - r * 0.245f, shoulderY + r * 0.185f)
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(cx - torsoW * 0.42f, shoulderY),
                HorizontalPoint(cx - r * 0.215f, shoulderY + r * 0.095f),
                HorizontalPoint(leftHand.x, leftHand.y),
            ),
            ink, teal, limbOuter, limbInner,
        )
        drawHand(canvas, leftHand.x, leftHand.y, r * 0.058f, colors, ink, outline)

        // Right arm raised high, waving.
        val raisedHand = OffsetF(cx + r * 0.355f, shoulderY - r * 0.335f)
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(cx + torsoW * 0.42f, shoulderY - r * 0.015f),
                HorizontalPoint(cx + r * 0.305f, shoulderY - r * 0.145f),
                HorizontalPoint(raisedHand.x, raisedHand.y),
            ),
            ink, teal, limbOuter, limbInner,
        )
        drawHand(canvas, raisedHand.x, raisedHand.y, r * 0.064f, colors, ink, outline)

        // Little "pick me!" sparkles around the raised hand.
        drawSparkle(canvas, raisedHand.x + r * 0.135f, raisedHand.y - r * 0.095f, r * 0.078f, colors, ink, outline * 0.7f)
        drawSparkle(canvas, raisedHand.x + r * 0.150f, raisedHand.y + r * 0.095f, r * 0.040f, colors, ink, outline * 0.6f)
        drawSparkle(canvas, cx - r * 0.355f, headCy - r * 0.055f, r * 0.048f, colors, ink, outline * 0.6f)

        return bitmap
    }

    /**
     * Empty classroom bench with a dotted outline of the missing student: the "absent" sticker.
     */
    fun renderEmptyBench(dark: Boolean, sizePx: Int, density: Float): Bitmap {
        val s = sizePx.coerceAtLeast(1).toFloat()
        val colors = widgetColors(dark)
        val ink = colors.ink.toArgb()
        val bitmap = Bitmap.createBitmap(s.toInt(), s.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val outline = max(1.35f * density, s * 0.032f)

        // Ground shadow.
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colors.shadow.toArgb()
            alpha = if (dark) 130 else 45
        }
        canvas.drawOval(RectF(s * 0.14f, s * 0.855f, s * 0.86f, s * 0.955f), shadow)

        // Dotted outline of the student who is not there (head + shoulders behind the bench).
        val dotted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = colors.inkMuted.toArgb()
            alpha = 205
            strokeWidth = outline * 0.85f
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(s * 0.055f, s * 0.045f), 0f)
        }
        canvas.drawCircle(s * 0.50f, s * 0.185f, s * 0.105f, dotted)
        val shoulders = RectF(s * 0.285f, s * 0.315f, s * 0.715f, s * 0.640f)
        canvas.drawRoundRect(shoulders, s * 0.16f, s * 0.16f, dotted)

        val wood = colors.yellowSoft.toArgb()
        val teal = colors.teal.toArgb()
        val limbOuter = max(2.2f * density, s * 0.050f)
        val limbInner = limbOuter * 0.42f

        // Frame posts between backrest and seat.
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (x in listOf(s * 0.275f, s * 0.725f)) {
            framePaint.color = ink
            framePaint.strokeWidth = limbOuter
            canvas.drawLine(x, s * 0.36f, x, s * 0.62f, framePaint)
            framePaint.color = teal
            framePaint.strokeWidth = limbInner
            canvas.drawLine(x, s * 0.36f, x, s * 0.62f, framePaint)
        }

        // Backrest plank.
        drawRoundBox(
            canvas, s * 0.16f, s * 0.285f, s * 0.68f, s * 0.115f, s * 0.038f,
            wood, ink, outline,
        )
        // Seat plank.
        drawRoundBox(
            canvas, s * 0.095f, s * 0.555f, s * 0.81f, s * 0.115f, s * 0.042f,
            wood, ink, outline,
        )

        // Bench legs (teal metal frame with ink outline).
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(s * 0.19f, s * 0.655f),
                HorizontalPoint(s * 0.145f, s * 0.885f),
            ),
            ink, teal, limbOuter, limbInner,
        )
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(s * 0.81f, s * 0.655f),
                HorizontalPoint(s * 0.855f, s * 0.885f),
            ),
            ink, teal, limbOuter, limbInner,
        )
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(s * 0.315f, s * 0.655f),
                HorizontalPoint(s * 0.300f, s * 0.835f),
            ),
            ink, teal, limbOuter * 0.85f, limbInner * 0.85f,
        )
        drawLimb(
            canvas,
            listOf(
                HorizontalPoint(s * 0.685f, s * 0.655f),
                HorizontalPoint(s * 0.700f, s * 0.835f),
            ),
            ink, teal, limbOuter * 0.85f, limbInner * 0.85f,
        )

        // A few little "nobody here" dust ticks above the empty seat.
        val dust = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = colors.inkFaint.toArgb()
            strokeWidth = outline * 0.7f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(s * 0.77f, s * 0.20f, s * 0.84f, s * 0.17f, dust)
        canvas.drawLine(s * 0.81f, s * 0.27f, s * 0.88f, s * 0.26f, dust)
        canvas.drawLine(s * 0.73f, s * 0.13f, s * 0.78f, s * 0.08f, dust)
        return bitmap
    }

    // ---- Shared drawing helpers -------------------------------------------------------------

    private data class OffsetF(val x: Float, val y: Float)

    private fun HorizontalPoint(x: Float, y: Float) = OffsetF(x, y)

    private fun drawLimb(
        canvas: Canvas,
        points: List<OffsetF>,
        ink: Int,
        inner: Int,
        outerWidth: Float,
        innerWidth: Float,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        paint.color = ink
        paint.strokeWidth = outerWidth
        for (i in 0 until points.lastIndex) {
            canvas.drawLine(points[i].x, points[i].y, points[i + 1].x, points[i + 1].y, paint)
        }
        paint.color = inner
        paint.strokeWidth = innerWidth
        for (i in 0 until points.lastIndex) {
            canvas.drawLine(points[i].x, points[i].y, points[i + 1].x, points[i + 1].y, paint)
        }
    }

    private fun drawFoot(canvas: Canvas, cx: Float, cy: Float, r: Float, colors: AttBotColors, ink: Int, outline: Float) {
        val w = r * 0.155f
        val h = r * 0.080f
        drawRoundBox(canvas, cx - w / 2f, cy - h / 2f, w, h, h * 0.48f, colors.teal.toArgb(), ink, outline * 0.9f)
    }

    private fun drawHand(canvas: Canvas, cx: Float, cy: Float, radius: Float, colors: AttBotColors, ink: Int, outline: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.paperRaised.toArgb()
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = outline * 0.9f
        }
        canvas.drawCircle(cx, cy, radius, fill)
        canvas.drawCircle(cx, cy, radius, stroke)
    }

    private fun drawRoundBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        radius: Float,
        fill: Int,
        stroke: Int,
        strokeWidth: Float,
    ) {
        val rect = RectF(x, y, x + width, y + height)
        val r = radius.coerceAtMost(minOf(width, height) / 2f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fill
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, r, r, fillPaint)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawRoundRect(rect, r, r, strokePaint)
    }

    private fun drawPathStroke(canvas: Canvas, path: Path, color: Int, width: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, paint)
    }

    private fun drawSparkle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        colors: AttBotColors,
        ink: Int,
        stroke: Float,
    ) {
        val r = radius
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx + r * 0.16f, cy - r * 0.16f, cx + r, cy)
            quadTo(cx + r * 0.16f, cy + r * 0.16f, cx, cy + r)
            quadTo(cx - r * 0.16f, cy + r * 0.16f, cx - r, cy)
            quadTo(cx - r * 0.16f, cy - r * 0.16f, cx, cy - r)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.yellow.toArgb()
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, fill)
        drawPathStroke(canvas, path, ink, stroke)
    }

    private fun drawSketchOutline(
        canvas: Canvas,
        path: Path,
        colors: AttBotColors,
        strokeWidth: Float,
        alpha: Int,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.ink.toArgb()
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.alpha = alpha
        }
        canvas.drawPath(path, paint)
    }

    /** Android-Canvas port of the app's deterministic hand-drawn rounded rectangle path. */
    private fun sketchyRoundRectPath(
        width: Float,
        height: Float,
        cornerRadius: Float,
        seed: Int,
        jitter: Float,
    ): Path {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val r = cornerRadius.coerceIn(0f, minOf(w, h) / 2f)
        val points = ArrayList<OffsetF>(40)

        fun addEdge(x0: Float, y0: Float, x1: Float, y1: Float) {
            val length = hypot(x1 - x0, y1 - y0)
            val steps = max(1, ceil(length / 22f).toInt())
            for (i in 0 until steps) {
                val t = i / steps.toFloat()
                points += OffsetF(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
            }
        }

        fun addArc(cx: Float, cy: Float, startDeg: Float, sweepDeg: Float) {
            val steps = 5
            for (i in 0 until steps) {
                val a = Math.toRadians((startDeg + sweepDeg * i / steps).toDouble())
                points += OffsetF(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat())
            }
        }

        addEdge(r, 0f, w - r, 0f)
        if (r > 0f) addArc(w - r, r, -90f, 90f) else points += OffsetF(w, 0f)
        addEdge(w, r, w, h - r)
        if (r > 0f) addArc(w - r, h - r, 0f, 90f) else points += OffsetF(w, h)
        addEdge(w - r, h, r, h)
        if (r > 0f) addArc(r, h - r, 90f, 90f) else points += OffsetF(0f, h)
        addEdge(0f, h - r, 0f, r)
        if (r > 0f) addArc(r, r, 180f, 90f) else points += OffsetF(0f, 0f)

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
            val u = distance / 24f
            val dx = jitter * (sin(u + s0) * 0.65f + sin(u * 2.3f + s1) * 0.35f)
            val dy = jitter * (cos(u * 1.1f + s2) * 0.65f + cos(u * 2.7f + s0) * 0.35f)
            if (index == 0) path.moveTo(p.x + dx, p.y + dy) else path.lineTo(p.x + dx, p.y + dy)
        }
        path.close()
        return path
    }
}
