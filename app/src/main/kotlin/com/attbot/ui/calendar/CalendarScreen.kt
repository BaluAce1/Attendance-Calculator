package com.attbot.ui.calendar

import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.attbot.core.designsystem.component.SketchButton
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchDivider
import com.attbot.core.designsystem.component.SketchIconButton
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.ui.home.EditTodayDialog
import com.attbot.ui.onboarding.IndianStates

/**
 * Stateful Calendar entry point: observes the ViewModel's month/selection state and the
 * partial-marking editor, re-reads "today" on resume, and hands immutable values + actions to the
 * stateless [CalendarScreen].
 */
@Composable
fun CalendarRoute(
    viewModel: CalendarViewModel,
    modifier: Modifier = Modifier,
    onOpenHolidays: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editState by viewModel.editState.collectAsStateWithLifecycle()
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
        CalendarScreen(
            state = current,
            modifier = modifier,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onGoToToday = viewModel::goToToday,
            onSelectDate = viewModel::selectDate,
            onMarkPresent = viewModel::markSelectedPresent,
            onMarkAbsent = viewModel::markSelectedAbsent,
            onEditDay = viewModel::openEditor,
            onNoClassOverride = viewModel::applyNoClassOverride,
            onHolidayOverride = viewModel::applyHolidayOverride,
            onClearDay = viewModel::clearSelectedDay,
            onOpenHolidays = onOpenHolidays,
        )
    } else {
        Box(modifier = modifier.fillMaxSize())
    }
    editState?.let { edit ->
        EditTodayDialog(
            state = edit,
            title = "Edit day",
            onTogglePeriod = viewModel::toggleEditPeriod,
            onSelectAll = viewModel::selectAllEditPeriods,
            onClear = viewModel::clearEditPeriods,
            onSave = viewModel::saveEdit,
            onDismiss = viewModel::dismissEdit,
        )
    }
}

