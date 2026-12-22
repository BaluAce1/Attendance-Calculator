package com.attbot.testing

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.attbot.actions.TodayActionHandler
import com.attbot.actions.TodayMarkService
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.data.local.db.SummaryCache
import com.attbot.data.repository.RoomAttendanceRepository
import com.attbot.data.repository.RoomHolidayRepository
import com.attbot.data.repository.RoomSemesterRepository
import com.attbot.data.repository.RoomTimetableRepository
import com.attbot.domain.model.UserSettings
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.time.TimeProvider
import com.attbot.reminders.ReminderDispatch
import com.attbot.ui.calendar.CalendarViewModel
import com.attbot.ui.home.HomeViewModel
import com.attbot.ui.holidays.HolidaysViewModel
import com.attbot.ui.onboarding.OnboardingViewModel
import com.attbot.ui.plan.PlanViewModel
import com.attbot.ui.settings.SettingsViewModel
import com.attbot.ui.start.AppStartViewModel
import com.attbot.widget.WidgetStateLoader
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Deterministic clock for tests. */
class FixedTimeProvider(
    @Volatile var fixedToday: LocalDate,
    @Volatile var fixedNow: Instant,
) : TimeProvider {
    override fun now(): Instant = fixedNow
    override fun today(): LocalDate = fixedToday
}

/** In-memory SettingsRepository for fast, hermetic tests (DataStore is tested separately). */
class InMemorySettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state
    val current: UserSettings get() = state.value
    override suspend fun getSettings(): UserSettings = state.value
    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings): UserSettings {
        state.update(transform)
        return state.value
    }
}

/**
 * Real Room (in-memory) + real repositories wired exactly like production, for DAO/repository,
 * ViewModel and Compose UI tests. Call [close] when done.
 */
