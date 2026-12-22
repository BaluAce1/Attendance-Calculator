package com.attbot.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.attbot.data.local.db.AttBotDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Storage singletons: Room database + DAOs and the Preferences DataStore file. */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AttBotDatabase =
        Room.databaseBuilder(context, AttBotDatabase::class.java, AttBotDatabase.NAME).build()

    @Provides
    fun provideSemesterDao(db: AttBotDatabase) = db.semesterDao()

    @Provides
    fun provideAttendanceDao(db: AttBotDatabase) = db.attendanceDao()

    @Provides
    fun provideTimetableDao(db: AttBotDatabase) = db.timetableDao()

    @Provides
    fun provideHolidayDao(db: AttBotDatabase) = db.holidayDao()

    @Provides
    fun provideSummaryDao(db: AttBotDatabase) = db.summaryDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("attbot_settings") },
        )
}
