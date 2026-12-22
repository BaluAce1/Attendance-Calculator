package com.attbot.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.sketch.sketchyLinePath
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType

/**
 * The base paper-and-pencil surface: hand-wobbled rounded rectangle, bold ink outline and a
 * hard offset comic shadow. Purely visual + layout; it never handles business logic.
 */
@Composable
fun SketchSurface(
    modifier: Modifier = Modifier,
    fill: Color = AttBotTheme.colors.paperRaised,
    outline: Color = AttBotTheme.colors.ink,
    shadow: Color = AttBotTheme.colors.shadow,
    cornerRadius: Dp = 22.dp,
    outlineWidth: Dp = 2.dp,
    shadowX: Dp = 3.dp,
    shadowY: Dp = 4.dp,
    jitter: Dp = 1.dp,
    seed: Int = 1,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .sketchyBackground(
                fill = fill,
                outline = outline,
                shadow = shadow,
                cornerRadius = cornerRadius,
                outlineWidth = outlineWidth,
                shadowX = shadowX,
                shadowY = shadowY,
                jitter = jitter,
                seed = seed,
            )
            .padding(contentPadding),
        content = content,
    )
}

/** A [SketchSurface] that lays its content out vertically. Optionally clickable. */
@Composable
fun SketchCard(
    modifier: Modifier = Modifier,
    fill: Color = AttBotTheme.colors.paperRaised,
    outline: Color = AttBotTheme.colors.ink,
    shadow: Color = AttBotTheme.colors.shadow,
    cornerRadius: Dp = 22.dp,
    outlineWidth: Dp = 2.dp,
    shadowX: Dp = 3.dp,
    shadowY: Dp = 4.dp,
    seed: Int = 1,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val base = if (onClick != null) {
        modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
    } else {
        modifier
    }
    SketchSurface(
        modifier = base,
        fill = fill,
        outline = outline,
        shadow = shadow,
        cornerRadius = cornerRadius,
        outlineWidth = outlineWidth,
        shadowX = shadowX,
        shadowY = shadowY,
        seed = seed,
        contentPadding = contentPadding,
    ) {
        Column(content = content)
    }
}

/**
 * Chunky sticker-style button. Disabled state keeps the ink outline (faded) so the layout
 * doesn't shift, and reports `enabled = false` to accessibility services.
 */
@Composable
fun SketchButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = AttBotTheme.colors.yellow,
    contentColor: Color = AttBotTheme.colors.onAccent,
    enabled: Boolean = true,
    cornerRadius: Dp = 16.dp,
    horizontalPadding: Dp = 18.dp,
    contentDescription: String? = null,
    seed: Int = 3,
) {
    val colors = AttBotTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val fill = if (enabled) containerColor else colors.paperSunken
    val ink = if (enabled) colors.ink else colors.inkFaint
    val fg = if (enabled) contentColor else colors.inkMuted
    val shadow = if (enabled) colors.shadow else colors.shadow.copy(alpha = 0.22f)
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .sketchyBackground(
                fill = fill,
                outline = ink,
                shadow = shadow,
                cornerRadius = cornerRadius,
                outlineWidth = 2.dp,
                shadowX = 2.5.dp,
                shadowY = 3.5.dp,
                jitter = 0.8.dp,
                seed = seed,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = horizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
        }
        Text(
            text = text,
            style = AttBotType.current.labelLarge,
            color = fg,
            textAlign = TextAlign.Center,
        )
    }
}

/** Square sticker button for icon-only actions (back, close, undo, ...). */
@Composable
fun SketchIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = AttBotTheme.colors.paperRaised,
    contentColor: Color = AttBotTheme.colors.ink,
    enabled: Boolean = true,
    seed: Int = 7,
) {
    val colors = AttBotTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val fg = if (enabled) contentColor else colors.inkFaint
    Box(
        modifier = modifier
            .size(48.dp)
            .sketchyBackground(
                fill = if (enabled) containerColor else colors.paperSunken,
                outline = if (enabled) colors.ink else colors.inkFaint,
                shadow = if (enabled) colors.shadow else colors.shadow.copy(alpha = 0.22f),
                cornerRadius = 16.dp,
                outlineWidth = 2.dp,
                shadowX = 2.5.dp,
                shadowY = 3.dp,
                jitter = 0.8.dp,
                seed = seed,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Small pill-shaped sticker label ("Sample preview", "On track", "Target 75%", ...).
 * Used for status, metadata and doodle captions.
 */
@Composable
fun StickerChip(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = AttBotTheme.colors.yellowSoft,
    contentColor: Color = AttBotTheme.colors.ink,
    outlineColor: Color = AttBotTheme.colors.ink,
    icon: ImageVector? = null,
    iconTint: Color = contentColor,
    seed: Int = 11,
    shadow: Boolean = true,
) {
    val colors = AttBotTheme.colors
    Row(
        modifier = modifier.sketchyBackground(
            fill = containerColor,
            outline = outlineColor,
            shadow = if (shadow) colors.shadow.copy(alpha = 0.85f) else Color.Transparent,
            cornerRadius = 50.dp,
            outlineWidth = 1.7.dp,
            shadowX = 2.dp,
            shadowY = 2.5.dp,
            jitter = 0.7.dp,
            seed = seed,
            doubleStroke = false,
        ).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(text = text, style = AttBotType.current.labelMedium, color = contentColor)
    }
}

/** Hand-drawn horizontal rule (slightly wavy, never a plain 1dp Material divider). */
@Composable
fun SketchDivider(
    modifier: Modifier = Modifier,
    color: Color = AttBotTheme.colors.ink.copy(alpha = 0.55f),
    seed: Int = 5,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(6.dp)) {
        val path = sketchyLinePath(size.width, seed, amplitude = 1.4.dp.toPx())
        translate(top = size.height / 2f) {
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
