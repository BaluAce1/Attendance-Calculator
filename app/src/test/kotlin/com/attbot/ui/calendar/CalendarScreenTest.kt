package com.attbot.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidayType
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.ui.home.EditTodayDialog
import com.attbot.ui.home.EditTodayUiState
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Robolectric + Compose UI tests for the stateless Calendar screen (month grid, selected-day
 * detail, action visibility) and the "Edit day" dialog in light and dark themes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalendarScreenTest {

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

    private val semester = Semester(
        id = 1L,
        name = "Semester 5",
        startDate = LocalDate.of(2026, 1, 5),
        endDate = LocalDate.of(2026, 1, 31),
        isActive = true,
        trackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDayDefault = 6,
        usesWeeklyTimetable = false,
        targetPercentage = 75.0,
        workingDays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
        ),
        createdAt = now,
    )

    private val republicDay = Holiday(
        id = "in-national-2026-01-26",
        date = LocalDate.of(2026, 1, 26),
        name = "Republic Day",
        type = HolidayType.NATIONAL,
    )

    private val baseRecords = listOf(
        AttendanceRecord.present(1L, LocalDate.of(2026, 1, 5), 6, 6, now),
        AttendanceRecord.absent(1L, LocalDate.of(2026, 1, 6), 6, now),
        AttendanceRecord.present(1L, LocalDate.of(2026, 1, 7), 6, 3, now),
    )

    private fun state(
        selectedDate: LocalDate = today,
        records: List<AttendanceRecord> = baseRecords,
        holidays: List<Holiday> = listOf(republicDay),
    ): CalendarUiState = CalendarStateFactory.build(
        semester = semester,
        timetable = null,
        records = records,
        holidays = holidays,
        month = YearMonth.of(2026, 1),
        selectedDate = selectedDate,
        today = today,
    )

    private data class Actions(
        val onPreviousMonth: () -> Unit = {},
        val onNextMonth: () -> Unit = {},
        val onGoToToday: () -> Unit = {},
        val onSelectDate: (LocalDate) -> Unit = {},
        val onMarkPresent: () -> Unit = {},
        val onMarkAbsent: () -> Unit = {},
        val onEditDay: () -> Unit = {},
        val onNoClassOverride: () -> Unit = {},
        val onHolidayOverride: () -> Unit = {},
        val onClearDay: () -> Unit = {},
        val onOpenHolidays: () -> Unit = {},
    )

    private fun setCalendar(
        darkTheme: Boolean = false,
        state: CalendarUiState = state(),
        actions: Actions = Actions(),
    ) {
        composeRule.setContent {
            AttBotTheme(darkTheme = darkTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .notebookPaper(AttBotTheme.colors),
                ) {
                    CalendarScreen(
                        state = state,
                        onPreviousMonth = actions.onPreviousMonth,
                        onNextMonth = actions.onNextMonth,
                        onGoToToday = actions.onGoToToday,
                        onSelectDate = actions.onSelectDate,
                        onMarkPresent = actions.onMarkPresent,
                        onMarkAbsent = actions.onMarkAbsent,
                        onEditDay = actions.onEditDay,
                        onNoClassOverride = actions.onNoClassOverride,
                        onHolidayOverride = actions.onHolidayOverride,
                        onClearDay = actions.onClearDay,
                        onOpenHolidays = actions.onOpenHolidays,
                    )
                }
            }
        }
    }

    private fun assertCalendarContent() {
        // Header.
        composeRule.onNodeWithText("Calendar").assertIsDisplayed()
        composeRule.onNodeWithText("Semester 5").assertIsDisplayed()
        composeRule.onNodeWithText("5 Jan 2026 – 31 Jan 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Holidays").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous month").assertExists()
        composeRule.onNodeWithContentDescription("Next month").assertExists()

        // Month + Monday-first grid.
        composeRule.onNodeWithText("January 2026").assertIsDisplayed()
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { day ->
            composeRule.onNodeWithText(day).assertExists()
        }
        composeRule.onNodeWithTag("calendar-day-2026-01-01").assertExists()
        composeRule.onNodeWithTag("calendar-day-2026-01-12").assertExists()
        composeRule.onNodeWithTag("calendar-day-2026-01-31").assertExists()
        composeRule.onNodeWithContentDescription("Mon, 12 Jan 2026, Today, Unmarked").assertExists()
        composeRule.onNodeWithContentDescription("Mon, 26 Jan 2026, Holiday").assertExists()
        composeRule.onNodeWithContentDescription("Mon, 5 Jan 2026, Present").assertExists()
        composeRule.onNodeWithContentDescription("Tue, 6 Jan 2026, Absent").assertExists()
        composeRule.onNodeWithContentDescription("Wed, 7 Jan 2026, Present, partial").assertExists()
        composeRule.onNodeWithContentDescription("Sun, 11 Jan 2026, Non-working day").assertExists()
        composeRule.onNodeWithContentDescription("Fri, 2 Jan 2026, Outside semester").assertExists()
        composeRule.onNodeWithText("Back to today").performScrollTo().assertIsDisplayed()

        // Selected-day card for unmarked today ("Unmarked" also appears in the legend).
        composeRule.onNodeWithText("Monday, 12 January 2026").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Unmarked").assertCountEquals(2)
        composeRule.onNodeWithText("6 periods scheduled").assertExists()
        composeRule.onNodeWithText("Today · tap Present, Absent, or Edit.").assertExists()
        composeRule.onNodeWithContentDescription("Mark selected day present").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark selected day absent").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Edit selected day").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark selected day no class").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark selected day holiday").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Clear selected day mark").assertDoesNotExist()
    }

    @Test
    fun lightThemeShowsMonthGridAndSelectedDay() {
        setCalendar(darkTheme = false)
        assertCalendarContent()
    }

    @Test
    fun darkThemeShowsMonthGridAndSelectedDay() {
        setCalendar(darkTheme = true)
        assertCalendarContent()
    }

    @Test
    fun daySelectionNavigationAndHeaderActionsAreForwarded() {
        val calls = mutableListOf<String>()
        setCalendar(
            actions = Actions(
                onPreviousMonth = { calls += "prev" },
                onNextMonth = { calls += "next" },
                onGoToToday = { calls += "today" },
                onSelectDate = { calls += "select:$it" },
                onMarkPresent = { calls += "present" },
                onMarkAbsent = { calls += "absent" },
                onEditDay = { calls += "edit" },
                onNoClassOverride = { calls += "noclass" },
                onHolidayOverride = { calls += "holiday" },
                onOpenHolidays = { calls += "holidays" },
            ),
        )
        composeRule.onNodeWithContentDescription("Previous month").performClick()
        composeRule.onNodeWithContentDescription("Next month").performClick()
        composeRule.onNodeWithTag("calendar-day-2026-01-15").performClick()
        composeRule.onNodeWithText("Back to today").performScrollTo().performClick()
        composeRule.onNodeWithText("Holidays").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Mark selected day present").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Mark selected day absent").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Edit selected day").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Mark selected day no class").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Mark selected day holiday").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf(
                "prev", "next", "select:2026-01-15", "today", "holidays",
                "present", "absent", "edit", "noclass", "holiday",
            ),
            calls,
        )
    }

    @Test
    fun clearAffordanceAppearsForMarkedPastDayAndIsForwarded() {
        val calls = mutableListOf<String>()
        setCalendar(
            state = state(selectedDate = LocalDate.of(2026, 1, 5)),
            actions = Actions(onClearDay = { calls += "clear" }),
        )
        composeRule.onNodeWithText("Monday, 5 January 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Present · all 6 periods attended").assertExists()
        composeRule.onNodeWithText("Tap Edit to change periods attended.").assertExists()
        composeRule.onNodeWithText("Clear mark").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Clear selected day mark").performClick()
        composeRule.onNodeWithContentDescription("Edit selected day").assertExists()
        // A marked day no longer asks to mark it all-present/all-absent again.
        composeRule.onNodeWithContentDescription("Mark selected day present").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Mark selected day absent").assertDoesNotExist()
        composeRule.waitForIdle()
        assertEquals(listOf("clear"), calls)
    }

    @Test
    fun alreadyIncludedDayShowsNeutralPurpleCardWithClearOnly() {
        val marker = AttendanceRecord.alreadyIncluded(1L, today, now)
        val calls = mutableListOf<String>()
        setCalendar(
            state = state(records = baseRecords + marker, selectedDate = today),
            actions = Actions(
                onMarkPresent = { calls += "present" },
                onMarkAbsent = { calls += "absent" },
                onEditDay = { calls += "edit" },
                onClearDay = { calls += "clear" },
            ),
        )
        composeRule
            .onNodeWithContentDescription("Mon, 12 Jan 2026, Today, Already included")
            .assertExists()
        composeRule.onNodeWithText("Monday, 12 January 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("In your opening totals").assertExists()
        composeRule
            .onNodeWithText(
                "AttBot doesn't know if you were present or absent. This day is already in your setup totals.",
            )
            .assertExists()
        // Badge + legend swatch both say "Already included".
        composeRule.onAllNodesWithText("Already included").assertCountEquals(2)
        composeRule.onNodeWithText("Clear mark").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Clear selected day mark").performClick()

        // Already-included days never offer Present/Absent/Edit, but overrides stay available.
        listOf(
            "Mark selected day present",
            "Mark selected day absent",
            "Edit selected day",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description).assertDoesNotExist()
        }
        composeRule.onNodeWithContentDescription("Mark selected day no class")
            .performScrollTo()
            .assertExists()
        composeRule.onNodeWithContentDescription("Mark selected day holiday").assertExists()
        composeRule.waitForIdle()
        assertEquals(listOf("clear"), calls)
    }

    @Test
    fun holidaySelectedHidesInapplicableActions() {
        setCalendar(state = state(selectedDate = LocalDate.of(2026, 1, 26)))
        composeRule.onNodeWithText("Monday, 26 January 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Republic Day").assertExists()
        listOf(
            "Mark selected day present",
            "Mark selected day absent",
            "Edit selected day",
            "Mark selected day no class",
            "Mark selected day holiday",
            "Clear selected day mark",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description).assertDoesNotExist()
        }
    }

    @Test
    fun futureDayOffersOverridesButNotMarkingOrEditing() {
        setCalendar(state = state(selectedDate = LocalDate.of(2026, 1, 15)))
        composeRule.onNodeWithText("Thursday, 15 January 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Future class day.").assertExists()
        composeRule.onNodeWithContentDescription("Mark selected day present").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Mark selected day absent").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Edit selected day").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Clear selected day mark").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Mark selected day no class").performScrollTo().assertExists()
        composeRule.onNodeWithContentDescription("Mark selected day holiday").assertExists()
    }

    @Test
    fun restDayOffersNoMarkingOrOverrideActions() {
        setCalendar(state = state(selectedDate = LocalDate.of(2026, 1, 11)))
        composeRule.onNodeWithText("Sunday, 11 January 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sunday is a rest day").assertExists()
        composeRule.onNodeWithText("No classes are scheduled on Sundays in this semester.").assertExists()
        listOf(
            "Mark selected day present",
            "Mark selected day absent",
            "Edit selected day",
            "Mark selected day no class",
            "Mark selected day holiday",
            "Clear selected day mark",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description).assertDoesNotExist()
        }
    }

    @Test
    fun editDayDialogShowsPeriodChipsAndForwardsActions() {
        var toggled = -1
        var allPresent = 0
        var cleared = 0
        var saved = 0
        var dismissed = 0
        val editState = EditTodayUiState(
            isPeriodWise = true,
            totalPeriods = 6,
            selectedPeriods = setOf(1, 2, 3),
            dateLabel = "Mon, 12 Jan 2026",
            isExisting = false,
        )
        composeRule.setContent {
            AttBotTheme(darkTheme = true) {
                EditTodayDialog(
                    state = editState,
                    title = "Edit day",
                    onTogglePeriod = { toggled = it },
                    onSelectAll = { allPresent++ },
                    onClear = { cleared++ },
                    onSave = { saved++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText("Edit day").assertExists()
        composeRule.onNodeWithText("Mon, 12 Jan 2026").assertExists()
        composeRule.onNodeWithText("Tap a period to unselect it if you missed that class.").assertExists()
        composeRule.onNodeWithText("Period 1").assertIsSelected()
        composeRule.onNodeWithText("Period 3").assertIsSelected()
        composeRule.onNodeWithText("Period 4").assertIsNotSelected()
        composeRule.onNodeWithText("3 of 6 periods attended").assertExists()

        composeRule.onNodeWithText("Period 4").performClick()
        composeRule.onNodeWithText("All present").performClick()
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNodeWithText("Save attendance").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(4, toggled)
        assertEquals(1, allPresent)
        assertEquals(1, cleared)
        assertEquals(1, saved)
        assertEquals(1, dismissed)
    }
}
