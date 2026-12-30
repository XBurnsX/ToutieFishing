package com.toutie.fishing.core.firebase.auth.di

import com.toutie.fishing.core.firebase.auth.data.AuthRepositoryImpl
import com.toutie.fishing.core.firebase.auth.domain.AuthRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository
}
