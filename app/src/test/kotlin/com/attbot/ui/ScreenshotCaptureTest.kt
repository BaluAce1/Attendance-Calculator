package com.attbot.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.attbot.core.designsystem.component.RobotBuddy
import com.attbot.core.designsystem.component.RobotMood
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.data.sample.SampleAttendance
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real UI off-device (Robolectric native graphics) by drawing the activity's view
 * hierarchy into a software bitmap, and writes PNGs to `app/build/outputs/screenshots/` for
 * visual review of onboarding, real Home and calendar in light and dark themes.
 *
 * (Compose's `captureToImage()` waits for a hardware frame callback that Robolectric never
 * delivers, so we draw the decor view directly instead.)
 *
 * Not an assertion test — failures here never affect app correctness, but a successful run
 * doubles as a full-render smoke test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h1520dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotCaptureTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 1, 12) // Monday
    private val now = Instant.parse("2026-01-12T08:00:00Z")

    private fun capture(name: String, windowView: android.view.View? = null) {
        composeRule.waitForIdle()
        val view = windowView ?: composeRule.activity.window.decorView
        if (view.width > 0 && view.height > 0) {
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(view.width, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(view.height, android.view.View.MeasureSpec.EXACTLY),
            )
            view.layout(view.left, view.top, view.right, view.bottom)
        } else {
            val root = composeRule.activity.window.decorView
            val width = if (root.width > 0) root.width else 780
            val height = if (root.height > 0) root.height else 3040
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, width, height)
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        val file = File(dir, "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("SCREENSHOT_SAVED ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private fun captureDialog(name: String) {
        composeRule.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        checkNotNull(dialog) { "No dialog window to capture" }
        val dialogView = dialog.window?.decorView
        checkNotNull(dialogView) { "Dialog has no decor view" }
        // Draw the dialog's own window (Compose Dialog lives in a separate window, not the activity).
        capture(name, windowView = dialogView)
    }

    @Test
    fun captureOnboardingLightAndDark() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        val graph = TestGraph(FixedTimeProvider(today, now))
        try {
            var dark by mutableStateOf(false)
            val startViewModel = graph.startViewModel()
            val onboardingViewModel = graph.onboardingViewModel()
            val homeViewModel = graph.homeViewModel()
            val calendarViewModel = graph.calendarViewModel()
            val holidaysViewModel = graph.holidaysViewModel()
            val planViewModel = graph.planViewModel()
            val settingsViewModel = graph.settingsViewModel()
            composeRule.setContent {
                AttBotTheme(darkTheme = dark) {
                    AttBotApp(
                        appStartViewModel = startViewModel,
                        onboardingViewModel = onboardingViewModel,
                        homeViewModel = homeViewModel,
                        calendarViewModel = calendarViewModel,
                        holidaysViewModel = holidaysViewModel,
                        planViewModel = planViewModel,
                        settingsViewModel = settingsViewModel,
                    )
                }
            }
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Let's set up your semester").fetchSemanticsNodes().isNotEmpty()
            }
            capture("onboarding-light")
            composeRule.runOnIdle { dark = true }
            capture("onboarding-dark")

            // Scroll to the bottom to capture the period/weekly/state sections next.
            composeRule.runOnIdle { dark = false }
            composeRule.onNodeWithText("Start tracking").performScrollTo()
            composeRule.waitForIdle()
            capture("onboarding-bottom-light")
        } finally {
            graph.close()
            Locale.setDefault(previous)
        }
    }

    @Test
    fun captureRealHomeLightDarkAndCalendar() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        val graph = TestGraph(FixedTimeProvider(today, now))
        try {
            // Seed the same "Semester 5" scenario as the sample snapshot through real repositories.
            val snapshot = SampleAttendance.snapshot(today, now)
            runBlocking {
                val id = graph.semesterRepository.createActiveSemester(snapshot.semester.copy(id = 0))
                require(id == SampleAttendance.SEMESTER_ID)
                snapshot.records.forEach { record ->
                    graph.attendanceRepository.saveRecord(record.copy(semesterId = id))
                }
                graph.settingsRepository.updateSettings {
                    it.copy(onboardingCompleted = true, activeSemesterId = id)
                }
            }
            var dark by mutableStateOf(false)
            val startViewModel = graph.startViewModel()
            val onboardingViewModel = graph.onboardingViewModel()
            val homeViewModel = graph.homeViewModel()
            val calendarViewModel = graph.calendarViewModel()
            val holidaysViewModel = graph.holidaysViewModel()
            val planViewModel = graph.planViewModel()
            val settingsViewModel = graph.settingsViewModel()
            composeRule.setContent {
                AttBotTheme(darkTheme = dark) {
                    AttBotApp(
                        appStartViewModel = startViewModel,
                        onboardingViewModel = onboardingViewModel,
                        homeViewModel = homeViewModel,
                        calendarViewModel = calendarViewModel,
                        holidaysViewModel = holidaysViewModel,
                        planViewModel = planViewModel,
                        settingsViewModel = settingsViewModel,
                    )
                }
            }
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("85.00").fetchSemanticsNodes().isNotEmpty()
            }
            capture("home-light")

            composeRule.runOnIdle { dark = true }
            capture("home-dark")

            composeRule.runOnIdle { dark = false }
            composeRule.onNode(hasText("Calendar") and isSelectable()).performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("January 2026").fetchSemanticsNodes().isNotEmpty()
            }
            capture("calendar-light")

            composeRule.runOnIdle { dark = true }
            capture("calendar-dark")

            // Real bundled holiday (Republic Day) selected in the month grid.
            composeRule.runOnIdle { dark = false }
            composeRule.onNodeWithTag("calendar-day-2026-01-26").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Monday, 26 January 2026").fetchSemanticsNodes().isNotEmpty()
            }
            capture("calendar-holiday-selected-light")

            // A day that already has a counted mark: primary actions are Edit + Clear mark.
            composeRule.onNodeWithTag("calendar-day-2026-01-09").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Friday, 9 January 2026").fetchSemanticsNodes().isNotEmpty()
            }
            capture("calendar-marked-selected-light")

            // Holidays management list + add-custom dialog.
            composeRule.onNodeWithText("Holidays").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Add custom holiday").fetchSemanticsNodes().isNotEmpty()
            }
            capture("holidays-light")
            composeRule.runOnIdle { dark = true }
            capture("holidays-dark")
            composeRule.onNodeWithText("Add custom holiday").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Save holiday").fetchSemanticsNodes().isNotEmpty()
            }
            captureDialog("add-holiday-dark")
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.onNodeWithContentDescription("Back to calendar").performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("January 2026").fetchSemanticsNodes().isNotEmpty()
            }

            // Partial-marking dialog (all periods preselected by default), captured from its window.
            composeRule.onNode(hasText("Home") and isSelectable()).performClick()
            composeRule.onNodeWithText("Edit").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Save attendance").fetchSemanticsNodes().isNotEmpty()
            }
            captureDialog("edit-today-dark")
            composeRule.onNodeWithText("Period 5").performClick()
            captureDialog("edit-today-dark-partial")
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()

            // Marked-today state: the merged Today card with status and the corner Edit button.
            composeRule.runOnIdle { dark = false }
            composeRule.onNodeWithText("Present").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("You marked today present.").fetchSemanticsNodes().isNotEmpty()
            }
            capture("home-marked-light")

            // Plan tab: compact standing hero, rolling 4-week planning calendar, simulation result.
            composeRule.runOnIdle { dark = false }
            composeRule.onNode(hasText("Plan") and isSelectable()).performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Your 4-week plan").fetchSemanticsNodes().isNotEmpty()
            }
            capture("plan-light")
            composeRule.runOnIdle { dark = true }
            capture("plan-dark")
            composeRule.runOnIdle { dark = false }
            // Compose a hypothetical burst: attend 2, bunk 1, attend 1. Nothing is persisted.
            composeRule.onNodeWithTag("plan-day-2026-01-13").performScrollTo().performClick()
            composeRule.onNodeWithTag("plan-day-2026-01-14").performScrollTo().performClick()
            composeRule.onNodeWithTag("plan-day-2026-01-15").performScrollTo()
                .performTouchInput { longClick() }
            composeRule.onNodeWithTag("plan-day-2026-01-16").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("After your plan").fetchSemanticsNodes().isNotEmpty()
            }
            capture("plan-simulated-light")
            composeRule.onNodeWithText("Edit target").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Save target").fetchSemanticsNodes().isNotEmpty()
            }
            captureDialog("edit-target-light")
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()

            // Settings (Phase 5): opt-in state, enabled state, time dialog and blocked banner.
            composeRule.runOnIdle { dark = false }
            composeRule.onNode(hasText("Settings") and isSelectable()).performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Daily reminders").fetchSemanticsNodes().isNotEmpty()
            }
            capture("settings-off-light")
            composeRule.runOnIdle { dark = true }
            capture("settings-off-dark")
            composeRule.runOnIdle { dark = false }
            composeRule.onNodeWithText("Turn on reminders").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Morning reminder").fetchSemanticsNodes().isNotEmpty()
            }
            capture("settings-on-light")
            composeRule.onNodeWithContentDescription("Change morning reminder time, currently 8:00 AM")
                .performScrollTo()
                .performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Save time").fetchSemanticsNodes().isNotEmpty()
            }
            captureDialog("reminder-time-light")
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()
            // Simulate notifications blocked in system settings and refresh the screen state.
            graph.notificationGate.allowed = false
            settingsViewModel.refresh()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Notifications are blocked").fetchSemanticsNodes().isNotEmpty()
            }
            capture("settings-blocked-light")
            composeRule.runOnIdle { dark = true }
            capture("settings-blocked-dark")
        } finally {
            graph.close()
            Locale.setDefault(previous)
        }
    }

    @Test
    fun captureRobotMoodsLightAndDark() {
        var dark by mutableStateOf(false)
        composeRule.setContent {
            AttBotTheme(darkTheme = dark) {
                val colors = AttBotTheme.colors
                val type = AttBotType.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .notebookPaper(colors)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RobotMood.entries.forEach { mood ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RobotBuddy(
                                    mood = mood,
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 112.dp,
                                )
                                Text(
                                    text = mood.name.lowercase(),
                                    style = type.bodySmall,
                                    color = colors.inkMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
        capture("robot-moods-light")
        composeRule.runOnIdle { dark = true }
        capture("robot-moods-dark")
    }
}
