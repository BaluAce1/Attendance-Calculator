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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.input.KeyboardType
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
import com.attbot.core.designsystem.component.SketchIconButton
import com.attbot.core.designsystem.component.SketchSelectChip
import com.attbot.core.designsystem.component.SketchStepper
import com.attbot.core.designsystem.component.SketchTextField
import com.attbot.core.designsystem.component.SketchToggleRow
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.domain.model.ThemeMode
import com.attbot.reminders.ReminderKind
import java.time.DayOfWeek

/**
 * Stateful Settings entry point. Collects immutable UI state and dialogs, refreshes
 * permission/scheduling on resume, and owns the runtime notification permission + SAF
 * document-picker launchers.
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

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.prepareRestore(uri)
    }

    val current = state
    if (current != null) {
        SettingsScreen(
            state = current,
            modifier = modifier,
            onSelectTheme = viewModel::setThemeMode,
            onEditSemester = viewModel::openSemesterEditor,
            onNewSemester = viewModel::openNewSemesterEditor,
            onSwitchSemester = viewModel::activateSemester,
            onRequestDeleteSemester = viewModel::requestDeleteSemester,
            onExportBackup = {
                runCatching { exportLauncher.launch(current.backupFileName) }
            },
            onRestoreBackup = {
                runCatching { restoreLauncher.launch(arrayOf("*/*")) }
            },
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

        current.semesterEditor?.let { editor ->
            SemesterEditorDialog(
                editor = editor,
                onEvent = viewModel::onSemesterEditorEvent,
            )
        }

        current.restorePreview?.let { preview ->
            RestoreConfirmDialog(
                preview = preview,
                onConfirm = viewModel::confirmRestore,
                onDismiss = viewModel::dismissRestore,
            )
        }

        current.pendingDeleteSemester?.let { deleteConfirm ->
            DeleteSemesterConfirmDialog(
                confirm = deleteConfirm,
                onConfirm = viewModel::confirmDeleteSemester,
                onDismiss = viewModel::dismissDeleteSemester,
            )
        }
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
 * Stateless Settings screen (paper + pencil notebook style). Every label, time, chip state and
 * message arrives pre-computed in [SettingsUiState]; callbacks only forward user intents.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
    onSelectTheme: (ThemeMode) -> Unit = {},
    onEditSemester: () -> Unit = {},
    onNewSemester: () -> Unit = {},
    onSwitchSemester: (Long) -> Unit = {},
    onRequestDeleteSemester: (Long) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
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

        AppearanceCard(
            state = state,
            onSelectTheme = onSelectTheme,
            modifier = Modifier.padding(top = 16.dp),
        )

        SemestersCard(
            state = state,
            onEditSemester = onEditSemester,
            onNewSemester = onNewSemester,
            onSwitchSemester = onSwitchSemester,
            onRequestDeleteSemester = onRequestDeleteSemester,
            modifier = Modifier.padding(top = 18.dp),
        )

        BackupCard(
            state = state,
            onExportBackup = onExportBackup,
            onRestoreBackup = onRestoreBackup,
            modifier = Modifier.padding(top = 18.dp),
        )

        RemindersCard(
            state = state,
            onEnableReminders = onEnableReminders,
            onReminderEnabledChange = onReminderEnabledChange,
            onEditReminderTime = onEditReminderTime,
            onOpenNotificationSettings = onOpenNotificationSettings,
            modifier = Modifier.padding(top = 18.dp),
        )

        WidgetCard(
            state = state,
            onAddWidget = onAddWidget,
            modifier = Modifier.padding(top = 18.dp),
        )
    }
}

@Composable
private fun AppearanceCard(
    state: SettingsUiState,
    onSelectTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.paperRaised,
        cornerRadius = 24.dp,
        seed = 51,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionIcon(
                icon = AttBotIcons.Sparkle,
                fill = colors.purple,
                seed = 52,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Appearance",
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "Choose warm cream paper, charcoal dark paper, or follow your phone.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.themeOptions.forEachIndexed { index, option ->
                SketchSelectChip(
                    text = option.label,
                    selected = option.selected,
                    onClick = { onSelectTheme(option.mode) },
                    accent = colors.purple,
                    modifier = Modifier.weight(1f),
                    seed = 53 + index,
                )
            }
        }
    }
}

