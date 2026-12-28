package com.example.tvsniffer.stats

import com.example.tvsniffer.data.model.SessionEntity

/** Pure-Kotlin filtering/statistics over sessions; no Android dependencies. */
object SessionStats {

    data class HostStat(val host: String, val sessions: Int, val bytes: Long)

    data class Summary(
        val totalSessions: Int,
        val totalBytes: Long,
        val byHost: List<HostStat> // ranked by bytes desc, then sessions desc
    )

    /** Display key for a session: DNS host when known, else destination IP. */
    fun hostKey(s: SessionEntity): String = s.host.ifEmpty { s.dstIp.ifEmpty { "(unknown)" } }

    /** Case-insensitive substring filter on host/IP (and URL, for imported HAR rows). */
    fun filterByHost(sessions: List<SessionEntity>, query: String): List<SessionEntity> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return sessions
        return sessions.filter {
            hostKey(it).lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }

    fun summarize(sessions: List<SessionEntity>, topHosts: Int = 5): Summary {
        val byHost = sessions.groupBy { hostKey(it) }
            .map { (host, rows) -> HostStat(host, rows.size, rows.sumOf { it.bytes.toLong() }) }
            .sortedWith(compareByDescending<HostStat> { it.bytes }.thenByDescending { it.sessions })
        return Summary(
            totalSessions = sessions.size,
            totalBytes = sessions.sumOf { it.bytes.toLong() },
            byHost = byHost.take(topHosts.coerceAtLeast(0))
        )
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    }
}
