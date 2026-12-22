package com.attbot.actions

import android.util.Log
import com.attbot.widget.WidgetUpdater
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared entry point for a quick action coming from the widget or a reminder notification.
 * Applies the mark through [TodayMarkService] and refreshes every placed widget afterwards
 * (even when the action was ignored, so a stale widget gets redrawn from current data).
 */
@Singleton
class TodayActionHandler @Inject constructor(
    private val todayMarkService: TodayMarkService,
    private val widgetUpdater: WidgetUpdater,
) {
    suspend fun mark(kind: TodayMarkKind, semesterId: Long, dateEpochDay: Long): MarkOutcome {
        val outcome = todayMarkService.mark(kind, semesterId, LocalDate.ofEpochDay(dateEpochDay))
        runCatching { widgetUpdater.updateAll() }
            .onFailure { error ->
                Log.w(TAG, "Widget refresh failed after $kind quick action", error)
            }
        return outcome
    }

    private companion object {
        const val TAG = "TodayActionHandler"
    }
}