/**
 * Stateless Calendar screen (paper + pencil notebook style).
 *
 * Layout: title + Holidays button → month card (month switcher, Monday-first hand-sticker day
 * grid, colour legend) → selected-day detail card with contextual actions (Present/Absent, Edit,
 * No class, Holiday, Clear mark). Every label and action flag arrives pre-computed in
 * [CalendarUiState]; this composable only lays out and styles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    state: CalendarUiState,
    modifier: Modifier = Modifier,
    onPreviousMonth: () -> Unit = {},
    onNextMonth: () -> Unit = {},
    onGoToToday: () -> Unit = {},
    onSelectDate: (java.time.LocalDate) -> Unit = {},
    onMarkPresent: () -> Unit = {},
    onMarkAbsent: () -> Unit = {},
    onEditDay: () -> Unit = {},
    onNoClassOverride: () -> Unit = {},
    onHolidayOverride: () -> Unit = {},
    onClearDay: () -> Unit = {},
    onOpenHolidays: () -> Unit = {},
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
        // ---- Header ---------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Calendar", style = type.headlineLarge, color = colors.ink)
                Text(
                    text = state.semesterName,
                    style = type.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
                Text(
                    text = state.semesterRangeLabel,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                )
            }
            SketchButton(
                text = "Holidays",
                onClick = onOpenHolidays,
                icon = AttBotIcons.Flag,
                containerColor = colors.yellow,
                cornerRadius = 14.dp,
                horizontalPadding = 12.dp,
                seed = 191,
            )
        }

        // ---- Month card -----------------------------------------------------------------
        SketchCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            fill = colors.paperRaised,
            cornerRadius = 22.dp,
            seed = 201,
            contentPadding = PaddingValues(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SketchIconButton(
                    icon = AttBotIcons.ChevronLeft,
                    contentDescription = "Previous month",
                    onClick = onPreviousMonth,
                    seed = 202,
                )
                Text(
                    text = state.monthLabel,
                    style = type.titleLarge,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(state.monthTestTag),
                )
                SketchIconButton(
                    icon = AttBotIcons.ChevronRight,
                    contentDescription = "Next month",
                    onClick = onNextMonth,
                    seed = 203,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 2.dp, end = 2.dp),
            ) {
                IndianStates.weekOrder.forEach { day ->
                    Text(
                        text = IndianStates.shortDayName(day),
                        style = type.labelMedium,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            state.days.chunked(7).forEachIndexed { rowIndex, week ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (rowIndex == 0) 6.dp else 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    week.forEach { day ->
                        if (day.date == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                            )
                        } else {
                            CalendarDayCell(
                                day = day,
                                onClick = { onSelectDate(day.date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            SketchDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = colors.ink.copy(alpha = 0.25f),
                seed = 204,
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                LegendSwatch(
                    label = "Present",
                    fill = colors.green,
                    seed = 205,
                )
                LegendSwatch(
                    label = "Absent",
                    fill = colors.coral,
                    seed = 206,
                )
                LegendSwatch(
                    label = "Already included",
                    fill = colors.purpleSoft,
                    seed = 251,
                )
                LegendSwatch(
                    label = "Holiday",
                    fill = colors.yellow,
                    seed = 207,
                )
                LegendSwatch(
                    label = "No class",
                    fill = colors.blueSoft,
                    seed = 208,
                )
                LegendSwatch(
                    label = "Unmarked",
                    fill = colors.paperRaised,
                    seed = 209,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                SketchButton(
                    text = "Back to today",
                    onClick = onGoToToday,
                    icon = AttBotIcons.Clock,
                    containerColor = colors.tealSoft,
                    contentColor = colors.ink,
                    cornerRadius = 14.dp,
                    horizontalPadding = 14.dp,
                    seed = 210,
                )
            }
        }

        // ---- Selected day detail + actions ------------------------------------------------
        SelectedDayCard(
            selected = state.selectedDay,
            onMarkPresent = onMarkPresent,
            onMarkAbsent = onMarkAbsent,
            onEditDay = onEditDay,
            onNoClassOverride = onNoClassOverride,
            onHolidayOverride = onHolidayOverride,
            onClearDay = onClearDay,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
private fun CalendarDayCell(
    day: CalendarDayUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val style = toneStyle(day.tone)
    val interactionSource = remember { MutableInteractionSource() }
    val seed = (day.date?.dayOfMonth ?: 1) + (day.date?.monthValue ?: 0) * 31
    Box(
        modifier = modifier
            .height(46.dp)
            .testTag(day.testTag)
            .semantics { contentDescription = day.contentDescription }
            .sketchyBackground(
                fill = style.fill,
                outline = if (day.isSelected) colors.ink else style.outline,
                shadow = if (day.isSelected) {
                    colors.shadow.copy(alpha = 0.95f)
                } else {
                    colors.shadow.copy(alpha = 0.35f)
                },
                cornerRadius = 12.dp,
                outlineWidth = if (day.isSelected) 3.dp else 1.5.dp,
                shadowX = if (day.isSelected) 2.4.dp else 1.2.dp,
                shadowY = if (day.isSelected) 2.8.dp else 1.5.dp,
                jitter = 0.6.dp,
                seed = seed,
                doubleStroke = false,
            )
            .selectable(
                selected = day.isSelected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.dayText,
                style = type.labelLarge,
                color = style.content,
            )
            if (day.isToday) {
                Box(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(5.dp)
                        .sketchyBackground(
                            fill = if (style.bright) colors.onAccent else colors.coral,
                            outline = colors.ink,
                            shadow = Color.Transparent,
                            cornerRadius = 3.dp,
                            outlineWidth = 1.dp,
                            shadowX = 0.dp,
                            shadowY = 0.dp,
                            jitter = 0.2.dp,
                            seed = seed + 7,
                            doubleStroke = false,
                        ),
                )
            }
        }
    }
}

private data class ToneStyle(
    val fill: Color,
    val content: Color,
    val outline: Color,
    val bright: Boolean,
)

@Composable
private fun toneStyle(tone: CalendarTone?): ToneStyle {
    val colors = AttBotTheme.colors
    return when (tone) {
        CalendarTone.PRESENT -> ToneStyle(colors.green, colors.onAccent, colors.ink, bright = true)
        CalendarTone.ABSENT -> ToneStyle(colors.coral, colors.onAccent, colors.ink, bright = true)
        CalendarTone.ALREADY_INCLUDED ->
            ToneStyle(colors.purpleSoft, colors.ink, colors.ink, bright = false)
        CalendarTone.HOLIDAY -> ToneStyle(colors.yellow, colors.onAccent, colors.ink, bright = true)
        CalendarTone.NO_CLASS -> ToneStyle(colors.blueSoft, colors.ink, colors.ink, bright = false)
        CalendarTone.NON_WORKING ->
            ToneStyle(colors.paperSunken, colors.inkMuted, colors.ink.copy(alpha = 0.45f), bright = false)
        CalendarTone.UNMARKED -> ToneStyle(colors.paperRaised, colors.ink, colors.ink, bright = false)
        CalendarTone.OUTSIDE, null ->
            ToneStyle(colors.paper, colors.inkFaint, colors.inkFaint, bright = false)
    }
}

@Composable
private fun LegendSwatch(
    label: String,
    fill: Color,
    seed: Int,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .sketchyBackground(
                    fill = fill,
                    outline = colors.ink,
                    shadow = Color.Transparent,
                    cornerRadius = 6.dp,
                    outlineWidth = 1.3.dp,
                    shadowX = 0.dp,
                    shadowY = 0.dp,
                    jitter = 0.3.dp,
                    seed = seed,
                    doubleStroke = false,
                ),
        )
        Spacer(Modifier.size(5.dp))
        Text(text = label, style = type.labelSmall, color = colors.inkMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedDayCard(
    selected: SelectedDayUi,
    onMarkPresent: () -> Unit,
    onMarkAbsent: () -> Unit,
    onEditDay: () -> Unit,
    onNoClassOverride: () -> Unit,
    onHolidayOverride: () -> Unit,
    onClearDay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val cardFill = when (selected.tone) {
        CalendarTone.PRESENT -> colors.greenSoft
        CalendarTone.ABSENT -> colors.coralSoft
        CalendarTone.ALREADY_INCLUDED -> colors.purpleSoft
        CalendarTone.HOLIDAY -> colors.yellowSoft
        CalendarTone.NO_CLASS -> colors.blueSoft
        else -> colors.paperRaised
    }
    val badge = when (selected.tone) {
        CalendarTone.PRESENT -> colors.green to colors.onAccent
        CalendarTone.ABSENT -> colors.coral to colors.onAccent
        CalendarTone.ALREADY_INCLUDED -> colors.purple to colors.onAccent
        CalendarTone.HOLIDAY -> colors.yellow to colors.onAccent
        CalendarTone.NO_CLASS -> colors.blue to colors.onAccent
        CalendarTone.NON_WORKING, CalendarTone.OUTSIDE -> colors.paperSunken to colors.inkMuted
        CalendarTone.UNMARKED -> colors.paperSunken to colors.ink
    }
    val markedWithPrimaryActions = selected.isMarked && selected.canMarkAttendance
    val showEditInSecondary = selected.canEditPeriods && !markedWithPrimaryActions
    val showClearInSecondary = selected.canClear && !markedWithPrimaryActions &&
        !selected.isAlreadyIncluded
    val hasSecondaryActions = showEditInSecondary || selected.canOverrideNoClass ||
        selected.canOverrideHoliday || showClearInSecondary

    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = cardFill,
        cornerRadius = 20.dp,
        seed = 211,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = selected.dateLabel,
                style = type.titleMedium,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            StickerChip(
                text = selected.badge,
                containerColor = badge.first,
                contentColor = badge.second,
                seed = 212,
                shadow = false,
            )
        }
        Text(
            text = selected.headline,
            style = type.titleLarge,
            color = colors.ink,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
        Text(
            text = selected.detail,
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        )
        if (selected.isAlreadyIncluded && selected.canClear) {
            // Already-included days never show Present/Absent/Edit; clearing is the only primary
            // action so the user must clear before marking the day explicitly.
            SketchButton(
                text = "Clear mark",
                onClick = onClearDay,
                icon = AttBotIcons.Close,
                containerColor = colors.paperRaised,
                contentColor = colors.ink,
                contentDescription = "Clear selected day mark",
                seed = 226,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
        }
        if (selected.canMarkAttendance) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (selected.isMarked) {
                    // Already marked: editing is the primary action; quick all-present/all-absent
                    // overwrites are gone so the card stops asking the same question again.
                    SketchButton(
                        text = "Edit",
                        onClick = onEditDay,
                        icon = AttBotIcons.Pencil,
                        containerColor = colors.yellow,
                        contentDescription = "Edit selected day",
                        seed = 223,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected.canClear) {
                        SketchButton(
                            text = "Clear mark",
                            onClick = onClearDay,
                            icon = AttBotIcons.Close,
                            containerColor = colors.paperRaised,
                            contentColor = colors.ink,
                            contentDescription = "Clear selected day mark",
                            seed = 226,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    SketchButton(
                        text = "Present",
                        onClick = onMarkPresent,
                        icon = AttBotIcons.Check,
                        containerColor = colors.green,
                        contentDescription = "Mark selected day present",
                        seed = 221,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Absent",
                        onClick = onMarkAbsent,
                        icon = AttBotIcons.Close,
                        containerColor = colors.coral,
                        contentDescription = "Mark selected day absent",
                        seed = 222,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (hasSecondaryActions) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showEditInSecondary) {
                    SketchButton(
                        text = "Edit",
                        onClick = onEditDay,
                        icon = AttBotIcons.Pencil,
                        containerColor = colors.yellow,
                        cornerRadius = 14.dp,
                        horizontalPadding = 14.dp,
                        contentDescription = "Edit selected day",
                        seed = 223,
                    )
                }
                if (selected.canOverrideNoClass) {
                    SketchButton(
                        text = "No class",
                        onClick = onNoClassOverride,
                        icon = AttBotIcons.Close,
                        containerColor = colors.blueSoft,
                        contentColor = colors.ink,
                        cornerRadius = 14.dp,
                        horizontalPadding = 14.dp,
                        contentDescription = "Mark selected day no class",
                        seed = 224,
                    )
                }
                if (selected.canOverrideHoliday) {
                    SketchButton(
                        text = "Holiday",
                        onClick = onHolidayOverride,
                        icon = AttBotIcons.Flag,
                        containerColor = colors.yellowSoft,
                        contentColor = colors.ink,
                        cornerRadius = 14.dp,
                        horizontalPadding = 14.dp,
                        contentDescription = "Mark selected day holiday",
                        seed = 225,
                    )
                }
                if (showClearInSecondary) {
                    SketchButton(
                        text = "Clear mark",
                        onClick = onClearDay,
                        icon = AttBotIcons.Close,
                        containerColor = colors.paperRaised,
                        contentColor = colors.ink,
                        cornerRadius = 14.dp,
                        horizontalPadding = 14.dp,
                        contentDescription = "Clear selected day mark",
                        seed = 226,
                    )
                }
            }
        }
    }
}
