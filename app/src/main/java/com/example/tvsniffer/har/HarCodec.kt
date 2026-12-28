package com.example.tvsniffer.har

import com.example.tvsniffer.data.model.SessionEntity
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * HAR 1.2 import/export for sessions.
 *
 * Import: reads `log.entries[]` (request method/url, response status,
 * startedDateTime, header/body sizes) into [SessionEntity] rows.
 * Export: writes sessions back as a minimal valid HAR. Capture only ever
 * sees metadata for HTTPS, so exported entries carry no headers/bodies —
 * host, method, status, sizes and timing only. Importing a full HAR from
 * another tool keeps method/url/status/sizes; headers and bodies are not
 * stored in the session model.
 *
 * Test data: samples/live-capture-living-room.har.json (15 entries,
 * example IPTV hosts) round-trips through [import] -> [export].
 * Uses org.json (built into Android); on the JVM add org.json:json for tests.
 */
object HarCodec {

    fun import(text: String): List<SessionEntity> {
        val entries = JSONObject(text).optJSONObject("log")?.optJSONArray("entries")
            ?: return emptyList()
        val out = ArrayList<SessionEntity>(entries.length())
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val req = e.optJSONObject("request") ?: continue
            val resp = e.optJSONObject("response")
            val url = req.optString("url")
            val uri = runCatching { URI(url) }.getOrNull()
            val host = uri?.host ?: ""
            val port = when {
                uri == null -> 0
                uri.port > 0 -> uri.port
                uri.scheme.equals("https", true) -> 443
                uri.scheme.equals("http", true) -> 80
                else -> 0
            }
            val bytes = sizeOf(req) + sizeOf(resp)
            out += SessionEntity(
                url = url,
                method = req.optString("method"),
                statusCode = resp?.optInt("status") ?: 0,
                timestamp = parseTime(e.optString("startedDateTime")),
                protocol = "HAR",
                host = host,
                dstIp = e.optString("serverIPAddress"),
                dstPort = port,
                bytes = bytes
            )
        }
        return out.sortedByDescending { it.timestamp }
    }

    fun export(sessions: List<SessionEntity>): String {
        val entries = JSONArray()
        for (s in sessions.sortedBy { it.timestamp }) {
            val url = s.url.ifEmpty {
                val scheme = if (s.dstPort == 443) "https" else "http"
                "$scheme://${s.host.ifEmpty { s.dstIp }}${if (s.dstPort > 0) ":${s.dstPort}" else ""}/"
            }
            entries.put(JSONObject().apply {
                put("startedDateTime", formatTime(s.timestamp))
                put("time", 0)
                put("request", JSONObject().apply {
                    put("method", s.method.ifEmpty { "GET" })
                    put("url", url)
                    put("httpVersion", "HTTP/1.1")
                    put("headers", JSONArray())
                    put("queryString", JSONArray())
                    put("cookies", JSONArray())
                    put("headersSize", -1)
                    put("bodySize", 0)
                })
                put("response", JSONObject().apply {
                    put("status", s.statusCode)
                    put("statusText", "")
                    put("httpVersion", "HTTP/1.1")
                    put("headers", JSONArray())
                    put("cookies", JSONArray())
                    put("content", JSONObject().apply {
                        put("size", s.bytes)
                        put("mimeType", "application/octet-stream")
                    })
                    put("redirectURL", "")
                    put("headersSize", -1)
                    put("bodySize", s.bytes)
                })
                put("cache", JSONObject())
                put("timings", JSONObject().apply { put("send", 0); put("wait", 0); put("receive", 0) })
                if (s.dstIp.isNotEmpty()) put("serverIPAddress", s.dstIp)
                put("_tvsnifferProtocol", s.protocol)
            })
        }
        return JSONObject().apply {
            put("log", JSONObject().apply {
                put("version", "1.2")
                put("creator", JSONObject().apply { put("name", "TVSniffer"); put("version", "0.1.0") })
                put("entries", entries)
            })
        }.toString(2)
    }

    private fun sizeOf(part: JSONObject?): Int {
        if (part == null) return 0
        val headers = part.optInt("headersSize", 0).coerceAtLeast(0)
        var body = part.optInt("bodySize", 0).coerceAtLeast(0)
        if (body == 0) body = part.optJSONObject("content")?.optInt("size", 0)?.coerceAtLeast(0) ?: 0
        return headers + body
    }

    private fun isoFormat() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun parseTime(s: String): Long {
        if (s.isEmpty()) return System.currentTimeMillis()
        for (pattern in listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")) {
            runCatching {
                return SimpleDateFormat(pattern, Locale.US)
                    .apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(s)!!.time
            }
        }
        return System.currentTimeMillis()
    }

    private fun formatTime(ms: Long): String = isoFormat().format(Date(ms))
}
