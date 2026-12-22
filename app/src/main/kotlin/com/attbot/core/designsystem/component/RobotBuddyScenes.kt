package com.attbot.core.designsystem.component

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.theme.AttBotColors

// ---------------------------------------------------------------------------------------------
// Scene dispatcher + shared robot building blocks
// ---------------------------------------------------------------------------------------------

internal fun DrawScope.drawRobotScene(mood: RobotMood, colors: AttBotColors) {
    val sticker = colors.robotStickerColors()
    when (mood) {
        RobotMood.UNKNOWN -> drawCuriousScene(sticker)
        RobotMood.BEACH -> drawBeachScene(sticker)
        RobotMood.CONFIDENT -> drawConfidentScene(sticker)
        RobotMood.ALMOST -> drawAlmostScene(sticker)
        RobotMood.NERVOUS -> drawNervousScene(sticker)
        RobotMood.SCARED -> drawScaredScene(sticker)
        RobotMood.SPOOKY -> drawSpookyScene(sticker)
        RobotMood.GRAVE -> drawGraveScene(sticker)
    }
}

/**
 * The robot is a sticker pasted onto the page, so in dark mode it keeps its light-mode palette
 * (dark ink outlines on a cream head, soft teal torso) instead of inverting with the theme.
 * Drawing it with dark tokens produced cream "chalk" outlines, a head/torso that vanished into
 * the dark card and a face drawn light-on-black, which made every mood reaction unreadable.
 */
private fun AttBotColors.robotStickerColors(): AttBotColors {
    if (!isDark) return this
    return copy(
        ink = Color(0xFF1E2430),
        inkMuted = Color(0xFF4B5563),
        inkFaint = Color(0xFF9A9488),
        paperRaised = Color(0xFFFFFDF5),
        paperSunken = Color(0xFFF5ECD6),
        teal = Color(0xFF0E9F9A),
        tealSoft = Color(0xFFD2F2EE),
        blue = Color(0xFF3B9FD8),
        blueSoft = Color(0xFFD7EDFB),
        coralSoft = Color(0xFFFFDFDA),
        // Warm night sand for the beach scene so the strip still reads on a dark card.
        yellowSoft = Color(0xFF8A6D35),
        shadow = Color(0xFF050403),
    )
}

/**
 * Ink for props drawn loose on the page background (question mark, shock ticks, bat, sun rays).
 * The robot's own outlines switch to dark ink in the sticker palette, so background props need
 * the page ink instead or they disappear in dark mode.
 */
private val AttBotColors.propInk: Color
    get() = if (isDark) Color(0xFFF3EBDD) else ink

/** Standing-robot proportions (normalised to full robot height [R], feet near [gy]). */
private class Standing(val cx: Float, val gy: Float, val R: Float) {
    val torsoW = R * 0.31f
    val torsoH = R * 0.25f
    val hipY = gy - R * 0.255f
    val torsoTop = hipY - torsoH
    val torsoCenter = Offset(cx, (torsoTop + hipY) / 2f)
    val torsoBottom = hipY
    val headW = R * 0.42f
    val headH = R * 0.33f
    val headCy = torsoTop - R * 0.035f - headH / 2f
    val headCenter = Offset(cx, headCy)
    val shoulderY = torsoTop + torsoH * 0.22f
    val leftShoulder = Offset(cx - torsoW * 0.5f, shoulderY)
    val rightShoulder = Offset(cx + torsoW * 0.5f, shoulderY)
    val leftHip = Offset(cx - torsoW * 0.24f, hipY)
    val rightHip = Offset(cx + torsoW * 0.24f, hipY)
}

private fun DrawScope.outlineWidth(R: Float): Float = (R * 0.042f).coerceAtLeast(1.4.dp.toPx())

private fun DrawScope.drawShadow(cx: Float, gy: Float, R: Float, colors: AttBotColors) {
    val alpha = if (colors.isDark) 0.42f else 0.14f
    drawOval(
        color = colors.shadow.copy(alpha = alpha),
        topLeft = Offset(cx - R * 0.30f, gy - R * 0.045f),
        size = Size(R * 0.60f, R * 0.085f),
    )
}

