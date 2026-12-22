package com.attbot.di

import com.attbot.actions.TodayActionHandler
import com.attbot.reminders.ReminderNotifier
import com.attbot.widget.WidgetStateLoader
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt entry point for non-injected platform entry points (the Glance widget and the reminder
 * action BroadcastReceiver), so they can reach the same singletons as the rest of the app without
 * duplicating graph setup.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AttBotEntryPoint {
    fun todayActionHandler(): TodayActionHandler

    fun reminderNotifier(): ReminderNotifier

    fun widgetStateLoader(): WidgetStateLoader
}
