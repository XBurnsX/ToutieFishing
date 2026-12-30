package com.toutie.fishing.core.billing.di

import com.toutie.fishing.core.billing.data.BillingManagerImpl
import com.toutie.fishing.core.billing.domain.BillingManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BillingModule {
    @Binds
    @Singleton
    abstract fun bindBillingManager(impl: BillingManagerImpl): BillingManager
}
