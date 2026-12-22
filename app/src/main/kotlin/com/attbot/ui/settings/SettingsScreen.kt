package com.attbot.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.attbot.core.designsystem.component.SketchButton
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchDivider
import com.attbot.core.designsystem.component.SketchStepper
import com.attbot.core.designsystem.component.SketchToggleRow
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.reminders.ReminderKind

/**
 * Stateful Settings entry point. Collects the immutable UI state + time-editor dialog, refreshes
 * permission/scheduling on resume, and owns the Android 13+ runtime notification permission
 * request (the only platform piece of opting in).
 */
@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val timeDialog by viewModel.timeDialog.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onNotificationPermissionResult()
    }

    val current = state
    if (current != null) {
        SettingsScreen(
            state = current,
            modifier = modifier,
            onEnableReminders = {
                viewModel.enableReminders()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !current.notificationsAllowed) {
                    runCatching {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            },
            onReminderEnabledChange = viewModel::setReminderEnabled,
            onEditReminderTime = viewModel::openTimeEditor,
            onOpenNotificationSettings = viewModel::openNotificationSettings,
            onAddWidget = viewModel::requestWidgetPin,
        )
    } else {
        Box(modifier = modifier.fillMaxSize())
    }

    timeDialog?.let { dialog ->
        ReminderTimeDialog(
            dialog = dialog,
            onIncrementHour = viewModel::incrementHour,
            onDecrementHour = viewModel::decrementHour,
            onIncrementMinute = viewModel::incrementMinute,
            onDecrementMinute = viewModel::decrementMinute,
            onSave = viewModel::saveTime,
            onDismiss = viewModel::dismissTimeEditor,
        )
    }
}

