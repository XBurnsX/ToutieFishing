package com.toutie.fishing.core.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EquipmentDao {
    @Query("SELECT * FROM equipment WHERE archived = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<EquipmentEntity>>

    /** Avec les articles retirés: pour que stats et historique gardent leurs noms. */
    @Query("SELECT * FROM equipment ORDER BY createdAt DESC")
    fun observeAllWithArchived(): Flow<List<EquipmentEntity>>

    @Query(
        "SELECT (SELECT COUNT(*) FROM session_lure_uses WHERE lureId = :id) + " +
            "(SELECT COUNT(*) FROM session_catches WHERE lureId = :id) + " +
            "(SELECT COUNT(*) FROM sessions WHERE rodId = :id)"
    )
    suspend fun historyCount(id: Long): Int

    @Query("SELECT * FROM equipment WHERE id = :id") fun observe(id: Long): Flow<EquipmentEntity?>

    @Insert suspend fun insert(item: EquipmentEntity): Long

    @Update suspend fun update(item: EquipmentEntity)

    @Delete suspend fun delete(item: EquipmentEntity)
}
