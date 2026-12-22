package com.attbot.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.attbot.backup.BackupPreview
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.UserSettings
import com.attbot.reminders.ReminderKind
import java.time.Instant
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

    private fun sampleSemester(id: Long = 1L, name: String = "Semester 5", isActive: Boolean = true) =
        Semester(
            id = id,
            name = name,
            startDate = LocalDate.of(2026, 1, 5),
            endDate = LocalDate.of(2026, 5, 15),
            isActive = isActive,
            trackingMode = TrackingMode.DAY_WISE,
            periodsPerDayDefault = 1,
            usesWeeklyTimetable = false,
            targetPercentage = 75.0,
            workingDays = SettingsStateFactory.DEFAULT_WORKING_DAYS,
            createdAt = Instant.parse("2026-01-05T08:00:00Z"),
        )

    private fun state(
        settings: UserSettings = UserSettings(),
        semesterName: String = "Semester 5",
        notificationsAllowed: Boolean = true,
        widgetPinSupported: Boolean = true,
        activeSemester: Semester? = sampleSemester(),
        semesters: List<Semester> = listOfNotNull(activeSemester),
        backupMessage: String? = null,
        backupMessageIsError: Boolean = false,
    ): SettingsUiState = SettingsStateFactory.build(
        settings = settings,
        semesterName = semesterName,
        notificationsAllowed = notificationsAllowed,
        widgetPinSupported = widgetPinSupported,
        activeSemester = activeSemester,
        semesters = semesters,
        backupMessage = backupMessage,
        backupMessageIsError = backupMessageIsError,
        locale = Locale.US,
    )

    private fun setScreen(
        state: SettingsUiState = state(),
        darkTheme: Boolean = false,
        onSelectTheme: (ThemeMode) -> Unit = {},
        onEditSemester: () -> Unit = {},
        onNewSemester: () -> Unit = {},
        onSwitchSemester: (Long) -> Unit = {},
        onRequestDeleteSemester: (Long) -> Unit = {},
        onExportBackup: () -> Unit = {},
        onRestoreBackup: () -> Unit = {},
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
                        onSelectTheme = onSelectTheme,
                        onEditSemester = onEditSemester,
                        onNewSemester = onNewSemester,
                        onSwitchSemester = onSwitchSemester,
                        onRequestDeleteSemester = onRequestDeleteSemester,
                        onExportBackup = onExportBackup,
                        onRestoreBackup = onRestoreBackup,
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
    fun optInStateShowsAppearanceSemestersBackupRemindersAndWidgetCards() {
        setScreen(state = state(UserSettings()))
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("AttBot · Semester 5").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("System").assertIsSelected()
        composeRule.onNodeWithText("Semesters").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Backup & restore").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Daily reminders").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Off").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Turn on reminders").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Morning · 8:00 AM · only on class days").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Evening · 6:30 PM · only if still unmarked").performScrollTo().assertIsDisplayed()
        // Toggles are not shown until the user opts in.
        composeRule.onNodeWithContentDescription("Morning reminder").assertDoesNotExist()
        composeRule.onNodeWithText("Home-screen widget").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Add widget").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("More settings — semester editing, weekly timetable, theme override and backup/restore — arrive in the next phase.")
            .assertDoesNotExist()
    }

    @Test
    fun appearanceSemestersAndBackupCallbacksForwardCorrectly() {
        val calls = mutableListOf<String>()
        val sem5 = sampleSemester(id = 2L, name = "Semester 5", isActive = true)
        val sem4 = sampleSemester(id = 1L, name = "Semester 4", isActive = false)
        setScreen(
            state = state(
                settings = UserSettings(themeMode = ThemeMode.LIGHT),
                activeSemester = sem5,
                semesters = listOf(sem5, sem4),
                backupMessage = "Backup exported.",
            ),
            onSelectTheme = { calls += "theme:$it" },
            onEditSemester = { calls += "edit" },
            onNewSemester = { calls += "new" },
            onSwitchSemester = { calls += "switch:$it" },
            onRequestDeleteSemester = { calls += "delete:$it" },
            onExportBackup = { calls += "export" },
            onRestoreBackup = { calls += "restore" },
        )
        composeRule.onNodeWithText("Light").assertIsSelected()
        composeRule.onNodeWithText("Dark").performScrollTo().performClick()
        composeRule.onNodeWithText("Edit semester").performScrollTo().performClick()
        composeRule.onNodeWithText("New semester").performScrollTo().performClick()
        composeRule.onNodeWithText("Switch").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Delete Semester 4").performScrollTo().performClick()
        composeRule.onNodeWithText("Export backup").performScrollTo().performClick()
        composeRule.onNodeWithText("Restore backup").performScrollTo().performClick()
        composeRule.onNodeWithText("Backup exported.").performScrollTo().assertIsDisplayed()
        assertEquals(
            listOf("theme:DARK", "edit", "new", "switch:1", "delete:1", "export", "restore"),
            calls,
        )
    }

    @Test
    fun semesterEditorDialogShowsBreakdownWarningsErrorsAndButtons() {
        val events = mutableListOf<SemesterEditorEvent>()
        val editor = SemesterEditorUi(
            mode = SemesterEditorMode.EDIT,
            semesterId = 1L,
            title = "Edit semester",
            name = "Semester 5",
            startDate = "2026-01-05",
            endDate = "2026-05-15",
            target = "75",
            attended = "0",
            conducted = "0",
            workingDays = SettingsStateFactory.DEFAULT_WORKING_DAYS,
            unitLabel = "days",
            trackingModeSummary = "Mode: Day-wise (1 day = 1 unit) · read-only",
            breakdownText = "Base 0 / 0 + Calendar 4 / 5 = 4 / 5 days",
            warnings = listOf("Setting conducted to 0 will clear 1 \"Already included\" mark."),
            errors = listOf("Enter a semester name."),
        )
        composeRule.setContent {
            AttBotTheme(darkTheme = false) {
                SemesterEditorDialog(editor = editor, onEvent = { events += it })
            }
        }
        composeRule.onNodeWithText("Edit semester").assertIsDisplayed()
        composeRule.onNodeWithText("Base 0 / 0 + Calendar 4 / 5 = 4 / 5 days").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Setting conducted to 0 will clear 1 \"Already included\" mark.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Enter a semester name.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").performScrollTo().performClick()
        composeRule.onNodeWithText("Cancel").performScrollTo().performClick()
        assertEquals(listOf(SemesterEditorEvent.Save, SemesterEditorEvent.Dismiss), events)
    }

    @Test
    fun restoreAndDeleteConfirmDialogsForwardCallbacks() {
        var confirmed = 0
        var dismissed = 0
        val preview = SettingsStateFactory.formatRestorePreview(
            fileName = "attbot-backup-2026-01-12.json",
            preview = BackupPreview(2, 10, 4, "2026-01-12T08:00:00Z", "0.1.0"),
        )
        composeRule.setContent {
            AttBotTheme(darkTheme = true) {
                RestoreConfirmDialog(
                    preview = preview,
                    onConfirm = { confirmed++ },
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.onNodeWithText("Restore backup?").assertIsDisplayed()
        composeRule.onNodeWithText("2 semesters, 10 records, 4 holidays").assertIsDisplayed()
        composeRule.onNodeWithText("This replaces all current AttBot data.").assertIsDisplayed()
        composeRule.onNodeWithText("Restore").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test
    fun darkThemeOptInStateIsRendered() {
        setScreen(state = state(UserSettings()), darkTheme = true)
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Daily reminders").performScrollTo().assertIsDisplayed()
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
        composeRule.onNodeWithText("On").performScrollTo().assertIsDisplayed()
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
        composeRule.onNodeWithText("Paused").performScrollTo().assertIsDisplayed()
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
        composeRule.onNodeWithText("Blocked").performScrollTo().assertIsDisplayed()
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
