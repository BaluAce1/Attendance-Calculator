package com.attbot.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.attbot.actions.TodayMarkKind
import com.attbot.di.AttBotEntryPoint
import dagger.hilt.android.EntryPointAccessors

/**
 * Glance callback for the widget's Present / Absent buttons. Runs in the Glance action receiver
 * (background) and writes through the same [com.attbot.actions.TodayActionHandler] as reminder
 * notifications, then refreshes every placed widget from the fresh state. There is deliberately
 * no "No class" action on the widget.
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
