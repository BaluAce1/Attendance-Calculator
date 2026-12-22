package com.attbot.widget

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.attbot.domain.model.AttendanceLevel
import kotlin.math.roundToInt

/**
 * Small hand-drawn ring gauge drawn into a bitmap for Glance (RemoteViews cannot draw arcs).
 * When a mark changes the percentage the widget recomposes with a new sweep, so the arc visibly
 * jumps/redraws to the new value instead of animating (no animated sweep on Glance).
 */
internal object WidgetGaugeRenderer {

    fun render(
        fraction: Float,
        level: AttendanceLevel,
        dark: Boolean,
        sizePx: Int,
    ): Bitmap {
        val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val stroke = sizePx * 0.115f
        val inset = stroke / 2f + sizePx * 0.045f
        val rect = RectF(inset, inset, sizePx - inset, sizePx - inset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Pencil-ish track ring.
        paint.strokeWidth = stroke
        paint.color = if (dark) TrackNight else TrackDay
        canvas.drawArc(rect, 0f, 360f, false, paint)

        if (safeFraction > 0f) {
            paint.color = when (level) {
                AttendanceLevel.GREEN -> if (dark) GreenNight else GreenDay
                AttendanceLevel.AMBER -> if (dark) AmberNight else AmberDay
                AttendanceLevel.RED -> if (dark) RedNight else RedDay
            }
            paint.strokeWidth = stroke
            canvas.drawArc(rect, -90f, 360f * safeFraction, false, paint)

            // Faint second pencil pass, slightly offset, for the notebook hand-drawn feel.
            val sketch = RectF(rect).apply {
                val offset = sizePx * 0.012f
                inset(-offset, -offset)
            }
            paint.strokeWidth = stroke * 0.24f
            paint.alpha = 105
            canvas.drawArc(sketch, -90f, 360f * safeFraction * 0.97f, false, paint)
            paint.alpha = 255
        }
        return bitmap
    }

    private const val TrackDay = 0xFFE9DFC8.toInt()
    private const val TrackNight = 0xFF2F3442.toInt()
    private const val GreenDay = 0xFF2E9E5B.toInt()
    private const val GreenNight = 0xFF4CCB84.toInt()
    private const val AmberDay = 0xFFF2A93B.toInt()
    private const val AmberNight = 0xFFFFC048.toInt()
    private const val RedDay = 0xFFF0564F.toInt()
    private const val RedNight = 0xFFFF7269.toInt()
}

/** Ring gauge bitmap with a real Glance [Text] percentage overlaid in the centre. */
@Composable
internal fun WidgetGauge(
    fraction: Float,
    percentText: String,
    description: String,
    level: AttendanceLevel,
    modifier: GlanceModifier = GlanceModifier,
    size: Dp = 60.dp,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val sizePx = (size.value * density).roundToInt().coerceAtLeast(48)
    val bitmap = remember(fraction, level, dark, sizePx) {
        WidgetGaugeRenderer.render(fraction, level, dark, sizePx)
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
                color = ColorProvider(day = InkDay, night = InkNight),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

private val InkDay = androidx.compose.ui.graphics.Color(0xFF1E2430)
private val InkNight = androidx.compose.ui.graphics.Color(0xFFF4ECDC)
