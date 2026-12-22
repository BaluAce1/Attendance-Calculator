package com.attbot.di

import com.attbot.core.common.SystemTimeProvider
import com.attbot.domain.time.TimeProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Application-wide bindings.
 *
 * Wires the clock. Storage and repository bindings live in [DatabaseModule] and
 * [RepositoryModule].
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTimeProvider(): TimeProvider = SystemTimeProvider()

    /**
     * Application-lifetime scope for work that must not be tied to an Activity or ViewModel,
     * such as keeping the home-screen widget in sync with the database while the process is alive.
     * A [SupervisorJob] keeps one failed child from cancelling the others.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * How long the inline Undo prompt stays visible after a mark. The ViewModel clears the
     * prompt after this delay; the UI fades the row out on its own.
     */
    @Provides
    @Singleton
    @Named("undoTimeoutMillis")
    fun provideUndoTimeoutMillis(): Long = 3_000L
}
