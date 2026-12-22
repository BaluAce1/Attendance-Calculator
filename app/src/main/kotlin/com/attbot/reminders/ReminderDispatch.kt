package com.attbot.reminders

import com.attbot.domain.model.TrackingMode
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import com.attbot.domain.time.TimeProvider
import com.attbot.widget.WidgetUpdater
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * The decision + side-effect body of a fired reminder. Extracted from the WorkManager worker so
 * it can be unit tested with the real in-memory repositories and fake notifier/scheduler.
 *
 * Flow on every run:
 * 1. Read settings + active semester. If reminders are no longer opted-in/enabled, cancel the
 *    chain and stop (nothing is posted).
 * 2. Append the next occurrence **first** so a failure while reading/posting can never stop
 *    tomorrow's reminder (the worker always reports success, so WorkManager never doubles the chain
 *    by retrying).
 * 3. Ignore a stale run whose scheduled local day is no longer today (e.g. delayed across midnight).
 * 4. Skip posting when notification permission is missing; the chain keeps running so reminders
 *    resume as soon as the user allows notifications.
 * 5. Apply the pure [ReminderStateFactory] rules (morning: conducted class days; evening: conducted
 *    class days still unmarked) and post via [ReminderNotifier]. Never auto-marks anything.
 */
@Singleton
class ReminderDispatch @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val timetableRepository: TimetableRepository,
    private val attendanceRepository: AttendanceRepository,
    private val holidayRepository: HolidayRepository,
    private val timeProvider: TimeProvider,
    private val notificationGate: NotificationGate,
    private val notifier: ReminderNotifier,
    private val scheduler: ReminderScheduler,
    private val widgetUpdater: WidgetUpdater,
) {

    /** Returns true when a notification was actually posted. */
    suspend fun dispatch(kind: ReminderKind, scheduledEpochDay: Long): Boolean {
        val settings = settingsRepository.getSettings()
        val semester = semesterRepository.getActiveSemester()
        val enabled = settings.notificationsAsked &&
            kind.isEnabled(settings) &&
            semester != null
        if (!enabled) {
            scheduler.cancel(kind)
            return false
        }

        scheduler.scheduleNext(kind, kind.minuteOfDay(settings))

        val today = timeProvider.today()
        if (today.toEpochDay() != scheduledEpochDay) return false
        if (!notificationGate.canPostNotifications()) return false

        val timetable = if (
            semester.trackingMode == TrackingMode.PERIOD_WISE && semester.usesWeeklyTimetable
        ) {
            timetableRepository.getTimetable(semester.id)
        } else {
            null
        }
        val records = attendanceRepository.observeRecords(semester.id).first()
        val holidays = holidayRepository.observeEnabledHolidayDates(settings.selectedStateCode).first()
        val decision = ReminderStateFactory.decide(
            kind = kind,
            semester = semester,
            timetable = timetable,
            records = records,
            enabledHolidayDates = holidays,
            today = today,
            now = timeProvider.now(),
        ) ?: return false

        val posted = runCatching { notifier.show(decision) }.isSuccess
        runCatching { widgetUpdater.updateAll() }
        return posted
    }
}
