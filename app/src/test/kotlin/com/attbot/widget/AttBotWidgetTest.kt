package com.attbot.widget

import android.content.Intent
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.testing.unit.assertHasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction as assertHasStartActivityIntentClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasStartActivityClickAction
import androidx.glance.testing.unit.hasText
import com.attbot.MainActivity
import com.attbot.actions.TodayMarkKind
import com.attbot.domain.model.AttendanceLevel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Glance unit-testing verification of the pictorial widget: the ring gauge percentage overlay,
 * big Present/Absent stickers wired to [WidgetActionCallback], the locked state after marking
 * with the percentage delta and pencil deep-link to today's edit dialog, and the absence of any
 * "No class" action.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AttBotWidgetTest {

    private fun state(
        todayState: WidgetTodayState = WidgetTodayState.QUICK_ACTIONS,
        deltaText: String? = null,
        deltaTone: WidgetDeltaTone? = null,
    ) = WidgetUiState(
        hasSemester = true,
        hasData = true,
        gaugeFraction = 0.75f,
        targetFraction = 0.75f,
        percentText = "75%",
        gaugeDescription = "Attendance 75.00%",
        level = AttendanceLevel.AMBER,
        countsText = "30 / 40",
        todayState = todayState,
        deltaText = deltaText,
        deltaTone = deltaTone,
        actionSemesterId = if (todayState == WidgetTodayState.QUICK_ACTIONS) 7L else null,
        actionDateEpochDay = if (todayState == WidgetTodayState.QUICK_ACTIONS) 20_466L else null,
        emptyMessage = null,
    )

    @Test
    fun unmarkedDayShowsGaugeAndTwoBigMarkStickersWithoutNoClass() =
        runGlanceAppWidgetUnitTest {
            setContext(RuntimeEnvironment.getApplication())
            provideComposable { AttBotWidgetContent(state()) }

            // Ring gauge with a real percentage label and spoken description.
            onNode(hasText("75%")).assertExists()
            onNode(hasContentDescription("Attendance 75.00%")).assertExists()
            onNode(hasText("30 / 40")).assertExists()

            val expectedStickers = listOf(
                "Present" to TodayMarkKind.PRESENT,
                "Absent" to TodayMarkKind.ABSENT,
            )
            for ((label, kind) in expectedStickers) {
                onNode(hasText(label)).assertExists()
                onNode(hasContentDescription("Mark today $label"))
                    .assertExists()
                    .assertHasRunCallbackClickAction<WidgetActionCallback>(
                        actionParametersOf(
                            WidgetActionKeys.MARK_KIND to kind.name,
                            WidgetActionKeys.SEMESTER_ID to 7L,
                            WidgetActionKeys.DATE_EPOCH_DAY to 20_466L,
                        ),
                    )
            }

            // Pictorial widget omits the No class action entirely.
            onNode(hasText("No class")).assertDoesNotExist()
            onNode(hasContentDescription("Mark today No class")).assertDoesNotExist()
            // The widget body opens the app; stickers mark in place instead.
            onNode(hasStartActivityClickAction<MainActivity>()).assertExists()
            onNode(hasContentDescription("Edit today")).assertDoesNotExist()
        }

    @Test
    fun markedPresentLocksIntoStaticStampWithDeltaAndPencilDeepLink() =
        runGlanceAppWidgetUnitTest {
            setContext(RuntimeEnvironment.getApplication())
            provideComposable {
                AttBotWidgetContent(
                    state(
                        todayState = WidgetTodayState.LOCKED_PRESENT,
                        deltaText = "▲ +2.28%",
                        deltaTone = WidgetDeltaTone.GAIN,
                    ),
                )
            }

            // Action stickers are gone; the chosen mark stays as a static stamp.
            onNode(hasContentDescription("Mark today Present")).assertDoesNotExist()
            onNode(hasContentDescription("Mark today Absent")).assertDoesNotExist()
            onNode(hasText("Present")).assertExists()
            onNode(hasContentDescription("Today marked present")).assertExists()
            // Delta replaces the counts line below the gauge.
            onNode(hasText("▲ +2.28%")).assertExists()
            onNode(hasText("30 / 40")).assertDoesNotExist()
            onNode(hasText("75%")).assertExists()

            // The pencil opens the app directly on today's edit dialog.
            val editIntent = Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_TODAY_EDIT)
            onNode(hasContentDescription("Edit today"))
                .assertExists()
                .assertHasStartActivityIntentClickAction(editIntent)
            // The rest of the widget still opens the app normally.
            onNode(hasContentDescription("Attendance 75.00%")).assertExists()
            onNode(hasStartActivityClickAction<MainActivity>()).assertExists()
        }

    @Test
    fun markedAbsentLocksIntoStaticStampWithNegativeDelta() =
        runGlanceAppWidgetUnitTest {
            setContext(RuntimeEnvironment.getApplication())
            provideComposable {
                AttBotWidgetContent(
                    state(
                        todayState = WidgetTodayState.LOCKED_ABSENT,
                        deltaText = "▼ -9.78%",
                        deltaTone = WidgetDeltaTone.LOSS,
                    ),
                )
            }

            onNode(hasContentDescription("Mark today Present")).assertDoesNotExist()
            onNode(hasContentDescription("Mark today Absent")).assertDoesNotExist()
            onNode(hasText("Absent")).assertExists()
            onNode(hasContentDescription("Today marked absent")).assertExists()
            onNode(hasText("▼ -9.78%")).assertExists()
            onNode(hasContentDescription("Edit today")).assertExists()
        }

    @Test
    fun unchangedPercentageShowsMutedZeroDelta() =
        runGlanceAppWidgetUnitTest {
            setContext(RuntimeEnvironment.getApplication())
            provideComposable {
                AttBotWidgetContent(
                    state(
                        todayState = WidgetTodayState.LOCKED_PRESENT,
                        deltaText = "0.00%",
                        deltaTone = WidgetDeltaTone.NEUTRAL,
                    ),
                )
            }

            onNode(hasText("0.00%")).assertExists()
            onNode(hasContentDescription("Edit today")).assertExists()
        }

    @Test
    fun nonClassDayShowsGaugeOnlyWithoutActionsOrPencil() =
        runGlanceAppWidgetUnitTest {
            setContext(RuntimeEnvironment.getApplication())
            provideComposable { AttBotWidgetContent(state(todayState = WidgetTodayState.NONE)) }

            onNode(hasText("75%")).assertExists()
            onNode(hasContentDescription("Attendance 75.00%")).assertExists()
            onNode(hasText("30 / 40")).assertExists()
            onNode(hasContentDescription("Mark today Present")).assertDoesNotExist()
            onNode(hasContentDescription("Mark today Absent")).assertDoesNotExist()
            onNode(hasContentDescription("Edit today")).assertDoesNotExist()
            onNode(hasStartActivityClickAction<MainActivity>()).assertExists()
        }

    @Test
    fun emptySemesterShowsSetupMessageWithoutActions() =
        runGlanceAppWidgetUnitTest {
            setContext(RuntimeEnvironment.getApplication())
            provideComposable {
                AttBotWidgetContent(
                    WidgetUiState(
                        hasSemester = false,
                        hasData = false,
                        gaugeFraction = 0f,
                        targetFraction = 0f,
                        percentText = "",
                        gaugeDescription = "",
                        level = AttendanceLevel.RED,
                        countsText = "",
                        todayState = WidgetTodayState.NONE,
                        deltaText = null,
                        deltaTone = null,
                        actionSemesterId = null,
                        actionDateEpochDay = null,
                        emptyMessage = "Open AttBot to set up your semester.",
                    ),
                )
            }

            onNode(hasText("Open AttBot to set up your semester.")).assertExists()
            onNode(hasContentDescription("Mark today Present")).assertDoesNotExist()
            onNode(hasContentDescription("Edit today")).assertDoesNotExist()
        }
}
