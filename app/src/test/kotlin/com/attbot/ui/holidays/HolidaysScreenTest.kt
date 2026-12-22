package com.attbot.ui.holidays

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.domain.model.Holiday
import com.attbot.domain.model.HolidaySource
import com.attbot.domain.model.HolidayType
import java.time.LocalDate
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
 * Robolectric + Compose UI tests for the stateless Holidays management screen and add dialog:
 * state selector, grouped rows, enable toggles, delete-only-custom affordance and callbacks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HolidaysScreenTest {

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

    private val holidays = listOf(
        Holiday(
            id = "in-national-2026-01-26",
            date = LocalDate.of(2026, 1, 26),
            name = "Republic Day",
            type = HolidayType.NATIONAL,
        ),
        Holiday(
            id = "in-national-2026-03-04",
            date = LocalDate.of(2026, 3, 4),
            name = "Holi",
            type = HolidayType.NATIONAL,
            enabled = false,
        ),
        Holiday(
            id = "in-ka-2026-03-19",
            date = LocalDate.of(2026, 3, 19),
            name = "Ugadi",
            type = HolidayType.STATE,
            stateCode = "KA",
        ),
        Holiday(
            id = "custom-ka-jun",
            date = LocalDate.of(2026, 6, 15),
            name = "Mysuru fest",
            type = HolidayType.CUSTOM,
            stateCode = "KA",
            source = HolidaySource.USER,
        ),
        Holiday(
            id = "custom-all-aug",
            date = LocalDate.of(2026, 8, 15),
            name = "College fest",
            type = HolidayType.CUSTOM,
            source = HolidaySource.USER,
        ),
        Holiday(
            id = "in-national-2027-01-26",
            date = LocalDate.of(2027, 1, 26),
            name = "Republic Day 2027",
            type = HolidayType.NATIONAL,
        ),
    )

    private fun sampleState(): HolidaysUiState = HolidaysStateFactory.build(holidays, "KA")

    private data class Actions(
        val onBack: () -> Unit = {},
        val onSelectState: (String?) -> Unit = {},
        val onToggleHoliday: (String, Boolean) -> Unit = { _, _ -> },
        val onDeleteHoliday: (String) -> Unit = {},
        val onOpenAddHoliday: () -> Unit = {},
    )

    private fun setHolidays(
        darkTheme: Boolean = false,
        state: HolidaysUiState = sampleState(),
        actions: Actions = Actions(),
    ) {
        composeRule.setContent {
            AttBotTheme(darkTheme = darkTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .notebookPaper(AttBotTheme.colors),
                ) {
                    HolidaysScreen(
                        state = state,
                        onBack = actions.onBack,
                        onSelectState = actions.onSelectState,
                        onToggleHoliday = actions.onToggleHoliday,
                        onDeleteHoliday = actions.onDeleteHoliday,
                        onOpenAddHoliday = actions.onOpenAddHoliday,
                    )
                }
            }
        }
    }

    private fun assertScreenContent() {
        composeRule.onNodeWithText("Holidays").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back to calendar").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Select state for holidays").assertIsDisplayed()
        composeRule.onNodeWithText("Karnataka").assertIsDisplayed()
        composeRule.onNodeWithText("6 holidays · 5 on").assertIsDisplayed()
        composeRule.onNodeWithText("Add custom holiday").assertIsDisplayed()

        composeRule.onNodeWithText("2026").assertExists()
        composeRule.onNodeWithText("2027").assertExists()

        composeRule.onNodeWithTag("holiday-row-in-national-2026-01-26").assertExists()
        composeRule.onNodeWithText("Republic Day").assertExists()
        composeRule.onNodeWithText("Mon, 26 Jan 2026").assertExists()
        composeRule.onNodeWithText("State holiday · Karnataka").assertExists()
        composeRule.onNodeWithText("Custom holiday · Karnataka").assertExists()
        composeRule.onNodeWithText("Custom holiday · All India").assertExists()
        composeRule.onNodeWithText("Thu, 19 Mar 2026").assertExists()
        composeRule.onNodeWithText("Mysuru fest").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("College fest").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Republic Day 2027").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lightThemeShowsGroupedHolidaysAndToggles() {
        setHolidays(darkTheme = false)
        assertScreenContent()
    }

    @Test
    fun darkThemeShowsGroupedHolidaysAndToggles() {
        setHolidays(darkTheme = true)
        assertScreenContent()
    }

    @Test
    fun backAddStateToggleAndDeleteCallbacksAreForwarded() {
        val calls = mutableListOf<String>()
        setHolidays(
            actions = Actions(
                onBack = { calls += "back" },
                onSelectState = { calls += "state:$it" },
                onToggleHoliday = { id, enabled -> calls += "toggle:$id:$enabled" },
                onDeleteHoliday = { calls += "delete:$it" },
                onOpenAddHoliday = { calls += "add" },
            ),
        )
        composeRule.onNodeWithContentDescription("Back to calendar").performClick()
        composeRule.onNodeWithTag("holiday-toggle-in-national-2026-01-26").performScrollTo().performClick()
        composeRule.onNodeWithTag("holiday-toggle-in-national-2026-03-04").performScrollTo().performClick()
        composeRule.onNodeWithTag("holiday-delete-custom-ka-jun").performScrollTo().performClick()
        composeRule.onNodeWithText("Add custom holiday").performScrollTo().performClick()

        // Only user-created custom holidays expose a delete control.
        composeRule.onNodeWithTag("holiday-delete-in-national-2026-01-26").assertDoesNotExist()
        composeRule.onNodeWithTag("holiday-delete-in-ka-2026-03-19").assertDoesNotExist()
        composeRule.onNodeWithTag("holiday-delete-custom-all-aug").assertExists()

        // State selector opens its dropdown and reports the chosen ISO code.
        composeRule.onNodeWithContentDescription("Select state for holidays").performScrollTo().performClick()
        composeRule.onNodeWithText("Andhra Pradesh").performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf(
                "back",
                "toggle:in-national-2026-01-26:false",
                "toggle:in-national-2026-03-04:true",
                "delete:custom-ka-jun",
                "add",
                "state:AP",
            ),
            calls,
        )
    }

    @Test
    fun emptyStateShowsMessage() {
        setHolidays(state = HolidaysStateFactory.build(emptyList(), null))
        composeRule.onNodeWithText("All India (no state)").assertIsDisplayed()
        composeRule.onNodeWithText("0 holidays · 0 on").assertIsDisplayed()
        composeRule.onNodeWithText("No holidays apply to All India (no state) yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Add your own with the button above, or pick another state.")
            .assertIsDisplayed()
    }

    @Test
    fun addHolidayDialogShowsScopeFieldsErrorsAndForwardsActions() {
        var saved = 0
        var dismissed = 0
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                AddHolidayDialog(
                    state = AddHolidayUiState(
                        nameText = "College fest",
                        dateText = "2026-08-15",
                        scopeLine = "Applies to Karnataka",
                        errors = listOf("Give the holiday a name."),
                    ),
                    onNameChange = {},
                    onDateChange = {},
                    onSave = { saved++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText("Add custom holiday").assertExists()
        composeRule.onNodeWithText("Applies to Karnataka").assertExists()
        composeRule.onNodeWithText("Holiday name").assertExists()
        composeRule.onNodeWithText("Date").assertExists()
        composeRule.onNodeWithText("YYYY-MM-DD").assertExists()
        composeRule.onNodeWithText("• Give the holiday a name.").assertExists()

        composeRule.onNodeWithText("Save holiday").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(1, saved)
        assertEquals(1, dismissed)
    }
}
