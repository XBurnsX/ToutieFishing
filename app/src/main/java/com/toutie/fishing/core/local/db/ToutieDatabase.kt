package com.toutie.fishing.core.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [LogbookEntity::class, MapEntity::class], version = 1, exportSchema = false)
abstract class ToutieDatabase : RoomDatabase() {
    abstract fun catchDao(): CatchDao
}
