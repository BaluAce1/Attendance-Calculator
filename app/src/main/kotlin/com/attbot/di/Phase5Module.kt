package com.attbot.di

import com.attbot.reminders.AndroidNotificationGate
import com.attbot.reminders.AndroidReminderNotifier
import com.attbot.reminders.NotificationGate
import com.attbot.reminders.ReminderNotifier
import com.attbot.reminders.ReminderScheduler
import com.attbot.reminders.WorkManagerReminderScheduler
import com.attbot.settings.AndroidSystemSettingsNavigator
import com.attbot.settings.SystemSettingsNavigator
import com.attbot.widget.AndroidWidgetPinManager
import com.attbot.widget.GlanceWidgetUpdater
import com.attbot.widget.WidgetPinManager
import com.attbot.widget.WidgetRefreshScheduler
import com.attbot.widget.WidgetUpdater
import com.attbot.widget.WorkManagerWidgetRefreshScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the Phase 5 reminder + widget platform implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class Phase5Module {

    @Binds
    @Singleton
    abstract fun bindNotificationGate(impl: AndroidNotificationGate): NotificationGate

    @Binds
    @Singleton
    abstract fun bindReminderNotifier(impl: AndroidReminderNotifier): ReminderNotifier

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(impl: WorkManagerReminderScheduler): ReminderScheduler

    @Binds
    @Singleton
    abstract fun bindWidgetUpdater(impl: GlanceWidgetUpdater): WidgetUpdater

    @Binds
    @Singleton
    abstract fun bindWidgetRefreshScheduler(
        impl: WorkManagerWidgetRefreshScheduler,
    ): WidgetRefreshScheduler

    @Binds
    @Singleton
    abstract fun bindWidgetPinManager(impl: AndroidWidgetPinManager): WidgetPinManager

    @Binds
    @Singleton
    abstract fun bindSystemSettingsNavigator(impl: AndroidSystemSettingsNavigator): SystemSettingsNavigator
}
