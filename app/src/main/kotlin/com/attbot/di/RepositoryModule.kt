package com.attbot.di

import com.attbot.data.local.datastore.DataStoreHolidaySeedMarker
import com.attbot.data.local.datastore.DataStoreSettingsRepository
import com.attbot.data.local.seed.HolidaySeedMarker
import com.attbot.data.repository.RoomAttendanceRepository
import com.attbot.data.repository.RoomHolidayRepository
import com.attbot.data.repository.RoomSemesterRepository
import com.attbot.data.repository.RoomTimetableRepository
import com.attbot.domain.repository.AttendanceRepository
import com.attbot.domain.repository.HolidayRepository
import com.attbot.domain.repository.SemesterRepository
import com.attbot.domain.repository.SettingsRepository
import com.attbot.domain.repository.TimetableRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the Room / DataStore repository implementations to the domain contracts. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSemesterRepository(impl: RoomSemesterRepository): SemesterRepository

    @Binds
    @Singleton
    abstract fun bindAttendanceRepository(impl: RoomAttendanceRepository): AttendanceRepository

    @Binds
    @Singleton
    abstract fun bindTimetableRepository(impl: RoomTimetableRepository): TimetableRepository

    @Binds
    @Singleton
    abstract fun bindHolidayRepository(impl: RoomHolidayRepository): HolidayRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindHolidaySeedMarker(impl: DataStoreHolidaySeedMarker): HolidaySeedMarker
}