private fun DrawScope.drawLimb(
    points: List<Offset>,
    R: Float,
    colors: AttBotColors,
    widthScale: Float = 1f,
) {
    val outer = (R * 0.062f * widthScale).coerceAtLeast(2.6.dp.toPx())
    val inner = outer * 0.40f
    points.zipWithNext { a, b ->
        drawLine(colors.ink, a, b, strokeWidth = outer, cap = StrokeCap.Round)
    }
    points.zipWithNext { a, b ->
        drawLine(colors.teal, a, b, strokeWidth = inner, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawHand(
    center: Offset,
    R: Float,
    colors: AttBotColors,
    outline: Float,
    fist: Boolean = false,
) {
    if (fist) {
        val half = R * 0.066f
        val tl = Offset(center.x - half, center.y - half)
        val radius = CornerRadius(half * 0.62f, half * 0.62f)
        drawRoundRect(colors.paperRaised, tl, Size(half * 2f, half * 2f), radius)
        drawRoundRect(colors.ink, tl, Size(half * 2f, half * 2f), radius, style = Stroke(outline * 0.9f))
        drawLine(
            color = colors.ink.copy(alpha = 0.55f),
            start = Offset(center.x - half * 0.45f, center.y + half * 0.32f),
            end = Offset(center.x + half * 0.45f, center.y + half * 0.32f),
            strokeWidth = outline * 0.42f,
            cap = StrokeCap.Round,
        )
    } else {
        val radius = R * 0.058f
        drawCircle(colors.paperRaised, radius, center)
        drawCircle(colors.ink, radius, center, style = Stroke(outline * 0.9f))
    }
}

private fun DrawScope.drawArm(
    shoulder: Offset,
    elbow: Offset,
    hand: Offset,
    R: Float,
    colors: AttBotColors,
    outline: Float,
    fist: Boolean = false,
) {
    drawLimb(listOf(shoulder, elbow, hand), R, colors)
    drawHand(hand, R, colors, outline, fist)
}

private fun DrawScope.drawFoot(
    center: Offset,
    angleDeg: Float,
    R: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val w = R * 0.155f
    val h = R * 0.080f
    rotate(angleDeg, center) {
        val tl = Offset(center.x - w / 2f, center.y - h / 2f)
        val radius = CornerRadius(h * 0.48f, h * 0.48f)
        drawRoundRect(colors.teal, tl, Size(w, h), radius)
        drawRoundRect(colors.ink, tl, Size(w, h), radius, style = Stroke(outline * 0.9f))
    }
}

private fun DrawScope.drawRobotTorso(
    center: Offset,
    w: Float,
    h: Float,
    tiltDeg: Float,
    accent: Color,
    colors: AttBotColors,
    outline: Float,
) {
    rotate(tiltDeg, center) {
        val tl = Offset(center.x - w / 2f, center.y - h / 2f)
        val radius = CornerRadius(w * 0.30f, w * 0.30f)
        drawRoundRect(colors.tealSoft, tl, Size(w, h), radius)
        drawRoundRect(colors.ink, tl, Size(w, h), radius, style = Stroke(outline))

        // Little chest emblem with a mood-coloured power bolt.
        val pw = w * 0.48f
        val ph = h * 0.44f
        val ptl = Offset(center.x - pw / 2f, center.y - ph / 2f)
        val pRadius = CornerRadius(ph * 0.42f, ph * 0.42f)
        drawRoundRect(colors.paperRaised, ptl, Size(pw, ph), pRadius)
        drawRoundRect(colors.ink, ptl, Size(pw, ph), pRadius, style = Stroke(outline * 0.72f))
        val bs = ph * 0.70f
        val bolt = Path().apply {
            moveTo(center.x + bs * 0.08f, center.y - bs * 0.48f)
            lineTo(center.x - bs * 0.31f, center.y + bs * 0.05f)
            lineTo(center.x - bs * 0.02f, center.y + bs * 0.05f)
            lineTo(center.x - bs * 0.12f, center.y + bs * 0.48f)
            lineTo(center.x + bs * 0.31f, center.y - bs * 0.10f)
            lineTo(center.x + bs * 0.02f, center.y - bs * 0.10f)
            close()
        }
        drawPath(bolt, color = accent)
        drawPath(
            bolt,
            color = colors.ink,
            style = Stroke(width = outline * 0.45f, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawRobotHead(
    center: Offset,
    w: Float,
    h: Float,
    tiltDeg: Float,
    mood: RobotMood,
    colors: AttBotColors,
    outline: Float,
    accent: Color,
) {
    val ink = colors.ink
    rotate(tiltDeg, center) {
        // Short neck stem connecting the head to the torso.
        val neckW = w * 0.26f
        val neckH = h * 0.36f
        val neckTL = Offset(center.x - neckW / 2f, center.y + h * 0.30f)
        val neckRadius = CornerRadius(neckW * 0.30f, neckW * 0.30f)
        drawRoundRect(colors.paperSunken, neckTL, Size(neckW, neckH), neckRadius)
        drawRoundRect(colors.ink, neckTL, Size(neckW, neckH), neckRadius, style = Stroke(outline * 0.80f))

        // Side ears behind the head.
        val earW = w * 0.14f
        val earH = h * 0.36f
        val earR = CornerRadius(earW * 0.45f, earW * 0.45f)
        val leftEar = Offset(center.x - w / 2f - earW * 0.72f, center.y - earH * 0.38f)
        val rightEar = Offset(center.x + w / 2f - earW * 0.28f, center.y - earH * 0.38f)
        drawRoundRect(colors.teal, leftEar, Size(earW, earH), earR)
        drawRoundRect(colors.teal, rightEar, Size(earW, earH), earR)
        drawRoundRect(ink, leftEar, Size(earW, earH), earR, style = Stroke(outline * 0.9f))
        drawRoundRect(ink, rightEar, Size(earW, earH), earR, style = Stroke(outline * 0.9f))

        // Antenna.
        val ballCenter = Offset(center.x, center.y - h * 0.5f - h * 0.30f)
        val ballR = h * 0.11f
        drawLine(
            color = ink,
            start = Offset(center.x, center.y - h * 0.48f),
            end = Offset(center.x, ballCenter.y),
            strokeWidth = outline * 0.9f,
            cap = StrokeCap.Round,
        )
        drawCircle(ink, ballR + outline * 0.35f, ballCenter)
        drawCircle(accent, ballR, ballCenter)

        // Head shell. The scared robot gets the anime fade: a dark-blue top melting into the
        // pale shell at the chin, like panicked cel shading.
        val tl = Offset(center.x - w / 2f, center.y - h / 2f)
        val radius = CornerRadius(h * 0.34f, h * 0.34f)
        if (mood == RobotMood.SCARED) {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF24425F),
                        Color(0xFF5B84AD),
                        colors.paperRaised,
                    ),
                    startY = tl.y,
                    endY = tl.y + h,
                ),
                topLeft = tl,
                size = Size(w, h),
                cornerRadius = radius,
            )
        } else {
            drawRoundRect(colors.paperRaised, tl, Size(w, h), radius)
        }
        drawRoundRect(ink, tl, Size(w, h), radius, style = Stroke(outline))

        drawFace(mood, center.x, center.y, w, h, colors, outline)
    }
}

private fun DrawScope.drawFace(
    mood: RobotMood,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val ink = colors.ink
    val thin = outline * 0.76f
    val white = colors.paperRaised
    val eyeDx = w * 0.205f
    val eyeY = cy - h * 0.05f
    val leftEye = Offset(cx - eyeDx, eyeY)
    val rightEye = Offset(cx + eyeDx, eyeY)
    val mouth = Offset(cx, cy + h * 0.20f)

    when (mood) {
        RobotMood.UNKNOWN -> {
            val eyeR = w * 0.070f
            for (eye in listOf(leftEye, rightEye)) {
                drawCircle(ink, eyeR, eye)
                drawCircle(white, eyeR * 0.30f, eye + Offset(-eyeR * 0.30f, -eyeR * 0.30f))
            }
            drawCircle(ink, w * 0.058f, Offset(cx, cy + h * 0.30f), style = Stroke(thin))
        }

        RobotMood.BEACH -> {
            val lensR = w * 0.120f
            val lensL = Offset(leftEye.x, eyeY)
            val lensRPos = Offset(rightEye.x, eyeY)
            drawLine(
                color = ink,
                start = Offset(cx - w * 0.42f, eyeY - h * 0.03f),
                end = Offset(lensL.x - lensR, eyeY),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(cx + w * 0.42f, eyeY - h * 0.03f),
                end = Offset(lensRPos.x + lensR, eyeY),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(lensL.x + lensR, eyeY),
                end = Offset(lensRPos.x - lensR, eyeY),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawCircle(ink, lensR, lensL)
            drawCircle(ink, lensR, lensRPos)
            drawLine(
                color = white.copy(alpha = 0.75f),
                start = lensL + Offset(-lensR * 0.45f, -lensR * 0.30f),
                end = lensL + Offset(lensR * 0.05f, -lensR * 0.55f),
                strokeWidth = thin * 0.72f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = white.copy(alpha = 0.75f),
                start = lensRPos + Offset(-lensR * 0.45f, -lensR * 0.30f),
                end = lensRPos + Offset(lensR * 0.05f, -lensR * 0.55f),
                strokeWidth = thin * 0.72f,
                cap = StrokeCap.Round,
            )
            drawSmile(ink, Offset(cx, cy + h * 0.18f), w * 0.145f, outline)
        }

        RobotMood.CONFIDENT -> {
            // Determined brows, bright eyes and a lopsided smirk.
            val eyeR = w * 0.074f
            for (eye in listOf(leftEye, rightEye)) {
                drawCircle(ink, eyeR, eye)
                drawCircle(white, eyeR * 0.34f, eye + Offset(-eyeR * 0.32f, -eyeR * 0.34f))
            }
            drawLine(
                color = ink,
                start = Offset(leftEye.x - w * 0.090f, eyeY - h * 0.130f),
                end = Offset(leftEye.x + w * 0.080f, eyeY - h * 0.090f),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(rightEye.x - w * 0.080f, eyeY - h * 0.090f),
                end = Offset(rightEye.x + w * 0.090f, eyeY - h * 0.130f),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            val smirk = Path().apply {
                moveTo(cx - w * 0.14f, cy + h * 0.150f)
                quadraticTo(cx + w * 0.015f, cy + h * 0.295f, cx + w * 0.145f, cy + h * 0.140f)
                quadraticTo(cx + w * 0.175f, cy + h * 0.110f, cx + w * 0.185f, cy + h * 0.060f)
            }
            drawPath(
                smirk,
                color = ink,
                style = Stroke(width = thin, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        RobotMood.ALMOST -> {
            val pupilR = w * 0.048f
            for (eye in listOf(leftEye, rightEye)) {
                drawCircle(ink, pupilR, eye + Offset(w * 0.020f, h * 0.025f))
                drawLine(
                    color = ink,
                    start = Offset(eye.x - w * 0.095f, eye.y - h * 0.045f),
                    end = Offset(eye.x + w * 0.095f, eye.y - h * 0.045f),
                    strokeWidth = outline * 0.9f,
                    cap = StrokeCap.Round,
                )
            }
            drawLine(
                color = ink,
                start = Offset(cx - w * 0.095f, mouth.y + h * 0.035f),
                end = Offset(cx + w * 0.085f, mouth.y - h * 0.005f),
                strokeWidth = outline * 0.9f,
                cap = StrokeCap.Round,
            )
        }

        RobotMood.NERVOUS -> {
            val eyeR = w * 0.086f
            for (eye in listOf(leftEye, rightEye)) {
                drawCircle(ink, eyeR, eye, style = Stroke(thin))
                drawCircle(ink, w * 0.027f, eye + Offset(0f, h * 0.015f))
            }
            val wobble = Path().apply {
                moveTo(cx - w * 0.17f, mouth.y + h * 0.02f)
                lineTo(cx - w * 0.085f, mouth.y - h * 0.045f)
                lineTo(cx, mouth.y + h * 0.025f)
                lineTo(cx + w * 0.085f, mouth.y - h * 0.045f)
                lineTo(cx + w * 0.17f, mouth.y + h * 0.02f)
            }
            drawPath(
                wobble,
                color = ink,
                style = Stroke(width = thin, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        RobotMood.SCARED -> {
            // High worried brows, huge saucer eyes and a wide scream.
            val eyeR = w * 0.105f
            val eyeShiftY = h * 0.025f
            for (eye in listOf(leftEye, rightEye)) {
                val c = eye + Offset(0f, eyeShiftY)
                drawCircle(white, eyeR, c)
                drawCircle(ink, eyeR, c, style = Stroke(thin * 1.05f))
                drawCircle(ink, w * 0.030f, c + Offset(0f, h * 0.010f))
            }
            drawLine(
                color = ink,
                start = Offset(leftEye.x - w * 0.085f, eyeY - h * 0.115f),
                end = Offset(leftEye.x + w * 0.070f, eyeY - h * 0.175f),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(rightEye.x - w * 0.070f, eyeY - h * 0.175f),
                end = Offset(rightEye.x + w * 0.085f, eyeY - h * 0.115f),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            // Wide open scream with a tongue and upper teeth.
            drawOval(
                color = ink,
                topLeft = Offset(cx - w * 0.085f, cy + h * 0.095f),
                size = Size(w * 0.17f, h * 0.25f),
            )
            drawOval(
                color = colors.coral,
                topLeft = Offset(cx - w * 0.045f, cy + h * 0.245f),
                size = Size(w * 0.090f, h * 0.072f),
            )
            drawRoundRect(
                color = colors.paperRaised,
                topLeft = Offset(cx - w * 0.055f, cy + h * 0.110f),
                size = Size(w * 0.110f, h * 0.038f),
                cornerRadius = CornerRadius(w * 0.015f, w * 0.015f),
            )
        }

        RobotMood.GRAVE -> {
            // Peacefully closed eyes and a tiny flat mouth: asleep for good (in the attendance).
            val eyeR = w * 0.062f
            for (eye in listOf(leftEye, rightEye)) {
                drawArc(
                    color = ink,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(eye.x - eyeR, eye.y - eyeR),
                    size = Size(eyeR * 2f, eyeR * 2f),
                    style = Stroke(width = thin, cap = StrokeCap.Round),
                )
            }
            drawLine(
                color = ink,
                start = Offset(cx - w * 0.070f, mouth.y + h * 0.030f),
                end = Offset(cx, mouth.y + h * 0.055f),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ink,
                start = Offset(cx, mouth.y + h * 0.055f),
                end = Offset(cx + w * 0.070f, mouth.y + h * 0.030f),
                strokeWidth = thin,
                cap = StrokeCap.Round,
            )
        }

        RobotMood.SPOOKY -> {
            val arm = w * 0.090f
            for (eye in listOf(leftEye, rightEye)) {
                drawLine(
                    color = ink,
                    start = eye + Offset(-arm, -arm),
                    end = eye + Offset(arm, arm),
                    strokeWidth = outline * 0.9f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = ink,
                    start = eye + Offset(-arm, arm),
                    end = eye + Offset(arm, -arm),
                    strokeWidth = outline * 0.9f,
                    cap = StrokeCap.Round,
                )
            }
            val teeth = Path().apply {
                moveTo(cx - w * 0.20f, cy + h * 0.25f)
                lineTo(cx - w * 0.13f, cy + h * 0.16f)
                lineTo(cx - w * 0.06f, cy + h * 0.26f)
                lineTo(cx + w * 0.01f, cy + h * 0.16f)
                lineTo(cx + w * 0.08f, cy + h * 0.26f)
                lineTo(cx + w * 0.15f, cy + h * 0.16f)
                lineTo(cx + w * 0.21f, cy + h * 0.25f)
            }
            drawPath(
                teeth,
                color = ink,
                style = Stroke(width = outline * 0.86f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun DrawScope.drawSmile(ink: Color, center: Offset, radius: Float, stroke: Float) {
    drawArc(
        color = ink,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
}

/** Teardrop-shaped sweat drop; [size] is roughly its height in pixels. */
private fun DrawScope.drawSweatDrop(
    x: Float,
    y: Float,
    size: Float,
    fill: Color,
    ink: Color,
    stroke: Float,
) {
    val half = size * 0.27f
    val path = Path().apply {
        moveTo(x, y - size * 0.46f)
        quadraticTo(x + half, y + size * 0.16f, x, y + size * 0.40f)
        quadraticTo(x - half, y + size * 0.16f, x, y - size * 0.46f)
        close()
    }
    drawPath(path, color = fill)
    drawPath(path, color = ink, style = Stroke(width = stroke, join = StrokeJoin.Round))
}

private fun DrawScope.drawSparkle(
    center: Offset,
    radius: Float,
    fill: Color,
    ink: Color,
    stroke: Float,
) {
    val r = radius
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x + r * 0.16f, center.y - r * 0.16f, center.x + r, center.y)
        quadraticTo(center.x + r * 0.16f, center.y + r * 0.16f, center.x, center.y + r)
        quadraticTo(center.x - r * 0.16f, center.y + r * 0.16f, center.x - r, center.y)
        quadraticTo(center.x - r * 0.16f, center.y - r * 0.16f, center.x, center.y - r)
        close()
    }
    drawPath(path, color = fill)
    drawPath(path, color = ink, style = Stroke(width = stroke, join = StrokeJoin.Round))
}

private fun DrawScope.drawQuestionMark(center: Offset, size: Float, ink: Color, stroke: Float) {
    val cx = center.x
    val cy = center.y
    val hook = Path().apply {
        moveTo(cx - size * 0.27f, cy - size * 0.22f)
        cubicTo(
            cx - size * 0.27f,
            cy - size * 0.72f,
            cx + size * 0.38f,
            cy - size * 0.72f,
            cx + size * 0.34f,
            cy - size * 0.20f,
        )
        cubicTo(cx + size * 0.31f, cy + size * 0.02f, cx, cy + size * 0.04f, cx, cy + size * 0.34f)
    }
    drawPath(
        hook,
        color = ink,
        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawCircle(ink, stroke * 0.68f, Offset(cx, cy + size * 0.66f))
}

// ---------------------------------------------------------------------------------------------
// Standing scenes: curious, confident, almost
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawCuriousScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.84f
    val gy = H * 0.91f
    val cx = W * 0.5f
    val outline = outlineWidth(R)
    val s = Standing(cx, gy, R)

    drawShadow(cx, gy, R, colors)

    drawLimb(listOf(s.leftHip, Offset(cx - R * 0.07f, gy - R * 0.14f), Offset(cx - R * 0.09f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx - R * 0.09f, gy - R * 0.036f), 0f, R, colors, outline)
    drawLimb(listOf(s.rightHip, Offset(cx + R * 0.07f, gy - R * 0.14f), Offset(cx + R * 0.09f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx + R * 0.09f, gy - R * 0.036f), 0f, R, colors, outline)

    drawRobotTorso(s.torsoCenter, s.torsoW, s.torsoH, 0f, colors.teal, colors, outline)
    drawRobotHead(s.headCenter, s.headW, s.headH, -5f, RobotMood.UNKNOWN, colors, outline, colors.teal)

    // One arm relaxed at the side, the other scratching the side of the head.
    drawArm(s.leftShoulder, Offset(cx - R * 0.235f, s.shoulderY + R * 0.10f), Offset(cx - R * 0.20f, s.shoulderY + R * 0.20f), R, colors, outline)
    drawArm(
        s.rightShoulder,
        Offset(cx + R * 0.26f, s.shoulderY),
        Offset(cx + R * 0.19f, s.headCy + R * 0.02f),
        R,
        colors,
        outline,
    )
    drawQuestionMark(
        center = Offset(cx + R * 0.42f, s.headCy - R * 0.25f),
        size = R * 0.22f,
        ink = colors.propInk,
        stroke = outline,
    )
}

private fun DrawScope.drawConfidentScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.84f
    val gy = H * 0.91f
    val cx = W * 0.5f
    val outline = outlineWidth(R)
    val s = Standing(cx, gy, R)

    drawShadow(cx, gy, R, colors)

    // Wide, planted victory stance.
    drawLimb(listOf(s.leftHip, Offset(cx - R * 0.115f, gy - R * 0.145f), Offset(cx - R * 0.145f, gy - R * 0.040f)), R, colors)
    drawFoot(Offset(cx - R * 0.145f, gy - R * 0.036f), -8f, R, colors, outline)
    drawLimb(listOf(s.rightHip, Offset(cx + R * 0.120f, gy - R * 0.150f), Offset(cx + R * 0.155f, gy - R * 0.040f)), R, colors)
    drawFoot(Offset(cx + R * 0.155f, gy - R * 0.036f), 8f, R, colors, outline)

    val torsoTilt = -2f
    drawRobotTorso(s.torsoCenter, s.torsoW, s.torsoH, torsoTilt, colors.yellow, colors, outline)
    drawRobotHead(s.headCenter, s.headW, s.headH, 5f, RobotMood.CONFIDENT, colors, outline, colors.teal)

    // Left fist planted firmly on the hip.
    drawArm(
        shoulder = Offset(cx - s.torsoW * 0.42f, s.shoulderY),
        elbow = Offset(cx - s.torsoW * 0.5f - R * 0.155f, s.shoulderY + R * 0.035f),
        hand = Offset(cx - s.torsoW * 0.5f - R * 0.010f, s.torsoBottom - R * 0.045f),
        R = R,
        colors = colors,
        outline = outline,
        fist = true,
    )
    // Right fist punched up in the air, clear of the head.
    val raisedFist = Offset(cx + R * 0.360f, s.shoulderY - R * 0.305f)
    drawArm(
        shoulder = Offset(cx + s.torsoW * 0.42f, s.shoulderY - R * 0.015f),
        elbow = Offset(cx + R * 0.330f, s.shoulderY - R * 0.095f),
        hand = raisedFist,
        R = R,
        colors = colors,
        outline = outline,
        fist = true,
    )

    // Victory sparkles around the raised fist.
    drawSparkle(
        center = Offset(raisedFist.x + R * 0.140f, raisedFist.y - R * 0.105f),
        radius = R * 0.075f,
        fill = colors.yellow,
        ink = colors.ink,
        stroke = outline * 0.7f,
    )
    drawSparkle(
        center = Offset(cx - R * 0.355f, s.headCy - R * 0.050f),
        radius = R * 0.050f,
        fill = colors.yellow,
        ink = colors.ink,
        stroke = outline * 0.7f,
    )
    drawSparkle(
        center = Offset(raisedFist.x + R * 0.150f, raisedFist.y + R * 0.115f),
        radius = R * 0.036f,
        fill = colors.yellow,
        ink = colors.ink,
        stroke = outline * 0.7f,
    )
}

private fun DrawScope.drawAlmostScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.82f
    val gy = H * 0.915f
    val cx = W * 0.40f
    val outline = outlineWidth(R)
    val ink = colors.ink
    val trackTop = H * 0.84f
    val curbTop = H * 0.968f
    val finishX = W * 0.80f

    // ---- Sky: two drifting clouds ----
    drawCloud(center = Offset(W * 0.10f, H * 0.21f), size = H * 0.075f, colors = colors, outline = outline)
    drawCloud(center = Offset(W * 0.31f, H * 0.11f), size = H * 0.052f, colors = colors, outline = outline)

    // ---- Stadium bleachers along the right, behind the finish area ----
    val bleacherTone = Color(0xFFD8D3C8)
    val bleacherShade = Color(0xFFBDB8AC)
    val standLeft = W * 0.57f
    val tiers = listOf(
        floatArrayOf(W * 0.65f, H * 0.30f, W * 1.02f, H * 0.46f),
        floatArrayOf(W * 0.61f, H * 0.46f, W * 1.02f, H * 0.64f),
        floatArrayOf(standLeft, H * 0.64f, W * 1.02f, H * 0.82f),
    )
    val crowdTones = listOf(colors.teal, colors.coral, colors.yellow, colors.blue, colors.purple)
    tiers.forEachIndexed { tierIndex, t ->
        val tl = Offset(t[0], t[1])
        val sz = Size(t[2] - t[0], t[3] - t[1])
        drawRect(bleacherTone, tl, sz)
        drawRect(bleacherShade, Offset(t[0], t[3] - H * 0.026f), Size(sz.width, H * 0.026f))
        drawRect(ink, tl, sz, style = Stroke(width = outline * 0.65f))
        // Crowd: rows of little spectator heads.
        val rows = if (tierIndex == 0) 1 else 2
        for (row in 0 until rows) {
            val y = t[1] + sz.height * (0.36f + row * 0.36f)
            val count = 8
            for (i in 0 until count) {
                val x = t[0] + sz.width * (0.07f + i * 0.115f)
                val tone = crowdTones[(i * 3 + row + tierIndex * 2) % crowdTones.size]
                drawCircle(tone, H * 0.020f, Offset(x, y))
                drawCircle(ink, H * 0.020f, Offset(x, y), style = Stroke(width = outline * 0.35f))
                // Shoulders under each head.
                drawArc(
                    color = tone.copy(alpha = 0.85f),
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(x - H * 0.030f, y + H * 0.018f),
                    size = Size(H * 0.060f, H * 0.060f),
                    style = Stroke(width = outline * 0.65f, cap = StrokeCap.Round),
                )
            }
        }
    }
    // Tiny hand-held flags waving in the stands.
    for ((fraction, tone) in listOf(0.60f to colors.yellow, 0.72f to colors.teal, 0.84f to colors.coral, 0.93f to colors.purple)) {
        val fx = standLeft + (W - standLeft) * fraction
        val top = H * 0.48f
        val base = H * 0.66f
        drawLine(ink, Offset(fx, base), Offset(fx, top), strokeWidth = outline * 0.55f, cap = StrokeCap.Round)
        val flag = Path().apply {
            moveTo(fx, top)
            lineTo(fx + W * 0.026f, top + H * 0.022f)
            lineTo(fx, top + H * 0.052f)
            close()
        }
        drawPath(flag, color = tone)
        drawPath(flag, color = ink, style = Stroke(width = outline * 0.42f, join = StrokeJoin.Round))
    }

    // ---- Bunting strung from the top-left corner to the near finish post ----
    val stringStart = Offset(-W * 0.01f, H * 0.05f)
    val stringEnd = Offset(finishX, H * 0.12f)
    val stringControl = Offset(W * 0.42f, H * 0.22f)
    val bunting = Path().apply {
        moveTo(stringStart.x, stringStart.y)
        quadraticTo(stringControl.x, stringControl.y, stringEnd.x, stringEnd.y)
    }
    drawPath(bunting, color = ink, style = Stroke(width = outline * 0.45f))
    val pennantTones = listOf(colors.coral, colors.yellow, colors.teal, colors.blue, colors.purple)
    for (i in 1..9) {
        val t = i / 10f
        val x = (1 - t) * (1 - t) * stringStart.x +
            2 * (1 - t) * t * stringControl.x +
            t * t * stringEnd.x
        val y = (1 - t) * (1 - t) * stringStart.y +
            2 * (1 - t) * t * stringControl.y +
            t * t * stringEnd.y
        val halfW = W * 0.020f
        val drop = H * 0.070f
        val pennant = Path().apply {
            moveTo(x - halfW, y)
            lineTo(x + halfW, y + H * 0.005f)
            lineTo(x, y + drop)
            close()
        }
        drawPath(pennant, color = pennantTones[i % pennantTones.size])
        drawPath(pennant, color = ink, style = Stroke(width = outline * 0.40f, join = StrokeJoin.Round))
    }

    // ---- Track surface, lane lines and the red/white curb ----
    val trackTone = Color(0xFFD98F78)
    val trackLine = Color(0xFFFFF4E4)
    drawRect(trackTone, Offset(0f, trackTop), Size(W, H - trackTop))
    drawLine(trackLine, Offset(0f, trackTop), Offset(W, trackTop), strokeWidth = outline * 0.9f)
    for (laneY in listOf(H * 0.895f, H * 0.945f)) {
        drawLine(trackLine.copy(alpha = 0.92f), Offset(0f, laneY), Offset(W, laneY), strokeWidth = outline * 0.55f)
    }
    // Curb: alternating red / white blocks along the very bottom of the track.
    val curbBlocks = 28
    val blockW = W / curbBlocks
    for (i in 0 until curbBlocks) {
        val blockColor = if (i % 2 == 0) colors.coral else trackLine
        drawRect(blockColor, Offset(i * blockW, curbTop), Size(blockW + 0.5f, H - curbTop))
    }
    drawLine(ink.copy(alpha = 0.55f), Offset(0f, curbTop), Offset(W, curbTop), strokeWidth = outline * 0.45f)

    // Lane number badge painted behind the runner.
    val laneBadge = Offset(W * 0.075f, H * 0.918f)
    drawCircle(trackLine, H * 0.030f, laneBadge)
    drawCircle(ink.copy(alpha = 0.55f), H * 0.030f, laneBadge, style = Stroke(width = outline * 0.45f))
    drawLine(
        ink,
        Offset(laneBadge.x - H * 0.006f, laneBadge.y - H * 0.014f),
        Offset(laneBadge.x - H * 0.006f, laneBadge.y + H * 0.014f),
        strokeWidth = outline * 0.55f,
        cap = StrokeCap.Round,
    )

    // ---- Finish area ----
    val nearPostTop = H * 0.12f
    val farX = W * 0.895f
    val farPostTop = H * 0.24f

    // Checkered finish line painted across the lane.
    val lineTop = trackTop + H * 0.010f
    val lineBottom = curbTop - H * 0.006f
    val lineW = W * 0.034f
    val rows = 4
    val rowH = (lineBottom - lineTop) / rows
    for (row in 0 until rows) {
        val y = lineTop + row * rowH
        val cellH = if (row == rows - 1) lineBottom - y else rowH
        for (col in 0 until 2) {
            val dark = (row + col) % 2 == 0
            drawRect(
                color = if (dark) ink else trackLine,
                topLeft = Offset(finishX - lineW / 2f + col * lineW / 2f, y),
                size = Size(lineW / 2f + 0.5f, cellH + 0.5f),
            )
        }
    }
    drawRect(
        ink,
        Offset(finishX - lineW / 2f, lineTop),
        Size(lineW, lineBottom - lineTop),
        style = Stroke(width = outline * 0.55f),
    )

    // Far post (thinner, further away) and near post.
    drawLine(
        ink.copy(alpha = 0.72f),
        Offset(farX, H * 0.90f),
        Offset(farX, farPostTop),
        strokeWidth = outline * 0.9f,
        cap = StrokeCap.Round,
    )
    drawLine(
        ink,
        Offset(finishX, H * 0.935f),
        Offset(finishX, nearPostTop),
        strokeWidth = outline * 1.25f,
        cap = StrokeCap.Round,
    )
    // Gold post caps.
    drawCircle(colors.yellow, outline * 1.25f, Offset(farX, farPostTop))
    drawCircle(ink, outline * 1.25f, Offset(farX, farPostTop), style = Stroke(width = outline * 0.42f))
    drawCircle(colors.yellow, outline * 1.55f, Offset(finishX, nearPostTop))
    drawCircle(ink, outline * 1.55f, Offset(finishX, nearPostTop), style = Stroke(width = outline * 0.45f))

    // Checkered banner sagging between the posts.
    val bannerTopNear = Offset(finishX, nearPostTop + H * 0.040f)
    val bannerTopFar = Offset(farX, farPostTop + H * 0.040f)
    val bannerH = H * 0.130f
    val sag = H * 0.050f
    val midX = (bannerTopNear.x + bannerTopFar.x) / 2f
    val midY = (bannerTopNear.y + bannerTopFar.y) / 2f
    val bannerPath = Path().apply {
        moveTo(bannerTopNear.x, bannerTopNear.y)
        quadraticTo(midX, midY + sag, bannerTopFar.x, bannerTopFar.y)
        lineTo(bannerTopFar.x, bannerTopFar.y + bannerH)
        quadraticTo(midX, midY + sag + bannerH, bannerTopNear.x, bannerTopNear.y + bannerH)
        close()
    }
    drawPath(bannerPath, color = trackLine)
    clipPath(bannerPath) {
        val cell = H * 0.044f
        var row = 0
        var by = bannerTopNear.y - cell
        while (by < bannerTopFar.y + bannerH + sag + cell) {
            var col = 0
            var bx = finishX
            while (bx < farX + cell) {
                if ((row + col) % 2 == 0) {
                    drawRect(ink, Offset(bx, by), Size(cell + 0.5f, cell + 0.5f))
                }
                bx += cell
                col++
            }
            by += cell
            row++
        }
    }
    drawPath(bannerPath, color = ink, style = Stroke(width = outline * 0.60f, join = StrokeJoin.Round))

    // Red finish ribbon stretched from the near post toward the runner's fist.
    val ribbonStart = Offset(finishX, H * 0.44f)
    val ribbonEnd = Offset(W * 0.55f, H * 0.505f)
    val ribbonControl = Offset(W * 0.68f, H * 0.42f)
    val ribbon = Path().apply {
        moveTo(ribbonStart.x, ribbonStart.y)
        quadraticTo(ribbonControl.x, ribbonControl.y, ribbonEnd.x, ribbonEnd.y)
    }
    drawPath(ribbon, color = ink, style = Stroke(width = H * 0.050f, cap = StrokeCap.Round))
    drawPath(ribbon, color = colors.coral, style = Stroke(width = H * 0.032f, cap = StrokeCap.Round))
    // A pale pin-stripe down the ribbon and a dangling loose end.
    drawPath(
        ribbon,
        color = trackLine.copy(alpha = 0.65f),
        style = Stroke(width = H * 0.008f, cap = StrokeCap.Round),
    )
    val ribbonTail = Path().apply {
        moveTo(ribbonEnd.x, ribbonEnd.y)
        quadraticTo(
            ribbonEnd.x - W * 0.016f,
            ribbonEnd.y + H * 0.050f,
            ribbonEnd.x - W * 0.034f,
            ribbonEnd.y + H * 0.055f,
        )
    }
    drawPath(ribbonTail, color = ink, style = Stroke(width = H * 0.044f, cap = StrokeCap.Round))
    drawPath(ribbonTail, color = colors.coral, style = Stroke(width = H * 0.028f, cap = StrokeCap.Round))

    // Confetti bursting around the finish line.
    val confetti = listOf(
        Triple(Offset(W * 0.62f, H * 0.30f), colors.coral, 24f),
        Triple(Offset(W * 0.69f, H * 0.20f), colors.yellow, -32f),
        Triple(Offset(W * 0.66f, H * 0.42f), colors.teal, 48f),
        Triple(Offset(W * 0.75f, H * 0.14f), colors.purple, -14f),
        Triple(Offset(W * 0.73f, H * 0.36f), colors.blue, 20f),
        Triple(Offset(W * 0.93f, H * 0.14f), colors.coral, 35f),
        Triple(Offset(W * 0.965f, H * 0.32f), colors.yellow, -24f),
        Triple(Offset(W * 0.58f, H * 0.22f), colors.blue, 15f),
        Triple(Offset(W * 0.90f, H * 0.44f), colors.teal, -40f),
        Triple(Offset(W * 0.77f, H * 0.52f), colors.yellow, 30f),
    )
    confetti.forEachIndexed { index, (pos, tone, deg) ->
        rotate(deg, pos) {
            if (index % 3 == 0) {
                drawCircle(tone, H * 0.014f, pos)
                drawCircle(ink.copy(alpha = 0.5f), H * 0.014f, pos, style = Stroke(width = outline * 0.25f))
            } else {
                drawRect(tone, Offset(pos.x - H * 0.014f, pos.y - H * 0.008f), Size(H * 0.028f, H * 0.016f))
                drawRect(ink.copy(alpha = 0.5f), Offset(pos.x - H * 0.014f, pos.y - H * 0.008f), Size(H * 0.028f, H * 0.016f), style = Stroke(width = outline * 0.25f))
            }
        }
    }

    // Speed lines trailing behind the runner.
    for ((lineY, lineLen) in listOf(
        Pair(H * 0.30f, W * 0.12f),
        Pair(H * 0.46f, W * 0.15f),
        Pair(H * 0.62f, W * 0.11f),
        Pair(H * 0.72f, W * 0.08f),
    )) {
        val x0 = cx - R * 0.42f - lineLen
        val x1 = cx - R * 0.42f
        drawLine(
            colors.propInk.copy(alpha = 0.65f),
            Offset(x0, lineY),
            Offset(x1, lineY),
            strokeWidth = outline * 0.55f,
            cap = StrokeCap.Round,
        )
        drawCircle(colors.propInk.copy(alpha = 0.65f), outline * 0.28f, Offset(x0 - outline * 0.8f, lineY))
    }

    drawShadow(cx, gy, R, colors)

    val hipY = gy - R * 0.255f
    val shoulderY = hipY - R * 0.20f

    // Far-side limbs first (drawn behind the torso): leg trailing, arm pumping back.
    drawLimb(
        listOf(
            Offset(cx - R * 0.02f, hipY),
            Offset(cx - R * 0.17f, gy - R * 0.17f),
            Offset(cx - R * 0.32f, gy - R * 0.05f),
        ),
        R,
        colors,
    )
    drawFoot(Offset(cx - R * 0.345f, gy - R * 0.045f), 32f, R, colors, outline)
    drawArm(
        shoulder = Offset(cx - R * 0.03f, shoulderY),
        elbow = Offset(cx - R * 0.20f, shoulderY + R * 0.15f),
        hand = Offset(cx - R * 0.10f, shoulderY + R * 0.20f),
        R = R,
        colors = colors,
        outline = outline,
        fist = true,
    )

    // Near leg driving forward: knee up, foot tucked under it.
    drawLimb(
        listOf(
            Offset(cx + R * 0.03f, hipY),
            Offset(cx + R * 0.23f, gy - R * 0.29f),
            Offset(cx + R * 0.21f, gy - R * 0.12f),
        ),
        R,
        colors,
    )
    drawFoot(Offset(cx + R * 0.215f, gy - R * 0.105f), -8f, R, colors, outline)
    // Motion arcs and dust puffs kicked up behind.
    for (arcR in listOf(0.10f, 0.18f)) {
        drawArc(
            color = colors.propInk.copy(alpha = 0.55f),
            startAngle = 130f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = Offset(cx - R * 0.40f - R * arcR, gy - R * 0.055f - R * arcR),
            size = Size(R * arcR * 2f, R * arcR * 2f),
            style = Stroke(width = outline * 0.45f, cap = StrokeCap.Round),
        )
    }
    for (puff in listOf(
        Offset(cx - R * 0.38f, gy - R * 0.02f),
        Offset(cx - R * 0.45f, gy - R * 0.05f),
        Offset(cx - R * 0.50f, gy - R * 0.015f),
    )) {
        drawCircle(colors.paperSunken, R * 0.026f, puff)
        drawCircle(colors.ink.copy(alpha = 0.5f), R * 0.026f, puff, style = Stroke(width = outline * 0.4f))
    }

    // Leaning sports-jersey torso in profile: coral kit, pale chest stripe and race number.
    val torsoCenter = Offset(cx + R * 0.03f, hipY - R * 0.125f)
    val torsoW = R * 0.27f
    val torsoH = R * 0.30f
    rotate(10f, torsoCenter) {
        val tl = Offset(torsoCenter.x - torsoW / 2f, torsoCenter.y - torsoH / 2f)
        val radius = CornerRadius(torsoW * 0.30f, torsoW * 0.30f)
        drawRoundRect(colors.coral, tl, Size(torsoW, torsoH), radius)
        drawLine(
            colors.paperRaised,
            Offset(tl.x + torsoW * 0.08f, torsoCenter.y - torsoH * 0.08f),
            Offset(tl.x + torsoW * 0.92f, torsoCenter.y - torsoH * 0.08f),
            strokeWidth = torsoH * 0.20f,
            cap = StrokeCap.Round,
        )
        val collar = Path().apply {
            moveTo(torsoCenter.x - torsoW * 0.22f, tl.y + torsoH * 0.03f)
            lineTo(torsoCenter.x + torsoW * 0.24f, tl.y + torsoH * 0.03f)
            lineTo(torsoCenter.x + torsoW * 0.16f, tl.y + torsoH * 0.24f)
            close()
        }
        drawPath(collar, color = colors.paperRaised)
        // Hand-stroked race number 7 on the chest.
        val numX = torsoCenter.x + torsoW * 0.02f
        val numY = torsoCenter.y + torsoH * 0.12f
        val numW = torsoW * 0.11f
        val numH = torsoH * 0.26f
        drawLine(
            colors.paperRaised,
            Offset(numX - numW, numY - numH * 0.5f),
            Offset(numX + numW, numY - numH * 0.5f),
            strokeWidth = outline * 0.85f,
            cap = StrokeCap.Round,
        )
        drawLine(
            colors.paperRaised,
            Offset(numX + numW, numY - numH * 0.5f),
            Offset(numX - numW * 0.35f, numY + numH * 0.55f),
            strokeWidth = outline * 0.85f,
            cap = StrokeCap.Round,
        )
        drawRoundRect(colors.ink, tl, Size(torsoW, torsoH), radius, style = Stroke(width = outline))
    }

    // Neck stem into the profile head.
    val neckTL = Offset(cx + R * 0.05f, torsoCenter.y - torsoH * 0.62f)
    drawRoundRect(
        colors.paperSunken,
        neckTL,
        Size(R * 0.09f, R * 0.10f),
        CornerRadius(R * 0.03f, R * 0.03f),
    )
    drawRoundRect(
        colors.ink,
        neckTL,
        Size(R * 0.09f, R * 0.10f),
        CornerRadius(R * 0.03f, R * 0.03f),
        style = Stroke(width = outline * 0.7f),
    )

    // Near arm pumping forward, fist driving up toward the finish.
    drawArm(
        shoulder = Offset(cx + R * 0.09f, shoulderY),
        elbow = Offset(cx + R * 0.26f, shoulderY + R * 0.13f),
        hand = Offset(cx + R * 0.20f, shoulderY - R * 0.01f),
        R = R,
        colors = colors,
        outline = outline,
        fist = true,
    )
    // Team wristband on the pumping forearm.
    val wrist = Offset(cx + R * 0.23f, shoulderY + R * 0.06f)
    drawCircle(colors.paperRaised, R * 0.042f, wrist)
    drawCircle(colors.ink, R * 0.042f, wrist, style = Stroke(width = outline * 0.6f))
    drawLine(
        colors.blue,
        Offset(wrist.x - R * 0.030f, wrist.y - R * 0.006f),
        Offset(wrist.x + R * 0.030f, wrist.y + R * 0.006f),
        strokeWidth = outline * 0.6f,
        cap = StrokeCap.Round,
    )

    // Profile head: shell, one ear, swept-back antenna, determined eye and mouth.
    val headW = R * 0.36f
    val headH = R * 0.31f
    val headCenter = Offset(cx + R * 0.10f, gy - R * 0.74f)
    val ballCenter = Offset(
        headCenter.x - headW * 0.44f,
        headCenter.y - headH * 0.5f - headH * 0.30f,
    )
    drawLine(
        colors.ink,
        Offset(headCenter.x - headW * 0.16f, headCenter.y - headH * 0.48f),
        ballCenter,
        strokeWidth = outline * 0.9f,
        cap = StrokeCap.Round,
    )
    drawCircle(colors.ink, headH * 0.115f + outline * 0.35f, ballCenter)
    drawCircle(colors.coral, headH * 0.115f, ballCenter)
    // Single visible ear at the back of the shell.
    val earW = headW * 0.15f
    val earH = headH * 0.38f
    val earTL = Offset(headCenter.x - headW / 2f - earW * 0.55f, headCenter.y - earH * 0.4f)
    drawRoundRect(colors.teal, earTL, Size(earW, earH), CornerRadius(earW * 0.45f, earW * 0.45f))
    drawRoundRect(
        colors.ink,
        earTL,
        Size(earW, earH),
        CornerRadius(earW * 0.45f, earW * 0.45f),
        style = Stroke(width = outline * 0.9f),
    )
    val headTL = Offset(headCenter.x - headW / 2f, headCenter.y - headH / 2f)
    val headRadius = CornerRadius(headH * 0.32f, headH * 0.32f)
    drawRoundRect(colors.paperRaised, headTL, Size(headW, headH), headRadius)
    drawRoundRect(colors.ink, headTL, Size(headW, headH), headRadius, style = Stroke(width = outline))
    // Determined profile eye looking right, with a slanted effort brow.
    val eye = Offset(headCenter.x + headW * 0.20f, headCenter.y - headH * 0.02f)
    val eyeR = headW * 0.085f
    drawCircle(colors.ink, eyeR, eye)
    drawCircle(colors.paperRaised, eyeR * 0.32f, eye + Offset(-eyeR * 0.3f, -eyeR * 0.3f))
    drawLine(
        colors.ink,
        Offset(eye.x - headW * 0.12f, eye.y - headH * 0.17f),
        Offset(eye.x + headW * 0.13f, eye.y - headH * 0.10f),
        strokeWidth = outline * 0.7f,
        cap = StrokeCap.Round,
    )
    // Gritted mouth line at the front of the shell.
    drawLine(
        colors.ink,
        Offset(headCenter.x + headW * 0.16f, headCenter.y + headH * 0.24f),
        Offset(headCenter.x + headW * 0.34f, headCenter.y + headH * 0.28f),
        strokeWidth = outline * 0.7f,
        cap = StrokeCap.Round,
    )
    // Flying sweat drops from the effort.
    drawSweatDrop(
        x = headCenter.x - headW * 0.62f,
        y = headCenter.y - headH * 0.10f,
        size = H * 0.060f,
        fill = colors.blue,
        ink = colors.ink,
        stroke = outline * 0.45f,
    )
    drawSweatDrop(
        x = headCenter.x - headW * 0.78f,
        y = headCenter.y - headH * 0.48f,
        size = H * 0.044f,
        fill = colors.blue,
        ink = colors.ink,
        stroke = outline * 0.40f,
    )

    // Bandana: cloth arc over the top of the shell, knot at the back, tails streaming behind.
    val knot = Offset(headCenter.x - headW * 0.48f, headCenter.y - headH * 0.30f)
    for (tailLift in listOf(-R * 0.07f, R * 0.015f)) {
        val tail = Path().apply {
            moveTo(knot.x, knot.y)
            quadraticTo(
                knot.x - R * 0.16f,
                knot.y + tailLift - R * 0.03f,
                knot.x - R * 0.30f,
                knot.y + tailLift + R * 0.03f,
            )
        }
        drawPath(
            tail,
            color = colors.coral,
            style = Stroke(width = headH * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    val band = Path().apply {
        moveTo(headCenter.x + headW * 0.46f, headCenter.y - headH * 0.16f)
        quadraticTo(
            headCenter.x + headW * 0.18f,
            headCenter.y - headH * 0.62f,
            knot.x,
            knot.y,
        )
    }
    drawPath(
        band,
        color = colors.coral,
        style = Stroke(width = headH * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    // Bandana knot and its little dangling flap under the tails.
    drawCircle(colors.coral, headH * 0.095f, knot)
    drawCircle(colors.ink, headH * 0.095f, knot, style = Stroke(width = outline * 0.6f))
    val flap = Path().apply {
        moveTo(knot.x - headH * 0.05f, knot.y + headH * 0.06f)
        lineTo(knot.x - headH * 0.30f, knot.y + headH * 0.16f)
        lineTo(knot.x - headH * 0.20f, knot.y + headH * 0.30f)
        close()
    }
    drawPath(flap, color = colors.coral)
    drawPath(flap, color = colors.ink, style = Stroke(width = outline * 0.5f, join = StrokeJoin.Round))
}

private fun DrawScope.drawCloud(center: Offset, size: Float, colors: AttBotColors, outline: Float) {
    val cloud = Path().apply {
        moveTo(center.x - size * 1.6f, center.y + size * 0.45f)
        cubicTo(
            center.x - size * 1.6f, center.y - size * 0.25f,
            center.x - size * 0.9f, center.y - size * 0.45f,
            center.x - size * 0.45f, center.y - size * 0.35f,
        )
        cubicTo(
            center.x - size * 0.25f, center.y - size * 0.95f,
            center.x + size * 0.55f, center.y - size * 0.95f,
            center.x + size * 0.75f, center.y - size * 0.35f,
        )
        cubicTo(
            center.x + size * 1.35f, center.y - size * 0.45f,
            center.x + size * 1.6f, center.y + size * 0.05f,
            center.x + size * 1.6f, center.y + size * 0.45f,
        )
        close()
    }
    drawPath(cloud, color = colors.paperRaised)
    drawPath(
        cloud,
        color = colors.ink,
        style = Stroke(width = outline * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}


// ---------------------------------------------------------------------------------------------
// Standing scenes: nervous, scared, spooky
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawNervousScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.84f
    val gy = H * 0.91f
    val cx = W * 0.5f
    val outline = outlineWidth(R)
    val s = Standing(cx, gy, R)

    drawShadow(cx, gy, R, colors)

    // Knock-kneed legs pressed together.
    drawLimb(listOf(s.leftHip, Offset(cx - R * 0.025f, gy - R * 0.14f), Offset(cx - R * 0.065f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx - R * 0.075f, gy - R * 0.036f), 8f, R, colors, outline)
    drawLimb(listOf(s.rightHip, Offset(cx + R * 0.025f, gy - R * 0.14f), Offset(cx + R * 0.065f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx + R * 0.075f, gy - R * 0.036f), -8f, R, colors, outline)
    // Little tremble marks beside the feet.
    for (side in listOf(-1f, 1f)) {
        val x = cx + side * R * 0.18f
        drawLine(
            colors.propInk.copy(alpha = 0.85f),
            Offset(x, gy - R * 0.085f),
            Offset(x + side * R * 0.018f, gy - R * 0.055f),
            strokeWidth = outline * 0.55f,
            cap = StrokeCap.Round,
        )
    }

    drawRobotTorso(s.torsoCenter, s.torsoW, s.torsoH, 0f, colors.teal, colors, outline)
    drawRobotHead(s.headCenter, s.headW, s.headH, 0f, RobotMood.NERVOUS, colors, outline, colors.teal)

    // Notebook hugged to the chest.
    val nbW = R * 0.20f
    val nbH = R * 0.17f
    val nbCenter = Offset(cx, s.torsoCenter.y + R * 0.02f)
    val nbTL = Offset(nbCenter.x - nbW / 2f, nbCenter.y - nbH / 2f)
    val nbRadius = CornerRadius(R * 0.025f, R * 0.025f)
    drawRoundRect(colors.blueSoft, nbTL, Size(nbW, nbH), nbRadius)
    drawRoundRect(colors.ink, nbTL, Size(nbW, nbH), nbRadius, style = Stroke(outline * 0.85f))
    drawLine(
        colors.ink.copy(alpha = 0.55f),
        Offset(nbCenter.x - nbW * 0.28f, nbCenter.y - nbH * 0.16f),
        Offset(nbCenter.x + nbW * 0.28f, nbCenter.y - nbH * 0.16f),
        strokeWidth = outline * 0.45f,
        cap = StrokeCap.Round,
    )
    drawLine(
        colors.ink.copy(alpha = 0.55f),
        Offset(nbCenter.x - nbW * 0.28f, nbCenter.y + nbH * 0.04f),
        Offset(nbCenter.x + nbW * 0.16f, nbCenter.y + nbH * 0.04f),
        strokeWidth = outline * 0.45f,
        cap = StrokeCap.Round,
    )

    drawArm(
        s.leftShoulder,
        Offset(cx - R * 0.215f, s.shoulderY + R * 0.09f),
        Offset(nbCenter.x - nbW * 0.56f, nbCenter.y + R * 0.025f),
        R,
        colors,
        outline,
    )
    drawArm(
        s.rightShoulder,
        Offset(cx + R * 0.215f, s.shoulderY + R * 0.09f),
        Offset(nbCenter.x + nbW * 0.56f, nbCenter.y + R * 0.025f),
        R,
        colors,
        outline,
    )
    drawSweatDrop(
        x = s.headCenter.x + s.headW * 0.80f,
        y = s.headCy - s.headH * 0.24f,
        size = R * 0.16f,
        fill = colors.blue,
        ink = colors.ink,
        stroke = outline * 0.42f,
    )
}

private fun DrawScope.drawScaredScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.66f
    val gy = H * 0.77f
    val cx = W * 0.5f
    val outline = outlineWidth(R)
    val s = Standing(cx, gy, R)

    // Ground shadow stays down while the robot leaps clear of it.
    drawOval(
        color = colors.shadow.copy(alpha = if (colors.isDark) 0.28f else 0.10f),
        topLeft = Offset(cx - R * 0.24f, H * 0.945f),
        size = Size(R * 0.48f, R * 0.075f),
    )
    // Speed lines trailing below the lifted feet.
    for (side in listOf(-1f, 1f)) {
        val x = cx + side * R * 0.19f
        drawLine(
            color = colors.propInk.copy(alpha = 0.65f),
            start = Offset(x, gy + R * 0.080f),
            end = Offset(x, gy + R * 0.180f),
            strokeWidth = outline * 0.55f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = colors.propInk.copy(alpha = 0.45f),
            start = Offset(x + side * R * 0.065f, gy + R * 0.070f),
            end = Offset(x + side * R * 0.065f, gy + R * 0.140f),
            strokeWidth = outline * 0.45f,
            cap = StrokeCap.Round,
        )
    }

    // Knees tucked up, feet off the ground and slightly apart.
    drawLimb(
        listOf(s.leftHip, Offset(cx - R * 0.165f, gy - R * 0.155f), Offset(cx - R * 0.110f, gy - R * 0.030f)),
        R,
        colors,
    )
    drawFoot(Offset(cx - R * 0.110f, gy - R * 0.028f), -26f, R, colors, outline)
    drawLimb(
        listOf(s.rightHip, Offset(cx + R * 0.165f, gy - R * 0.155f), Offset(cx + R * 0.110f, gy - R * 0.030f)),
        R,
        colors,
    )
    drawFoot(Offset(cx + R * 0.110f, gy - R * 0.028f), 26f, R, colors, outline)

    drawRobotTorso(s.torsoCenter, s.torsoW, s.torsoH, 0f, colors.coral, colors, outline)
    drawRobotHead(s.headCenter, s.headW, s.headH, 0f, RobotMood.SCARED, colors, outline, colors.teal)

    // Arms flung high in panic.
    drawArm(
        shoulder = s.leftShoulder,
        elbow = Offset(cx - R * 0.305f, s.shoulderY - R * 0.120f),
        hand = Offset(cx - R * 0.360f, s.shoulderY - R * 0.315f),
        R = R,
        colors = colors,
        outline = outline,
    )
    drawArm(
        shoulder = s.rightShoulder,
        elbow = Offset(cx + R * 0.305f, s.shoulderY - R * 0.120f),
        hand = Offset(cx + R * 0.360f, s.shoulderY - R * 0.315f),
        R = R,
        colors = colors,
        outline = outline,
    )

    // Shock dashes radiating above the antenna.
    val tickBaseY = s.headCy - s.headH * 0.5f - R * 0.110f
    val ticks = listOf(
        Triple(-0.320f, 0.050f, 0.135f),
        Triple(-0.160f, 0.000f, 0.155f),
        Triple(0.000f, -0.030f, 0.170f),
        Triple(0.160f, 0.000f, 0.155f),
        Triple(0.320f, 0.050f, 0.135f),
    )
    for ((dx, dy, length) in ticks) {
        val start = Offset(cx + dx * R, tickBaseY + dy * R)
        val dirX = if (dx == 0f) 0f else kotlin.math.sign(dx) * 0.45f
        drawLine(
            color = colors.propInk,
            start = start,
            end = Offset(start.x + dirX * length * R, start.y - length * R),
            strokeWidth = outline * 0.82f,
            cap = StrokeCap.Round,
        )
    }

    // Sweat drops flying off outside the raised arms.
    drawSweatDrop(
        x = cx - R * 0.525f,
        y = s.headCy + R * 0.045f,
        size = R * 0.15f,
        fill = colors.blue,
        ink = colors.ink,
        stroke = outline * 0.42f,
    )
    drawSweatDrop(
        x = cx + R * 0.510f,
        y = s.headCy - R * 0.065f,
        size = R * 0.15f,
        fill = colors.blue,
        ink = colors.ink,
        stroke = outline * 0.42f,
    )
}

private fun DrawScope.drawSpookyScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.84f
    val gy = H * 0.91f
    val cx = W * 0.5f
    val outline = outlineWidth(R)
    val s = Standing(cx, gy, R)

    // Full moon top-right with crater freckles.
    val moon = Offset(W * 0.84f, H * 0.24f)
    val moonR = H * 0.135f
    drawCircle(colors.paperSunken, moonR, moon)
    drawCircle(colors.propInk, moonR, moon, style = Stroke(width = outline * 0.8f))
    for (crater in listOf(
        Offset(moon.x - moonR * 0.35f, moon.y - moonR * 0.25f),
        Offset(moon.x + moonR * 0.30f, moon.y + moonR * 0.35f),
        Offset(moon.x + moonR * 0.05f, moon.y - moonR * 0.55f),
    )) {
        drawCircle(colors.ink.copy(alpha = 0.30f), moonR * 0.16f, crater)
    }

    // Crooked bare tree on the left: a leaning trunk and claw-like branches.
    val treeBase = Offset(W * 0.10f, gy + R * 0.02f)
    val treeMid = Offset(W * 0.135f, gy - R * 0.34f)
    val treeTop = Offset(W * 0.115f, gy - R * 0.58f)
    drawLine(colors.propInk, treeBase, treeMid, strokeWidth = outline * 2.1f, cap = StrokeCap.Round)
    drawLine(colors.propInk, treeMid, treeTop, strokeWidth = outline * 1.3f, cap = StrokeCap.Round)
    // Root flare so the trunk plants into the ground instead of floating.
    drawLine(
        colors.propInk,
        treeBase,
        Offset(treeBase.x - W * 0.030f, treeBase.y + H * 0.018f),
        strokeWidth = outline * 1.1f,
        cap = StrokeCap.Round,
    )
    drawLine(
        colors.propInk,
        treeBase,
        Offset(treeBase.x + W * 0.032f, treeBase.y + H * 0.018f),
        strokeWidth = outline * 1.1f,
        cap = StrokeCap.Round,
    )
    drawLine(
        colors.propInk,
        treeMid,
        Offset(W * 0.205f, gy - R * 0.47f),
        strokeWidth = outline * 0.8f,
        cap = StrokeCap.Round,
    )
    drawLine(
        colors.propInk,
        Offset(W * 0.19f, gy - R * 0.44f),
        Offset(W * 0.235f, gy - R * 0.40f),
        strokeWidth = outline * 0.55f,
        cap = StrokeCap.Round,
    )
    drawLine(
        colors.propInk,
        treeTop,
        Offset(W * 0.065f, gy - R * 0.70f),
        strokeWidth = outline * 0.7f,
        cap = StrokeCap.Round,
    )
    drawLine(
        colors.propInk,
        treeTop,
        Offset(W * 0.175f, gy - R * 0.68f),
        strokeWidth = outline * 0.65f,
        cap = StrokeCap.Round,
    )

    drawShadow(cx, gy, R, colors)

    // Zombie shamble: one foot dragging, the other lifted.
    drawLimb(listOf(s.leftHip, Offset(cx - R * 0.08f, gy - R * 0.13f), Offset(cx - R * 0.10f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx - R * 0.10f, gy - R * 0.036f), 0f, R, colors, outline)
    drawLimb(listOf(s.rightHip, Offset(cx + R * 0.11f, gy - R * 0.16f), Offset(cx + R * 0.17f, gy - R * 0.085f)), R, colors)
    drawFoot(Offset(cx + R * 0.19f, gy - R * 0.085f), 14f, R, colors, outline)

    drawRobotTorso(s.torsoCenter, s.torsoW, s.torsoH, 0f, colors.coral, colors, outline)
    drawRobotHead(s.headCenter, s.headW, s.headH, -3f, RobotMood.SPOOKY, colors, outline, colors.coral)

    // Arms stretched out in a harmless zombie pose.
    drawArm(
        s.leftShoulder,
        Offset(cx - R * 0.26f, s.shoulderY + R * 0.02f),
        Offset(cx - R * 0.39f, s.shoulderY + R * 0.085f),
        R,
        colors,
        outline,
    )
    drawArm(
        s.rightShoulder,
        Offset(cx + R * 0.26f, s.shoulderY + R * 0.02f),
        Offset(cx + R * 0.39f, s.shoulderY + R * 0.085f),
        R,
        colors,
        outline,
    )

    drawBat(
        center = Offset(cx - R * 0.40f, s.headCy - R * 0.18f),
        size = R * 0.17f,
        ink = colors.propInk,
        eyeFill = colors.coral,
    )
    // Wispy little ghost puffs near the feet.
    for (side in listOf(-1f, 1f)) {
        val x = cx + side * R * 0.29f
        val y = gy - R * 0.035f
        val wisp = Path().apply {
            moveTo(x - side * R * 0.05f, y)
            quadraticTo(x, y - R * 0.05f, x + side * R * 0.04f, y - R * 0.015f)
            quadraticTo(x + side * R * 0.07f, y + R * 0.015f, x + side * R * 0.09f, y - R * 0.015f)
        }
        drawPath(
            wisp,
            color = colors.propInk.copy(alpha = 0.75f),
            style = Stroke(width = outline * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    // Low fog banks rolling across the ground.
    for (fogY in listOf(H * 0.965f, H * 0.915f)) {
        val fog = Path().apply {
            moveTo(cx - R * 0.85f, fogY)
            quadraticTo(cx - R * 0.45f, fogY - R * 0.045f, cx - R * 0.10f, fogY)
            quadraticTo(cx + R * 0.25f, fogY + R * 0.040f, cx + R * 0.60f, fogY)
            quadraticTo(cx + R * 0.80f, fogY - R * 0.030f, cx + R * 0.95f, fogY)
        }
        drawPath(
            fog,
            color = colors.propInk.copy(alpha = 0.45f),
            style = Stroke(width = outline * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Grave scene (below 20%): big gray tombstone with the robot's smiling memorial portrait, a
// flower bouquet, a candle and plenty of grass. Deliberately no robot body here — the robot has
// already "passed away" in the attendance metaphor.
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawGraveScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val R = H * 0.62f
    val outline = outlineWidth(R)
    val ink = colors.ink

    val stoneLight = Color(0xFFD4D1C8)
    val stoneMid = Color(0xFFBEBBB1)
    val stoneDark = Color(0xFF9D9A90)
    val stoneShadow = Color(0xFF7C7970)
    val grassLight = Color(0xFFBFD8B4)
    val grassGreen = Color(0xFF4E9A5C)
    val grassDark = Color(0xFF35703F)

    // Soft grass mound along the bottom of the scene.
    val mound = Path().apply {
        moveTo(0f, H * 0.84f)
        quadraticTo(W * 0.22f, H * 0.77f, W * 0.50f, H * 0.80f)
        quadraticTo(W * 0.78f, H * 0.83f, W, H * 0.78f)
        lineTo(W, H)
        lineTo(0f, H)
        close()
    }
    drawPath(mound, color = grassLight)
    drawPath(mound, color = grassDark, style = Stroke(width = outline * 0.55f))

    // Clouds in the corners.
    drawCloud(center = Offset(W * 0.13f, H * 0.22f), size = H * 0.070f, colors = colors, outline = outline)
    drawCloud(center = Offset(W * 0.86f, H * 0.17f), size = H * 0.058f, colors = colors, outline = outline)

    // Geometry of the big tombstone, centred in the scene.
    val stoneW = H * 1.04f
    val stoneH = H * 0.86f
    val stoneCx = W * 0.50f
    val baseY = H * 0.92f
    val stoneTL = Offset(stoneCx - stoneW / 2f, baseY - stoneH)
    val stoneRadius = CornerRadius(stoneW * 0.48f, stoneW * 0.48f)

    // Ground shadow under the slab.
    drawOval(
        color = colors.shadow.copy(alpha = if (colors.isDark) 0.42f else 0.14f),
        topLeft = Offset(stoneCx - stoneW * 0.74f, baseY - H * 0.005f),
        size = Size(stoneW * 1.48f, H * 0.10f),
    )

    // Base slab: darker gray stone with a pale bevel and a chalky top highlight.
    val slabW = stoneW * 1.20f
    val slabH = H * 0.080f
    val slabTL = Offset(stoneCx - slabW / 2f, baseY - H * 0.035f)
    val slabRadius = CornerRadius(H * 0.030f, H * 0.030f)
    drawRoundRect(stoneDark, slabTL, Size(slabW, slabH), slabRadius)
    drawRoundRect(
        Color(0xFFE6E3DB).copy(alpha = 0.75f),
        Offset(slabTL.x + slabH * 0.22f, slabTL.y + slabH * 0.15f),
        Size(slabW - slabH * 0.44f, slabH * 0.14f),
        CornerRadius(slabH * 0.07f, slabH * 0.07f),
    )
    drawRoundRect(ink, slabTL, Size(slabW, slabH), slabRadius, style = Stroke(width = outline * 0.9f))

    // Stone body: vertical gray gradient, outline, and a chalky highlight streak.
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(stoneLight, stoneMid, stoneDark),
            startY = stoneTL.y,
            endY = stoneTL.y + stoneH,
        ),
        topLeft = stoneTL,
        size = Size(stoneW, stoneH),
        cornerRadius = stoneRadius,
    )
    drawRoundRect(ink, stoneTL, Size(stoneW, stoneH), stoneRadius, style = Stroke(width = outline * 1.1f))
    val streak = Path().apply {
        moveTo(stoneTL.x + stoneW * 0.13f, stoneTL.y + stoneH * 0.36f)
        quadraticTo(
            stoneTL.x + stoneW * 0.11f,
            stoneTL.y + stoneH * 0.15f,
            stoneTL.x + stoneW * 0.30f,
            stoneTL.y + stoneH * 0.085f,
        )
    }
    drawPath(
        streak,
        color = Color.White.copy(alpha = 0.38f),
        style = Stroke(width = outline * 1.1f, cap = StrokeCap.Round),
    )

    // Inset arch frame following the stone's contour: the memorial photo mount.
    val frameInsetX = H * 0.055f
    val frameTL = Offset(stoneTL.x + frameInsetX, stoneTL.y + H * 0.045f)
    val frameSize = Size(stoneW - frameInsetX * 2f, stoneH - H * 0.115f)
    val frameRadius = CornerRadius((stoneW - frameInsetX * 2f) * 0.48f, (stoneW - frameInsetX * 2f) * 0.48f)
    drawRoundRect(
        stoneShadow.copy(alpha = 0.78f),
        frameTL,
        frameSize,
        frameRadius,
        style = Stroke(width = outline * 0.7f),
    )

    // The robot's smiling memorial portrait mounted on the stone.
    drawTombstonePortrait(
        center = Offset(stoneCx, stoneTL.y + stoneH * 0.45f),
        w = H * 0.54f,
        h = H * 0.40f,
        colors = colors,
        outline = outline,
    )
    drawTombstoneLetters(
        center = Offset(stoneCx, stoneTL.y + stoneH * 0.80f),
        letterH = H * 0.112f,
        ink = ink.copy(alpha = 0.88f),
        stroke = outline * 0.55f,
    )

    // Cracks and chips in the gray stone.
    val crack = Path().apply {
        moveTo(stoneCx + stoneW * 0.36f, stoneTL.y + stoneH * 0.14f)
        lineTo(stoneCx + stoneW * 0.28f, stoneTL.y + stoneH * 0.27f)
        lineTo(stoneCx + stoneW * 0.36f, stoneTL.y + stoneH * 0.39f)
        lineTo(stoneCx + stoneW * 0.30f, stoneTL.y + stoneH * 0.48f)
    }
    drawPath(
        crack,
        color = stoneShadow,
        style = Stroke(width = outline * 0.50f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    val crack2 = Path().apply {
        moveTo(stoneCx - stoneW * 0.37f, stoneTL.y + stoneH * 0.52f)
        lineTo(stoneCx - stoneW * 0.31f, stoneTL.y + stoneH * 0.60f)
        lineTo(stoneCx - stoneW * 0.36f, stoneTL.y + stoneH * 0.68f)
    }
    drawPath(
        crack2,
        color = stoneShadow.copy(alpha = 0.72f),
        style = Stroke(width = outline * 0.42f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    // Moss hugging the foot of the stone.
    for ((mx, my, mr) in listOf(
        Triple(stoneTL.x + stoneW * 0.10f, baseY - H * 0.008f, H * 0.050f),
        Triple(stoneTL.x + stoneW * 0.88f, baseY - H * 0.004f, H * 0.040f),
        Triple(stoneCx + stoneW * 0.40f, baseY - H * 0.020f, H * 0.026f),
    )) {
        drawOval(grassGreen, Offset(mx - mr, my - mr * 0.55f), Size(mr * 2f, mr * 1.1f))
    }

    // Flower bouquet resting at the foot of the stone.
    drawBouquet(
        tie = Offset(stoneCx + stoneW * 0.47f, baseY - H * 0.040f),
        size = H * 0.33f,
        colors = colors,
        outline = outline,
    )

    // Candle standing on the left edge of the slab.
    val candleX = stoneCx - stoneW * 0.53f
    val candleW = H * 0.060f
    val candleH = H * 0.150f
    val candleBottom = slabTL.y
    val candleTL = Offset(candleX - candleW / 2f, candleBottom - candleH)
    val candleFill = Color(0xFFFFF8EA)
    drawRoundRect(candleFill, candleTL, Size(candleW, candleH), CornerRadius(candleW * 0.25f, candleW * 0.25f))
    // Wax drips.
    drawOval(candleFill, Offset(candleTL.x - candleW * 0.08f, candleTL.y + candleH * 0.10f), Size(candleW * 0.30f, candleH * 0.34f))
    drawOval(candleFill, Offset(candleTL.x + candleW * 0.80f, candleTL.y + candleH * 0.18f), Size(candleW * 0.28f, candleH * 0.26f))
    drawRoundRect(ink, candleTL, Size(candleW, candleH), CornerRadius(candleW * 0.25f, candleW * 0.25f), style = Stroke(width = outline * 0.6f))
    drawLine(ink, Offset(candleX, candleTL.y), Offset(candleX, candleTL.y - H * 0.022f), strokeWidth = outline * 0.45f, cap = StrokeCap.Round)
    val flame = Offset(candleX, candleTL.y - H * 0.052f)
    drawCircle(colors.yellow.copy(alpha = 0.35f), H * 0.050f, flame + Offset(0f, H * 0.010f))
    drawSweatDrop(
        x = flame.x,
        y = flame.y,
        size = H * 0.115f,
        fill = colors.yellow,
        ink = ink,
        stroke = outline * 0.45f,
    )

    // Grass: dense tufts along the ground and around the slab.
    val tufts = listOf(
        0.03f, 0.07f, 0.11f, 0.16f, 0.21f, 0.26f, 0.32f, 0.38f,
        0.445f, 0.555f, 0.62f, 0.68f, 0.74f, 0.79f, 0.84f, 0.89f, 0.94f, 0.98f,
    )
    tufts.forEachIndexed { index, fraction ->
        drawGrassTuft(
            x = W * fraction,
            baseY = H * (if (index % 2 == 0) 0.975f else 0.950f),
            height = H * (0.055f + (index % 3) * 0.015f),
            bladeColor = if (index % 2 == 0) grassDark else grassGreen,
            stroke = outline * 0.34f,
        )
    }
    // Blades poking up right at the slab's front edge.
    for (x in listOf(stoneCx - stoneW * 0.56f, stoneCx + stoneW * 0.22f, stoneCx - stoneW * 0.20f)) {
        drawGrassTuft(x, baseY + H * 0.030f, H * 0.050f, grassDark, outline * 0.30f)
    }
    // Tiny wildflowers dotted through the grass.
    for ((pos, petal, center) in listOf(
        Triple(Offset(W * 0.09f, H * 0.925f), colors.coral, colors.yellow),
        Triple(Offset(W * 0.24f, H * 0.905f), Color(0xFFFFFFFF), colors.yellow),
        Triple(Offset(W * 0.34f, H * 0.955f), colors.purple, colors.yellow),
        Triple(Offset(W * 0.66f, H * 0.945f), Color(0xFFFFFFFF), colors.yellow),
        Triple(Offset(W * 0.79f, H * 0.915f), colors.yellow, colors.coral),
        Triple(Offset(W * 0.91f, H * 0.945f), colors.blue, colors.yellow),
    )) {
        val r = H * 0.013f
        for (k in 0..4) {
            val a = Math.toRadians((k * 72).toDouble())
            drawCircle(
                petal,
                r,
                pos + Offset(
                    (kotlin.math.cos(a) * r * 1.4f).toFloat(),
                    (kotlin.math.sin(a) * r * 1.4f).toFloat(),
                ),
            )
        }
        drawCircle(center, r * 0.9f, pos)
        drawCircle(ink.copy(alpha = 0.55f), r * 0.9f, pos, style = Stroke(width = outline * 0.22f))
    }
    // Pebbles in the grass.
    for (pebble in listOf(
        Offset(W * 0.19f, H * 0.965f),
        Offset(W * 0.73f, H * 0.975f),
        Offset(W * 0.86f, H * 0.955f),
    )) {
        drawOval(stoneDark, Offset(pebble.x - H * 0.022f, pebble.y), Size(H * 0.044f, H * 0.022f))
        drawOval(
            ink.copy(alpha = 0.55f),
            Offset(pebble.x - H * 0.022f, pebble.y),
            Size(H * 0.044f, H * 0.022f),
            style = Stroke(width = outline * 0.25f),
        )
    }
}

private fun DrawScope.drawGrassTuft(
    x: Float,
    baseY: Float,
    height: Float,
    bladeColor: Color,
    stroke: Float,
) {
    val blades = listOf(
        -0.55f to -1.00f,
        -0.28f to -1.15f,
        0f to -1.32f,
        0.28f to -1.12f,
        0.55f to -0.95f,
    )
    blades.forEach { (lean, scale) ->
        val tip = Offset(x + lean * height * 0.42f, baseY + scale * height)
        val ctrl = Offset(x + lean * height * 0.10f, baseY + scale * height * 0.45f)
        val blade = Path().apply {
            moveTo(x + lean * height * 0.08f, baseY)
            quadraticTo(ctrl.x, ctrl.y, tip.x, tip.y)
        }
        drawPath(blade, color = bladeColor, style = Stroke(width = (stroke * 2f).coerceAtLeast(1.2f), cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawBouquet(
    tie: Offset,
    size: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val ink = colors.ink
    val stemW = outline * 0.62f
    val leafGreen = Color(0xFF4E9A5C)

    // Paper wrap cone behind the stems.
    val cone = Path().apply {
        moveTo(tie.x - size * 0.13f, tie.y - size * 0.04f)
        lineTo(tie.x + size * 0.13f, tie.y - size * 0.04f)
        lineTo(tie.x + size * 0.025f, tie.y + size * 0.26f)
        lineTo(tie.x - size * 0.025f, tie.y + size * 0.26f)
        close()
    }
    drawPath(cone, color = Color(0xFFFFF4E4))
    drawPath(cone, color = ink, style = Stroke(width = outline * 0.55f, join = StrokeJoin.Round))

    // Leaves tucked low between the stems.
    for ((dx, dy) in listOf(-0.24f to -0.40f, 0.18f to -0.36f, 0.33f to -0.50f, -0.09f to -0.28f)) {
        val leafCenter = Offset(tie.x + dx * size, tie.y + dy * size)
        rotate(if (dx < 0f) -36f else 36f, leafCenter) {
            val tl = Offset(leafCenter.x - size * 0.075f, leafCenter.y - size * 0.028f)
            drawOval(leafGreen, tl, Size(size * 0.15f, size * 0.056f))
            drawOval(ink.copy(alpha = 0.55f), tl, Size(size * 0.15f, size * 0.056f), style = Stroke(width = outline * 0.30f))
        }
    }

    // Stems fanning out from the tie to five blooms.
    val blooms = listOf(
        Triple(-0.34f, -0.86f, colors.coral),
        Triple(-0.16f, -1.02f, colors.yellow),
        Triple(0.04f, -1.10f, colors.purple),
        Triple(0.22f, -0.98f, colors.blue),
        Triple(0.38f, -0.82f, colors.coral),
    )
    blooms.forEachIndexed { index, (dx, dy, petal) ->
        val bloom = Offset(tie.x + dx * size, tie.y + dy * size)
        drawLine(ink, tie, bloom, strokeWidth = stemW + outline * 0.35f, cap = StrokeCap.Round)
        drawLine(leafGreen, tie, bloom, strokeWidth = stemW, cap = StrokeCap.Round)
        val petalR = size * (if (index == 2) 0.058f else 0.050f)
        for (k in 0..5) {
            val a = Math.toRadians((k * 60 + index * 15).toDouble())
            val pc = bloom + Offset(
                (kotlin.math.cos(a) * petalR * 1.35f).toFloat(),
                (kotlin.math.sin(a) * petalR * 1.35f).toFloat(),
            )
            drawCircle(petal, petalR, pc)
            drawCircle(ink.copy(alpha = 0.70f), petalR, pc, style = Stroke(width = outline * 0.28f))
        }
        drawCircle(colors.yellow, petalR * 0.85f, bloom)
        drawCircle(ink.copy(alpha = 0.70f), petalR * 0.85f, bloom, style = Stroke(width = outline * 0.26f))
    }

    // Ribbon bow at the tie: two loops, a knot and trailing tails.
    for (side in listOf(-1f, 1f)) {
        val loopCenter = Offset(tie.x + side * size * 0.062f, tie.y - size * 0.010f)
        rotate(side * 22f, loopCenter) {
            val tl = Offset(loopCenter.x - size * 0.052f, loopCenter.y - size * 0.028f)
            drawOval(colors.coral, tl, Size(size * 0.104f, size * 0.056f))
            drawOval(ink, tl, Size(size * 0.104f, size * 0.056f), style = Stroke(width = outline * 0.40f))
        }
    }
    for (side in listOf(-1f, 1f)) {
        val tail = Path().apply {
            moveTo(tie.x + side * size * 0.015f, tie.y + size * 0.02f)
            quadraticTo(
                tie.x + side * size * 0.07f,
                tie.y + size * 0.11f,
                tie.x + side * size * 0.10f,
                tie.y + size * 0.17f,
            )
        }
        drawPath(tail, color = ink, style = Stroke(width = outline * 1.1f, cap = StrokeCap.Round))
        drawPath(tail, color = colors.coral, style = Stroke(width = outline * 0.68f, cap = StrokeCap.Round))
    }
    drawCircle(colors.coral, size * 0.030f, tie)
    drawCircle(ink, size * 0.030f, tie, style = Stroke(width = outline * 0.42f))
}


/** The robot's memorial portrait on its tombstone: shell, ears, antenna and a smiling face. */
private fun DrawScope.drawTombstonePortrait(
    center: Offset,
    w: Float,
    h: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val ink = colors.ink
    val thin = outline * 0.75f

    // Ears behind the shell.
    val earW = w * 0.14f
    val earH = h * 0.36f
    val earR = CornerRadius(earW * 0.45f, earW * 0.45f)
    val leftEar = Offset(center.x - w / 2f - earW * 0.72f, center.y - earH * 0.38f)
    val rightEar = Offset(center.x + w / 2f - earW * 0.28f, center.y - earH * 0.38f)
    drawRoundRect(colors.teal, leftEar, Size(earW, earH), earR)
    drawRoundRect(colors.teal, rightEar, Size(earW, earH), earR)
    drawRoundRect(ink, leftEar, Size(earW, earH), earR, style = Stroke(width = outline * 0.9f))
    drawRoundRect(ink, rightEar, Size(earW, earH), earR, style = Stroke(width = outline * 0.9f))

    // Antenna with a coral ball.
    val ballCenter = Offset(center.x, center.y - h * 0.5f - h * 0.28f)
    val ballR = h * 0.115f
    drawLine(
        color = ink,
        start = Offset(center.x, center.y - h * 0.48f),
        end = Offset(center.x, ballCenter.y),
        strokeWidth = outline * 0.9f,
        cap = StrokeCap.Round,
    )
    drawCircle(ink, ballR + outline * 0.35f, ballCenter)
    drawCircle(colors.coral, ballR, ballCenter)

    // Shell.
    val tl = Offset(center.x - w / 2f, center.y - h / 2f)
    val radius = CornerRadius(h * 0.34f, h * 0.34f)
    drawRoundRect(colors.paperRaised, tl, Size(w, h), radius)
    drawRoundRect(ink, tl, Size(w, h), radius, style = Stroke(width = outline))

    // Happy closed smiling eyes: upward arcs.
    val eyeR = w * 0.075f
    val eyeY = center.y - h * 0.04f
    for (eyeDx in listOf(-w * 0.20f, w * 0.20f)) {
        val eye = Offset(center.x + eyeDx, eyeY)
        drawArc(
            color = ink,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(eye.x - eyeR, eye.y - eyeR),
            size = Size(eyeR * 2f, eyeR * 2f),
            style = Stroke(width = thin, cap = StrokeCap.Round),
        )
    }
    drawSmile(ink, Offset(center.x, center.y + h * 0.06f), w * 0.17f, thin)
    // Rosy memorial-photo cheeks.
    for (cheekDx in listOf(-w * 0.28f, w * 0.28f)) {
        drawCircle(
            colors.coral.copy(alpha = 0.45f),
            w * 0.050f,
            Offset(center.x + cheekDx, center.y + h * 0.13f),
        )
    }
    // Little flower pinned in the portrait's hair corner.
    val flower = Offset(center.x - w * 0.33f, center.y - h * 0.38f)
    for (angleStep in 0..4) {
        val a = Math.toRadians((angleStep * 72).toDouble())
        drawCircle(
            colors.coral,
            w * 0.048f,
            flower + Offset(
                (kotlin.math.cos(a) * w * 0.062f).toFloat(),
                (kotlin.math.sin(a) * w * 0.062f).toFloat(),
            ),
        )
    }
    drawCircle(colors.yellow, w * 0.042f, flower)
}


/** Hand-stroked R-I-P letters for the tombstone (no font assets in the sticker scenes). */
private fun DrawScope.drawTombstoneLetters(center: Offset, letterH: Float, ink: Color, stroke: Float) {
    val hH = letterH / 2f
    val wHalf = letterH * 0.30f
    val gap = letterH * 0.22f
    fun letterOrigin(index: Int): Offset = Offset(center.x + (index - 1) * (wHalf * 2f + gap), center.y)

    // R
    letterOrigin(0).let { o ->
        drawLine(ink, Offset(o.x - wHalf, o.y - hH), Offset(o.x - wHalf, o.y + hH), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x - wHalf, o.y - hH), Offset(o.x + wHalf * 0.8f, o.y - hH), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x + wHalf * 0.8f, o.y - hH), Offset(o.x + wHalf * 0.8f, o.y), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x + wHalf * 0.8f, o.y), Offset(o.x - wHalf, o.y), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x, o.y), Offset(o.x + wHalf, o.y + hH), strokeWidth = stroke, cap = StrokeCap.Round)
    }
    // I
    letterOrigin(1).let { o ->
        drawLine(ink, Offset(o.x, o.y - hH), Offset(o.x, o.y + hH), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x - wHalf * 0.7f, o.y - hH), Offset(o.x + wHalf * 0.7f, o.y - hH), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x - wHalf * 0.7f, o.y + hH), Offset(o.x + wHalf * 0.7f, o.y + hH), strokeWidth = stroke, cap = StrokeCap.Round)
    }
    // P
    letterOrigin(2).let { o ->
        drawLine(ink, Offset(o.x - wHalf, o.y - hH), Offset(o.x - wHalf, o.y + hH), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x - wHalf, o.y - hH), Offset(o.x + wHalf * 0.8f, o.y - hH), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x + wHalf * 0.8f, o.y - hH), Offset(o.x + wHalf * 0.8f, o.y), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(ink, Offset(o.x + wHalf * 0.8f, o.y), Offset(o.x - wHalf, o.y), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawBat(center: Offset, size: Float, ink: Color, eyeFill: Color) {
    val cx = center.x
    val cy = center.y
    val w = size

    // Left wing.
    val left = Path().apply {
        moveTo(cx - w * 0.08f, cy)
        lineTo(cx - w, cy - w * 0.55f)
        quadraticTo(cx - w * 0.62f, cy - w * 0.30f, cx - w * 0.44f, cy - w * 0.02f)
        quadraticTo(cx - w * 0.28f, cy - w * 0.14f, cx - w * 0.08f, cy + w * 0.28f)
        close()
    }
    val right = Path().apply {
        moveTo(cx + w * 0.08f, cy)
        lineTo(cx + w, cy - w * 0.55f)
        quadraticTo(cx + w * 0.62f, cy - w * 0.30f, cx + w * 0.44f, cy - w * 0.02f)
        quadraticTo(cx + w * 0.28f, cy - w * 0.14f, cx + w * 0.08f, cy + w * 0.28f)
        close()
    }
    drawPath(left, color = ink)
    drawPath(right, color = ink)
    drawOval(ink, Offset(cx - w * 0.11f, cy - w * 0.16f), Size(w * 0.22f, w * 0.40f))
    drawCircle(eyeFill, w * 0.045f, Offset(cx - w * 0.075f, cy - w * 0.04f))
    drawCircle(eyeFill, w * 0.045f, Offset(cx + w * 0.075f, cy - w * 0.04f))
}

// ---------------------------------------------------------------------------------------------
// Beach scene: full-body robot chilling on the sand under a striped umbrella
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawBeachScene(colors: AttBotColors) {
    val W = size.width
    val H = size.height
    val cx = W * 0.44f
    val R = H * 0.92f
    val outline = outlineWidth(R)

    // Sun in the top-left corner.
    drawSun(center = Offset(W * 0.105f, H * 0.26f), radius = H * 0.068f, colors = colors, outline = outline)

    // Sand dune along the bottom of the card.
    val duneLine = Path().apply {
        moveTo(0f, H * 0.875f)
        cubicTo(W * 0.16f, H * 0.840f, W * 0.32f, H * 0.855f, W * 0.48f, H * 0.865f)
        cubicTo(W * 0.68f, H * 0.875f, W * 0.84f, H * 0.835f, W, H * 0.855f)
    }
    val sand = Path().apply {
        addPath(duneLine)
        lineTo(W, H)
        lineTo(0f, H)
        close()
    }
    drawPath(sand, color = colors.yellowSoft.copy(alpha = if (colors.isDark) 0.85f else 0.82f))
    drawPath(
        duneLine,
        color = colors.ink.copy(alpha = 0.42f),
        style = Stroke(width = outline * 0.50f, cap = StrokeCap.Round),
    )
    for (dot in listOf(
        Offset(W * 0.080f, H * 0.940f),
        Offset(W * 0.280f, H * 0.915f),
        Offset(W * 0.720f, H * 0.935f),
        Offset(W * 0.920f, H * 0.920f),
    )) {
        drawCircle(colors.ink.copy(alpha = 0.28f), H * 0.009f, dot)
    }

    // Umbrella pole and canopy sit behind the robot, planted just to its right.
    val umbCx = cx + R * 0.42f
    val umbTopY = H * 0.075f
    val umbBaseY = H * 0.285f
    drawLine(
        color = colors.propInk,
        start = Offset(umbCx, H * 0.895f),
        end = Offset(umbCx, umbBaseY),
        strokeWidth = outline * 1.10f,
        cap = StrokeCap.Round,
    )
    drawBeachUmbrella(
        cx = umbCx,
        topY = umbTopY,
        baseY = umbBaseY,
        halfW = R * 0.72f,
        colors = colors,
        outline = outline,
    )

    // Striped beach towel over the sand.
    drawBeachTowel(
        cx = cx - R * 0.060f,
        cy = H * 0.918f,
        width = R * 1.34f,
        height = R * 0.145f,
        colors = colors,
        outline = outline,
    )

    // Seated robot leaning back on one arm, knees up.
    val hipY = H * 0.855f
    val torsoH = R * 0.24f
    val torsoW = R * 0.31f
    val torsoCenter = Offset(cx - R * 0.012f, hipY - torsoH * 0.5f)
    val headW = R * 0.42f
    val headH = R * 0.33f
    val headCenter = Offset(cx + R * 0.030f, hipY - torsoH - R * 0.035f - headH * 0.5f)

    drawOval(
        color = colors.shadow.copy(alpha = if (colors.isDark) 0.38f else 0.13f),
        topLeft = Offset(cx - R * 0.34f, H * 0.910f),
        size = Size(R * 0.68f, R * 0.075f),
    )

    // Far leg stretched out along the towel.
    drawLimb(
        listOf(
            Offset(cx - R * 0.050f, hipY + R * 0.015f),
            Offset(cx - R * 0.165f, hipY + R * 0.020f),
            Offset(cx - R * 0.295f, hipY + R * 0.055f),
        ),
        R,
        colors,
    )
    drawFoot(Offset(cx - R * 0.325f, hipY + R * 0.050f), -12f, R, colors, outline)

    drawRobotTorso(torsoCenter, torsoW, torsoH, 8f, colors.yellow, colors, outline)
    drawRobotHead(headCenter, headW, headH, 5f, RobotMood.BEACH, colors, outline, colors.yellow)

    // Near leg bent a little higher, foot resting on the towel.
    drawLimb(
        listOf(
            Offset(cx + R * 0.015f, hipY + R * 0.010f),
            Offset(cx - R * 0.115f, hipY - R * 0.045f),
            Offset(cx - R * 0.245f, hipY + R * 0.045f),
        ),
        R,
        colors,
    )
    drawFoot(Offset(cx - R * 0.215f, hipY + R * 0.050f), -8f, R, colors, outline)

    // Right arm propped back on the towel.
    drawArm(
        shoulder = Offset(torsoCenter.x + R * 0.120f, torsoCenter.y - R * 0.015f),
        elbow = Offset(cx + R * 0.190f, hipY - R * 0.055f),
        hand = Offset(cx + R * 0.270f, hipY + R * 0.045f),
        R = R,
        colors = colors,
        outline = outline,
    )

    // Left arm bent out holding a cool drink.
    val drinkHand = Offset(cx - R * 0.285f, hipY - R * 0.065f)
    drawArm(
        shoulder = Offset(torsoCenter.x - R * 0.115f, torsoCenter.y + R * 0.015f),
        elbow = Offset(cx - R * 0.265f, hipY - R * 0.035f),
        hand = drinkHand,
        R = R,
        colors = colors,
        outline = outline,
    )
    drawBeachDrink(
        hand = drinkHand,
        handRadius = R * 0.058f,
        R = R,
        colors = colors,
        outline = outline,
    )

    // A tiny starfish on the sand at the right.
    drawStarfish(
        center = Offset(W * 0.725f, H * 0.935f),
        radius = R * 0.062f,
        rotationDeg = -18f,
        fill = colors.coral,
        ink = colors.ink,
        stroke = outline * 0.55f,
    )
}

private fun DrawScope.drawSun(center: Offset, radius: Float, colors: AttBotColors, outline: Float) {
    for (i in 0 until 8) {
        val angle = Math.toRadians((i * 45).toDouble())
        val dx = kotlin.math.cos(angle).toFloat()
        val dy = kotlin.math.sin(angle).toFloat()
        drawLine(
            color = colors.propInk.copy(alpha = 0.85f),
            start = Offset(center.x + dx * radius * 1.38f, center.y + dy * radius * 1.38f),
            end = Offset(center.x + dx * radius * 1.86f, center.y + dy * radius * 1.86f),
            strokeWidth = outline * 0.6f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(colors.ink, radius + outline * 0.42f, center)
    drawCircle(colors.yellow, radius, center)
}

private fun DrawScope.drawBeachUmbrella(
    cx: Float,
    topY: Float,
    baseY: Float,
    halfW: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val panels = 5
    val canopyH = baseY - topY
    val scallop = canopyH * 0.16f
    val bottomY = baseY + scallop + 2f
    val dome = Path().apply {
        moveTo(cx - halfW, baseY)
        cubicTo(
            cx - halfW * 0.94f,
            baseY - canopyH * 0.58f,
            cx - halfW * 0.52f,
            topY,
            cx,
            topY,
        )
        cubicTo(
            cx + halfW * 0.52f,
            topY,
            cx + halfW * 0.94f,
            baseY - canopyH * 0.58f,
            cx + halfW,
            baseY,
        )
        for (i in panels - 1 downTo 0) {
            val xR = cx - halfW + ((i + 1) / panels.toFloat()) * 2f * halfW
            val xL = cx - halfW + (i / panels.toFloat()) * 2f * halfW
            quadraticTo((xL + xR) / 2f, baseY + scallop * 1.35f, xL, baseY)
        }
        close()
    }

    clipPath(dome) {
        drawRect(
            color = colors.coral,
            topLeft = Offset(cx - halfW, topY),
            size = Size(halfW * 2f, bottomY - topY),
        )
        for (i in 0 until panels step 2) {
            val x0 = cx - halfW + (i / panels.toFloat()) * 2f * halfW
            val x1 = cx - halfW + ((i + 1) / panels.toFloat()) * 2f * halfW
            val panel = Path().apply {
                moveTo(cx, topY)
                lineTo(x1, bottomY)
                lineTo(x0, bottomY)
                close()
            }
            drawPath(panel, color = colors.yellow)
        }
    }
    drawPath(
        dome,
        color = colors.ink,
        style = Stroke(width = outline * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    // Rib seams from the crown to each scallop join.
    for (i in 1 until panels) {
        val x = cx - halfW + (i / panels.toFloat()) * 2f * halfW
        drawLine(
            color = colors.ink.copy(alpha = 0.50f),
            start = Offset(cx, topY),
            end = Offset(x, baseY),
            strokeWidth = outline * 0.50f,
            cap = StrokeCap.Round,
        )
    }
    // Top knob.
    val knobY = topY - outline * 1.05f
    drawLine(colors.ink, Offset(cx, topY), Offset(cx, knobY), outline * 0.85f, cap = StrokeCap.Round)
    drawCircle(colors.ink, outline * 0.50f, Offset(cx, knobY))
}

private fun DrawScope.drawBeachTowel(
    cx: Float,
    cy: Float,
    width: Float,
    height: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val tl = Offset(cx - width / 2f, cy - height / 2f)
    val corner = height * 0.36f
    val shape = Path().apply {
        moveTo(tl.x + corner, tl.y)
        lineTo(tl.x + width - corner, tl.y)
        quadraticTo(tl.x + width, tl.y, tl.x + width, tl.y + corner)
        lineTo(tl.x + width, tl.y + height - corner)
        quadraticTo(tl.x + width, tl.y + height, tl.x + width - corner, tl.y + height)
        lineTo(tl.x + corner, tl.y + height)
        quadraticTo(tl.x, tl.y + height, tl.x, tl.y + height - corner)
        lineTo(tl.x, tl.y + corner)
        quadraticTo(tl.x, tl.y, tl.x + corner, tl.y)
        close()
    }
    val radius = CornerRadius(corner, corner)
    clipPath(shape) {
        drawRect(colors.paperRaised, tl, Size(width, height))
        val stripeW = width / 8f
        var i = 0
        var x = tl.x
        while (x < tl.x + width) {
            if (i % 2 == 0) {
                drawRect(colors.coral, Offset(x, tl.y), Size(stripeW, height))
            }
            x += stripeW
            i++
        }
    }
    drawRoundRect(
        color = colors.ink,
        topLeft = tl,
        size = Size(width, height),
        cornerRadius = radius,
        style = Stroke(outline * 0.85f),
    )
    // Little fringe strokes at both short ends.
    val fringe = height * 0.30f
    for (side in listOf(-1f, 1f)) {
        val edgeX = cx + side * width / 2f
        for (k in 0..2) {
            val y = cy - height * 0.28f + k * height * 0.28f
            drawLine(
                color = colors.ink.copy(alpha = 0.60f),
                start = Offset(edgeX, y),
                end = Offset(edgeX + side * fringe, y),
                strokeWidth = outline * 0.40f,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawBeachDrink(
    hand: Offset,
    handRadius: Float,
    R: Float,
    colors: AttBotColors,
    outline: Float,
) {
    val cupW = R * 0.112f
    val cupH = R * 0.155f
    val center = Offset(hand.x, hand.y - handRadius * 0.45f)
    val topY = center.y - cupH * 0.5f
    val bottomY = center.y + cupH * 0.5f

    rotate(-6f, center) {
        val cup = Path().apply {
            moveTo(center.x - cupW * 0.5f, topY)
            lineTo(center.x + cupW * 0.5f, topY)
            lineTo(center.x + cupW * 0.36f, bottomY)
            lineTo(center.x - cupW * 0.36f, bottomY)
            close()
        }
        drawPath(cup, color = colors.paperRaised)
        // Coral juice in the lower part of the cup.
        val juice = Path().apply {
            moveTo(center.x - cupW * 0.44f, topY + cupH * 0.42f)
            lineTo(center.x + cupW * 0.44f, topY + cupH * 0.42f)
            lineTo(center.x + cupW * 0.36f, bottomY)
            lineTo(center.x - cupW * 0.36f, bottomY)
            close()
        }
        drawPath(juice, color = colors.coral)
        drawPath(
            cup,
            color = colors.ink,
            style = Stroke(width = outline * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Straw with a little bend.
        val strawTop = Offset(center.x + cupW * 0.42f, topY - R * 0.125f)
        drawLine(
            color = colors.ink,
            start = Offset(center.x + cupW * 0.12f, topY),
            end = strawTop,
            strokeWidth = outline * 0.78f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = colors.ink,
            start = strawTop,
            end = Offset(strawTop.x + cupW * 0.26f, strawTop.y - cupH * 0.14f),
            strokeWidth = outline * 0.78f,
            cap = StrokeCap.Round,
        )
        // Lemon wheel on the rim.
        val lemon = Offset(center.x - cupW * 0.40f, topY)
        drawCircle(colors.ink, R * 0.042f + outline * 0.26f, lemon)
        drawCircle(colors.yellow, R * 0.042f, lemon)
    }
}

private fun DrawScope.drawStarfish(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    fill: Color,
    ink: Color,
    stroke: Float,
) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else radius * 0.46f
        val angle = Math.toRadians((rotationDeg - 90f + i * 36f).toDouble())
        val x = center.x + kotlin.math.cos(angle).toFloat() * r
        val y = center.y + kotlin.math.sin(angle).toFloat() * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = fill)
    drawPath(path, color = ink, style = Stroke(width = stroke, join = StrokeJoin.Round))
}

