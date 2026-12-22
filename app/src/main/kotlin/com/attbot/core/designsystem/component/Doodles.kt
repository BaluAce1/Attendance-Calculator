package com.attbot.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Original hand-drawn four-point sparkle with a tiny companion dot. Purely decorative. */
@Composable
fun SparkleDoodle(
    modifier: Modifier = Modifier,
    color: Color,
    size: Dp = 26.dp,
    strokeWidth: Dp = 2.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.46f
        val cy = h * 0.5f
        val long = w * 0.36f
        val short = w * 0.11f
        val path = Path().apply {
            moveTo(cx, cy - long)
            quadraticTo(cx + short * 0.4f, cy - short * 0.4f, cx + long, cy)
            quadraticTo(cx + short * 0.4f, cy + short * 0.4f, cx, cy + long)
            quadraticTo(cx - short * 0.4f, cy + short * 0.4f, cx - long, cy)
            quadraticTo(cx - short * 0.4f, cy - short * 0.4f, cx, cy - long)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(color = color, radius = w * 0.055f, center = Offset(w * 0.86f, h * 0.2f))
    }
}

/** Wavy hand-drawn underline / squiggle. Purely decorative. */
@Composable
fun SquiggleDoodle(
    modifier: Modifier = Modifier,
    color: Color,
    strokeWidth: Dp = 2.5.dp,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val amplitude = (h / 2f - strokeWidth.toPx() / 2f).coerceAtLeast(1f)
        val waves = 3f
        val steps = 28
        val path = Path()
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = w * t
            val y = midY + amplitude * kotlin.math.sin(t * waves * 2f * Math.PI.toFloat()) * (0.55f + 0.45f * kotlin.math.sin(t * Math.PI.toFloat()))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Three little motion ticks, like pencil emphasis marks around a doodle. Purely decorative. */
@Composable
fun TickDoodle(
    modifier: Modifier = Modifier,
    color: Color,
    strokeWidth: Dp = 2.dp,
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.12f, h * 0.2f), Offset(w * 0.36f, h * 0.08f), stroke.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.08f, h * 0.52f), Offset(w * 0.32f, h * 0.46f), stroke.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.18f, h * 0.86f), Offset(w * 0.38f, h * 0.72f), stroke.width, StrokeCap.Round)
    }
}
