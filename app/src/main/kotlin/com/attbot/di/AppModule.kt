package com.attbot.di

import com.attbot.core.common.SystemTimeProvider
import com.attbot.domain.time.TimeProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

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
     * How long the inline Undo prompt stays visible after a mark. The ViewModel clears the
     * prompt after this delay; the UI fades the row out on its own.
     */
    @Provides
    @Singleton
    @Named("undoTimeoutMillis")
    fun provideUndoTimeoutMillis(): Long = 3_000L
}
