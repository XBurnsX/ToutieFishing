package com.toutie.fishing.core.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE id = :id") fun observe(id: Long): Flow<SessionEntity?>

    @Insert suspend fun insert(item: SessionEntity): Long

    @Update suspend fun update(item: SessionEntity)

    @Query("SELECT * FROM session_catches WHERE sessionId = :id AND byOther = 0 ORDER BY at ASC")
    fun observeCatches(id: Long): Flow<List<SessionCatchEntity>>

    /** Mes prises seulement: celles des autres pêcheurs ne comptent dans aucune statistique. */
    @Query("SELECT * FROM session_catches WHERE byOther = 0 ORDER BY at DESC")
    fun observeAllCatches(): Flow<List<SessionCatchEntity>>

    /** Prises d'un autre pêcheur: épingles mauves sur la carte, rien d'autre. */
    @Query("SELECT * FROM session_catches WHERE byOther = 1 ORDER BY at DESC")
    fun observeOtherCatches(): Flow<List<SessionCatchEntity>>

    @Query("SELECT * FROM session_lure_uses ORDER BY startedAt ASC")
    fun observeAllUses(): Flow<List<SessionLureUseEntity>>

    @Query("SELECT * FROM sessions") fun observeAllSessions(): Flow<List<SessionEntity>>

    @Insert suspend fun insertCatch(item: SessionCatchEntity): Long

    @Query("DELETE FROM session_catches WHERE id = :id") suspend fun deleteCatch(id: Long)

    @Query("SELECT * FROM session_catches WHERE id = :id") suspend fun getCatch(id: Long): SessionCatchEntity?

    @Update suspend fun updateCatch(item: SessionCatchEntity)

    @Query("SELECT * FROM session_lure_uses WHERE sessionId = :id ORDER BY startedAt ASC")
    fun observeUses(id: Long): Flow<List<SessionLureUseEntity>>

    @Insert suspend fun insertUse(item: SessionLureUseEntity): Long

    @Update suspend fun updateUse(item: SessionLureUseEntity)

    @Query("SELECT * FROM session_pauses ORDER BY startedAt ASC")
    fun observeAllPauses(): Flow<List<SessionPauseEntity>>

    @Insert suspend fun insertLoss(item: LureLossEntity): Long

    @Query("SELECT * FROM lure_losses ORDER BY at ASC")
    fun observeAllLosses(): Flow<List<LureLossEntity>>

    @Insert suspend fun insertPause(item: SessionPauseEntity): Long

    @Query("UPDATE session_pauses SET endedAt = :end WHERE sessionId = :sessionId AND endedAt IS NULL")
    suspend fun closePause(sessionId: Long, end: Long)
}
