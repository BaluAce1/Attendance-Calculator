package com.attbot.ui.plan

import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
import com.attbot.core.designsystem.component.AttendanceGauge
import com.attbot.core.designsystem.component.SketchButton
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchDivider
import com.attbot.core.designsystem.component.SketchSelectChip
import com.attbot.core.designsystem.component.SketchTextField
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotColors
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import java.time.LocalDate

/**
 * Stateful Plan entry point: collects the ViewModel's immutable state and forwards user intents.
 */
@Composable
fun PlanRoute(
    viewModel: PlanViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val targetDialog by viewModel.targetDialog.collectAsStateWithLifecycle()

    // Re-read "today" whenever the tab resumes so the rolling window rolls over at midnight.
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
        PlanScreen(
            state = current,
            modifier = modifier,
            onMarkAttended = viewModel::markPlannedAttended,
            onMarkAbsent = viewModel::markPlannedAbsent,
            onResetPlan = viewModel::resetPlan,
            onEditTarget = viewModel::openTargetEditor,
        )
    } else {
        Box(modifier = modifier.fillMaxSize())
    }

    targetDialog?.let { dialog ->
        EditTargetDialog(
            state = dialog,
            onTargetChange = viewModel::onTargetInputChange,
            onSelectPreset = viewModel::selectTargetPreset,
            onSave = viewModel::saveTarget,
            onDismiss = viewModel::dismissTargetEditor,
        )
    }
}

/**
 * Stateless Plan screen (paper + pencil notebook style).
 *
 * Layout: header -> compact "Right now" hero (small gauge + Edit target) -> 4-week planning
 * calendar -> simulation result card. Only class days in the window are interactive; holidays,
 * non-working days, no-class days, outside-semester dates and already-recorded days are read-only.
 * Every string and number arrives pre-computed in [PlanUiState].
 */
@Composable
fun PlanScreen(
    state: PlanUiState,
    modifier: Modifier = Modifier,
    onMarkAttended: (LocalDate) -> Unit = {},
    onMarkAbsent: (LocalDate) -> Unit = {},
    onResetPlan: () -> Unit = {},
    onEditTarget: () -> Unit = {},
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
        PlanHeader(state = state)

        PlanHeroCard(
            hero = state.hero,
            targetChipText = state.targetChipText,
            onEditTarget = onEditTarget,
            modifier = Modifier.padding(top = 14.dp),
        )

        PlanCalendarSection(
            calendar = state.calendar,
            onMarkAttended = onMarkAttended,
            onMarkAbsent = onMarkAbsent,
            onResetPlan = onResetPlan,
            modifier = Modifier.padding(top = 20.dp),
        )

        PlanResultCard(
            result = state.result,
            modifier = Modifier.padding(top = 18.dp),
        )

        Text(
            text = "Plan marks are only a simulation. Your real attendance, records and summary " +
                "stay exactly as they are.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 14.dp, start = 2.dp, end = 2.dp),
        )
    }
}

