package com.example.tvsniffer.data.model
import androidx.room.Entity
import androidx.room.PrimaryKey
/** One observed connection. For HTTPS only metadata is visible (host/IP/port/bytes/time), never plaintext. */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val url: String = "",
    val method: String = "",
    val statusCode: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val protocol: String = "",      // TCP / UDP / DNS
    val host: String = "",          // DNS name when known, else ""
    val srcIp: String = "", val srcPort: Int = 0,
    val dstIp: String = "", val dstPort: Int = 0,
    val bytes: Int = 0
)
