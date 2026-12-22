package com.attbot.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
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
    private val stateLoader: WidgetStateLoader,
) : WidgetUpdater {
    override suspend fun updateAll() {
        val ids = GlanceAppWidgetManager(context).getGlanceIds(AttBotWidget::class.java)
        if (ids.isEmpty()) return
        val state = stateLoader.load()
        val widget = AttBotWidget()
        for (id in ids) {
            var changed = false
            // Persist the fresh state first: update() only pokes an already-running session with a
            // state-change event, and the session recomposes from currentState<Preferences>().
            updateAppWidgetState(context, id) { preferences ->
                if (WidgetStateCodec.read(preferences) != state) {
                    WidgetStateCodec.write(preferences, state)
                    changed = true
                }
            }
            // Identical state means identical pixels (the content is a pure function of it), so a
            // redraw would only re-render every bitmap. Refresh triggers are frequent (each DB
            // change, every resume, the midnight worker), so skipping here is the difference
            // between "cheap no-op" and "re-render the whole widget several times a minute".
            if (changed) widget.update(context, id)
        }
    }
}