@Composable
private fun SemestersCard(
    state: SettingsUiState,
    onEditSemester: () -> Unit,
    onNewSemester: () -> Unit,
    onSwitchSemester: (Long) -> Unit,
    onRequestDeleteSemester: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.paperRaised,
        cornerRadius = 24.dp,
        seed = 61,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionIcon(
                icon = AttBotIcons.Calendar,
                fill = colors.blue,
                seed = 62,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Semesters",
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = state.semesterTitle,
            style = type.titleMedium,
            color = colors.ink,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (state.semesterRangeText.isNotEmpty()) {
            Text(
                text = state.semesterRangeText,
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        Text(
            text = state.openingTotalsText,
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SketchButton(
                text = "Edit semester",
                onClick = onEditSemester,
                icon = AttBotIcons.Pencil,
                containerColor = colors.blue,
                seed = 63,
                modifier = Modifier.weight(1f),
            )
            SketchButton(
                text = "New semester",
                onClick = onNewSemester,
                containerColor = colors.paperRaised,
                contentColor = colors.ink,
                seed = 64,
                modifier = Modifier.weight(1f),
            )
        }

        if (state.semesters.isNotEmpty()) {
            SketchDivider(
                modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                seed = 65,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.semesters.forEachIndexed { index, row ->
                    SemesterListRow(
                        row = row,
                        onSwitch = { onSwitchSemester(row.id) },
                        onDelete = { onRequestDeleteSemester(row.id) },
                        seed = 66 + index,
                    )
                }
            }
        }

        state.semesterMessage?.let { message ->
            Text(
                text = message,
                style = type.bodySmall,
                color = if (state.semesterMessageIsError) colors.statusRedText else colors.statusGreenText,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun SemesterListRow(
    row: SemesterRowUi,
    onSwitch: () -> Unit,
    onDelete: () -> Unit,
    seed: Int,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sketchyBackground(
                fill = if (row.isActive) colors.blueSoft else colors.paperSunken,
                outline = colors.ink,
                shadow = colors.shadow.copy(alpha = 0.55f),
                cornerRadius = 14.dp,
                outlineWidth = 1.5.dp,
                shadowX = 1.6.dp,
                shadowY = 2.dp,
                jitter = 0.5.dp,
                seed = seed,
                doubleStroke = false,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = row.name, style = type.titleMedium, color = colors.ink)
            Text(text = row.dateRangeText, style = type.bodySmall, color = colors.inkMuted)
        }
        Spacer(Modifier.width(8.dp))
        if (row.isActive) {
            StickerChip(
                text = row.statusChip,
                containerColor = colors.greenSoft,
                contentColor = colors.statusGreenText,
                seed = seed + 20,
                shadow = false,
            )
        } else {
            SketchButton(
                text = "Switch",
                onClick = onSwitch,
                containerColor = colors.yellow,
                horizontalPadding = 12.dp,
                seed = seed + 20,
            )
        }
        if (row.canDelete) {
            Spacer(Modifier.width(6.dp))
            SketchIconButton(
                icon = AttBotIcons.Close,
                contentDescription = row.deleteContentDescription,
                onClick = onDelete,
                containerColor = colors.coralSoft,
                contentColor = colors.statusRedText,
                seed = seed + 40,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

@Composable
private fun BackupCard(
    state: SettingsUiState,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.paperRaised,
        cornerRadius = 24.dp,
        seed = 101,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionIcon(
                icon = AttBotIcons.Shield,
                fill = colors.green,
                seed = 102,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Backup & restore",
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "Save a local JSON snapshot of every semester, mark, holiday toggle, and setting. " +
                "Restoring replaces all current data.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SketchButton(
                text = if (state.backupBusy) "Working..." else "Export backup",
                onClick = onExportBackup,
                enabled = !state.backupBusy,
                containerColor = colors.green,
                seed = 103,
                modifier = Modifier.weight(1f),
            )
            SketchButton(
                text = "Restore backup",
                onClick = onRestoreBackup,
                enabled = !state.backupBusy,
                containerColor = colors.paperRaised,
                contentColor = colors.ink,
                seed = 104,
                modifier = Modifier.weight(1f),
            )
        }
        state.backupMessage?.let { message ->
            Text(
                text = message,
                style = type.bodySmall,
                color = if (state.backupMessageIsError) colors.statusRedText else colors.statusGreenText,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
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
            text = "A hand-drawn paper gauge with Present (robot) and Absent (bench) buttons to " +
                "mark today without opening the app. After marking, tap the pencil to edit.",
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

/** Dialog for creating a semester or editing the active semester's metadata and opening totals. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SemesterEditorDialog(
    editor: SemesterEditorUi,
    onEvent: (SemesterEditorEvent) -> Unit,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Dialog(
        onDismissRequest = { onEvent(SemesterEditorEvent.Dismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            SketchCard(
                modifier = Modifier.fillMaxWidth(),
                fill = colors.paperRaised,
                cornerRadius = 24.dp,
                seed = 311,
                contentPadding = PaddingValues(18.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(text = editor.title, style = type.titleLarge, color = colors.ink)
                    editor.trackingModeSummary?.let { modeText ->
                        Text(
                            text = modeText,
                            style = type.bodySmall,
                            color = colors.inkMuted,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }

                    SketchTextField(
                        label = "Semester name",
                        value = editor.name,
                        onValueChange = { onEvent(SemesterEditorEvent.NameChanged(it)) },
                        placeholder = "Semester 1",
                        seed = 312,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SketchTextField(
                            label = "Start date",
                            value = editor.startDate,
                            onValueChange = { onEvent(SemesterEditorEvent.StartChanged(it)) },
                            placeholder = "YYYY-MM-DD",
                            seed = 313,
                            modifier = Modifier.weight(1f),
                        )
                        SketchTextField(
                            label = "End date",
                            value = editor.endDate,
                            onValueChange = { onEvent(SemesterEditorEvent.EndChanged(it)) },
                            placeholder = "YYYY-MM-DD",
                            seed = 314,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SketchTextField(
                        label = "Target (%)",
                        value = editor.target,
                        onValueChange = { onEvent(SemesterEditorEvent.TargetChanged(it)) },
                        placeholder = "75",
                        keyboardType = KeyboardType.Decimal,
                        seed = 315,
                        modifier = Modifier.padding(top = 10.dp),
                    )

                    Text(
                        text = "Opening base (${editor.unitLabel})",
                        style = type.labelMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = "Only base totals are editable; final totals are computed with your Calendar marks.",
                        style = type.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SketchTextField(
                            label = "Attended",
                            value = editor.attended,
                            onValueChange = { onEvent(SemesterEditorEvent.AttendedChanged(it)) },
                            keyboardType = KeyboardType.Number,
                            seed = 316,
                            modifier = Modifier.weight(1f),
                        )
                        SketchTextField(
                            label = "Conducted",
                            value = editor.conducted,
                            onValueChange = { onEvent(SemesterEditorEvent.ConductedChanged(it)) },
                            keyboardType = KeyboardType.Number,
                            seed = 317,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    editor.breakdownText?.let { breakdown ->
                        Text(
                            text = breakdown,
                            style = type.bodySmall,
                            color = colors.ink,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    Text(
                        text = "Working days",
                        style = type.labelMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DayOfWeek.entries.forEachIndexed { index, day ->
                            SketchSelectChip(
                                text = SettingsStateFactory.dayShortLabel(day),
                                selected = day in editor.workingDays,
                                onClick = { onEvent(SemesterEditorEvent.WorkingDayToggled(day)) },
                                accent = colors.blue,
                                seed = 320 + index,
                            )
                        }
                    }

                    if (editor.warnings.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            editor.warnings.forEach { warning ->
                                Text(
                                    text = warning,
                                    style = type.bodySmall,
                                    color = colors.statusAmberText,
                                )
                            }
                        }
                    }

                    if (editor.errors.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            editor.errors.forEach { error ->
                                Text(
                                    text = error,
                                    style = type.bodySmall,
                                    color = colors.statusRedText,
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
                            onClick = { onEvent(SemesterEditorEvent.Dismiss) },
                            enabled = !editor.isSaving,
                            icon = AttBotIcons.Close,
                            containerColor = colors.paperRaised,
                            contentColor = colors.ink,
                            seed = 330,
                            modifier = Modifier.weight(1f),
                        )
                        SketchButton(
                            text = if (editor.isSaving) "Saving..." else "Save",
                            onClick = { onEvent(SemesterEditorEvent.Save) },
                            enabled = !editor.isSaving,
                            icon = AttBotIcons.Check,
                            containerColor = colors.blue,
                            seed = 331,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** Confirmation dialog shown after decoding a backup file and before replacing local data. */
@Composable
internal fun RestoreConfirmDialog(
    preview: RestorePreviewUi,
    onConfirm: () -> Unit,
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
                seed = 341,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(text = "Restore backup?", style = type.titleLarge, color = colors.ink)
                Text(
                    text = preview.fileName,
                    style = type.titleMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = preview.exportedAtText,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = preview.summaryText,
                    style = type.bodyMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    text = preview.warning,
                    style = type.bodySmall,
                    color = colors.statusRedText,
                    modifier = Modifier.padding(top = 8.dp),
                )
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
                        seed = 342,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Restore",
                        onClick = onConfirm,
                        icon = AttBotIcons.Check,
                        containerColor = colors.coral,
                        seed = 343,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Confirmation dialog before deleting a semester and its records. */
@Composable
internal fun DeleteSemesterConfirmDialog(
    confirm: DeleteSemesterConfirmUi,
    onConfirm: () -> Unit,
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
                seed = 351,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(text = "Delete semester?", style = type.titleLarge, color = colors.ink)
                Text(
                    text = confirm.warning,
                    style = type.bodyMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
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
                        seed = 352,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Delete",
                        onClick = onConfirm,
                        icon = AttBotIcons.Close,
                        containerColor = colors.coral,
                        seed = 353,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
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
