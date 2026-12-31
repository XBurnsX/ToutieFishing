package com.toutie.fishing.core.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [LogbookEntity::class, MapEntity::class, EquipmentEntity::class, SpotEntity::class, SessionEntity::class, SessionCatchEntity::class, SessionLureUseEntity::class, SessionPauseEntity::class, LureLossEntity::class], version = 19, exportSchema = false)
abstract class ToutieDatabase : RoomDatabase() {
    abstract fun catchDao(): CatchDao

    abstract fun equipmentDao(): EquipmentDao

    abstract fun spotDao(): SpotDao

    abstract fun sessionDao(): SessionDao
}
