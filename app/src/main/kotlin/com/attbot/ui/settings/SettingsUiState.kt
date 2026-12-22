package com.attbot.ui.settings

import com.attbot.backup.BackupPreview
import com.attbot.domain.model.AttendanceRecord
import com.attbot.domain.model.AttendanceStatus
import com.attbot.domain.model.Semester
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.TrackingMode
import com.attbot.domain.model.UserSettings
import com.attbot.reminders.ReminderKind
import com.attbot.core.common.PercentFormatter
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale

/**
 * Immutable, fully formatted Settings screen state. Everything the composable shows (times, chip
 * labels, hints, semester rows, backup messages, banner visibility) is decided here so the
 * screen contains layout only.
 */
data class SettingsUiState(
    val subtitle: String,
    // Appearance
    val themeMode: ThemeMode,
    val themeOptions: List<ThemeOptionUi>,
    // Semesters
    val semesterTitle: String,
    val semesterRangeText: String,
    val openingTotalsText: String,
    val semesters: List<SemesterRowUi>,
    val semesterMessage: String?,
    val semesterMessageIsError: Boolean,
    // Backup & restore
    val backupBusy: Boolean,
    val backupMessage: String?,
    val backupMessageIsError: Boolean,
    val backupFileName: String,
    // Dialogs
    val restorePreview: RestorePreviewUi?,
    val semesterEditor: SemesterEditorUi?,
    val pendingDeleteSemester: DeleteSemesterConfirmUi?,
    // Reminders
    val remindersOptedIn: Boolean,
    val reminderStatusChip: String,
    val morningEnabled: Boolean,
    val morningTimeText: String,
    val eveningEnabled: Boolean,
    val eveningTimeText: String,
    val notificationsAllowed: Boolean,
    val showPermissionBanner: Boolean,
    // Widget
    val widgetPinSupported: Boolean,
    val widgetButtonLabel: String,
    val widgetHint: String,
    val morningChipDescription: String,
    val eveningChipDescription: String,
)

data class ThemeOptionUi(
    val mode: ThemeMode,
    val label: String,
    val selected: Boolean,
)

data class SemesterRowUi(
    val id: Long,
    val name: String,
    val dateRangeText: String,
    val statusChip: String,
    val isActive: Boolean,
    val canDelete: Boolean,
    val deleteContentDescription: String,
)

data class RestorePreviewUi(
    val fileName: String,
    val exportedAtText: String,
    val summaryText: String,
    val semesterCount: Int,
    val recordCount: Int,
    val holidayCount: Int,
    val warning: String,
)

data class DeleteSemesterConfirmUi(
    val semesterId: Long,
    val name: String,
    val warning: String,
)

enum class SemesterEditorMode { CREATE, EDIT }

data class SemesterEditorUi(
    val mode: SemesterEditorMode,
    val semesterId: Long,
    val title: String,
    val name: String,
    val startDate: String,
    val endDate: String,
    val target: String,
    val attended: String,
    val conducted: String,
    val workingDays: Set<DayOfWeek>,
    val unitLabel: String,
    val trackingModeSummary: String?,
    val breakdownText: String?,
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val isSaving: Boolean = false,
)

/** Intents emitted by [SemesterEditorDialog]. */
sealed interface SemesterEditorEvent {
    data class NameChanged(val value: String) : SemesterEditorEvent
    data class StartChanged(val value: String) : SemesterEditorEvent
    data class EndChanged(val value: String) : SemesterEditorEvent
    data class TargetChanged(val value: String) : SemesterEditorEvent
    data class AttendedChanged(val value: String) : SemesterEditorEvent
    data class ConductedChanged(val value: String) : SemesterEditorEvent
    data class WorkingDayToggled(val day: DayOfWeek) : SemesterEditorEvent
    data object Save : SemesterEditorEvent
    data object Dismiss : SemesterEditorEvent
}

/** Validated, parsed values ready to be persisted by [SettingsViewModel]. */
data class ParsedSemesterForm(
    val name: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val targetPercentage: Double,
    val openingAttended: Int,
    val openingConducted: Int,
    val workingDays: Set<DayOfWeek>,
)

/** State of the hand-drawn hour/minute editor dialog for one reminder time. */
data class ReminderTimeDialogUi(
    val kind: ReminderKind,
    val title: String,
    val timeText: String,
    val hour: Int,
    val minute: Int,
) {
    val subtitle: String
        get() = when (kind) {
            ReminderKind.MORNING -> "Only fires on conducted class days."
            ReminderKind.EVENING -> "Only fires when today is a conducted class day still unmarked."
        }
}

object SettingsStateFactory {

