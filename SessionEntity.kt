package com.example.tvsniffer.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val url: String,
    val method: String,
    val statusCode: Int,
    val timestamp: Long
)
