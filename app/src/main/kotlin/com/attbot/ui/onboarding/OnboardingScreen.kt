package com.attbot.ui.onboarding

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.attbot.core.designsystem.component.SketchButton
import com.attbot.core.designsystem.component.SketchCard
import com.attbot.core.designsystem.component.SketchCheckRow
import com.attbot.core.designsystem.component.SketchDivider
import com.attbot.core.designsystem.component.SketchSelectChip
import com.attbot.core.designsystem.component.SketchStepper
import com.attbot.core.designsystem.component.SketchSurface
import com.attbot.core.designsystem.component.SketchTextField
import com.attbot.core.designsystem.component.SquiggleDoodle
import com.attbot.core.designsystem.component.StickerChip
import com.attbot.core.designsystem.icons.AttBotIcons
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.domain.model.TrackingMode
import com.attbot.ui.components.StateSelector
import java.time.DayOfWeek
import java.time.LocalDate

/** Stateful onboarding entry point: observes the ViewModel in a lifecycle-aware way. */
@Composable
fun OnboardingRoute(
    viewModel: OnboardingViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    OnboardingScreen(state = state, onEvent = viewModel::onEvent, modifier = modifier)
}

/**
 * Stateless onboarding / semester setup screen (paper + pencil style).
 *
 * Single scrollable page covering all required setup fields: welcome, tracking mode, period
 * configuration (fixed periods/day or weekly timetable), opening balance, target, semester
 * dates, working days, Indian state for holidays, and Save.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onEvent: (OnboardingEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 10.dp, bottom = 28.dp),
    ) {
        // ---- Welcome header -------------------------------------------------------------
        Text(text = "AttBot", style = type.headlineLarge, color = colors.ink)
        Text(
            text = "Let's set up your semester",
            style = type.handNote,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 2.dp),
        )

        SketchCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            fill = colors.tealSoft,
            cornerRadius = 20.dp,
            seed = 102,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .sketchyBackground(
                            fill = colors.teal,
                            outline = colors.ink,
                            shadow = colors.shadow.copy(alpha = 0.85f),
                            cornerRadius = 14.dp,
                            outlineWidth = 1.8.dp,
                            shadowX = 2.dp,
                            shadowY = 2.4.dp,
                            jitter = 0.7.dp,
                            seed = 103,
                            doubleStroke = false,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AttBotIcons.Target,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Welcome to AttBot", style = type.titleMedium, color = colors.ink)
                    Text(
                        text = "Track attendance offline, in periods or whole days.",
                        style = type.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        // ---- Tracking mode --------------------------------------------------------------
        SectionTitle("How do you track attendance?", topPadding = 18)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SketchSelectChip(
                text = "Day-wise",
                selected = state.trackingMode == TrackingMode.DAY_WISE,
                onClick = { onEvent(OnboardingEvent.TrackingModeChanged(TrackingMode.DAY_WISE)) },
                accent = colors.teal,
                selectedContentColor = colors.onAccent,
                seed = 110,
                modifier = Modifier.weight(1f),
            )
            SketchSelectChip(
                text = "Period-wise",
                selected = state.trackingMode == TrackingMode.PERIOD_WISE,
                onClick = { onEvent(OnboardingEvent.TrackingModeChanged(TrackingMode.PERIOD_WISE)) },
                accent = colors.teal,
                selectedContentColor = colors.onAccent,
                seed = 111,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = if (state.isPeriodWise) {
                "Track each period of the day. You can mark a day partially present."
            } else {
                "One tap marks the whole day. Each day counts as one unit."
            },
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
        )

        // ---- Periods configuration ------------------------------------------------------
        if (state.isPeriodWise) {
            SectionTitle("Periods", topPadding = 18)
            SketchCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                fill = colors.paperRaised,
                cornerRadius = 20.dp,
                seed = 120,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Periods per day", style = type.titleMedium, color = colors.ink)
                        Text(
                            text = "Default for every working day",
                            style = type.bodySmall,
                            color = colors.inkMuted,
                        )
                    }
                    SketchStepper(
                        valueText = state.periodsPerDay.toString(),
                        onDecrement = { onEvent(OnboardingEvent.PeriodsPerDayDelta(-1)) },
                        onIncrement = { onEvent(OnboardingEvent.PeriodsPerDayDelta(1)) },
                        decrementDescription = "Decrease periods per day",
                        incrementDescription = "Increase periods per day",
                        canDecrement = state.periodsPerDay > 1,
                        canIncrement = state.periodsPerDay < OnboardingUiState.MAX_PERIODS_PER_DAY,
                        seed = 121,
                    )
                }
                SketchDivider(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    seed = 122,
                )
                SketchCheckRow(
                    title = "Weekly timetable",
                    subtitle = "Some weekdays have different period counts",
                    checked = state.usesWeeklyTimetable,
                    onCheckedChange = { onEvent(OnboardingEvent.WeeklyTimetableToggled(it)) },
                    modifier = Modifier.padding(top = 12.dp),
                    accent = colors.teal,
                    seed = 123,
                )
                if (state.isWeeklyTimetableActive) {
                    Text(
                        text = "Tap + or - for each working day. Set 0 for a day with no classes.",
                        style = type.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    IndianStates.weekOrder.filter { it in state.workingDays }.forEachIndexed { index, day ->
                        val dayName = IndianStates.shortDayName(day)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = dayName,
                                style = type.titleMedium,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            SketchStepper(
                                valueText = state.periodsForDay(day).toString(),
                                onDecrement = { onEvent(OnboardingEvent.TimetableDayDelta(day, -1)) },
                                onIncrement = { onEvent(OnboardingEvent.TimetableDayDelta(day, 1)) },
                                decrementDescription = "Decrease periods on $dayName",
                                incrementDescription = "Increase periods on $dayName",
                                canDecrement = state.periodsForDay(day) > 0,
                                canIncrement = state.periodsForDay(day) < OnboardingUiState.MAX_PERIODS_PER_DAY,
                                valueModifier = Modifier.width(44.dp),
                                seed = 130 + index * 3,
                            )
                        }
                    }
                }
            }
        }

        // ---- Classes already conducted + target -----------------------------------------
        SectionTitle("Classes already conducted", topPadding = 18)
        Text(
            text = "Optional: classes already held this semester. These totals may include " +
                "today — if they do, mark today as already included so it isn't counted twice.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SketchTextField(
                label = "Attended",
                value = state.openingAttendedText,
                onValueChange = { onEvent(OnboardingEvent.OpeningAttendedChanged(it)) },
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f),
                seed = 141,
            )
            SketchTextField(
                label = "Conducted",
                value = state.openingConductedText,
                onValueChange = { onEvent(OnboardingEvent.OpeningConductedChanged(it)) },
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f),
                seed = 142,
            )
        }
        Text(
            text = if (state.isPeriodWise) "Count periods, not days." else "Count days, not periods.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
        )
        SketchTextField(
            label = "Target %",
            value = state.targetText,
            onValueChange = { onEvent(OnboardingEvent.TargetChanged(it)) },
            keyboardType = KeyboardType.Decimal,
            helper = "Stay at or above this percentage. 75 is the usual minimum.",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            seed = 143,
        )

        // ---- Semester details -----------------------------------------------------------
        SectionTitle("Your semester", topPadding = 18)
        SketchTextField(
            label = "Semester name",
            value = state.semesterName,
            onValueChange = { onEvent(OnboardingEvent.NameChanged(it)) },
            placeholder = "e.g. Semester 5",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            seed = 151,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SketchTextField(
                label = "Start date",
                value = state.startDateText,
                onValueChange = { onEvent(OnboardingEvent.StartDateChanged(it)) },
                helper = "YYYY-MM-DD",
                modifier = Modifier.weight(1f),
                seed = 152,
            )
            SketchTextField(
                label = "End date",
                value = state.endDateText,
                onValueChange = { onEvent(OnboardingEvent.EndDateChanged(it)) },
                helper = "YYYY-MM-DD",
                modifier = Modifier.weight(1f),
                seed = 153,
            )
        }

        // ---- Working days ---------------------------------------------------------------
        SectionTitle("Working days", topPadding = 18)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IndianStates.weekOrder.forEachIndexed { index, day ->
                val label = IndianStates.shortDayName(day)
                SketchSelectChip(
                    text = label,
                    selected = day in state.workingDays,
                    onClick = { onEvent(OnboardingEvent.WorkingDayToggled(day)) },
                    accent = colors.yellow,
                    selectedContentColor = colors.onAccent,
                    seed = 160 + index,
                )
            }
        }
        Text(
            text = "Sunday is off by default. Tap a day to toggle it.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp),
        )

        // ---- Holidays state -------------------------------------------------------------
        SectionTitle("Holidays", topPadding = 18)
        Text(
            text = "Pick your state to include its holidays alongside national holidays.",
            style = type.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp),
        )
        StateSelector(
            selectedCode = state.stateCode,
            selectedName = state.stateName,
            onSelected = { onEvent(OnboardingEvent.StateSelected(it)) },
            modifier = Modifier.padding(top = 8.dp),
        )

        // ---- Validation / save errors ---------------------------------------------------
        if (state.errors.isNotEmpty() || state.errorMessage != null) {
            SketchCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                fill = colors.statusRedSoft,
                cornerRadius = 18.dp,
                seed = 170,
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = state.errorMessage ?: "Please fix these before saving:",
                    style = type.titleMedium,
                    color = colors.statusRedText,
                )
                state.errors.forEach { error ->
                    Text(
                        text = "• $error",
                        style = type.bodySmall,
                        color = colors.statusRedText,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        // ---- Save -----------------------------------------------------------------------
        SketchButton(
            text = if (state.isSaving) "Saving..." else "Start tracking",
            onClick = { onEvent(OnboardingEvent.Save) },
            icon = AttBotIcons.Check,
            enabled = !state.isSaving,
            seed = 181,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "One class at a time — you've got this!",
                style = type.handNote,
                color = colors.ink,
            )
            Spacer(Modifier.width(8.dp))
            SquiggleDoodle(
                modifier = Modifier
                    .width(44.dp)
                    .height(10.dp),
                color = colors.coral,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String, topPadding: Int) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Text(
        text = text,
        style = type.titleLarge,
        color = colors.ink,
        modifier = Modifier.padding(top = topPadding.dp, start = 2.dp),
    )
}

// ---------------------------------------------------------------------------------------------
// Preview
// ---------------------------------------------------------------------------------------------

@Preview(name = "Onboarding – light", showBackground = true, widthDp = 390, heightDp = 1400)
@Composable
private fun OnboardingPreview() {
    AttBotTheme(darkTheme = false) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(0.dp),
        ) {
            OnboardingScreen(
                state = OnboardingUiState.initial(LocalDate.of(2026, 1, 5)),
                onEvent = {},
            )
        }
    }
}
