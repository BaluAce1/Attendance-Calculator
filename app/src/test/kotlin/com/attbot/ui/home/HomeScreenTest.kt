package com.attbot.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.attbot.core.designsystem.component.RobotMood
import com.attbot.core.designsystem.component.AttendanceGauge
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.Motion
import com.attbot.data.sample.SampleAttendance
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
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
 * Robolectric + Compose UI tests for the stateless Home screen and the Edit Today dialog in
 * both light and dark themes. Runs on the JVM (no emulator required).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    private fun sampleState(isSamplePreview: Boolean = false): HomeUiState {
        val today = LocalDate.of(2026, 1, 12) // Monday
        val now = Instant.parse("2026-01-12T08:00:00Z")
        val snapshot = SampleAttendance.snapshot(today, now)
        return HomeStateFactory.build(
            semester = snapshot.semester,
            timetable = snapshot.timetable,
            records = snapshot.records,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
            isSamplePreview = isSamplePreview,
        )
    }

    private fun setHome(darkTheme: Boolean, state: HomeUiState = sampleState(), actions: HomeActions = HomeActions()) {
        composeRule.setContent {
            AttBotTheme(darkTheme = darkTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .notebookPaper(AttBotTheme.colors),
                ) {
                    HomeScreen(
                        state = state,
                        onOpenCalendar = actions.onOpenCalendar,
                        onMarkPresent = actions.onMarkPresent,
                        onMarkAbsent = actions.onMarkAbsent,
                        onMarkAlreadyIncluded = actions.onMarkAlreadyIncluded,
                        onClearToday = actions.onClearToday,
                        onEditToday = actions.onEditToday,
                        onUndo = actions.onUndo,
                    )
                }
            }
        }
    }

    private data class HomeActions(
        val onOpenCalendar: () -> Unit = {},
        val onMarkPresent: () -> Unit = {},
        val onMarkAbsent: () -> Unit = {},
        val onMarkAlreadyIncluded: () -> Unit = {},
        val onClearToday: () -> Unit = {},
        val onEditToday: () -> Unit = {},
        val onUndo: () -> Unit = {},
    )

    private fun assertSampleHomeContent() {
        // Header.
        composeRule.onNodeWithText("AttBot").assertIsDisplayed()
        composeRule.onNodeWithText("Monday, 12 January").assertIsDisplayed()

        // Hero card: semester, target, gauge value + status chip + attended/needed lines.
        composeRule.onNodeWithText("Semester 5").assertExists()
        composeRule.onNodeWithText("Period-wise · 6 periods/day").assertExists()
        composeRule.onNodeWithText("Target 75%").assertExists()
        // The gauge shows the big number and a smaller "%" as separate text nodes.
        composeRule.onNodeWithText("85.00").assertExists()
        composeRule.onNodeWithText("Safe").assertExists()
        composeRule.onNodeWithText("51 / 60 periods attended").assertExists()
        composeRule.onNodeWithText("Target 75% reached — nothing needed.").assertExists()
        // The gauge exposes an accessible description of the value + target.
        composeRule
            .onNodeWithContentDescription("Attendance 85.00 percent, target 75 percent")
            .assertExists()
        // The robot mascot reacts to the 85% band.
        composeRule.onNodeWithContentDescription("AttBot buddy: confident").assertExists()
        // The reach/outlook line at the bottom was removed.
        composeRule.onNodeWithText("With perfect attendance from here", substring = true).assertDoesNotExist()

        // Sample preview notice is NOT part of the real screen.
        composeRule.onNodeWithText("Sample preview").assertDoesNotExist()
        composeRule.onNodeWithText("You're looking at sample data").assertDoesNotExist()

        // The single Today card asks how today went; Edit lives in its top-right corner.
        composeRule.onNodeWithText("How was today?").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Next up: today · 6 periods").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Present").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Absent").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Edit").performScrollTo().assertIsDisplayed().assertIsEnabled()
        // The sample fixture has no opening totals, so the quiet "Already included" choice is not
        // offered (it only appears when onboarding totals could already contain today).
        composeRule.onNodeWithText("Already included").assertDoesNotExist()

        // Flat "This semester" stats; the duplicate Attended tile is gone.
        composeRule.onNodeWithText("This semester").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Attended").assertDoesNotExist()
        composeRule.onNodeWithText("8 periods").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("≈ 1 day + 2 periods").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0 periods").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("One class at a time", substring = true).assertDoesNotExist()

        // What-if card.
        composeRule.onNodeWithText("What if... the next 6 periods?").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("86.36%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+1.36%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("77.27%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("-7.73%").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lightThemeShowsStyledHome() {
        setHome(darkTheme = false)
        assertSampleHomeContent()
    }

    @Test
    fun darkThemeShowsStyledHome() {
        setHome(darkTheme = true)
        assertSampleHomeContent()
    }

    @Test
    fun calendarOpenMarkAndEditButtonsInvokeCallbacks() {
        var opened = 0
        var present = 0
        var absent = 0
        var edit = 0
        setHome(
            darkTheme = false,
            actions = HomeActions(
                onOpenCalendar = { opened++ },
                onMarkPresent = { present++ },
                onMarkAbsent = { absent++ },
                onEditToday = { edit++ },
            ),
        )
        composeRule.onNodeWithContentDescription("Open calendar").performClick()
        composeRule.onNodeWithText("Present").performScrollTo().performClick()
        composeRule.onNodeWithText("Absent").performScrollTo().performClick()
        composeRule.onNodeWithText("Edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, opened)
        assertEquals(1, present)
        assertEquals(1, absent)
        assertEquals(1, edit)
    }

    @Test
    fun undoInsideTodayCardInvokesUndo() {
        var undone = 0
        val state = sampleState().copy(undo = UndoUi("Marked today present"))
        setHome(
            darkTheme = false,
            state = state,
            actions = HomeActions(onUndo = { undone++ }),
        )
        composeRule.onNodeWithText("Marked today present").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, undone)
        // There is no separate dismiss control / extra banner window anymore.
        composeRule.onNodeWithContentDescription("Dismiss undo").assertDoesNotExist()
    }

    private fun stateWithOpeningTotals(
        today: LocalDate = LocalDate.of(2026, 1, 12),
        extraRecords: List<AttendanceRecord> = emptyList(),
        undo: UndoUi? = null,
    ): HomeUiState {
        val now = Instant.parse("2026-01-12T08:00:00Z")
        val snapshot = SampleAttendance.snapshot(today, now)
        return HomeStateFactory.build(
            semester = snapshot.semester.copy(
                openingAttendedPeriods = 10,
                openingConductedPeriods = 20,
            ),
            timetable = snapshot.timetable,
            records = snapshot.records + extraRecords,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
            undo = undo,
        )
    }

    @Test
    fun alreadyIncludedChoiceShowsWithOpeningTotalsAndInvokesCallback() {
        var alreadyIncluded = 0
        var present = 0
        var absent = 0
        var edit = 0
        setHome(
            darkTheme = false,
            state = stateWithOpeningTotals(),
            actions = HomeActions(
                onMarkPresent = { present++ },
                onMarkAbsent = { absent++ },
                onMarkAlreadyIncluded = { alreadyIncluded++ },
                onEditToday = { edit++ },
            ),
        )
        composeRule.onNodeWithText("How was today?").performScrollTo().assertIsDisplayed()
        // All three choices coexist: Present, Absent, the corner Edit, and the quiet third option.
        composeRule.onNodeWithText("Present").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Absent").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Edit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Already included").performScrollTo().assertIsDisplayed()
        composeRule
            .onNodeWithText(
                "If your setup totals already include today, mark it here so it isn't counted twice.",
            )
            .assertExists()
        composeRule.onNodeWithContentDescription("Mark today as already included").performClick()
        composeRule.onNodeWithText("Present").performScrollTo().performClick()
        composeRule.onNodeWithText("Absent").performScrollTo().performClick()
        composeRule.onNodeWithText("Edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, alreadyIncluded)
        assertEquals(1, present)
        assertEquals(1, absent)
        assertEquals(1, edit)
    }

    @Test
    fun alreadyIncludedTodayReplacesEditWithClearAndHidesMarkActions() {
        val today = LocalDate.of(2026, 1, 12)
        val now = Instant.parse("2026-01-12T08:00:00Z")
        val marker = AttendanceRecord.alreadyIncluded(SampleAttendance.SEMESTER_ID, today, now)
        var cleared = 0
        setHome(
            darkTheme = true,
            state = stateWithOpeningTotals(
                today = today,
                extraRecords = listOf(marker),
                undo = UndoUi("Marked today as already included"),
            ),
            actions = HomeActions(onClearToday = { cleared++ }),
        )
        composeRule.onNodeWithText("Already included in your opening totals.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Next class: Tue, 13 Jan · 6 periods")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Present").assertDoesNotExist()
        composeRule.onNodeWithText("Absent").assertDoesNotExist()
        composeRule.onNodeWithText("Already included").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("Clear").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithContentDescription("Clear today already included mark").performClick()
        // The inline Undo row still lives inside the Today card.
        composeRule.onNodeWithText("Marked today as already included").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
        assertEquals(1, cleared)
    }

    @Test
    fun markedTodayCollapsesQuickActionsToEditOnly() {
        val today = LocalDate.of(2026, 1, 12)
        val now = Instant.parse("2026-01-12T08:00:00Z")
        val snapshot = SampleAttendance.snapshot(today, now)
        val marked = snapshot.records + AttendanceRecord.present(
            semesterId = SampleAttendance.SEMESTER_ID,
            date = today,
            periodsTotal = SampleAttendance.PERIODS_PER_DAY,
            periodsPresent = SampleAttendance.PERIODS_PER_DAY,
            updatedAt = now,
        )
        val state = HomeStateFactory.build(
            semester = snapshot.semester,
            timetable = snapshot.timetable,
            records = marked,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
        )
        setHome(darkTheme = false, state = state)
        // Merged Today card: status headline, no mark buttons, Edit stays in the corner.
        composeRule.onNodeWithText("You marked today present.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Present").assertDoesNotExist()
        composeRule.onNodeWithText("Absent").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").performScrollTo().assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun noClassTodayShowsNoMarkOrEditActions() {
        val today = LocalDate.of(2026, 1, 11) // Sunday
        val now = Instant.parse("2026-01-11T08:00:00Z")
        val snapshot = SampleAttendance.snapshot(today, now)
        val state = HomeStateFactory.build(
            semester = snapshot.semester,
            timetable = snapshot.timetable,
            records = snapshot.records,
            enabledHolidayDates = snapshot.enabledHolidayDates,
            today = today,
            now = now,
        )
        setHome(darkTheme = false, state = state)
        composeRule.onNodeWithText("No classes today — enjoy the break.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Present").assertDoesNotExist()
        composeRule.onNodeWithText("Absent").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
    }

    @Test
    fun editTodayDialogStartsWithAllPeriodsSelectedAndSavesToggledSelection() {
        var toggled: Int? = null
        var saved = 0
        var dismissed = 0
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                EditTodayDialog(
                    state = EditTodayUiState(
                        isPeriodWise = true,
                        totalPeriods = 6,
                        selectedPeriods = setOf(1, 2, 3, 4, 5, 6),
                        dateLabel = "Today · Mon, 12 Jan",
                        isExisting = false,
                    ),
                    onTogglePeriod = { toggled = it },
                    onSelectAll = {},
                    onClear = {},
                    onSave = { saved++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText("Edit today").assertIsDisplayed()
        composeRule.onNodeWithText("All 6 periods attended").assertIsDisplayed()
        composeRule.onNodeWithText("Period 5").performClick()
        composeRule.onNodeWithText("Save attendance").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(5, toggled)
        assertEquals(1, saved)
        assertEquals(1, dismissed)
    }

    @Test
    fun editTodayDialogShowsPartialCountAndDayWiseLabel() {
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                EditTodayDialog(
                    state = EditTodayUiState(
                        isPeriodWise = true,
                        totalPeriods = 6,
                        selectedPeriods = setOf(1, 2, 3, 4),
                        dateLabel = "Today · Mon, 12 Jan",
                        isExisting = false,
                    ),
                    onTogglePeriod = {},
                    onSelectAll = {},
                    onClear = {},
                    onSave = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("4 of 6 periods attended").assertIsDisplayed()
        composeRule.onNodeWithText("4 / 6").assertDoesNotExist()
    }

    @Test
    fun beachMoodMascotIsShownWhenAttendanceIsHigh() {
        setHome(darkTheme = false, state = sampleState().copy(robotMood = RobotMood.BEACH))
        composeRule.onNodeWithContentDescription("AttBot buddy: chilling at the beach").assertExists()
    }

    @Test
    fun gaugeCountsUpToNewPercentageInsteadOfJumping() {
        var percent by mutableStateOf(10.0)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                AttendanceGauge(
                    percent = percent,
                    targetPercent = 75.0,
                    level = AttendanceLevel.GREEN,
                    statusLabel = "Safe",
                    hasData = true,
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("10.00").assertExists()

        composeRule.runOnIdle { percent = 50.0 }
        composeRule.mainClock.advanceTimeByFrame() // recompose with the new target
        // The displayed number has not snapped to the new target on the first frame...
        composeRule.onNodeWithText("50.00").assertDoesNotExist()
        // ...and only reaches it once the slow sweep/count-up animation has run.
        composeRule.mainClock.advanceTimeBy(Motion.gaugeSweepMillis.toLong() + 200L)
        composeRule.onNodeWithText("50.00").assertExists()
    }

    @Test
    fun dayWiseEditDialogUsesPresentChip() {
        composeRule.setContent {
            AttBotTheme(darkTheme = true) {
                EditTodayDialog(
                    state = EditTodayUiState(
                        isPeriodWise = false,
                        totalPeriods = 1,
                        selectedPeriods = setOf(1),
                        dateLabel = "Today · Mon, 12 Jan",
                        isExisting = false,
                    ),
                    onTogglePeriod = {},
                    onSelectAll = {},
                    onClear = {},
                    onSave = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("Present").assertIsDisplayed()
        composeRule.onNodeWithText("Present for the day").assertIsDisplayed()
        assertTrue(true)
    }
}
