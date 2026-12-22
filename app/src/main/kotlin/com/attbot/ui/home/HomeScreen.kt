package com.attbot.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.attbot.core.designsystem.component.AttendanceGauge
import com.attbot.core.designsystem.component.RobotBuddy
import com.attbot.core.designsystem.component.SketchButton
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchDivider
import com.attbot.core.designsystem.component.SketchIconButton
import com.attbot.core.designsystem.component.SketchSelectChip
import com.attbot.core.designsystem.component.SketchSurface
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.core.designsystem.theme.Motion
import com.attbot.data.sample.SampleAttendance
import java.time.Instant
import java.time.LocalDate

/**
 * Stateful Home entry point: observes the ViewModel's [StateFlow]s in a lifecycle-aware way and
 * hands immutable values + action lambdas to the stateless [HomeScreen] and [EditTodayDialog].
 */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier,
    onOpenCalendar: () -> Unit = {},
    /** Incremented when the Home tab is tapped while already on Home: scroll back to the top. */
    scrollTopRequest: Int = 0,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editState by viewModel.editState.collectAsStateWithLifecycle()
    // Re-read "today" whenever the screen resumes so the date rolls over at midnight.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val current = state
    if (current != null) {
        HomeScreen(
            state = current,
            modifier = modifier,
            scrollTopRequest = scrollTopRequest,
            onOpenCalendar = onOpenCalendar,
            onMarkPresent = viewModel::markTodayPresent,
            onMarkAbsent = viewModel::markTodayAbsent,
            onMarkAlreadyIncluded = viewModel::markTodayAlreadyIncluded,
            onClearToday = viewModel::clearTodayAlreadyIncluded,
            onEditToday = viewModel::openEditToday,
            onUndo = viewModel::undoLastChange,
        )
    } else {
        Box(modifier = modifier.fillMaxSize())
    }
    editState?.let { edit ->
        EditTodayDialog(
            state = edit,
            onTogglePeriod = viewModel::toggleEditPeriod,
            onSelectAll = viewModel::selectAllEditPeriods,
            onClear = viewModel::clearEditPeriods,
            onSave = viewModel::saveEdit,
            onDismiss = viewModel::dismissEdit,
        )
    }
}