/**
 * Stateless Settings screen (paper + pencil notebook style). Every label, time and banner flag
 * arrives pre-computed in [SettingsUiState]; callbacks only forward user intents.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
    onEnableReminders: () -> Unit = {},
    onReminderEnabledChange: (ReminderKind, Boolean) -> Unit = { _, _ -> },
    onEditReminderTime: (ReminderKind) -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onAddWidget: () -> Unit = {},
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        ) {
            Text(text = "Settings", style = type.headlineLarge, color = colors.ink)
            Text(
                text = state.subtitle,
                style = type.bodyMedium,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }

        RemindersCard(
            state = state,
            onEnableReminders = onEnableReminders,
            onReminderEnabledChange = onReminderEnabledChange,
            onEditReminderTime = onEditReminderTime,
            onOpenNotificationSettings = onOpenNotificationSettings,
            modifier = Modifier.padding(top = 16.dp),
        )

        WidgetCard(
            state = state,
            onAddWidget = onAddWidget,
            modifier = Modifier.padding(top = 18.dp),
        )

        Text(
            text = "More settings — semester editing, weekly timetable, theme override and " +
                "backup/restore — arrive in the next phase.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 16.dp, start = 2.dp, end = 2.dp),
        )
    }
}

@Composable
private fun RemindersCard(
    state: SettingsUiState,
    onEnableReminders: () -> Unit,
    onReminderEnabledChange: (ReminderKind, Boolean) -> Unit,
    onEditReminderTime: (ReminderKind) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val chipColors = when {
        !state.remindersOptedIn -> colors.paperSunken to colors.inkMuted
        state.reminderStatusChip == "Blocked" -> colors.coralSoft to colors.statusRedText
        state.reminderStatusChip == "Paused" -> colors.yellowSoft to colors.statusAmberText
        else -> colors.greenSoft to colors.statusGreenText
    }
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.paperRaised,
        cornerRadius = 24.dp,
        seed = 71,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionIcon(
                icon = AttBotIcons.Bell,
                fill = colors.yellow,
                seed = 72,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Daily reminders",
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            StickerChip(
                text = state.reminderStatusChip,
                containerColor = chipColors.first,
                contentColor = chipColors.second,
                seed = 73,
                shadow = false,
            )
        }

        if (!state.remindersOptedIn) {
            Text(
                text = "Gentle nudges, never guilt trips",
                style = type.titleMedium,
                color = colors.ink,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                text = "Reminders stay off until you turn them on. Morning pings only on conducted " +
                    "class days; evening pings only if today is a conducted class day that is " +
                    "still unmarked. They never mark you absent for you.",
                style = type.bodyMedium,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 5.dp),
            )
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                ReminderPreviewLine(
                    icon = AttBotIcons.Clock,
                    text = "Morning · ${state.morningTimeText} · only on class days",
                    seed = 75,
                )
                ReminderPreviewLine(
                    icon = AttBotIcons.Bell,
                    text = "Evening · ${state.eveningTimeText} · only if still unmarked",
                    seed = 76,
                )
            }
            SketchButton(
                text = "Turn on reminders",
                onClick = onEnableReminders,
                icon = AttBotIcons.Bell,
                containerColor = colors.yellow,
                seed = 77,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SketchToggleRow(
                    title = "Morning reminder",
                    subtitle = "Only on conducted class days",
                    checked = state.morningEnabled,
                    onCheckedChange = { onReminderEnabledChange(ReminderKind.MORNING, it) },
                    modifier = Modifier.weight(1f),
                    accent = colors.yellow,
                    seed = 81,
                )
                Spacer(Modifier.width(8.dp))
                TimeChip(
                    timeText = state.morningTimeText,
                    description = state.morningChipDescription,
                    onClick = { onEditReminderTime(ReminderKind.MORNING) },
                    seed = 82,
                )
            }

            SketchDivider(
                modifier = Modifier.padding(top = 4.dp),
                seed = 83,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SketchToggleRow(
                    title = "Evening reminder",
                    subtitle = "Only if today is still unmarked",
                    checked = state.eveningEnabled,
                    onCheckedChange = { onReminderEnabledChange(ReminderKind.EVENING, it) },
                    modifier = Modifier.weight(1f),
                    accent = colors.purple,
                    seed = 84,
                )
                Spacer(Modifier.width(8.dp))
                TimeChip(
                    timeText = state.eveningTimeText,
                    description = state.eveningChipDescription,
                    onClick = { onEditReminderTime(ReminderKind.EVENING) },
                    seed = 85,
                )
            }

            if (state.showPermissionBanner) {
                SketchDivider(
                    modifier = Modifier.padding(top = 8.dp),
                    seed = 86,
                )
                Text(
                    text = "Notifications are blocked",
                    style = type.titleMedium,
                    color = colors.statusRedText,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    text = "AttBot can't show reminders until notifications are allowed in system " +
                        "settings. Your choices above are saved.",
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                SketchButton(
                    text = "Open notification settings",
                    onClick = onOpenNotificationSettings,
                    icon = AttBotIcons.Settings,
                    containerColor = colors.coral,
                    seed = 87,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                )
            }

            Text(
                text = "Reminders never mark you absent. A notification from another day is ignored " +
                    "if you tap it late.",
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun WidgetCard(
    state: SettingsUiState,
    onAddWidget: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.paperRaised,
        cornerRadius = 24.dp,
        seed = 91,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionIcon(
                icon = AttBotIcons.Widget,
                fill = colors.teal,
                seed = 92,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Home-screen widget",
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "A small ring gauge, with ✓ / ✗ stickers to mark today without opening the " +
                "app. After marking, tap the pencil to edit.",
            style = type.bodyMedium,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (state.widgetPinSupported) {
            SketchButton(
                text = state.widgetButtonLabel,
                onClick = onAddWidget,
                icon = AttBotIcons.Widget,
                containerColor = colors.teal,
                seed = 93,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
        }
        Text(
            text = state.widgetHint,
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun SectionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    fill: androidx.compose.ui.graphics.Color,
    seed: Int,
) {
    val colors = AttBotTheme.colors
    Box(
        modifier = Modifier
            .size(38.dp)
            .sketchyBackground(
                fill = fill,
                outline = colors.ink,
                shadow = colors.shadow,
                cornerRadius = 12.dp,
                outlineWidth = 1.8.dp,
                shadowX = 2.dp,
                shadowY = 2.4.dp,
                jitter = 0.6.dp,
                seed = seed,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onAccent,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ReminderPreviewLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    seed: Int,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .sketchyBackground(
                    fill = colors.yellowSoft,
                    outline = colors.ink,
                    shadow = androidx.compose.ui.graphics.Color.Transparent,
                    cornerRadius = 10.dp,
                    outlineWidth = 1.5.dp,
                    shadowX = 0.dp,
                    shadowY = 0.dp,
                    jitter = 0.4.dp,
                    seed = seed,
                    doubleStroke = false,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.ink,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(text = text, style = type.bodyMedium, color = colors.ink)
    }
}

@Composable
private fun TimeChip(
    timeText: String,
    description: String,
    onClick: () -> Unit,
    seed: Int,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
            .sketchyBackground(
                fill = colors.yellowSoft,
                outline = colors.ink,
                shadow = colors.shadow.copy(alpha = 0.85f),
                cornerRadius = 14.dp,
                outlineWidth = 1.7.dp,
                shadowX = 2.dp,
                shadowY = 2.4.dp,
                jitter = 0.6.dp,
                seed = seed,
                doubleStroke = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = AttBotIcons.Clock,
            contentDescription = null,
            tint = colors.ink,
            modifier = Modifier.size(14.dp),
        )
        Text(text = timeText, style = type.labelMedium, color = colors.ink)
    }
}

/** Hand-drawn hour / 5-minute stepper dialog for changing one reminder's time. */
@Composable
internal fun ReminderTimeDialog(
    dialog: ReminderTimeDialogUi,
    onIncrementHour: () -> Unit,
    onDecrementHour: () -> Unit,
    onIncrementMinute: () -> Unit,
    onDecrementMinute: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            SketchCard(
                modifier = Modifier.fillMaxWidth(),
                fill = colors.paperRaised,
                cornerRadius = 24.dp,
                seed = 301,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(text = dialog.title, style = type.titleLarge, color = colors.ink)
                Text(
                    text = dialog.subtitle,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
                Text(
                    text = dialog.timeText,
                    style = type.headlineLarge,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
                Text(
                    text = "Hour",
                    style = type.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SketchStepper(
                        valueText = dialog.hour.toString().padStart(2, '0'),
                        onDecrement = onDecrementHour,
                        onIncrement = onIncrementHour,
                        decrementDescription = "Hour earlier",
                        incrementDescription = "Hour later",
                        seed = 302,
                    )
                }
                Text(
                    text = "Minute (5-minute steps)",
                    style = type.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SketchStepper(
                        valueText = dialog.minute.toString().padStart(2, '0'),
                        onDecrement = onDecrementMinute,
                        onIncrement = onIncrementMinute,
                        decrementDescription = "Minute earlier",
                        incrementDescription = "Minute later",
                        seed = 304,
                    )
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
                        seed = 306,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Save time",
                        onClick = onSave,
                        icon = AttBotIcons.Check,
                        containerColor = colors.yellow,
                        seed = 307,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
