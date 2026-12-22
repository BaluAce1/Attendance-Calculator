package com.attbot.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Launcher widget pinning, abstracted so Settings can be tested without a real launcher. */
interface WidgetPinManager {
    fun isPinSupported(): Boolean

    /** Asks the launcher to pin the AttBot widget; returns false when unsupported. */
    fun requestPin(): Boolean
}

@Singleton
class AndroidWidgetPinManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : WidgetPinManager {

    override fun isPinSupported(): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    override fun requestPin(): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(context, AttBotWidgetReceiver::class.java)
        return manager.requestPinAppWidget(provider, null, null)
    }
}