/**
 * Stateless Home screen (paper + pencil notebook style).
 *
 * Priority order on the page: calendar button -> big circular gauge with current % ->
 * attended/total + target-needed lines -> full-body robot vignette along the card's bottom edge
 * -> single Today card (ask "How was today?" with Present/Absent when unmarked, status when
 * marked, Edit in the top-right corner) -> what-if tiles -> this-semester stats list. Only the
 * hero gauge card and the Today card (which also holds the inline Undo row) are raised paper
 * cards; what-if and stats sit directly on the notebook paper with light dividers and no
 * decorative icon badges. Every string arrives pre-computed in [HomeUiState]; this composable
 * only lays out and styles.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    modifier: Modifier = Modifier,
    scrollTopRequest: Int = 0,
    onOpenCalendar: () -> Unit = {},
    onMarkPresent: () -> Unit = {},
    onMarkAbsent: () -> Unit = {},
    onMarkAlreadyIncluded: () -> Unit = {},
    onClearToday: () -> Unit = {},
    onEditToday: () -> Unit = {},
    onUndo: () -> Unit = {},
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollTopRequest) {
        if (scrollTopRequest > 0) scrollState.animateScrollTo(0)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp)
            .padding(bottom = 20.dp),
    ) {
        HomeHeader(state = state, onOpenCalendar = onOpenCalendar)

        // ---- Hero gauge card -----------------------------------------------------------
        SketchCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            fill = colors.paperRaised,
            seed = 3,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = state.semesterName, style = type.titleLarge, color = colors.ink)
                    Text(
                        text = state.modeLabel,
                        style = type.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
                StickerChip(
                    text = "Target ${state.targetText}",
                    containerColor = colors.yellowSoft,
                    contentColor = colors.ink,
                    icon = AttBotIcons.Target,
                    seed = 9,
                    shadow = false,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                AttendanceGauge(
                    percent = state.percent,
                    targetPercent = state.targetPercent,
                    level = state.level,
                    statusLabel = state.statusLabel,
                    hasData = state.hasData,
                )
            }
            Text(
                text = state.attendedLine,
                style = type.titleMedium,
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            Text(
                text = state.neededLine,
                style = type.bodyMedium,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, start = 6.dp, end = 6.dp),
            )
            // Full-body robot vignette sitting along the bottom of the hero card.
            RobotBuddy(
                mood = state.robotMood,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        // ---- Today card: status or question, mark/edit/undo all in one window ----------
        TodayCard(
            today = state.today,
            undo = state.undo,
            onMarkPresent = onMarkPresent,
            onMarkAbsent = onMarkAbsent,
            onMarkAlreadyIncluded = onMarkAlreadyIncluded,
            onClearToday = onClearToday,
            onEditToday = onEditToday,
            onUndo = onUndo,
            modifier = Modifier.padding(top = 14.dp),
        )

        // ---- What-if: sits directly on the paper, no raised card -----------------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
        ) {
            Text(
                text = state.whatIf.title,
                style = type.titleMedium,
                color = colors.ink,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WhatIfTile(
                    label = state.whatIf.attendLabel,
                    percentText = state.whatIf.attendPercentText,
                    deltaText = state.whatIf.attendDeltaText,
                    deltaTone = state.whatIf.attendDeltaTone,
                    seed = 31,
                    modifier = Modifier.weight(1f),
                )
                WhatIfTile(
                    label = state.whatIf.missLabel,
                    percentText = state.whatIf.missPercentText,
                    deltaText = state.whatIf.missDeltaText,
                    deltaTone = state.whatIf.missDeltaTone,
                    seed = 32,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ---- This semester: three flat stat rows separated by sketchy rules ------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp),
        ) {
            Text(text = "This semester", style = type.titleMedium, color = colors.ink)
            StatRow(stat = state.canMiss, modifier = Modifier.padding(top = 10.dp))
            SketchDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = colors.ink.copy(alpha = 0.25f),
                seed = 51,
            )
            StatRow(stat = state.needed)
            SketchDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = colors.ink.copy(alpha = 0.25f),
                seed = 52,
            )
            StatRow(stat = state.remaining)
        }

        // ---- Sample preview notice (previews only) --------------------------------------
        if (state.isSamplePreview) {
            SketchCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                fill = colors.yellowSoft,
                cornerRadius = 20.dp,
                seed = 27,
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(text = state.previewNoticeTitle, style = type.titleMedium, color = colors.ink)
                Text(
                    text = state.previewNoticeBody,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * Merged "Today" card. One window handles the whole day:
 * - unmarked conducted class day: asks "How was today?" with Present / Absent buttons;
 * - marked day: shows the saved status, keeps only the Edit action in the top-right corner and
 *   tucks a quiet Undo row inside the same card;
 * - non-class day: explains why, with no actions.
 */