class TestGraph(
    val clock: FixedTimeProvider,
    val settingsRepository: InMemorySettingsRepository = InMemorySettingsRepository(),
    private val undoTimeoutMillis: Long = 3_000L,
) {
    // Dedicated Room executors so [close] can drain every in-flight query/refresh before the test
    // resets Dispatchers.Main; otherwise a late Room continuation can resume on Main concurrently
    // with the next test's setMain/resetMain and trip kotlinx-coroutines-test's concurrency guard.
    private val dbQueryExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "attbot-test-room-query").apply { isDaemon = true }
    }
    private val dbTransactionExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "attbot-test-room-tx").apply { isDaemon = true }
    }

    val db: AttBotDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AttBotDatabase::class.java,
    ).allowMainThreadQueries()
        .setQueryExecutor(dbQueryExecutor)
        .setTransactionExecutor(dbTransactionExecutor)
        .build()

    val summaryCache: SummaryCache = SummaryCache(
        semesterDao = db.semesterDao(),
        attendanceDao = db.attendanceDao(),
        timetableDao = db.timetableDao(),
        holidayDao = db.holidayDao(),
        summaryDao = db.summaryDao(),
        settingsRepository = settingsRepository,
        timeProvider = clock,
    )
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    val semesterRepository = RoomSemesterRepository(db, summaryCache)
    val attendanceRepository = RoomAttendanceRepository(db, summaryCache)
    val timetableRepository = RoomTimetableRepository(db, summaryCache)
    val holidaySeedMarker = InMemoryHolidaySeedMarker()
    val holidayRepository = RoomHolidayRepository(appContext, db, summaryCache, holidaySeedMarker)

    // Phase 5 fakes shared by the ViewModels and dispatch tests.
    val reminderScheduler = FakeReminderScheduler()
    val notificationGate = FakeNotificationGate()
    val reminderNotifier = FakeReminderNotifier()
    val widgetUpdater = FakeWidgetUpdater()
    val widgetRefreshScheduler = FakeWidgetRefreshScheduler()
    val widgetPinManager = FakeWidgetPinManager()
    val systemSettingsNavigator = FakeSystemSettingsNavigator()
    val backupController = FakeBackupController()

    val todayMarkService: TodayMarkService = TodayMarkService(
        attendanceRepository = attendanceRepository,
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        holidayRepository = holidayRepository,
        settingsRepository = settingsRepository,
        timeProvider = clock,
    )

    val todayActionHandler: TodayActionHandler = TodayActionHandler(
        todayMarkService = todayMarkService,
        widgetUpdater = widgetUpdater,
    )

    val reminderDispatch: ReminderDispatch = ReminderDispatch(
        settingsRepository = settingsRepository,
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        attendanceRepository = attendanceRepository,
        holidayRepository = holidayRepository,
        timeProvider = clock,
        notificationGate = notificationGate,
        notifier = reminderNotifier,
        scheduler = reminderScheduler,
        widgetUpdater = widgetUpdater,
    )

    val widgetStateLoader: WidgetStateLoader = WidgetStateLoader(
        attendanceRepository = attendanceRepository,
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        holidayRepository = holidayRepository,
        settingsRepository = settingsRepository,
        timeProvider = clock,
    )

    /**
     * Owns every ViewModel built by this graph so [close] can cancel their `viewModelScope`s
     * before the database is closed (otherwise a live Room flow can race the close).
     */
    private val viewModelStore = ViewModelStore()
    private var viewModelCount = 0

    private fun <T : ViewModel> retain(viewModel: T): T {
        viewModelStore.put("vm-${viewModelCount++}", viewModel)
        return viewModel
    }

    fun homeViewModel(): HomeViewModel = retain(HomeViewModel(
        attendanceRepository = attendanceRepository,
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        holidayRepository = holidayRepository,
        settingsRepository = settingsRepository,
        timeProvider = clock,
        undoTimeoutMillis = undoTimeoutMillis,
    ))

    fun onboardingViewModel(): OnboardingViewModel = retain(OnboardingViewModel(
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        settingsRepository = settingsRepository,
        timeProvider = clock,
    ))

    fun startViewModel(): AppStartViewModel = retain(AppStartViewModel(
        settingsRepository = settingsRepository,
        semesterRepository = semesterRepository,
        holidayRepository = holidayRepository,
        attendanceRepository = attendanceRepository,
        timeProvider = clock,
        reminderScheduler = reminderScheduler,
        widgetRefreshScheduler = widgetRefreshScheduler,
    ))

    fun calendarViewModel(): CalendarViewModel = retain(CalendarViewModel(
        attendanceRepository = attendanceRepository,
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        holidayRepository = holidayRepository,
        settingsRepository = settingsRepository,
        timeProvider = clock,
    ))

    fun holidaysViewModel(): HolidaysViewModel = retain(HolidaysViewModel(
        holidayRepository = holidayRepository,
        settingsRepository = settingsRepository,
        semesterRepository = semesterRepository,
        attendanceRepository = attendanceRepository,
        timeProvider = clock,
    ))

    fun planViewModel(): PlanViewModel = retain(PlanViewModel(
        attendanceRepository = attendanceRepository,
        semesterRepository = semesterRepository,
        timetableRepository = timetableRepository,
        holidayRepository = holidayRepository,
        settingsRepository = settingsRepository,
        timeProvider = clock,
    ))

    fun settingsViewModel(): SettingsViewModel = retain(SettingsViewModel(
        settingsRepository = settingsRepository,
        semesterRepository = semesterRepository,
        attendanceRepository = attendanceRepository,
        notificationGate = notificationGate,
        reminderScheduler = reminderScheduler,
        widgetPinManager = widgetPinManager,
        widgetUpdater = widgetUpdater,
        systemSettingsNavigator = systemSettingsNavigator,
        backupController = backupController,
        timeProvider = clock,
    ))

    fun close() {
        viewModelStore.clear()
        db.close()
        dbQueryExecutor.shutdown()
        dbTransactionExecutor.shutdown()
        dbQueryExecutor.awaitTermination(5, TimeUnit.SECONDS)
        dbTransactionExecutor.awaitTermination(5, TimeUnit.SECONDS)
    }
}
