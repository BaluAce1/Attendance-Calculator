package com.attbot.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.Motion

/**
 * AttBot's robot mood, derived only from the attendance percentage band. The mascot is a small
 * hand-drawn vignette at the bottom of the hero card — not a separate theme — so the notebook
 * identity stays intact.
 */
enum class RobotMood(val label: String) {
    /** No conducted classes yet. */
    UNKNOWN("curious"),

    /** 90% and above. */
    BEACH("chilling at the beach"),

    /** 75%–89.99% (75% is the usual college pass mark, so confident starts there). */
    CONFIDENT("confident"),

    /** 70%–74.99%: just short of the finish line. */
    ALMOST("almost there"),

    /** 60%–69.99%. */
    NERVOUS("nervous"),

    /** 40%–59.99%. */
    SCARED("scared"),

    /** 20%–39.99%. */
    SPOOKY("spooky"),

    /** Below 20%: attendance is in the grave. */
    GRAVE("resting in peace"),
}

/** Pure band mapping for the robot mascot. Non-finite or missing data stays [RobotMood.UNKNOWN]. */
fun robotMoodFor(percent: Double, hasData: Boolean): RobotMood {
    if (!hasData || !percent.isFinite()) return RobotMood.UNKNOWN
    return when {
        percent >= 90.0 -> RobotMood.BEACH
        percent >= 75.0 -> RobotMood.CONFIDENT
        percent >= 70.0 -> RobotMood.ALMOST
        percent >= 60.0 -> RobotMood.NERVOUS
        percent >= 40.0 -> RobotMood.SCARED
        percent >= 20.0 -> RobotMood.SPOOKY
        else -> RobotMood.GRAVE
    }
}

/**
 * Full-body hand-drawn robot vignette whose pose and props react to [mood]. Everything is drawn
 * in code in the same ink-outline sticker style (no image assets). Each mood fills the width of
 * the hero card's bottom strip. When the mood changes it gives a short pop (1.0 → 1.06 → 1.0)
 * driven by Compose animations, so it honours the system animator duration scale and stays still
 * on first composition or when animations are off.
 */
@Composable
fun RobotBuddy(
    mood: RobotMood,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
) {
    val colors = AttBotTheme.colors
    val pulse = remember { Animatable(1f) }
    var previousMood by remember { mutableStateOf<RobotMood?>(null) }
    LaunchedEffect(mood) {
        if (previousMood != null && previousMood != mood) {
            pulse.snapTo(1f)
            pulse.animateTo(
                targetValue = 1.06f,
                animationSpec = tween(durationMillis = Motion.quickMillis, easing = FastOutSlowInEasing),
            )
            pulse.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = Motion.standardMillis, easing = FastOutSlowInEasing),
            )
        }
        previousMood = mood
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
                transformOrigin = TransformOrigin.Center
            }
            .semantics { contentDescription = "AttBot buddy: ${mood.label}" },
    ) {
        drawRobotScene(mood, colors)
    }
}
