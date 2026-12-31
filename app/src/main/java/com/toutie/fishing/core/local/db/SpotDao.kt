package com.toutie.fishing.core.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SpotDao {
    @Query("SELECT * FROM spots ORDER BY createdAt DESC") fun observeAll(): Flow<List<SpotEntity>>

    @Insert suspend fun insert(item: SpotEntity): Long

    @Update suspend fun update(item: SpotEntity)

    @Delete suspend fun delete(item: SpotEntity)
}
