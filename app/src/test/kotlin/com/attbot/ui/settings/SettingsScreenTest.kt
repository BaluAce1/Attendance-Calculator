package com.attbot.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.domain.model.UserSettings
import com.attbot.reminders.ReminderKind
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
 * Robolectric + Compose UI tests for the stateless Settings screen and reminder time dialog:
 * opt-in copy, toggles, time chips, permission banner, widget card states and callbacks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {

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

    private fun state(
        settings: UserSettings = UserSettings(),
        semesterName: String = "Semester 5",
        notificationsAllowed: Boolean = true,
        widgetPinSupported: Boolean = true,
    ): SettingsUiState = SettingsStateFactory.build(
        settings = settings,
        semesterName = semesterName,
        notificationsAllowed = notificationsAllowed,
        widgetPinSupported = widgetPinSupported,
    )

    private fun setScreen(
        state: SettingsUiState = state(),
        darkTheme: Boolean = false,
        onEnableReminders: () -> Unit = {},
        onReminderEnabledChange: (ReminderKind, Boolean) -> Unit = { _, _ -> },
        onEditReminderTime: (ReminderKind) -> Unit = {},
        onOpenNotificationSettings: () -> Unit = {},
        onAddWidget: () -> Unit = {},
    ) {
        composeRule.setContent {
            AttBotTheme(darkTheme = darkTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .notebookPaper(AttBotTheme.colors),
                ) {
                    SettingsScreen(
                        state = state,
                        onEnableReminders = onEnableReminders,
                        onReminderEnabledChange = onReminderEnabledChange,
                        onEditReminderTime = onEditReminderTime,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onAddWidget = onAddWidget,
                    )
                }
            }
        }
    }

    @Test
    fun optInStateShowsIntroPreviewTimesAndWidgetCard() {
        setScreen(state = state(UserSettings()))
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("AttBot · Semester 5").assertIsDisplayed()
        composeRule.onNodeWithText("Daily reminders").assertIsDisplayed()
        composeRule.onNodeWithText("Off").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on reminders").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Morning · 8:00 AM · only on class days").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Evening · 6:30 PM · only if still unmarked").performScrollTo().assertIsDisplayed()
        // Toggles are not shown until the user opts in.
        composeRule.onNodeWithContentDescription("Morning reminder").assertDoesNotExist()
        composeRule.onNodeWithText("Home-screen widget").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Add widget").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("More settings — semester editing, weekly timetable, theme override and backup/restore — arrive in the next phase.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun darkThemeOptInStateIsRendered() {
        setScreen(state = state(UserSettings()), darkTheme = true)
        composeRule.onNodeWithText("Daily reminders").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on reminders").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Home-screen widget").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun optInButtonForwardsCallback() {
        var calls = 0
        setScreen(
            state = state(UserSettings()),
            onEnableReminders = { calls++ },
        )
        composeRule.onNodeWithText("Turn on reminders").performScrollTo().performClick()
        assertEquals(1, calls)
    }

    @Test
    fun optedInStateShowsTogglesTimeChipsAndTogglesCallbacks() {
        val calls = mutableListOf<String>()
        setScreen(
            state = state(
                UserSettings(
                    notificationsAsked = true,
                    morningReminderEnabled = true,
                    eveningReminderEnabled = false,
                ),
            ),
            onReminderEnabledChange = { kind, enabled -> calls += "toggle:$kind:$enabled" },
            onEditReminderTime = { calls += "edit:$it" },
        )
        composeRule.onNodeWithText("On").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Morning reminder").performScrollTo().assertIsOn()
        composeRule.onNodeWithContentDescription("Evening reminder").performScrollTo().assertIsOff()
        composeRule.onNodeWithText("Morning reminder").assertExists()
        composeRule.onNodeWithText("Only on conducted class days").assertExists()
        composeRule.onNodeWithText("Only if today is still unmarked").assertExists()
        // Opt-in preview button is gone; both time chips remain.
        composeRule.onNodeWithText("Turn on reminders").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Change morning reminder time, currently 8:00 AM")
            .assertExists()
        composeRule.onNodeWithContentDescription("Change evening reminder time, currently 6:30 PM")
            .assertExists()
        composeRule.onNodeWithText("8:00 AM").assertExists()
        composeRule.onNodeWithText("6:30 PM").assertExists()
        composeRule.onNodeWithText("Reminders never mark you absent. A notification from another day is ignored if you tap it late.")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Morning reminder").performClick()
        composeRule.onNodeWithContentDescription("Evening reminder").performClick()
        composeRule.onNodeWithContentDescription("Change morning reminder time, currently 8:00 AM")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithContentDescription("Change evening reminder time, currently 6:30 PM")
            .performClick()
        assertEquals(
            listOf(
                "toggle:MORNING:false",
                "toggle:EVENING:true",
                "edit:MORNING",
                "edit:EVENING",
            ),
            calls,
        )
    }

    @Test
    fun pausedStateShowsPausedChipWithoutPermissionBanner() {
        setScreen(
            state = state(
                UserSettings(
                    notificationsAsked = true,
                    morningReminderEnabled = false,
                    eveningReminderEnabled = false,
                ),
                notificationsAllowed = false,
            ),
        )
        composeRule.onNodeWithText("Paused").assertIsDisplayed()
        composeRule.onNodeWithText("Notifications are blocked").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Morning reminder").performScrollTo().assertIsOff()
        composeRule.onNodeWithContentDescription("Evening reminder").performScrollTo().assertIsOff()
    }

    @Test
    fun blockedPermissionShowsBannerAndOpensSystemSettings() {
        var opened = 0
        setScreen(
            state = state(
                UserSettings(notificationsAsked = true),
                notificationsAllowed = false,
            ),
            onOpenNotificationSettings = { opened++ },
        )
        composeRule.onNodeWithText("Blocked").assertIsDisplayed()
        composeRule.onNodeWithText("Notifications are blocked").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open notification settings").performScrollTo().performClick()
        assertEquals(1, opened)
        composeRule.onNodeWithText("AttBot can't show reminders until notifications are allowed in system settings. Your choices above are saved.")
            .assertExists()
    }

    @Test
    fun widgetCardHandlesUnsupportedLauncherAndAddCallback() {
        var added = 0
        setScreen(
            state = state(widgetPinSupported = true),
            onAddWidget = { added++ },
        )
        composeRule.onNodeWithText("Add widget").performScrollTo().performClick()
        assertEquals(1, added)
        composeRule.onNodeWithText("Pin AttBot for a glanceable gauge and one-tap marks.")
            .assertExists()
    }

    @Test
    fun widgetCardHidesPinButtonWhenUnsupported() {
        setScreen(state = state(widgetPinSupported = false))
        composeRule.onNodeWithText("Add widget").assertDoesNotExist()
        composeRule.onNodeWithText("Long-press your home screen, open Widgets, then drag AttBot onto it.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun timeDialogShowsCurrentTimeAndForwardsStepperAndButtonCallbacks() {
        val calls = mutableListOf<String>()
        val dialog = SettingsStateFactory.timeDialog(ReminderKind.MORNING, 8 * 60)
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                ReminderTimeDialog(
                    dialog = dialog,
                    onIncrementHour = { calls += "hour+" },
                    onDecrementHour = { calls += "hour-" },
                    onIncrementMinute = { calls += "min+" },
                    onDecrementMinute = { calls += "min-" },
                    onSave = { calls += "save" },
                    onDismiss = { calls += "dismiss" },
                )
            }
        }
        composeRule.onNodeWithText("Morning reminder time").assertIsDisplayed()
        composeRule.onNodeWithText("Only fires on conducted class days.").assertIsDisplayed()
        composeRule.onNodeWithText("8:00 AM").assertIsDisplayed()
        composeRule.onNodeWithText("08").assertIsDisplayed()
        composeRule.onNodeWithText("00").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Hour later").performClick()
        composeRule.onNodeWithContentDescription("Hour earlier").performClick()
        composeRule.onNodeWithContentDescription("Minute later").performClick()
        composeRule.onNodeWithContentDescription("Minute earlier").performClick()
        composeRule.onNodeWithText("Save time").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(
            listOf("hour+", "hour-", "min+", "min-", "save", "dismiss"),
            calls,
        )
    }
}
