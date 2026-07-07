package com.example.tvsniffer.data.model

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface SessionDao {
    @Insert
    suspend fun insertSession(session: SessionEntity)

    @Query("SELECT * FROM sessions")
    suspend fun getAllSessions(): List<SessionEntity>
}
