package com.attbot.core.designsystem.component

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
    when (mood) {
        RobotMood.UNKNOWN -> drawCuriousScene(colors)
        RobotMood.BEACH -> drawBeachScene(colors)
        RobotMood.CONFIDENT -> drawConfidentScene(colors)
        RobotMood.ALMOST -> drawAlmostScene(colors)
        RobotMood.NERVOUS -> drawNervousScene(colors)
        RobotMood.SCARED -> drawScaredScene(colors)
        RobotMood.SPOOKY -> drawSpookyScene(colors)
    }
}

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

        // Head shell.
        val tl = Offset(center.x - w / 2f, center.y - h / 2f)
        val radius = CornerRadius(h * 0.34f, h * 0.34f)
        drawRoundRect(colors.paperRaised, tl, Size(w, h), radius)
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
        ink = colors.ink,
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
    val gy = H * 0.91f
    val cx = W * 0.48f
    val outline = outlineWidth(R)
    val s = Standing(cx, gy, R)

    drawShadow(cx, gy, R, colors)

    // Mid-stride legs.
    drawLimb(listOf(s.leftHip, Offset(cx - R * 0.12f, gy - R * 0.13f), Offset(cx - R * 0.13f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx - R * 0.13f, gy - R * 0.036f), -8f, R, colors, outline)
    drawLimb(listOf(s.rightHip, Offset(cx + R * 0.12f, gy - R * 0.15f), Offset(cx + R * 0.17f, gy - R * 0.04f)), R, colors)
    drawFoot(Offset(cx + R * 0.17f, gy - R * 0.036f), 8f, R, colors, outline)

    drawRobotTorso(s.torsoCenter, s.torsoW, s.torsoH, 0f, colors.teal, colors, outline)
    drawRobotHead(s.headCenter, s.headW, s.headH, 4f, RobotMood.ALMOST, colors, outline, colors.teal)

    // Back arm swings behind; front arm reaches for the star just out of reach.
    drawArm(
        s.leftShoulder,
        Offset(cx - R * 0.24f, s.shoulderY + R * 0.05f),
        Offset(cx - R * 0.29f, s.shoulderY + R * 0.13f),
        R,
        colors,
        outline,
    )
    val reachHand = Offset(cx + R * 0.34f, s.headCy + R * 0.16f)
    drawArm(
        s.rightShoulder,
        Offset(cx + R * 0.26f, s.shoulderY - R * 0.02f),
        reachHand,
        R,
        colors,
        outline,
    )

    val star = Offset(cx + R * 0.48f, s.headCy + R * 0.02f)
    drawSparkle(star, R * 0.105f, colors.yellow, colors.ink, outline * 0.8f)
    // Three little "so close" dots arc from the fingertips toward the star.
    for (i in 1..3) {
        val t = i / 4f
        val x = reachHand.x + (star.x - reachHand.x) * t
        val y = reachHand.y + (star.y - reachHand.y) * t - R * 0.035f * (1f - t) * t * 4f
        drawCircle(colors.inkMuted, R * 0.013f, Offset(x, y))
    }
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
            colors.inkMuted.copy(alpha = 0.75f),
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
            color = colors.ink.copy(alpha = 0.55f),
            start = Offset(x, gy + R * 0.080f),
            end = Offset(x, gy + R * 0.180f),
            strokeWidth = outline * 0.55f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = colors.ink.copy(alpha = 0.38f),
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
            color = colors.ink,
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
        ink = colors.ink,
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
            color = colors.inkMuted.copy(alpha = 0.72f),
            style = Stroke(width = outline * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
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
        color = colors.ink,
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
            color = colors.ink.copy(alpha = 0.78f),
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

