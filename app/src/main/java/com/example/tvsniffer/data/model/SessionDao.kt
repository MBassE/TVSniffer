package com.example.tvsniffer.data.model
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
@Dao
interface SessionDao {
    @Insert suspend fun insertSession(session: SessionEntity): Long
    @Query("SELECT * FROM sessions ORDER BY timestamp DESC LIMIT 500")
    fun observeSessions(): Flow<List<SessionEntity>>
    @Query("SELECT * FROM sessions ORDER BY timestamp DESC")
    suspend fun getAllSessions(): List<SessionEntity>
    @Query("DELETE FROM sessions") suspend fun clear()
}