@Composable
private fun PlanHeader(state: PlanUiState) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        Text(text = "Plan", style = type.headlineLarge, color = colors.ink)
        Text(
            text = state.headerSubtitle,
            style = type.bodyMedium,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun PlanHeroCard(
    hero: PlanHeroUi,
    targetChipText: String,
    onEditTarget: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.paperRaised,
        seed = 62,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = hero.eyebrow,
                style = type.labelSmall,
                color = colors.inkMuted,
                modifier = Modifier.weight(1f),
            )
            StickerChip(
                text = targetChipText,
                containerColor = colors.yellowSoft,
                contentColor = colors.ink,
                icon = AttBotIcons.Target,
                seed = 67,
                shadow = false,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AttendanceGauge(
                percent = hero.percent,
                targetPercent = hero.targetPercent,
                level = hero.level,
                statusLabel = hero.statusLabel,
                hasData = hero.hasData,
                gaugeSize = 148.dp,
                compact = true,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hero.attendedLine,
                    style = type.titleMedium,
                    color = colors.ink,
                )
                Text(
                    text = hero.detail,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
                SketchButton(
                    text = "Edit target",
                    onClick = onEditTarget,
                    icon = AttBotIcons.Target,
                    containerColor = colors.yellow,
                    contentDescription = "Edit target",
                    horizontalPadding = 12.dp,
                    seed = 68,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanCalendarSection(
    calendar: PlanCalendarUi,
    onMarkAttended: (LocalDate) -> Unit,
    onMarkAbsent: (LocalDate) -> Unit,
    onResetPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = calendar.title, style = type.titleMedium, color = colors.ink)
                Text(
                    text = calendar.windowLabel,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            if (calendar.canReset) {
                SketchButton(
                    text = "Reset",
                    onClick = onResetPlan,
                    icon = AttBotIcons.Close,
                    containerColor = colors.paperRaised,
                    contentColor = colors.ink,
                    horizontalPadding = 12.dp,
                    seed = 69,
                    modifier = Modifier.widthIn(min = 92.dp),
                )
            }
        }
        Text(
            text = "Tap a class day to attend it. Hold it to bunk. Holidays and off days are read-only.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 6.dp),
        )
        SketchCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            fill = colors.paperRaised,
            seed = 70,
            contentPadding = PaddingValues(10.dp),
        ) {
            Column {
                Row(modifier = Modifier.fillMaxWidth()) {
                    calendar.weekdayLabels.forEach { label ->
                        Text(
                            text = label,
                            style = type.labelSmall,
                            color = colors.inkMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                calendar.days.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        week.forEach { day ->
                            if (day.date == null) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                )
                            } else {
                                PlanDayCell(
                                    day = day,
                                    onMarkAttended = onMarkAttended,
                                    onMarkAbsent = onMarkAbsent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                PlanLegend(
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PlanDayCell(
    day: PlanDayUi,
    onMarkAttended: (LocalDate) -> Unit,
    onMarkAbsent: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    val style = planToneStyle(day.tone, colors)
    val seed = (day.date?.dayOfMonth ?: 1) + (day.date?.monthValue ?: 0) * 31
    val base = modifier
        .testTag(day.testTag)
        .semantics { contentDescription = day.contentDescription }
        .sketchyBackground(
            fill = style.fill,
            outline = if (day.isToday) colors.ink else colors.ink.copy(alpha = 0.55f),
            shadow = if (day.isInteractive) colors.shadow.copy(alpha = 0.35f) else Color.Transparent,
            cornerRadius = 10.dp,
            outlineWidth = if (day.isToday) 2.2.dp else 1.3.dp,
            shadowX = if (day.isInteractive) 1.2.dp else 0.dp,
            shadowY = if (day.isInteractive) 1.5.dp else 0.dp,
            jitter = 0.5.dp,
            seed = seed,
            doubleStroke = false,
        )
    val clickable = if (day.isInteractive) {
        // combinedClickable performs the standard long-press haptic feedback itself.
        Modifier.combinedClickable(
            onClick = { onMarkAttended(day.date!!) },
            onLongClick = { onMarkAbsent(day.date!!) },
            onClickLabel = "Mark attended",
            onLongClickLabel = "Mark absent",
        )
    } else {
        Modifier
    }
    Box(
        modifier = base.then(clickable),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.dayText,
            style = type.labelMedium,
            color = style.content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanLegend(modifier: Modifier = Modifier) {
    val colors = AttBotTheme.colors
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PlanLegendItem(colors.statusGreenSoft, "Attended")
        PlanLegendItem(colors.statusRedSoft, "Absent")
        PlanLegendItem(colors.yellowSoft, "Holiday")
        PlanLegendItem(colors.blueSoft, "No class")
        PlanLegendItem(colors.paperSunken, "Off / recorded")
    }
}

@Composable
private fun PlanLegendItem(swatch: Color, label: String) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .sketchyBackground(
                    fill = swatch,
                    outline = colors.ink.copy(alpha = 0.7f),
                    shadow = Color.Transparent,
                    cornerRadius = 3.dp,
                    outlineWidth = 1.dp,
                    shadowX = 0.dp,
                    shadowY = 0.dp,
                    jitter = 0.2.dp,
                    seed = label.hashCode(),
                    doubleStroke = false,
                ),
        )
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = type.labelSmall, color = colors.inkMuted)
    }
}

@Composable
private fun PlanResultCard(
    result: PlanResultUi,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    SketchCard(
        modifier = modifier.fillMaxWidth(),
        fill = colors.blueSoft,
        cornerRadius = 20.dp,
        seed = 63,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = result.title,
                style = type.titleMedium,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            if (result.hasPlan) {
                StickerChip(
                    text = "Simulation",
                    containerColor = colors.paperRaised,
                    contentColor = colors.ink,
                    seed = 71,
                    shadow = false,
                )
            }
        }
        if (result.hasPlan) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = result.currentPercentText,
                    style = type.titleMedium,
                    color = colors.inkMuted,
                )
                Text(
                    text = "  →  ",
                    style = type.titleMedium,
                    color = colors.inkMuted,
                )
                Text(
                    text = result.projectedPercentText,
                    style = type.titleLarge,
                    color = colors.ink,
                )
                Spacer(Modifier.weight(1f))
                result.deltaText?.let { delta ->
                    Text(
                        text = delta,
                        style = type.labelLarge,
                        color = deltaColor(result.deltaTone, colors),
                    )
                }
            }
            Text(
                text = result.countsText,
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = result.projectedCountsText,
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 1.dp),
            )
            Text(
                text = result.outcomeText,
                style = type.labelLarge,
                color = outcomeColor(result.outcomeTone, colors),
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Text(
                text = result.currentPercentText,
                style = type.titleLarge,
                color = colors.ink,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = result.countsText,
                style = type.bodyMedium,
                color = colors.ink,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = result.projectedCountsText,
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        SketchDivider(
            modifier = Modifier.padding(top = 10.dp),
            color = colors.ink.copy(alpha = 0.22f),
            seed = 72,
        )
        Text(
            text = result.detail,
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private data class PlanToneStyle(
    val fill: Color,
    val content: Color,
)

private fun planToneStyle(tone: PlanDayTone?, colors: AttBotColors): PlanToneStyle = when (tone) {
    PlanDayTone.ATTENDED -> PlanToneStyle(colors.statusGreenSoft, colors.statusGreenText)
    PlanDayTone.ABSENT -> PlanToneStyle(colors.statusRedSoft, colors.statusRedText)
    PlanDayTone.UNPLANNED -> PlanToneStyle(colors.paperRaised, colors.ink)
    PlanDayTone.RECORDED -> PlanToneStyle(colors.paperSunken, colors.inkMuted)
    PlanDayTone.HOLIDAY -> PlanToneStyle(colors.yellowSoft, colors.ink)
    PlanDayTone.NO_CLASS -> PlanToneStyle(colors.blueSoft, colors.ink)
    PlanDayTone.NON_WORKING -> PlanToneStyle(colors.paperSunken, colors.inkMuted)
    PlanDayTone.OUTSIDE, null -> PlanToneStyle(colors.paper, colors.inkFaint)
}

private fun outcomeColor(tone: PlanOutcomeTone, colors: AttBotColors): Color = when (tone) {
    PlanOutcomeTone.MET -> colors.statusGreenText
    PlanOutcomeTone.MISSED -> colors.statusRedText
    PlanOutcomeTone.NEUTRAL -> colors.inkMuted
}

private fun deltaColor(tone: PlanDeltaTone, colors: AttBotColors): Color = when (tone) {
    PlanDeltaTone.GAIN -> colors.statusGreenText
    PlanDeltaTone.LOSS -> colors.statusRedText
    PlanDeltaTone.NEUTRAL -> colors.inkMuted
}

/** Paper-styled dialog for changing the active semester's target percentage. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTargetDialog(
    state: TargetEditUiState,
    onTargetChange: (String) -> Unit,
    onSelectPreset: (String) -> Unit,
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
                seed = 271,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(text = "Edit target", style = type.titleLarge, color = colors.ink)
                Text(
                    text = state.subtitle,
                    style = type.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 1.dp),
                )
                SketchTextField(
                    label = "Target percentage",
                    value = state.targetText,
                    onValueChange = onTargetChange,
                    placeholder = "75",
                    helper = state.helperText,
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    seed = 272,
                )
                Text(
                    text = "Quick pick",
                    style = type.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = 12.dp),
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.presets.forEachIndexed { index, preset ->
                        SketchSelectChip(
                            text = preset.label,
                            selected = preset.selected,
                            onClick = { onSelectPreset(preset.valueText) },
                            seed = 280 + index,
                        )
                    }
                }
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
                        seed = 273,
                        modifier = Modifier.weight(1f),
                    )
                    SketchButton(
                        text = "Save target",
                        onClick = onSave,
                        icon = AttBotIcons.Check,
                        containerColor = colors.yellow,
                        seed = 274,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
