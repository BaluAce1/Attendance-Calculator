package com.attbot.di

import com.attbot.backup.BackupController
import com.attbot.backup.RoomBackupController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the Phase 6 backup/restore implementation. */
@Module
@InstallIn(SingletonComponent::class)
abstract class Phase6Module {

    @Binds
    @Singleton
    abstract fun bindBackupController(impl: RoomBackupController): BackupController
}
