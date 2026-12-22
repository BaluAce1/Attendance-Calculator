package com.attbot.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Refreshes every placed AttBot widget from current repository data. */
interface WidgetUpdater {
    suspend fun updateAll()
}

@Singleton
class GlanceWidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
) : WidgetUpdater {
    override suspend fun updateAll() {
        AttBotWidget().updateAll(context)
    }
}
