package com.toutie.fishing.core.local.di

import android.content.Context
import androidx.room.Room
import com.toutie.fishing.core.local.db.CatchDao
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.Migrations
import com.toutie.fishing.core.local.db.SessionDao
import com.toutie.fishing.core.local.db.SpotDao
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
        Room.databaseBuilder(context, ToutieDatabase::class.java, "toutiefishing.db")
            .addMigrations(Migrations.MIGRATION_1_2, Migrations.MIGRATION_2_3, Migrations.MIGRATION_3_4, Migrations.MIGRATION_4_5, Migrations.MIGRATION_5_6, Migrations.MIGRATION_6_7, Migrations.MIGRATION_7_8, Migrations.MIGRATION_8_9, Migrations.MIGRATION_9_10, Migrations.MIGRATION_10_11, Migrations.MIGRATION_11_12, Migrations.MIGRATION_12_13, Migrations.MIGRATION_13_14, Migrations.MIGRATION_14_15, Migrations.MIGRATION_15_16, Migrations.MIGRATION_16_17, Migrations.MIGRATION_17_18, Migrations.MIGRATION_18_19, Migrations.MIGRATION_19_20, Migrations.MIGRATION_20_21, Migrations.MIGRATION_21_22, Migrations.MIGRATION_22_23)
            .build()

    @Provides fun provideCatchDao(db: ToutieDatabase): CatchDao = db.catchDao()

    @Provides fun provideSpotDao(db: ToutieDatabase): SpotDao = db.spotDao()

    @Provides fun provideSessionDao(db: ToutieDatabase): SessionDao = db.sessionDao()

    @Provides fun provideEquipmentDao(db: ToutieDatabase): EquipmentDao = db.equipmentDao()
}