    private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
    private val exportedAtFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.US)

    val DEFAULT_WORKING_DAYS: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    )

    fun build(
        settings: UserSettings,
        semesterName: String,
        notificationsAllowed: Boolean,
        widgetPinSupported: Boolean,
        activeSemester: Semester? = null,
        semesters: List<Semester> = listOfNotNull(activeSemester),
        semesterMessage: String? = null,
        semesterMessageIsError: Boolean = false,
        backupFileName: String = "attbot-backup.json",
        backupBusy: Boolean = false,
        backupMessage: String? = null,
        backupMessageIsError: Boolean = false,
        restorePreview: RestorePreviewUi? = null,
        semesterEditor: SemesterEditorUi? = null,
        pendingDeleteSemester: DeleteSemesterConfirmUi? = null,
        locale: Locale = Locale.getDefault(),
    ): SettingsUiState {
        val optedIn = settings.notificationsAsked
        val anyEnabled = settings.morningReminderEnabled || settings.eveningReminderEnabled
        val statusChip = when {
            !optedIn -> "Off"
            !anyEnabled -> "Paused"
            !notificationsAllowed -> "Blocked"
            else -> "On"
        }
        val effectiveName = activeSemester?.name ?: semesterName
        val canDelete = semesters.size > 1
        val themeOptions = listOf(
            ThemeOptionUi(ThemeMode.SYSTEM, "System", settings.themeMode == ThemeMode.SYSTEM),
            ThemeOptionUi(ThemeMode.LIGHT, "Light", settings.themeMode == ThemeMode.LIGHT),
            ThemeOptionUi(ThemeMode.DARK, "Dark", settings.themeMode == ThemeMode.DARK),
        )
        val semesterRows = semesters.map { sem ->
            SemesterRowUi(
                id = sem.id,
                name = sem.name,
                dateRangeText = formatDateRange(sem.startDate, sem.endDate),
                statusChip = if (sem.isActive) "Active" else "Archived",
                isActive = sem.isActive,
                canDelete = canDelete,
                deleteContentDescription = "Delete ${sem.name}",
            )
        }
        val openingTotalsText = if (activeSemester != null) {
            val unit = unitWord(activeSemester.trackingMode)
            "Opening base: ${activeSemester.openingAttendedPeriods} / ${activeSemester.openingConductedPeriods} $unit · Target ${PercentFormatter.formatTrimmed(activeSemester.targetPercentage)}%"
        } else {
            "No active semester yet."
        }
        val morningText = formatTime(settings.morningReminderMinuteOfDay, locale)
        val eveningText = formatTime(settings.eveningReminderMinuteOfDay, locale)
        return SettingsUiState(
            subtitle = if (effectiveName.isBlank()) "AttBot · Settings" else "AttBot · $effectiveName",
            themeMode = settings.themeMode,
            themeOptions = themeOptions,
            semesterTitle = activeSemester?.name ?: effectiveName.ifBlank { "No semester" },
            semesterRangeText = activeSemester?.let { formatDateRange(it.startDate, it.endDate) }.orEmpty(),
            openingTotalsText = openingTotalsText,
            semesters = semesterRows,
            semesterMessage = semesterMessage,
            semesterMessageIsError = semesterMessageIsError,
            backupBusy = backupBusy,
            backupMessage = backupMessage,
            backupMessageIsError = backupMessageIsError,
            backupFileName = backupFileName,
            restorePreview = restorePreview,
            semesterEditor = semesterEditor,
            pendingDeleteSemester = pendingDeleteSemester,
            remindersOptedIn = optedIn,
            reminderStatusChip = statusChip,
            morningEnabled = settings.morningReminderEnabled,
            morningTimeText = morningText,
            eveningEnabled = settings.eveningReminderEnabled,
            eveningTimeText = eveningText,
            notificationsAllowed = notificationsAllowed,
            showPermissionBanner = optedIn && anyEnabled && !notificationsAllowed,
            widgetPinSupported = widgetPinSupported,
            widgetButtonLabel = if (widgetPinSupported) "Add widget" else "",
            widgetHint = if (widgetPinSupported) {
                "Pin AttBot for a glanceable gauge and one-tap marks."
            } else {
                "Long-press your home screen, open Widgets, then drag AttBot onto it."
            },
            morningChipDescription = "Change morning reminder time, currently $morningText",
            eveningChipDescription = "Change evening reminder time, currently $eveningText",
        )
    }

    fun formatDateRange(start: LocalDate, end: LocalDate): String =
        "${shortDateFormatter.format(start)} – ${shortDateFormatter.format(end)}"

    fun formatRestorePreview(
        fileName: String,
        preview: BackupPreview,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): RestorePreviewUi {
        val exportedAtText = preview.exportedAt?.let { raw ->
            runCatching {
                exportedAtFormatter.withZone(zoneId).format(Instant.parse(raw))
            }.getOrNull()
        } ?: "Unknown date"
        val semWord = if (preview.semesterCount == 1) "semester" else "semesters"
        val recWord = if (preview.recordCount == 1) "record" else "records"
        val holWord = if (preview.holidayCount == 1) "holiday" else "holidays"
        return RestorePreviewUi(
            fileName = fileName,
            exportedAtText = "Exported $exportedAtText · v${preview.appVersion}",
            summaryText = "${preview.semesterCount} $semWord, ${preview.recordCount} $recWord, ${preview.holidayCount} $holWord",
            semesterCount = preview.semesterCount,
            recordCount = preview.recordCount,
            holidayCount = preview.holidayCount,
            warning = "This replaces all current AttBot data.",
        )
    }

    fun deleteConfirm(semester: Semester): DeleteSemesterConfirmUi = DeleteSemesterConfirmUi(
        semesterId = semester.id,
        name = semester.name,
        warning = if (semester.isActive) {
            "This deletes \"${semester.name}\" and all of its attendance records. Another semester will become active."
        } else {
            "This deletes \"${semester.name}\" and all of its attendance records."
        },
    )

    fun editSemesterEditor(
        semester: Semester,
        records: List<AttendanceRecord>,
    ): SemesterEditorUi {
        val unit = unitWord(semester.trackingMode)
        val modeSummary = when {
            semester.trackingMode == TrackingMode.DAY_WISE -> "Mode: Day-wise (1 day = 1 unit) · read-only"
            semester.usesWeeklyTimetable -> "Mode: Period-wise (weekly timetable) · read-only"
            else -> "Mode: Period-wise (${semester.periodsPerDayDefault} periods/day) · read-only"
        }
        val base = SemesterEditorUi(
            mode = SemesterEditorMode.EDIT,
            semesterId = semester.id,
            title = "Edit semester",
            name = semester.name,
            startDate = semester.startDate.toString(),
            endDate = semester.endDate.toString(),
            target = PercentFormatter.formatTrimmed(semester.targetPercentage),
            attended = semester.openingAttendedPeriods.toString(),
            conducted = semester.openingConductedPeriods.toString(),
            workingDays = semester.workingDays,
            unitLabel = unit,
            trackingModeSummary = modeSummary,
            breakdownText = null,
        )
        return enrichEditor(base, records)
    }

    fun newSemesterEditor(
        existingCount: Int,
        today: LocalDate,
        defaultTarget: Double,
    ): SemesterEditorUi = SemesterEditorUi(
        mode = SemesterEditorMode.CREATE,
        semesterId = 0L,
        title = "New semester",
        name = "Semester ${existingCount + 1}",
        startDate = today.toString(),
        endDate = today.plusDays(120).toString(),
        target = PercentFormatter.formatTrimmed(defaultTarget),
        attended = "0",
        conducted = "0",
        workingDays = DEFAULT_WORKING_DAYS,
        unitLabel = "days",
        trackingModeSummary = "New semesters start in day-wise mode.",
        breakdownText = null,
    )

    fun enrichEditor(
        editor: SemesterEditorUi,
        records: List<AttendanceRecord>,
    ): SemesterEditorUi {
        if (editor.mode == SemesterEditorMode.CREATE) {
            return editor.copy(breakdownText = null, warnings = emptyList())
        }
        val start = parseDateOrNull(editor.startDate)
        val end = parseDateOrNull(editor.endDate)
        val validRange = start != null && end != null && !end.isBefore(start)
        val counted = records.filter { rec ->
            val inRange = if (validRange) {
                !rec.date.isBefore(start) && !rec.date.isAfter(end)
            } else {
                true
            }
            inRange && (rec.status == AttendanceStatus.PRESENT || rec.status == AttendanceStatus.ABSENT)
        }
        val calAttended = counted.sumOf { it.periodsPresent }
        val calConducted = counted.sumOf { it.periodsTotal }
        val attended = editor.attended.trim().toIntOrNull()
        val conducted = editor.conducted.trim().toIntOrNull()
        val breakdown = if (attended != null && conducted != null && attended >= 0 && conducted >= 0 && attended <= conducted) {
            "Base $attended / $conducted + Calendar $calAttended / $calConducted = ${attended + calAttended} / ${conducted + calConducted} ${editor.unitLabel}"
        } else {
            "Calendar marks: $calAttended / $calConducted ${editor.unitLabel}"
        }
        val warnings = ArrayList<String>()
        val alreadyIncludedCount = records.count { it.status == AttendanceStatus.ALREADY_INCLUDED }
        if (conducted == 0 && alreadyIncludedCount > 0) {
            val suffix = if (alreadyIncludedCount == 1) "mark" else "marks"
            warnings += "Setting conducted to 0 will clear $alreadyIncludedCount \"Already included\" $suffix."
        }
        if (validRange) {
            val outsideCount = records.count { rec ->
                (rec.status == AttendanceStatus.PRESENT ||
                    rec.status == AttendanceStatus.ABSENT ||
                    rec.status == AttendanceStatus.ALREADY_INCLUDED) &&
                    (rec.date.isBefore(start) || rec.date.isAfter(end))
            }
            if (outsideCount > 0) {
                val noun = if (outsideCount == 1) "mark falls" else "marks fall"
                warnings += "$outsideCount $noun outside this date range and won't be counted."
            }
        }
        return editor.copy(breakdownText = breakdown, warnings = warnings)
    }

    fun validateEditor(editor: SemesterEditorUi): Pair<ParsedSemesterForm?, List<String>> {
        val errors = ArrayList<String>()
        val name = editor.name.trim()
        if (name.isEmpty()) errors += "Enter a semester name."

        val start = parseDateOrNull(editor.startDate)
        val end = parseDateOrNull(editor.endDate)
        if (start == null) errors += "Enter start date as YYYY-MM-DD."
        if (end == null) errors += "Enter end date as YYYY-MM-DD."
        if (start != null && end != null && end.isBefore(start)) {
            errors += "End date can't be before start date."
        }

        val target = editor.target.trim().toDoubleOrNull()
        if (target == null || !target.isFinite() || target !in Semester.MIN_TARGET..Semester.MAX_TARGET) {
            errors += "Target must be between 0 and 100."
        }

        val attended = editor.attended.trim().toIntOrNull()
        val conducted = editor.conducted.trim().toIntOrNull()
        if (attended == null || attended < 0) errors += "Attended must be 0 or more."
        if (conducted == null || conducted < 0) errors += "Conducted must be 0 or more."
        if (attended != null && conducted != null && attended >= 0 && conducted >= 0 && attended > conducted) {
            errors += "Attended can't be more than conducted."
        }

        if (editor.workingDays.isEmpty()) errors += "Pick at least one working day."

        return if (errors.isEmpty() && start != null && end != null && target != null && attended != null && conducted != null) {
            ParsedSemesterForm(
                name = name,
                startDate = start,
                endDate = end,
                targetPercentage = target,
                openingAttended = attended,
                openingConducted = conducted,
                workingDays = editor.workingDays,
            ) to emptyList()
        } else {
            null to errors
        }
    }

    fun dayShortLabel(day: DayOfWeek): String =
        day.getDisplayName(TextStyle.SHORT, Locale.US).take(3)

    private fun unitWord(mode: TrackingMode): String =
        if (mode == TrackingMode.DAY_WISE) "days" else "periods"

    private fun parseDateOrNull(text: String): LocalDate? = try {
        LocalDate.parse(text.trim())
    } catch (_: DateTimeParseException) {
        null
    }

    fun formatTime(minuteOfDay: Int): String = formatTime(minuteOfDay, Locale.getDefault())

    fun formatTime(minuteOfDay: Int, locale: Locale): String {
        val normalized = ((minuteOfDay % UserSettings.MINUTES_PER_DAY) + UserSettings.MINUTES_PER_DAY) %
            UserSettings.MINUTES_PER_DAY
        val time = LocalTime.of(normalized / 60, normalized % 60)
        return DateTimeFormatter.ofPattern("h:mm a", locale).format(time)
    }

    /** Rounds to the nearest 5 minutes because the editor steps minutes in 5-minute increments. */
    fun timeDialog(kind: ReminderKind, minuteOfDay: Int): ReminderTimeDialogUi {
        val normalized = ((minuteOfDay % UserSettings.MINUTES_PER_DAY) + UserSettings.MINUTES_PER_DAY) %
            UserSettings.MINUTES_PER_DAY
        val snapped = ((normalized + 2) / 5) * 5
        val hour = (snapped / 60) % 24
        val minute = snapped % 60
        return ReminderTimeDialogUi(
            kind = kind,
            title = when (kind) {
                ReminderKind.MORNING -> "Morning reminder time"
                ReminderKind.EVENING -> "Evening reminder time"
            },
            timeText = formatTime(hour * 60 + minute),
            hour = hour,
            minute = minute,
        )
    }

    fun adjustHour(hour: Int, delta: Int): Int = ((hour + delta) % 24 + 24) % 24

    fun adjustMinute(minute: Int, delta: Int): Int = ((minute + delta * 5) % 60 + 60) % 60

    fun timeDialogAfter(
        dialog: ReminderTimeDialogUi,
        hour: Int,
        minute: Int,
    ): ReminderTimeDialogUi = dialog.copy(
        hour = hour,
        minute = minute,
        timeText = formatTime(hour * 60 + minute),
    )
}
