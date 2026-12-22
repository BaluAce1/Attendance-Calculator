package com.attbot.di

import javax.inject.Qualifier

/**
 * Qualifier for the single application-lifetime [kotlinx.coroutines.CoroutineScope].
 *
 * Used by components that must outlive a screen or an activity (e.g. the widget refresh observer)
 * without leaking a `lifecycleScope`. The scope never gets cancelled: it is cancelled by the
 * process dying, which is exactly the lifetime we want for "keep the widget in sync".
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