@Composable
private fun TodayCard(
    today: TodayUi,
    undo: UndoUi?,
    onMarkPresent: () -> Unit,
    onMarkAbsent: () -> Unit,
    onMarkAlreadyIncluded: () -> Unit,
    onClearToday: () -> Unit,
    onEditToday: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.tealSoft,
        cornerRadius = 20.dp,
        seed = 6,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Today", style = type.labelSmall, color = colors.inkMuted)
                Text(
                    text = today.headline,
                    style = type.titleMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(top = 1.dp),
                )
                Text(
                    text = today.detail,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            if (today.enabled && today.isAlreadyIncluded) {
                Spacer(Modifier.width(8.dp))
                SketchButton(
                    text = "Clear",
                    onClick = onClearToday,
                    icon = AttBotIcons.Close,
                    containerColor = colors.yellow,
                    cornerRadius = 14.dp,
                    horizontalPadding = 12.dp,
                    contentDescription = "Clear today already included mark",
                    seed = 44,
                )
            } else if (today.enabled) {
                Spacer(Modifier.width(8.dp))
                SketchButton(
                    text = "Edit",
                    onClick = onEditToday,
                    icon = AttBotIcons.Pencil,
                    containerColor = colors.yellow,
                    cornerRadius = 14.dp,
                    horizontalPadding = 12.dp,
                    seed = 43,
                )
            }
        }
        if (today.enabled && !today.marked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SketchButton(
                    text = "Present",
                    onClick = onMarkPresent,
                    icon = AttBotIcons.Check,
                    containerColor = colors.green,
                    contentDescription = "Mark today present",
                    seed = 41,
                    modifier = Modifier.weight(1f),
                )
                SketchButton(
                    text = "Absent",
                    onClick = onMarkAbsent,
                    icon = AttBotIcons.Close,
                    containerColor = colors.coral,
                    contentDescription = "Mark today absent",
                    seed = 42,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (today.canMarkAlreadyIncluded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            ) {
                SketchButton(
                    text = "Already included",
                    onClick = onMarkAlreadyIncluded,
                    containerColor = colors.paperRaised,
                    contentColor = colors.ink,
                    contentDescription = "Mark today as already included",
                    seed = 44,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "If your setup totals already include today, mark it here so it " +
                        "isn't counted twice.",
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
        AnimatedContent(
            targetState = undo,
            transitionSpec = {
                (fadeIn(tween(Motion.quickMillis)) + expandVertically(tween(Motion.quickMillis)))
                    .togetherWith(
                        fadeOut(tween(Motion.standardMillis)) +
                            shrinkVertically(tween(Motion.standardMillis)),
                    )
            },
            label = "undoRow",
        ) { currentUndo ->
            if (currentUndo != null) {
                // Undo lives inside the Today card so marking never spawns a second window.
                // It stays for a few seconds and then fades away; tapping it restores instantly.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AttBotIcons.Check,
                        contentDescription = null,
                        tint = colors.statusGreenText,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = currentUndo.message,
                        style = type.labelLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    SketchButton(
                        text = "Undo",
                        onClick = onUndo,
                        containerColor = colors.paperRaised,
                        contentColor = colors.ink,
                        cornerRadius = 14.dp,
                        horizontalPadding = 14.dp,
                        seed = 45,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    state: HomeUiState,
    onOpenCalendar: () -> Unit,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "AttBot", style = type.headlineLarge, color = colors.ink)
            Text(
                text = state.todayLabel,
                style = type.bodyMedium,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        if (state.isSamplePreview) {
            StickerChip(
                text = "Sample preview",
                containerColor = colors.yellowSoft,
                contentColor = colors.ink,
                icon = AttBotIcons.Pencil,
                seed = 5,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        SketchIconButton(
            icon = AttBotIcons.Calendar,
            contentDescription = "Open calendar",
            onClick = onOpenCalendar,
            containerColor = colors.paperRaised,
            seed = 4,
        )
    }
}

/** Flat stat line: label + caption on the left, value on the right. No card, no icon badge. */
@Composable
private fun StatRow(
    stat: StatUi,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stat.label, style = type.labelMedium, color = colors.inkMuted)
            Text(
                text = stat.caption,
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stat.value,
            style = type.statValue,
            color = colors.ink,
            textAlign = TextAlign.End,
        )
    }
}

/** Flat what-if tile on the notebook paper: no fill accent, no shadow, no icon. */
@Composable
private fun WhatIfTile(
    label: String,
    percentText: String,
    deltaText: String,
    deltaTone: DeltaTone,
    seed: Int,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val deltaColor = when (deltaTone) {
        DeltaTone.GAIN -> colors.statusGreenText
        DeltaTone.LOSS -> colors.statusRedText
        DeltaTone.NEUTRAL -> colors.inkMuted
    }
    SketchSurface(
        modifier = modifier,
        fill = colors.paperRaised,
        outline = colors.ink.copy(alpha = 0.55f),
        shadow = colors.shadow.copy(alpha = 0f),
        cornerRadius = 14.dp,
        outlineWidth = 1.6.dp,
        shadowX = 0.dp,
        shadowY = 0.dp,
        jitter = 0.7.dp,
        seed = seed,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column {
            Text(text = label, style = type.labelMedium, color = colors.inkMuted)
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(text = percentText, style = type.titleLarge, color = colors.ink)
                Spacer(Modifier.width(5.dp))
                Text(
                    text = deltaText,
                    style = type.labelLarge,
                    color = deltaColor,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

/**
 * Paper-styled partial-marking / edit-today overlay. All periods start selected when the day was
 * unmarked; tapping a period chip toggles it. Saving all -> PRESENT, none -> ABSENT, some ->
 * partial PRESENT.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTodayDialog(
    state: EditTodayUiState,
    onTogglePeriod: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Edit today",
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
                seed = 71,
                contentPadding = PaddingValues(18.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(text = title, style = type.titleLarge, color = colors.ink)
                    Text(
                        text = state.dateLabel,
                        style = type.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
                Text(
                    text = state.hintText,
                    style = type.bodyMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..state.totalPeriods).forEach { period ->
                        SketchSelectChip(
                            text = state.chipLabel(period),
                            selected = state.isSelected(period),
                            onClick = { onTogglePeriod(period) },
                            accent = colors.teal,
                            selectedContentColor = colors.onAccent,
                            seed = 80 + period,
                        )
                    }
                }
                Text(
                    text = state.summaryText,
                    style = type.titleMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SketchButton(
                        text = "All present",
                        onClick = onSelectAll,
                        icon = AttBotIcons.Check,
                        containerColor = colors.blueSoft,
                        contentColor = colors.ink,
                        enabled = state.selectedCount < state.totalPeriods,
                        seed = 91,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Clear",
                        onClick = onClear,
                        icon = AttBotIcons.Close,
                        containerColor = colors.coralSoft,
                        contentColor = colors.ink,
                        enabled = state.selectedCount > 0,
                        seed = 92,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SketchButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        icon = AttBotIcons.Close,
                        containerColor = colors.paperRaised,
                        contentColor = colors.ink,
                        seed = 93,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Save attendance",
                        onClick = onSave,
                        icon = AttBotIcons.Check,
                        containerColor = colors.yellow,
                        seed = 94,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Previews (static sample date so design reviews and screenshots are deterministic)
// ---------------------------------------------------------------------------------------------

private fun previewState(): HomeUiState {
    val today = LocalDate.of(2026, 1, 12) // a Monday
    val now = Instant.parse("2026-01-12T08:00:00Z")
    val snapshot = SampleAttendance.snapshot(today, now)
    return HomeStateFactory.build(
        semester = snapshot.semester,
        timetable = snapshot.timetable,
        records = snapshot.records,
        enabledHolidayDates = snapshot.enabledHolidayDates,
        today = today,
        now = now,
        isSamplePreview = true,
    )
}

@Composable
private fun HomePreviewFrame(darkTheme: Boolean) {
    AttBotTheme(darkTheme = darkTheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .notebookPaper(AttBotTheme.colors),
        ) {
            HomeScreen(state = previewState(), modifier = Modifier.fillMaxSize())
        }
    }
}

@Preview(name = "Home – light", showBackground = true, widthDp = 390, heightDp = 1400)
@Composable
private fun HomeLightPreview() {
    HomePreviewFrame(darkTheme = false)
}

@Preview(name = "Home – dark", showBackground = true, widthDp = 390, heightDp = 1400)
@Composable
private fun HomeDarkPreview() {
    HomePreviewFrame(darkTheme = true)
}
