package com.attbot.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType

/**
 * Paper-styled single-line text field. Exposes [label] as its test tag (`field:<label>`) and
 * accessibility description so Compose UI tests can target it reliably.
 */
@Composable
fun SketchTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    helper: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    seed: Int = 3,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Column(modifier = modifier) {
        Text(text = label, style = type.labelMedium, color = colors.inkMuted)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = type.bodyLarge.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.ink),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
                .testTag("field:$label")
                .semantics(mergeDescendants = true) { contentDescription = label }
                .sketchyBackground(
                    fill = colors.paperRaised,
                    outline = colors.ink,
                    shadow = colors.shadow.copy(alpha = 0.85f),
                    cornerRadius = 14.dp,
                    outlineWidth = 1.8.dp,
                    shadowX = 2.dp,
                    shadowY = 2.5.dp,
                    jitter = 0.7.dp,
                    seed = seed,
                    doubleStroke = false,
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(text = placeholder, style = type.bodyLarge, color = colors.inkFaint)
                    }
                    innerTextField()
                }
            },
        )
        if (helper != null) {
            Text(
                text = helper,
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp),
            )
        }
    }
}

/** Small square hand-drawn button used by steppers ("-", "+"). */
@Composable
private fun StepButton(
    symbol: String,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    seed: Int,
) {
    val colors = AttBotTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(42.dp)
            .sketchyBackground(
                fill = if (enabled) colors.yellow else colors.paperSunken,
                outline = if (enabled) colors.ink else colors.inkFaint,
                shadow = if (enabled) colors.shadow.copy(alpha = 0.85f) else Color.Transparent,
                cornerRadius = 12.dp,
                outlineWidth = 1.8.dp,
                shadowX = 1.8.dp,
                shadowY = 2.2.dp,
                jitter = 0.6.dp,
                seed = seed,
                doubleStroke = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = AttBotType.current.titleLarge,
            color = if (enabled) colors.onAccent else colors.inkFaint,
        )
    }
}

/** "− 6 +" stepper with a caption showing what the number means. */
@Composable
fun SketchStepper(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementDescription: String,
    incrementDescription: String,
    modifier: Modifier = Modifier,
    canDecrement: Boolean = true,
    canIncrement: Boolean = true,
    valueModifier: Modifier = Modifier.widthIn(min = 72.dp),
    seed: Int = 5,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        StepButton(
            symbol = "-",
            contentDescription = decrementDescription,
            onClick = onDecrement,
            enabled = canDecrement,
            seed = seed,
        )
        Text(
            text = valueText,
            style = type.titleLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
            modifier = valueModifier,
        )
        StepButton(
            symbol = "+",
            contentDescription = incrementDescription,
            onClick = onIncrement,
            enabled = canIncrement,
            seed = seed + 1,
        )
    }
}

/**
 * Selectable sticker chip. Reports selected state via `selectable` semantics (Role.RadioButton)
 * so both accessibility services and tests can inspect it.
 */
@Composable
fun SketchSelectChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AttBotTheme.colors.yellow,
    selectedContentColor: Color = AttBotTheme.colors.onAccent,
    seed: Int = 7,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
            .sketchyBackground(
                fill = if (selected) accent else colors.paperRaised,
                outline = colors.ink,
                shadow = colors.shadow.copy(alpha = if (selected) 0.9f else 0.4f),
                cornerRadius = 50.dp,
                outlineWidth = if (selected) 2.2.dp else 1.6.dp,
                shadowX = 2.dp,
                shadowY = 2.4.dp,
                jitter = 0.7.dp,
                seed = seed,
                doubleStroke = false,
            )
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = type.labelLarge,
            color = if (selected) selectedContentColor else colors.ink,
            textAlign = TextAlign.Center,
        )
    }
}

/** Simple two-line toggle row (title + description + hand-drawn checkbox). */
@Composable
fun SketchCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AttBotTheme.colors.teal,
    seed: Int = 11,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sketchyBackground(
                fill = if (checked) accent.copy(alpha = 0.16f) else colors.paperRaised,
                outline = colors.ink,
                shadow = colors.shadow.copy(alpha = 0.6f),
                cornerRadius = 16.dp,
                outlineWidth = 1.7.dp,
                shadowX = 2.dp,
                shadowY = 2.4.dp,
                jitter = 0.7.dp,
                seed = seed,
                doubleStroke = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) },
            )
            .semantics(mergeDescendants = true) { this.contentDescription = title }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .sketchyBackground(
                    fill = if (checked) accent else colors.paperRaised,
                    outline = colors.ink,
                    shadow = Color.Transparent,
                    cornerRadius = 7.dp,
                    outlineWidth = 1.9.dp,
                    shadowX = 0.dp,
                    shadowY = 0.dp,
                    jitter = 0.5.dp,
                    seed = seed + 3,
                    doubleStroke = false,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Text(text = "✓", style = type.labelLarge, color = colors.onAccent)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = type.titleMedium, color = colors.ink)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(text = subtitle, style = type.bodySmall, color = colors.inkMuted)
            }
        }
    }
}

/**
 * Hand-drawn switch row (title + subtitle + wobbly track/knob). Uses `Role.Switch` semantics so
 * accessibility services and tests can read the on/off state via `ToggleableState`.
 */
@Composable
fun SketchToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AttBotTheme.colors.teal,
    enabled: Boolean = true,
    seed: Int = 13,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = title }
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.titleMedium,
                color = if (enabled) colors.ink else colors.inkMuted,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(text = subtitle, style = type.bodySmall, color = colors.inkMuted)
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .sketchyBackground(
                    fill = if (checked) accent else colors.paperSunken,
                    outline = colors.ink,
                    shadow = colors.shadow.copy(alpha = if (enabled) 0.6f else 0.2f),
                    cornerRadius = 15.dp,
                    outlineWidth = 1.8.dp,
                    shadowX = 1.8.dp,
                    shadowY = 2.2.dp,
                    jitter = 0.5.dp,
                    seed = seed,
                    doubleStroke = false,
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .sketchyBackground(
                        fill = colors.paperRaised,
                        outline = colors.ink,
                        shadow = Color.Transparent,
                        cornerRadius = 10.dp,
                        outlineWidth = 1.6.dp,
                        shadowX = 0.dp,
                        shadowY = 0.dp,
                        jitter = 0.4.dp,
                        seed = seed + 3,
                        doubleStroke = false,
                    ),
            )
        }
    }
}
