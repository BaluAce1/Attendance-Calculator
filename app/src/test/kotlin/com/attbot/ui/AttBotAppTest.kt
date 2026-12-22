package com.attbot.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.runBlocking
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
 * End-to-end UI tests for the real app shell: onboarding saves and lands on Home, marking
 * today Present updates the gauge percentage, and the four bottom-bar tabs navigate.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AttBotAppTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var previousLocale: Locale
    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")
    private lateinit var graph: TestGraph

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        graph = TestGraph(FixedTimeProvider(today, now))
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
        graph.close()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 8_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun setApp(
        darkTheme: Boolean = false,
        openTodayEditRequest: Boolean = false,
        onOpenTodayEditConsumed: () -> Unit = {},
    ) {
        val startViewModel = graph.startViewModel()
        val onboardingViewModel = graph.onboardingViewModel()
        val homeViewModel = graph.homeViewModel()
        val calendarViewModel = graph.calendarViewModel()
        val holidaysViewModel = graph.holidaysViewModel()
        val planViewModel = graph.planViewModel()
        val settingsViewModel = graph.settingsViewModel()
        composeRule.setContent {
            AttBotTheme(darkTheme = darkTheme) {
                AttBotApp(
                    appStartViewModel = startViewModel,
                    onboardingViewModel = onboardingViewModel,
                    homeViewModel = homeViewModel,
                    calendarViewModel = calendarViewModel,
                    holidaysViewModel = holidaysViewModel,
                    planViewModel = planViewModel,
                    settingsViewModel = settingsViewModel,
                    openTodayEditRequest = openTodayEditRequest,
                    onOpenTodayEditConsumed = onOpenTodayEditConsumed,
                )
            }
        }
    }

    /** Seeds a completed onboarding state directly in the DB (as if onboarding was saved). */
    private fun seedSemester(
        name: String = "Semester 5",
        mode: TrackingMode = TrackingMode.PERIOD_WISE,
        periodsPerDay: Int = 6,
        openingAttended: Int = 0,
        openingConducted: Int = 0,
    ) {
        runBlocking {
            graph.semesterRepository.createActiveSemester(
                Semester(
                    id = 0L,
                    name = name,
                    startDate = LocalDate.of(2026, 1, 5),
                    endDate = LocalDate.of(2026, 1, 31),
                    isActive = true,
                    trackingMode = mode,
                    periodsPerDayDefault = if (mode == TrackingMode.DAY_WISE) 1 else periodsPerDay,
                    usesWeeklyTimetable = false,
                    targetPercentage = 75.0,
                    workingDays = setOf(
                        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
                    ),
                    createdAt = now,
                    openingAttendedPeriods = openingAttended,
                    openingConductedPeriods = openingConducted,
                ),
            )
            graph.settingsRepository.updateSettings {
                it.copy(onboardingCompleted = true, activeSemesterId = 1L)
            }
        }
    }

    @Test
    fun onboardingSavesAndLandsOnHome() {
        setApp()
        waitForText("Let's set up your semester")
        composeRule.onNodeWithText("AttBot").assertIsDisplayed()

        // Defaults are valid: save straight away.
        composeRule.onNodeWithText("Start tracking").performScrollTo().performClick()

        // Landed on real Home (no sample chip) with the newly created semester and empty gauge.
        waitForText("Present")
        composeRule.onNodeWithText("Semester 1").assertExists()
        composeRule.onNodeWithText("No classes yet").assertExists()
        composeRule.onNodeWithText("Sample preview").assertDoesNotExist()
        composeRule.onNodeWithText("Present").performScrollTo().assertIsEnabled()
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsSelected()

        val settings = runBlocking { graph.settingsRepository.getSettings() }
        assertTrue(settings.onboardingCompleted)
        val stored = runBlocking { graph.semesterRepository.getActiveSemester() }
        assertEquals("Semester 1", stored?.name)
        assertEquals(TrackingMode.PERIOD_WISE, stored?.trackingMode)
        assertEquals(6, stored?.periodsPerDayDefault)
    }

    @Test
    fun onboardingDayWiseSelectionIsPersisted() {
        setApp()
        waitForText("Let's set up your semester")
        composeRule.onNodeWithText("Day-wise").performScrollTo().performClick()
        composeRule.onNodeWithText("Start tracking").performScrollTo().performClick()
        waitForText("Day-wise · counted in days")
        composeRule.onNodeWithText("Semester 1").assertExists()
        val stored = runBlocking { graph.semesterRepository.getActiveSemester() }
        assertEquals(TrackingMode.DAY_WISE, stored?.trackingMode)
        assertEquals(1, stored?.periodsPerDayDefault)
    }

    @Test
    fun markTodayPresentUpdatesPercentageOnHome() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNodeWithText("No classes yet").assertExists()
        composeRule.onNodeWithContentDescription("Attendance not started, target 75 percent").assertExists()

        composeRule.onNodeWithText("Present").performScrollTo().performClick()

        waitForText("100.00")
        composeRule.onNodeWithText("Safe").assertExists()
        composeRule.onNodeWithText("6 / 6 periods attended").assertExists()
        composeRule.onNodeWithText("You marked today present.").assertExists()
        // Marking collapses the mark buttons; only the corner Edit button remains.
        composeRule.onNodeWithText("How was today?").assertDoesNotExist()
        composeRule.onNodeWithText("Present").assertDoesNotExist()
        composeRule.onNodeWithText("Absent").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").performScrollTo().assertExists()

        // The persisted summary agrees with the UI (single transaction recompute).
        val summary = runBlocking { graph.attendanceRepository.getSummary(1L) }
        assertEquals(6, summary?.attendedPeriods)
        assertEquals(6, summary?.conductedPeriods)
        assertEquals(100.0, summary?.attendancePercent)
    }

    @Test
    fun partialMarkingDialogDefaultsAllSelectedAndSavesChosenPeriods() {
        seedSemester()
        setApp()
        waitForText("How was today?")

        composeRule.onNodeWithText("Edit").performScrollTo().performClick()
        waitForText("Save attendance")
        // All 6 period chips start selected.
        composeRule.onNodeWithText("All 6 periods attended").assertExists()
        for (period in 1..6) {
            composeRule.onNodeWithText("Period $period").assertIsSelected()
        }
        // Unselect periods 5 and 6 -> 4/6 attended = 66.67%.
        composeRule.onNodeWithText("Period 5").performClick()
        composeRule.onNodeWithText("Period 6").performClick()
        composeRule.onNodeWithText("4 of 6 periods attended").assertExists()
        composeRule.onNodeWithText("Save attendance").performClick()

        waitForText("66.67")
        composeRule.onNodeWithText("4 / 6 periods attended").assertExists()
        composeRule.onNodeWithText("Below target").assertExists()
        composeRule.onNodeWithText("Save attendance").assertDoesNotExist()
        // After saving, the Today card shows the partial mark as present, with only Edit.
        composeRule.onNodeWithText("You marked today present.").assertExists()
        composeRule.onNodeWithText("Present").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").performScrollTo().assertExists()

        val record = runBlocking { graph.attendanceRepository.getRecord(1L, today) }
        assertEquals(4, record?.periodsPresent)
        assertEquals(6, record?.periodsTotal)
        assertTrue(record?.isPartial == true)
    }

    @Test
    fun markTodayAbsentLowersPercentageAndUndoRestores() {
        seedSemester(openingAttended = 6, openingConducted = 6)
        setApp()
        waitForText("100.00")
        composeRule.onNodeWithText("Absent").performScrollTo().performClick()
        waitForText("50.00")
        composeRule.onNodeWithText("Below target").assertExists()
        composeRule.onNodeWithText("6 / 12 periods attended").assertExists()
        composeRule.onNodeWithText("You marked today absent.").assertExists()
        composeRule.onNodeWithText("Present").assertDoesNotExist()
        composeRule.onNodeWithText("Absent").assertDoesNotExist()

        composeRule.onNodeWithText("Undo").performScrollTo().performClick()
        waitForText("100.00")
        composeRule.onNodeWithText("No classes yet").assertDoesNotExist()
        composeRule.onNodeWithText("6 / 6 periods attended").assertExists()
        // Undo removes today's record, so the ask + Present/Absent buttons return.
        composeRule.onNodeWithText("How was today?").performScrollTo().assertExists()
        composeRule.onNodeWithText("Present").performScrollTo().assertExists()
        composeRule.onNodeWithText("Absent").performScrollTo().assertExists()
    }

    @Test
    fun widgetPencilRequestOpensTodaysEditDialogOnce() {
        seedSemester()
        var consumed = 0
        setApp(openTodayEditRequest = true, onOpenTodayEditConsumed = { consumed++ })
        waitForText("Save attendance")
        composeRule.onNodeWithText("All 6 periods attended").assertExists()
        assertEquals(1, consumed)
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("How was today?").performScrollTo().assertIsDisplayed()
        assertEquals(1, consumed)
    }

    @Test
    fun allTabsNavigateAndReturnHome() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsSelected()

        composeRule.onNode(hasText("Calendar") and isSelectable()).performClick()
        waitForText("January 2026")
        composeRule.onNodeWithText("Arrives in Phase 3").assertDoesNotExist()
        composeRule.onAllNodesWithText("Calendar").assertCountEquals(2) // screen title + tab label
        composeRule.onNodeWithText("Back to today").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Calendar") and isSelectable()).assertIsSelected()
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsNotSelected()

        composeRule.onNode(hasText("Plan") and isSelectable()).performClick()
        waitForText("Your 4-week plan")
        composeRule.onNodeWithText("No plan yet").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("No classes yet").assertExists()
        composeRule.onNode(hasText("Plan") and isSelectable()).assertIsSelected()

        composeRule.onNode(hasText("Settings") and isSelectable()).performClick()
        waitForText("Daily reminders")
        composeRule.onNodeWithText("Arrives across Phases 5+").assertDoesNotExist()
        composeRule.onNodeWithText("Turn on reminders").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Settings") and isSelectable()).assertIsSelected()

        composeRule.onNode(hasText("Home") and isSelectable()).performClick()
        composeRule.waitForIdle()
        waitForText("Semester 5")
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsSelected()
    }

    @Test
    fun homeCalendarIconOpensCalendarTab() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNodeWithContentDescription("Open calendar").performClick()
        waitForText("January 2026")
        composeRule.onNodeWithText("Arrives in Phase 3").assertDoesNotExist()
        composeRule.onNodeWithText("Back to today").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Calendar") and isSelectable()).assertIsSelected()
    }

    @Test
    fun calendarHolidaysButtonOpensManagementAndBackReturns() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNode(hasText("Calendar") and isSelectable()).performClick()
        waitForText("January 2026")

        composeRule.onNodeWithText("Holidays").performClick()
        waitForText("Add custom holiday")
        composeRule.onNodeWithText("Holidays").assertIsDisplayed()
        composeRule.onNode(hasText("Calendar") and isSelectable()).assertIsSelected()

        composeRule.onNodeWithContentDescription("Back to calendar").performClick()
        waitForText("January 2026")
        composeRule.onNodeWithText("Back to today").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsOptInTogglesAndEditsReminderTimeThroughRealApp() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNode(hasText("Settings") and isSelectable()).performClick()
        waitForText("Turn on reminders")
        graph.reminderScheduler.clear()

        composeRule.onNodeWithText("Turn on reminders").performScrollTo().performClick()
        waitForText("Morning reminder")
        composeRule.onNodeWithText("On").assertExists()
        assertTrue(graph.settingsRepository.current.notificationsAsked)
        val afterOptIn = graph.reminderScheduler.syncCalls.last()
        assertTrue(afterOptIn.second)
        assertEquals(8 * 60, afterOptIn.first.morningReminderMinuteOfDay)

        composeRule.onNodeWithContentDescription("Change morning reminder time, currently 8:00 AM")
            .performScrollTo()
            .performClick()
        waitForText("Morning reminder time")
        composeRule.onNodeWithContentDescription("Hour later").performClick()
        composeRule.onNodeWithContentDescription("Minute later").performClick()
        composeRule.onNodeWithText("9:05 AM").assertExists()
        composeRule.onNodeWithText("Save time").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Save time").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithContentDescription("Change morning reminder time, currently 9:05 AM")
            .performScrollTo()
            .assertExists()
        assertEquals(9 * 60 + 5, graph.settingsRepository.current.morningReminderMinuteOfDay)
        assertEquals(9 * 60 + 5, graph.reminderScheduler.syncCalls.last().first.morningReminderMinuteOfDay)

        composeRule.onNodeWithContentDescription("Evening reminder").performScrollTo().performClick()
        composeRule.waitUntil(5_000) { !graph.settingsRepository.current.eveningReminderEnabled }
        assertEquals(false, graph.reminderScheduler.syncCalls.last().first.eveningReminderEnabled)
    }

    @Test
    fun tappingSelectedTabIsANoOp() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNode(hasText("Home") and isSelectable()).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Semester 5").assertExists()
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsSelected()
    }

    @Test
    fun tappingHomeWhileOnHomeScrollsBackToTop() {
        seedSemester()
        setApp()
        waitForText("Present")
        // Scroll deep into Home, then tap the Home tab: it should return to the hero card
        // instead of being swallowed as an already-selected no-op.
        composeRule.onNodeWithText("Classes left").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Home") and isSelectable()).performClick()
        composeRule.waitUntil(timeoutMillis = 8_000) {
            runCatching {
                composeRule.onNodeWithText("Semester 5").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsSelected()
    }

    @Test
    fun homeTabFromHolidaysReturnsHome() {
        seedSemester()
        setApp()
        waitForText("Present")
        composeRule.onNode(hasText("Calendar") and isSelectable()).performClick()
        waitForText("January 2026")
        composeRule.onNodeWithText("Holidays").performClick()
        waitForText("Add custom holiday")

        composeRule.onNode(hasText("Home") and isSelectable()).performClick()
        composeRule.waitForIdle()
        waitForText("Semester 5")
        composeRule.onNode(hasText("Home") and isSelectable()).assertIsSelected()
        // The deep Holidays stack must be gone, not merely covered during a transition.
        composeRule.onNodeWithText("Add custom holiday").assertDoesNotExist()
        composeRule.onNodeWithText("Holidays").assertDoesNotExist()
    }

    @Test
    fun navigationShellWorksInDarkTheme() {
        seedSemester()
        setApp(darkTheme = true)
        waitForText("Present")
        composeRule.onNode(hasText("Calendar") and isSelectable()).performClick()
        waitForText("January 2026")
        composeRule.onNodeWithText("Arrives in Phase 3").assertDoesNotExist()
        composeRule.onNode(hasText("Home") and isSelectable()).performClick()
        composeRule.waitForIdle()
        waitForText("Semester 5")
    }
}
