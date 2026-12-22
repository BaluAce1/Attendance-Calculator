package com.attbot.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.component.SketchSurface
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.ui.onboarding.IndianStates

/**
 * Hand-drawn dropdown for picking the Indian state / UT used to filter holidays.
 * "All India (no state)" maps to `null`. Shared by onboarding and Holidays management.
 */
@Composable
fun StateSelector(
    selectedCode: String?,
    selectedName: String,
    onSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
    description: String = "Select state for holidays",
    seed: Int = 171,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier.fillMaxWidth()) {
        SketchSurface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = description }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.DropdownList,
                    onClick = { expanded = true },
                ),
            fill = colors.paperRaised,
            cornerRadius = 16.dp,
            outlineWidth = 1.8.dp,
            shadowX = 2.dp,
            shadowY = 2.5.dp,
            jitter = 0.7.dp,
            seed = seed,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "State for holidays", style = type.labelMedium, color = colors.inkMuted)
                    Text(
                        text = selectedName,
                        style = type.titleMedium,
                        color = colors.ink,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Icon(
                    imageVector = AttBotIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.height(320.dp),
            containerColor = colors.paperRaised,
        ) {
            DropdownMenuItem(
                text = { Text(IndianStates.allIndiaLabel, style = type.bodyLarge, color = colors.ink) },
                onClick = {
                    expanded = false
                    onSelected(null)
                },
            )
            IndianStates.list.forEach { state ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = state.name,
                            style = type.bodyLarge,
                            color = if (state.code == selectedCode) colors.teal else colors.ink,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(state.code)
                    },
                )
            }
        }
    }
}
