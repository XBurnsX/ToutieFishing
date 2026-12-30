package com.toutie.fishing.core.firebase.firestore.di

import com.toutie.fishing.core.firebase.firestore.data.FirestoreRepositoryImpl
import com.toutie.fishing.core.firebase.firestore.data.UserPlanRepositoryImpl
import com.toutie.fishing.core.firebase.firestore.domain.FirestoreRepository
import com.toutie.fishing.core.firebase.firestore.domain.UserPlanRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FirestoreModule {
    @Binds
    @Singleton
    abstract fun bindFirestoreRepository(impl: FirestoreRepositoryImpl): FirestoreRepository

    @Binds
    @Singleton
    abstract fun bindUserPlanRepository(impl: UserPlanRepositoryImpl): UserPlanRepository
}
