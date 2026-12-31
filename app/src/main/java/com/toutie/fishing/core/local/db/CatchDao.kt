package com.toutie.fishing.core.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CatchDao {
    @Query("SELECT * FROM logbooks ORDER BY waktuMillis DESC")
    fun observeLogbooks(): Flow<List<LogbookEntity>>

    @Query("SELECT * FROM maps") fun observeMaps(): Flow<List<MapEntity>>

    @Query("SELECT COUNT(*) FROM logbooks") fun observeCount(): Flow<Int>

    @Upsert suspend fun upsertLogbook(entity: LogbookEntity)

    @Query("SELECT * FROM logbooks WHERE id = :id") suspend fun getLogbook(id: String): LogbookEntity?

    @Upsert suspend fun upsertMap(entity: MapEntity)

    @Query("DELETE FROM logbooks WHERE id = :id") suspend fun deleteLogbook(id: String)

    @Query("DELETE FROM maps WHERE logbookId = :logbookId")
    suspend fun deleteMapsForLogbook(logbookId: String)
}
