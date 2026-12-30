package com.toutie.fishing.core.firebase.storage.di

import com.toutie.fishing.core.firebase.storage.data.StorageRepositoryImpl
import com.toutie.fishing.core.firebase.storage.domain.StorageRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindStorageRepository(impl: StorageRepositoryImpl): StorageRepository
}
