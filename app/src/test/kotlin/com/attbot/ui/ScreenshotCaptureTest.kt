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
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.toArgb
import com.attbot.R
import com.attbot.core.designsystem.component.RobotBuddy
import com.attbot.core.designsystem.component.RobotMood
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.core.designsystem.theme.DarkAttBotColors
import com.attbot.core.designsystem.theme.LightAttBotColors
import com.attbot.core.designsystem.theme.statusFill
import com.attbot.data.sample.SampleAttendance
import com.attbot.domain.model.AttendanceLevel
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.Semester
import com.attbot.domain.model.TrackingMode
import com.attbot.testing.FixedTimeProvider
import com.attbot.testing.TestGraph
import com.attbot.widget.WidgetArtRenderer
import com.attbot.widget.WidgetGaugeRenderer
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
            composeRule.runOnIdle { dark = true }
            capture("settings-on-dark")
            composeRule.runOnIdle { dark = false }
            composeRule.onNodeWithText("Edit semester").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Save").fetchSemanticsNodes().isNotEmpty()
            }
            captureDialog("settings-semester-editor-light")
            composeRule.runOnIdle { dark = true }
            captureDialog("settings-semester-editor-dark")
            composeRule.onNodeWithText("Cancel").performScrollTo().performClick()
            composeRule.runOnIdle { dark = false }
            composeRule.waitForIdle()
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
    fun captureAlreadyIncludedLightDarkAndCalendar() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        val graph = TestGraph(FixedTimeProvider(today, now))
        try {
            // Same sample scenario, but with an opening balance so today may be "Already included".
            val snapshot = SampleAttendance.snapshot(today, now)
            runBlocking {
                val id = graph.semesterRepository.createActiveSemester(
                    snapshot.semester.copy(
                        id = 0,
                        openingAttendedPeriods = 10,
                        openingConductedPeriods = 20,
                    ),
                )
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
                composeRule.onAllNodesWithText("76.25").fetchSemanticsNodes().isNotEmpty()
            }
            capture("home-already-included-option-light")
            composeRule.runOnIdle { dark = true }
            capture("home-already-included-option-dark")

            // Mark today as already included from the Today card.
            composeRule.runOnIdle { dark = false }
            composeRule.onNodeWithText("Already included").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("Already included in your opening totals.")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            capture("home-already-included-marked-light")
            composeRule.runOnIdle { dark = true }
            capture("home-already-included-marked-dark")

            // Calendar shows the neutral purple "Already included" state with Clear only.
            composeRule.runOnIdle { dark = false }
            composeRule.onNode(hasText("Calendar") and isSelectable()).performClick()
            composeRule.waitUntil(8_000) {
                composeRule.onAllNodesWithText("In your opening totals").fetchSemanticsNodes().isNotEmpty()
            }
            capture("calendar-already-included-light")
            composeRule.runOnIdle { dark = true }
            capture("calendar-already-included-dark")
        } finally {
            graph.close()
            Locale.setDefault(previous)
        }
    }

    @Test
    fun captureWidgetMockupsLightAndDark() {
        for (dark in listOf(false, true)) {
            val suffix = if (dark) "dark" else "light"
            saveBitmap("widget-mockup-quick-$suffix", renderWidgetMockup(dark, WidgetMockupMode.QUICK))
            saveBitmap("widget-mockup-locked-$suffix", renderWidgetMockup(dark, WidgetMockupMode.LOCKED))
            saveBitmap("widget-mockup-none-$suffix", renderWidgetMockup(dark, WidgetMockupMode.NONE))
            saveBitmap("widget-art-robot-$suffix", renderWidgetArtSheet(dark, robot = true))
            saveBitmap("widget-art-bench-$suffix", renderWidgetArtSheet(dark, robot = false))
        }
    }

    private enum class WidgetMockupMode { QUICK, LOCKED, NONE }

    private fun saveBitmap(name: String, bitmap: Bitmap) {
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        val file = File(dir, "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("SCREENSHOT_SAVED ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    /**
     * Test-side composite of the Glance widget layout so the hand-drawn art can be reviewed off
     * device: 340x150dp notebook page, centred 270° gauge, and the Present/Absent or locked row.
     */
    private fun renderWidgetMockup(dark: Boolean, mode: WidgetMockupMode): Bitmap {
        val density = 2f
        val w = (340f * density).roundToInt()
        val h = (150f * density).roundToInt()
        val colors = if (dark) DarkAttBotColors else LightAttBotColors
        val bitmap = WidgetArtRenderer.renderNotebookBackground(dark, w, h, density)
        val canvas = Canvas(bitmap)
        fun px(dp: Float) = dp * density

        fun drawSketchCard(x: Float, y: Float, cw: Float, ch: Float, fill: androidx.compose.ui.graphics.Color, seed: Int) {
            val card = WidgetArtRenderer.renderSketchCard(
                dark = dark,
                fill = fill,
                widthPx = (cw * density).roundToInt(),
                heightPx = (ch * density).roundToInt(),
                density = density,
                seed = seed,
                cornerRadiusDp = 16f,
                outlineDp = 1.8f,
            )
            canvas.drawBitmap(card, px(x), px(y), null)
        }

        fun drawText(text: String, centerX: Float, baselineY: Float, sizeSp: Float, color: Int, bold: Boolean = true) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textAlign = Paint.Align.CENTER
                textSize = sizeSp * density
                typeface = Typeface.create("casual", if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
            canvas.drawText(text, px(centerX), px(baselineY), paint)
        }

        fun drawGauge(centerX: Float, topY: Float, delta: Boolean) {
            val gaugePx = (72f * density).roundToInt()
            val gauge = WidgetGaugeRenderer.render(
                fraction = 0.85f,
                targetFraction = 0.75f,
                level = AttendanceLevel.GREEN,
                dark = dark,
                sizePx = gaugePx,
            )
            canvas.drawBitmap(gauge, px(centerX - 36f), px(topY), null)
            drawText(
                text = "85%",
                centerX = centerX,
                baselineY = topY + 36f + 5.5f,
                sizeSp = 16f,
                color = colors.ink.toArgb(),
            )
            if (delta) {
                drawText(
                    text = "▲ +2.28%",
                    centerX = centerX,
                    baselineY = topY + 72f + 11f,
                    sizeSp = 12f,
                    color = colors.statusGreenText.toArgb(),
                )
            } else {
                drawText(
                    text = "51 / 60",
                    centerX = centerX,
                    baselineY = topY + 72f + 10f,
                    sizeSp = 10f,
                    color = colors.inkMuted.toArgb(),
                    bold = false,
                )
            }
        }

        val buttonY = 8f + (134f - 84f) / 2f
        when (mode) {
            WidgetMockupMode.QUICK -> {
                drawSketchCard(8f, buttonY, 117f, 84f, colors.greenSoft, seed = 41)
                val robot = WidgetArtRenderer.renderRobotRaisingHand(
                    dark, (40f * density).roundToInt(), density,
                )
                canvas.drawBitmap(robot, px(66.5f - 20f), px(buttonY + 9f), null)
                drawText("Present", 66.5f, buttonY + 65f, 13f, colors.ink.toArgb())

                drawSketchCard(215f, buttonY, 117f, 84f, colors.coralSoft, seed = 42)
                val bench = WidgetArtRenderer.renderEmptyBench(
                    dark, (40f * density).roundToInt(), density,
                )
                canvas.drawBitmap(bench, px(273.5f - 20f), px(buttonY + 9f), null)
                drawText("Absent", 273.5f, buttonY + 65f, 13f, colors.ink.toArgb())

                drawGauge(centerX = 170f, topY = 30f, delta = false)
            }

            WidgetMockupMode.LOCKED -> {
                drawSketchCard(8f, buttonY, 117f, 84f, colors.greenSoft, seed = 61)
                val robot = WidgetArtRenderer.renderRobotRaisingHand(
                    dark, (38f * density).roundToInt(), density,
                )
                canvas.drawBitmap(robot, px(66.5f - 19f), px(buttonY + 10f), null)
                drawText("Present", 66.5f, buttonY + 65f, 12f, colors.ink.toArgb())

                drawGauge(centerX = 170f, topY = 30f, delta = true)

                drawSketchCard(244.5f, 46f, 58f, 58f, colors.yellow, seed = 53)
                val pencil = ContextCompat.getDrawable(
                    RuntimeEnvironment.getApplication(),
                    R.drawable.ic_widget_pencil,
                )
                if (pencil != null) {
                    val size = (22f * density).roundToInt()
                    val left = px(273.5f - 11f).roundToInt()
                    val top = px(46f + 29f - 11f).roundToInt()
                    pencil.setBounds(left, top, left + size, top + size)
                    pencil.setTint(colors.onAccent.toArgb())
                    pencil.draw(canvas)
                }
            }

            WidgetMockupMode.NONE -> drawGauge(centerX = 170f, topY = 32f, delta = false)
        }
        return bitmap
    }

    private fun renderWidgetArtSheet(dark: Boolean, robot: Boolean): Bitmap {
        val density = 2f
        val size = 170
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val colors = if (dark) DarkAttBotColors else LightAttBotColors
        canvas.drawColor(colors.paper.toArgb())
        val art = if (robot) {
            WidgetArtRenderer.renderRobotRaisingHand(dark, 160, density)
        } else {
            WidgetArtRenderer.renderEmptyBench(dark, 160, density)
        }
        canvas.drawBitmap(art, 5f, 5f, null)
        return bitmap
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
