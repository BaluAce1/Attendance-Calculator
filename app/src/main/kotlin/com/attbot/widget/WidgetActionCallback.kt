package com.attbot.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.attbot.actions.TodayMarkKind
import com.attbot.di.AttBotEntryPoint
import dagger.hilt.android.EntryPointAccessors

/**
 * Glance callback for the widget's Present / Absent / No class stickers. Runs in the Glance
 * session (background) and writes through the same [com.attbot.actions.TodayActionHandler] as
 * reminder notifications, then redraws all widgets from the fresh state.
 */
class WidgetActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val rawKind = parameters[WidgetActionKeys.MARK_KIND] ?: return
        val markKind = TodayMarkKind.entries.firstOrNull { it.name == rawKind } ?: return
        val semesterId = parameters[WidgetActionKeys.SEMESTER_ID] ?: return
        val epochDay = parameters[WidgetActionKeys.DATE_EPOCH_DAY] ?: return
        val handler = EntryPointAccessors.fromApplication(
            context.applicationContext,
            AttBotEntryPoint::class.java,
        ).todayActionHandler()
        handler.mark(markKind, semesterId, epochDay)
    }
}
