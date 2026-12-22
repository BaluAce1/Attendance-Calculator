package com.attbot.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Manifest receiver that hands the launcher's widget lifecycle to [AttBotWidget]. */
class AttBotWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AttBotWidget()
}
