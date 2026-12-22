package com.attbot.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.attbot.core.common.PercentFormatter
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.core.designsystem.theme.Motion
import com.attbot.core.designsystem.theme.statusFill
import com.attbot.core.designsystem.theme.statusSoft
import com.attbot.core.designsystem.theme.statusText
import com.attbot.domain.model.AttendanceLevel
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val TOTAL_SWEEP = 270f

/**
 * Hand-drawn circular attendance gauge.
 *
 * Visual anatomy (outer → inner): ink outline around the whole track, paper track, ink outline
 * around the progress arc, status-coloured progress arc with a soft marker highlight, and a
 * sunny-yellow pin at the target percentage. The centre holds the percentage in Kalam Bold and
 * a status sticker chip.
 *
 * Motion: the sweep and the displayed number are driven by [animateFloatAsState] with the same
 * tween, so the percentage counts up/down in step with the arc. Compose reads the system animator
 * duration scale, so everything snaps instantly when animations are turned off system-wide. When
 * the percentage goes up, the number also gets a brief, gentle scale pulse (1.0 → 1.07 → 1.0) —
 * subtle feedback on an improvement without confetti or bouncing layouts.
 *
 * @param percent display percentage (0..100, already rounded for display).
 * @param targetPercent target percentage (0..100) marked on the ring.
 * @param level drives the progress colour (RED / AMBER / GREEN).
 * @param statusLabel short sticker text such as "On track".
 * @param hasData false renders an empty track with a "–" value (nothing conducted yet).
 * @param compact tightens the ring, arc and centre text for small inline gauges (e.g. Plan).
 */
