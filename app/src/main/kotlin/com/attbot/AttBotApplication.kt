package com.attbot

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point.
 *
 * Intentionally does NO heavy work in onCreate(): no database opens, no JSON parsing,
 * no synchronous DataStore reads. Startup work is deferred to background components
 * (see README "Performance notes").
 *
 * Implements [Configuration.Provider] so WorkManager is initialised on demand with Hilt's
 * [HiltWorkerFactory] (the default `WorkManagerInitializer` is removed in the manifest). The
 * factory is injected lazily by Hilt before any component asks for WorkManager.
 */
@HiltAndroidApp
class AttBotApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
