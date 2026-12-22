package com.attbot.widget

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.attbot.core.designsystem.theme.DarkAttBotColors
import com.attbot.core.designsystem.theme.LightAttBotColors
import com.attbot.core.designsystem.theme.statusFill
import com.attbot.domain.model.AttendanceLevel
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hand-drawn ring gauge drawn into a bitmap for Glance (RemoteViews cannot draw arcs). It mirrors
 * the app's [com.attbot.core.designsystem.component.AttendanceGauge]: a 270° open arc in ink with
 * a paper-sunken track, status-coloured progress with a white pencil highlight, and a sunny-yellow
 * target pin on the ring. The arc jumps directly to the new value (no animation on Glance).
 */
internal object WidgetGaugeRenderer {

    private const val START_ANGLE = 135f
    private const val TOTAL_SWEEP = 270f

    fun render(
        fraction: Float,
        targetFraction: Float,
        level: AttendanceLevel,
        dark: Boolean,
        sizePx: Int,
    ): Bitmap {
        val s = sizePx.coerceAtLeast(1).toFloat()
        val colors = widgetColors(dark)
        val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        val safeTarget = if (targetFraction.isFinite()) targetFraction.coerceIn(0f, 1f) else 0f
        val bitmap = Bitmap.createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val stroke = s * 0.108f
        val outlineExtra = s * 0.030f
        val pinRadius = s * 0.036f
        val pinOutline = s * 0.013f
        val pinGap = s * 0.034f
        val radius = s / 2f - stroke / 2f - pinGap - pinRadius - pinOutline
        val cx = s / 2f
        val cy = s / 2f
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // 1. Track with ink outline.
        paint.strokeWidth = stroke + outlineExtra
        paint.color = colors.ink.toArgb()
        canvas.drawArc(rect, START_ANGLE, TOTAL_SWEEP, false, paint)
        paint.strokeWidth = stroke
        paint.color = colors.paperSunken.toArgb()
        canvas.drawArc(rect, START_ANGLE, TOTAL_SWEEP, false, paint)

        // 2. Progress arc with ink outline and hand-coloured highlight passes.
        val sweep = safeFraction * TOTAL_SWEEP
        if (sweep > 0.5f) {
            paint.strokeWidth = stroke + outlineExtra
            paint.color = colors.ink.toArgb()
            canvas.drawArc(rect, START_ANGLE, sweep, false, paint)

            val fill = colors.statusFill(level).toArgb()
            paint.strokeWidth = stroke
            paint.color = fill
            canvas.drawArc(rect, START_ANGLE, sweep, false, paint)

            paint.strokeWidth = stroke * 0.42f
            paint.alpha = 135
            val sketch = RectF(
                rect.left + s * 0.011f,
                rect.top + s * 0.008f,
                rect.right - s * 0.008f,
                rect.bottom - s * 0.011f,
            )
            canvas.drawArc(
                sketch,
                START_ANGLE + 2.5f,
                (sweep - 5f).coerceAtLeast(0f),
                false,
                paint,
            )

            paint.alpha = if (dark) 56 else 97
            paint.color = android.graphics.Color.WHITE
            paint.strokeWidth = (s * 0.032f).coerceAtLeast(1.2f)
            canvas.drawArc(
                rect,
                START_ANGLE + 6f,
                (sweep * 0.55f - 6f).coerceAtLeast(0f),
                false,
                paint,
            )
            paint.alpha = 255
        }

        // 3. Target pin on the ring.
        val angleRad = Math.toRadians((START_ANGLE + TOTAL_SWEEP * safeTarget).toDouble())
        val dirX = cos(angleRad).toFloat()
        val dirY = sin(angleRad).toFloat()
        paint.strokeWidth = s * 0.030f
        paint.color = colors.ink.toArgb()
        val tickInner = radius - stroke / 2f - s * 0.008f
        val tickOuter = radius + stroke / 2f + s * 0.008f
        canvas.drawLine(
            cx + dirX * tickInner,
            cy + dirY * tickInner,
            cx + dirX * tickOuter,
            cy + dirY * tickOuter,
            paint,
        )
        val pinDistance = radius + stroke / 2f + pinGap + pinRadius
        val pinX = cx + dirX * pinDistance
        val pinY = cy + dirY * pinDistance
        paint.style = Paint.Style.FILL
        paint.color = colors.ink.toArgb()
        canvas.drawCircle(pinX, pinY, pinRadius + pinOutline, paint)
        paint.color = colors.yellow.toArgb()
        canvas.drawCircle(pinX, pinY, pinRadius, paint)
        return bitmap
    }
}

/** Ring gauge bitmap with a real Glance [Text] percentage overlaid in the centre. */
@Composable
internal fun WidgetGauge(
    fraction: Float,
    targetFraction: Float,
    percentText: String,
    description: String,
    level: AttendanceLevel,
    modifier: GlanceModifier = GlanceModifier,
    size: Dp = 74.dp,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val sizePx = (size.value * density).roundToInt().coerceAtLeast(48)
    val bitmap = remember(fraction, targetFraction, level, dark, sizePx) {
        WidgetGaugeRenderer.render(fraction, targetFraction, level, dark, sizePx)
    }
    val percentSize = when {
        percentText.length <= 3 -> 16.sp
        percentText.length <= 5 -> 14.sp
        else -> 12.sp
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = description,
            modifier = GlanceModifier.size(size),
        )
        Text(
            text = percentText,
            style = TextStyle(
                color = ColorProvider(
                    day = LightAttBotColors.ink,
                    night = DarkAttBotColors.ink,
                ),
                fontSize = percentSize,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily("casual"),
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}