@Composable
fun AttendanceGauge(
    percent: Double,
    targetPercent: Double,
    level: AttendanceLevel,
    statusLabel: String,
    modifier: Modifier = Modifier,
    hasData: Boolean = true,
    gaugeSize: Dp = 224.dp,
    compact: Boolean = false,
) {
    val colors = AttBotTheme.colors
    val typography = AttBotType.current
    val safePercent = if (percent.isFinite()) percent.coerceIn(0.0, 100.0) else 0.0
    val targetFraction = if (targetPercent.isFinite()) (targetPercent / 100.0).coerceIn(0.0, 1.0).toFloat() else 0f
    val targetValue = if (hasData) (safePercent / 100.0).coerceIn(0.0, 1.0).toFloat() else 0f

    val progress by animateFloatAsState(
        targetValue = targetValue,
        animationSpec = tween(durationMillis = Motion.gaugeSweepMillis, easing = FastOutSlowInEasing),
        label = "gaugeSweep",
    )

    // The big number follows the same curve as the arc so the value visibly counts up/down.
    val animatedPercent by animateFloatAsState(
        targetValue = if (hasData) safePercent.toFloat() else 0f,
        animationSpec = tween(durationMillis = Motion.gaugeSweepMillis, easing = FastOutSlowInEasing),
        label = "gaugeValue",
    )

    // Gentle scale pulse on the number only when the value actually increases.
    val valuePulse = remember { Animatable(1f) }
    var previousTarget by remember { mutableFloatStateOf(targetValue) }
    LaunchedEffect(targetValue, hasData) {
        if (hasData && targetValue > previousTarget + 0.0001f) {
            valuePulse.snapTo(1f)
            valuePulse.animateTo(1.07f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
            valuePulse.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        }
        previousTarget = targetValue
    }

    val fillColor = colors.statusFill(level)
    // Rendered as a large number + smaller "%" so the value never touches the ring.
    val valueText = if (hasData) PercentFormatter.formatPercent(animatedPercent.toDouble()) else "–"
    val accessibility = if (hasData) {
        "Attendance ${PercentFormatter.formatPercent(safePercent)} percent, " +
            "target ${PercentFormatter.formatTrimmed(targetPercent)} percent"
    } else {
        "Attendance not started, target ${PercentFormatter.formatTrimmed(targetPercent)} percent"
    }

    Box(
        modifier = modifier.size(gaugeSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .semantics {
                    contentDescription = accessibility
                    stateDescription = statusLabel
                },
        ) {
            val ringInset = (if (compact) 28.dp else 44.dp).toPx()
            val ringDiameter = min(size.width, size.height) - ringInset
            val ringTopLeft = Offset((size.width - ringDiameter) / 2f, (size.height - ringDiameter) / 2f)
            val ringSize = Size(ringDiameter, ringDiameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val arcWidth = (if (compact) 11.dp else 16.dp).toPx()
            val outlineExtra = (if (compact) 3.dp else 4.dp).toPx()
            val centerRadius = ringDiameter / 2f

            // 1. Track with ink outline.
            drawArc(
                color = colors.ink,
                startAngle = START_ANGLE,
                sweepAngle = TOTAL_SWEEP,
                useCenter = false,
                topLeft = ringTopLeft,
                size = ringSize,
                style = Stroke(width = arcWidth + outlineExtra, cap = StrokeCap.Round),
            )
            drawArc(
                color = colors.paperSunken,
                startAngle = START_ANGLE,
                sweepAngle = TOTAL_SWEEP,
                useCenter = false,
                topLeft = ringTopLeft,
                size = ringSize,
                style = Stroke(width = arcWidth, cap = StrokeCap.Round),
            )

            // 2. Progress arc with ink outline (only when there is something to show).
            val sweep = progress * TOTAL_SWEEP
            if (sweep > 0.5f) {
                drawArc(
                    color = colors.ink,
                    startAngle = START_ANGLE,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = arcWidth + outlineExtra, cap = StrokeCap.Round),
                )
                drawArc(
                    color = fillColor,
                    startAngle = START_ANGLE,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = arcWidth, cap = StrokeCap.Round),
                )
                // Pencil-highlight streak + slightly offset second pass for a hand-coloured look.
                drawArc(
                    color = fillColor.copy(alpha = 0.55f),
                    startAngle = START_ANGLE + 2.5f,
                    sweepAngle = (sweep - 5f).coerceAtLeast(0f),
                    useCenter = false,
                    topLeft = Offset(ringTopLeft.x + 2.5.dp.toPx(), ringTopLeft.y + 2.dp.toPx()),
                    size = Size(ringDiameter - 5.dp.toPx(), ringDiameter - 4.dp.toPx()),
                    style = Stroke(width = arcWidth * 0.42f, cap = StrokeCap.Round),
                )
                drawArc(
                    color = Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.38f),
                    startAngle = START_ANGLE + 6f,
                    sweepAngle = (sweep * 0.55f - 6f).coerceAtLeast(0f),
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // 3. Target pin on the ring.
            drawTargetMarker(
                center = center,
                radius = centerRadius,
                arcWidth = arcWidth,
                fraction = targetFraction,
                ink = colors.ink,
                dotFill = colors.yellow,
                dotOutline = colors.ink,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.graphicsLayer {
                    scaleX = valuePulse.value
                    scaleY = valuePulse.value
                    transformOrigin = TransformOrigin.Center
                },
            ) {
                Text(
                    text = valueText,
                    style = if (compact) {
                        typography.gaugeValue.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                        )
                    } else {
                        typography.gaugeValue.copy(fontWeight = FontWeight.Bold)
                    },
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                if (hasData) {
                    Text(
                        text = "%",
                        style = if (compact) {
                            typography.gaugeValue.copy(fontSize = 15.sp, lineHeight = 17.sp)
                        } else {
                            typography.gaugeValue.copy(fontSize = 20.sp, lineHeight = 22.sp)
                        },
                        color = colors.ink,
                        modifier = Modifier.padding(
                            start = 1.dp,
                            bottom = if (compact) 4.dp else 6.dp,
                        ),
                    )
                }
            }
            StickerChip(
                text = statusLabel,
                containerColor = colors.statusSoft(level),
                contentColor = colors.statusText(level),
                outlineColor = colors.statusText(level),
                seed = 23,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private fun DrawScope.drawTargetMarker(
    center: Offset,
    radius: Float,
    arcWidth: Float,
    fraction: Float,
    ink: Color,
    dotFill: Color,
    dotOutline: Color,
) {
    val angleRad = Math.toRadians((START_ANGLE + TOTAL_SWEEP * fraction).toDouble())
    val dirX = cos(angleRad).toFloat()
    val dirY = sin(angleRad).toFloat()

    // Short radial tick across the track.
    val inner = radius - arcWidth / 2f - 1.dp.toPx()
    val outer = radius + arcWidth / 2f + 1.dp.toPx()
    drawLine(
        color = ink,
        start = Offset(center.x + dirX * inner, center.y + dirY * inner),
        end = Offset(center.x + dirX * outer, center.y + dirY * outer),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
    )

    // Yellow pin just outside the track (sized to stay inside the 44dp reserved margin).
    val pinDistance = radius + arcWidth / 2f + 7.dp.toPx()
    val pinCenter = Offset(center.x + dirX * pinDistance, center.y + dirY * pinDistance)
    val pinRadius = 5.5.dp.toPx()
    drawCircle(color = dotOutline, radius = pinRadius + 1.5.dp.toPx(), center = pinCenter)
    drawCircle(color = dotFill, radius = pinRadius, center = pinCenter)
}
