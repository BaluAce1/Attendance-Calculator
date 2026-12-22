package com.attbot.ui.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.data.sample.SampleAttendance
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Robolectric + Compose UI tests for the stateless Plan simulator: rendering in light and dark
 * themes, hypothetical attended/absent result states, tap/long-press forwarding with haptic
 * feedback, non-interactive days, reset, and the Edit target dialog.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlanScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var previousLocale: Locale
    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun sampleState(planMarks: Map<LocalDate, PlanDayMark> = emptyMap()): PlanUiState {
        val snapshot = SampleAttendance.snapshot(today, now)
        return PlanStateFactory.build(
            semester = snapshot.semester,
            timetable = snapshot.timetable,
            records = snapshot.records,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
            planMarks = planMarks,
        )
    }

    private class RecordingHaptic : HapticFeedback {
        val types = mutableListOf<HapticFeedbackType>()
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            types += hapticFeedbackType
        }
    }

    private data class PlanActions(
        val onMarkAttended: (LocalDate) -> Unit = {},
        val onMarkAbsent: (LocalDate) -> Unit = {},
        val onResetPlan: () -> Unit = {},
        val onEditTarget: () -> Unit = {},
    )

    private fun setPlan(
        darkTheme: Boolean,
        state: PlanUiState = sampleState(),
        actions: PlanActions = PlanActions(),
        haptic: HapticFeedback? = null,
    ) {
        composeRule.setContent {
            AttBotTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(
                    LocalHapticFeedback provides (haptic ?: RecordingHaptic()),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .notebookPaper(AttBotTheme.colors),
                    ) {
                        PlanScreen(
                            state = state,
                            onMarkAttended = actions.onMarkAttended,
                            onMarkAbsent = actions.onMarkAbsent,
                            onResetPlan = actions.onResetPlan,
                            onEditTarget = actions.onEditTarget,
                        )
                    }
                }
            }
        }
    }

    private fun assertSamplePlanContent() {
        // Header.
        composeRule.onNodeWithText("Plan").assertIsDisplayed()
        composeRule.onNodeWithText("Semester 5 · 4-week planner").assertIsDisplayed()

        // Compact standing hero.
        composeRule.onNodeWithText("Right now").assertExists()
        composeRule.onNodeWithText("Target 75%").assertExists()
        composeRule.onNodeWithText("Safe").assertExists()
        composeRule.onNodeWithText("85.00").assertExists()
        composeRule
            .onNodeWithContentDescription("Attendance 85.00 percent, target 75 percent")
            .assertExists()
        composeRule.onNodeWithText("51 / 60 periods attended").assertExists()
        composeRule
            .onNodeWithText("This is your real attendance. The calendar below is only a simulation.")
            .assertExists()
        composeRule.onNodeWithText("Edit target").assertExists()

        // Rolling 4-week planning calendar.
        composeRule.onNodeWithText("Your 4-week plan").assertExists()
        composeRule.onNodeWithText("Next 4 weeks · 12 Jan – 8 Feb").assertExists()
        composeRule
            .onNodeWithText("Tap a class day to attend it. Hold it to bunk. Holidays and off days are read-only.")
            .assertExists()
        composeRule.onNodeWithTag("plan-day-2026-01-12").assertExists()
        composeRule.onNodeWithTag("plan-day-2026-02-08").assertExists()
        composeRule.onNodeWithText("Attended").assertExists()
        composeRule.onNodeWithText("Holiday").assertExists()

        // Empty simulation result.
        composeRule.onNodeWithText("No plan yet").performScrollTo().assertIsDisplayed()
        composeRule
            .onNodeWithText("Tap a class day above to add it to your plan.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Current totals: 51 / 60 periods attended").assertExists()
        composeRule
            .onNodeWithText("Simulation only — your attendance data is unchanged.")
            .assertExists()
    }

    @Test
    fun `sample plan renders in light theme`() {
        setPlan(darkTheme = false)
        assertSamplePlanContent()
    }

    @Test
    fun `sample plan renders in dark theme`() {
        setPlan(darkTheme = true)
        composeRule.onNodeWithText("Your 4-week plan").assertExists()
        composeRule.onNodeWithTag("plan-day-2026-01-13").assertExists()
        composeRule.onNodeWithText("No plan yet").performScrollTo().assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("Attendance 85.00 percent, target 75 percent")
            .assertExists()
    }

    @Test
    fun `planned state shows the projected result`() {
        setPlan(
            darkTheme = false,
            state = sampleState(
                planMarks = mapOf(
                    LocalDate.of(2026, 1, 13) to PlanDayMark.ATTENDED,
                    LocalDate.of(2026, 1, 14) to PlanDayMark.ABSENT,
                ),
            ),
        )
        composeRule.onNodeWithText("After your plan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Simulation").assertExists()
        composeRule.onNodeWithText("79.17%").assertExists()
        composeRule.onNodeWithText("-5.83%").assertExists()
        composeRule
            .onNodeWithText("1 day attended · 1 day absent · 12 periods over 2 days")
            .assertExists()
        composeRule.onNodeWithText("Projected totals: 57 / 72 periods attended").assertExists()
        composeRule.onNodeWithText("Meets the 75% target").assertExists()
        composeRule.onNodeWithText("Reset").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `planned shortfall state reports how far below target the plan ends`() {
        val everyClassDay = sampleState().calendar.days
            .filter { it.isInteractive }
            .associate { it.date!! to PlanDayMark.ABSENT }
        setPlan(darkTheme = false, state = sampleState(planMarks = everyClassDay))
        composeRule.onNodeWithText("25.00%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("-60.00%").assertExists()
        composeRule.onNodeWithText("50% short of the 75% target").assertExists()
        composeRule.onNodeWithText("Projected totals: 51 / 204 periods attended").assertExists()
    }

    @Test
    fun `tap marks attended and long press marks absent with haptic feedback`() {
        val attended = mutableListOf<LocalDate>()
        val absent = mutableListOf<LocalDate>()
        val haptic = RecordingHaptic()
        setPlan(
            darkTheme = false,
            actions = PlanActions(
                onMarkAttended = { attended += it },
                onMarkAbsent = { absent += it },
            ),
            haptic = haptic,
        )
        composeRule.onNodeWithTag("plan-day-2026-01-13").performScrollTo().performClick()
        composeRule.onNodeWithTag("plan-day-2026-01-14").performScrollTo().performTouchInput { longClick() }

        assertEquals(listOf(LocalDate.of(2026, 1, 13)), attended)
        assertEquals(listOf(LocalDate.of(2026, 1, 14)), absent)
        assertEquals(listOf(HapticFeedbackType.LongPress), haptic.types)
    }

    @Test
    fun `non-interactive days ignore taps and long presses`() {
        val attended = mutableListOf<LocalDate>()
        val absent = mutableListOf<LocalDate>()
        val haptic = RecordingHaptic()
        setPlan(
            darkTheme = false,
            actions = PlanActions(
                onMarkAttended = { attended += it },
                onMarkAbsent = { absent += it },
            ),
            haptic = haptic,
        )
        // Sunday is a non-working day, read-only in the planner.
        composeRule.onNodeWithTag("plan-day-2026-01-18").performScrollTo().performClick()
        composeRule.onNodeWithTag("plan-day-2026-01-18").performTouchInput { longClick() }

        assertTrue(attended.isEmpty())
        assertTrue(absent.isEmpty())
        assertTrue(haptic.types.isEmpty())
    }

    @Test
    fun `reset and edit target forward their actions`() {
        var resets = 0
        var edits = 0
        setPlan(
            darkTheme = false,
            state = sampleState(
                planMarks = mapOf(LocalDate.of(2026, 1, 13) to PlanDayMark.ATTENDED),
            ),
            actions = PlanActions(
                onResetPlan = { resets++ },
                onEditTarget = { edits++ },
            ),
        )
        composeRule.onNodeWithText("Reset").performScrollTo().performClick()
        composeRule.onNodeWithText("Edit target").performScrollTo().performClick()
        assertEquals(1, resets)
        assertEquals(1, edits)
    }

    @Test
    fun `edit target dialog shows current target presets field error and forwards actions`() {
        val dialog = PlanStateFactory.targetDialog(
            semester = SampleAttendance.snapshot(today, now).semester.copy(targetPercentage = 75.0),
            targetText = "80",
            errors = listOf("Target must be between 0 and 100."),
        )
        var typed = ""
        var preset = ""
        var saves = 0
        var dismisses = 0
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .notebookPaper(AttBotTheme.colors),
                ) {
                    EditTargetDialog(
                        state = dialog,
                        onTargetChange = { typed = it },
                        onSelectPreset = { preset = it },
                        onSave = { saves++ },
                        onDismiss = { dismisses++ },
                    )
                }
            }
        }
        composeRule.onNodeWithText("Edit target").assertIsDisplayed()
        composeRule.onNodeWithText("For Semester 5 · currently 75%").assertExists()
        composeRule.onNodeWithTag("field:Target percentage").assertExists()
        composeRule.onNodeWithText("Enter 0 to 100. Decimals like 77.5 are fine.").assertExists()
        composeRule.onNodeWithText("Quick pick").assertExists()
        composeRule.onNode(hasText("80%") and isSelectable()).assertIsSelected()
        composeRule.onNode(hasText("75%") and isSelectable()).assertIsNotSelected()
        composeRule.onNodeWithText("• Target must be between 0 and 100.").assertExists()

        composeRule.onNodeWithTag("field:Target percentage").performTextReplacement("77.5")
        assertEquals("77.5", typed)
        composeRule.onNode(hasText("85%") and isSelectable()).performClick()
        assertEquals("85", preset)
        composeRule.onNodeWithText("Save target").performClick()
        assertEquals(1, saves)
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, dismisses)
    }
}
