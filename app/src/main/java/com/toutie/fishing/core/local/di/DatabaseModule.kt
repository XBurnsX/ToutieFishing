package com.toutie.fishing.core.local.di

import android.content.Context
import androidx.room.Room
import com.toutie.fishing.core.local.db.CatchDao
import com.toutie.fishing.core.local.db.ToutieDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ToutieDatabase =
        Room.databaseBuilder(context, ToutieDatabase::class.java, "toutiefishing.db").build()

    @Provides fun provideCatchDao(db: ToutieDatabase): CatchDao = db.catchDao()
}
