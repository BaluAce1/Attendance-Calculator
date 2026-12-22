package com.attbot.ui.holidays

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.attbot.core.designsystem.component.SketchButton
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchIconButton
import com.attbot.core.designsystem.component.SketchTextField
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.ui.components.StateSelector

/**
 * Stateful Holidays entry point: observes the ViewModel's list state + add dialog and forwards
 * actions to the stateless [HolidaysScreen] and [AddHolidayDialog].
 */
@Composable
fun HolidaysRoute(
    viewModel: HolidaysViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val addDialog by viewModel.addDialog.collectAsStateWithLifecycle()
    val current = state
    if (current != null) {
        HolidaysScreen(
            state = current,
            modifier = modifier,
            onBack = onBack,
            onSelectState = viewModel::selectState,
            onToggleHoliday = viewModel::toggleHoliday,
            onDeleteHoliday = viewModel::deleteHoliday,
            onOpenAddHoliday = viewModel::openAddHoliday,
        )
    } else {
        Box(modifier = modifier.fillMaxSize())
    }
    addDialog?.let { dialog ->
        AddHolidayDialog(
            state = dialog,
            onNameChange = viewModel::updateAddName,
            onDateChange = viewModel::updateAddDate,
            onSave = viewModel::saveAddHoliday,
            onDismiss = viewModel::dismissAddHoliday,
        )
    }
}

/**
 * Stateless holiday management screen: back to calendar, state filter, summary + add button,
 * year-grouped holiday rows with on/off toggles (and delete for custom rows).
 */
@Composable
fun HolidaysScreen(
    state: HolidaysUiState,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onSelectState: (String?) -> Unit = {},
    onToggleHoliday: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteHoliday: (String) -> Unit = {},
    onOpenAddHoliday: () -> Unit = {},
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SketchIconButton(
                icon = AttBotIcons.ArrowBack,
                contentDescription = "Back to calendar",
                onClick = onBack,
                seed = 231,
            )
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Holidays", style = type.headlineLarge, color = colors.ink)
                Text(
                    text = "National holidays always apply. State holidays follow your pick; " +
                        "custom holidays belong to that state (or All India).",
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }

        StateSelector(
            selectedCode = state.selectedStateCode,
            selectedName = state.selectedStateName,
            onSelected = onSelectState,
            modifier = Modifier.padding(top = 14.dp),
            seed = 232,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.summaryLine,
                style = type.titleMedium,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
            SketchButton(
                text = "Add custom holiday",
                onClick = onOpenAddHoliday,
                icon = AttBotIcons.Sparkle,
                containerColor = colors.yellow,
                cornerRadius = 14.dp,
                horizontalPadding = 12.dp,
                seed = 233,
            )
        }

        if (state.emptyMessage != null) {
            SketchCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                fill = colors.paperRaised,
                cornerRadius = 20.dp,
                seed = 234,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(text = state.emptyMessage, style = type.titleMedium, color = colors.ink)
                Text(
                    text = "Add your own with the button above, or pick another state.",
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        state.groups.forEach { group ->
            Text(
                text = group.label,
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.padding(top = 18.dp, start = 2.dp),
            )
            group.rows.forEachIndexed { index, row ->
                HolidayRowCard(
                    row = row,
                    seed = 240 + (row.id.hashCode() and 0x1FFF) + index,
                    onToggle = { enabled -> onToggleHoliday(row.id, enabled) },
                    onDelete = { onDeleteHoliday(row.id) },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun HolidayRowCard(
    row: HolidayRowUi,
    seed: Int,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(row.rowTestTag),
        fill = if (row.enabled) colors.paperRaised else colors.paperSunken,
        cornerRadius = 18.dp,
        seed = seed,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = type.titleMedium,
                    color = if (row.enabled) colors.ink else colors.inkMuted,
                )
                Text(
                    text = row.dateLabel,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
                Text(
                    text = row.scopeLabel,
                    style = type.labelSmall,
                    color = colors.inkMuted,
                )
            }
            Spacer(Modifier.size(8.dp))
            ToggleBox(
                enabled = row.enabled,
                description = row.toggleDescription,
                testTag = row.toggleTestTag,
                seed = seed + 1,
                onToggle = onToggle,
            )
            if (row.canDelete) {
                Spacer(Modifier.size(8.dp))
                SketchIconButton(
                    icon = AttBotIcons.Close,
                    contentDescription = row.deleteDescription,
                    onClick = onDelete,
                    containerColor = colors.coralSoft,
                    seed = seed + 2,
                    modifier = Modifier.testTag(row.deleteTestTag),
                )
            }
        }
    }
}

@Composable
private fun ToggleBox(
    enabled: Boolean,
    description: String,
    testTag: String,
    seed: Int,
    onToggle: (Boolean) -> Unit,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(42.dp)
            .testTag(testTag)
            .semantics { contentDescription = description }
            .sketchyBackground(
                fill = if (enabled) colors.green else colors.paperSunken,
                outline = if (enabled) colors.ink else colors.inkMuted,
                shadow = colors.shadow.copy(alpha = if (enabled) 0.8f else 0.25f),
                cornerRadius = 12.dp,
                outlineWidth = 1.8.dp,
                shadowX = 1.8.dp,
                shadowY = 2.2.dp,
                jitter = 0.6.dp,
                seed = seed,
                doubleStroke = false,
            )
            .toggleable(
                value = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (enabled) {
            Text(text = "✓", style = type.titleMedium, color = colors.onAccent)
        }
    }
}

/** Paper-styled dialog for adding a custom holiday for the selected state (or All India). */
@Composable
fun AddHolidayDialog(
    state: AddHolidayUiState,
    onNameChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            SketchCard(
                modifier = Modifier.fillMaxWidth(),
                fill = colors.paperRaised,
                cornerRadius = 24.dp,
                seed = 251,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(text = "Add custom holiday", style = type.titleLarge, color = colors.ink)
                Text(
                    text = state.scopeLine,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
                SketchTextField(
                    label = state.nameLabel,
                    value = state.nameText,
                    onValueChange = onNameChange,
                    placeholder = state.namePlaceholder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    seed = 252,
                )
                SketchTextField(
                    label = state.dateLabel,
                    value = state.dateText,
                    onValueChange = onDateChange,
                    placeholder = state.datePlaceholder,
                    helper = state.dateHelper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    seed = 253,
                )
                if (state.errors.isNotEmpty()) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        state.errors.forEach { error ->
                            Text(
                                text = "• $error",
                                style = type.bodySmall,
                                color = colors.statusRedText,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SketchButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        icon = AttBotIcons.Close,
                        containerColor = colors.paperRaised,
                        contentColor = colors.ink,
                        seed = 254,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Save holiday",
                        onClick = onSave,
                        icon = AttBotIcons.Check,
                        containerColor = colors.yellow,
                        seed = 255,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
