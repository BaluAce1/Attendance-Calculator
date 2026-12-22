package com.attbot.widget

import android.util.Log
import com.attbot.data.local.db.AttBotDatabase
import com.attbot.di.ApplicationScope
import com.attbot.domain.repository.SettingsRepository
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Keeps placed widgets in sync with data changes made **inside** the app.
 *
 * Before this, the widget only refreshed on `MainActivity.onResume`, quick actions and reminders.
 * `onResume` fires *before* the user marks today, so marking on Home and then going back to the
 * launcher left yesterday's numbers on the widget until the app was opened again. This observer
 * watches the Room tables the widget reads plus the settings DataStore and refreshes in the
 * application scope, so it survives the Activity being stopped or recreated.
 *
 * Refreshes are coalesced (250 ms) because a single save writes records and the cached summary in
 * one transaction, and a semester edit touches several tables. [GlanceWidgetUpdater] additionally
 * skips redraws when the computed state is unchanged, so the extra triggers stay cheap.
 *
 * Background-only changes (widget quick actions, reminder workers) refresh explicitly and do not
 * depend on this observer, which only runs while the app process is alive.
 */
@Singleton
class WidgetRefreshObserver @Inject constructor(
    private val database: AttBotDatabase,
    private val settingsRepository: SettingsRepository,
    private val widgetUpdater: WidgetUpdater,
    @param:ApplicationScope private val scope: CoroutineScope,
) {

    private val started = AtomicBoolean(false)

    /** `replay = 1` guarantees the first refresh is not lost before the collector subscribes. */
    private val requests = MutableSharedFlow<Unit>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Idempotent; called once per process from [com.attbot.MainActivity]. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            merge(
                requests,
                database.invalidationTracker.createFlow(*WATCHED_TABLES).map { },
                settingsRepository.settings.drop(1).map { },
            ).collectLatest {
                delay(DEBOUNCE_MILLIS)
                refreshNow()
            }
        }
        requestRefresh()
    }

    /** Asks for a refresh on the next coalesced tick (e.g. when the app returns to the foreground). */
    fun requestRefresh() {
        requests.tryEmit(Unit)
    }

    private suspend fun refreshNow() {
        runCatching { widgetUpdater.updateAll() }
            .onFailure { error -> Log.w(TAG, "Widget refresh failed", error) }
    }

    companion object {
        private const val TAG = "WidgetRefreshObserver"
        private const val DEBOUNCE_MILLIS = 250L

        /** Room table names the widget's numbers depend on (see the entity declarations). */
        internal val WATCHED_TABLES = arrayOf(
            "attendance_records",
            "semesters",
            "weekly_timetable",
            "holidays",
        )
    }
}
