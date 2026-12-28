package com.example.tvsniffer.capture
import com.example.tvsniffer.data.model.SessionEntity

/** Pure-Kotlin IPv4 parser (unit-testable, no Android deps). Metadata only. */
object PacketParser {
    data class Parsed(val session: SessionEntity, val ipHeaderLen: Int, val transportOffset: Int,
                      val payloadOffset: Int, val payloadLen: Int, val protocolNum: Int)

    fun parse(pkt: ByteArray, len: Int): Parsed? {
        if (len < 20) return null
        val version = (pkt[0].toInt() shr 4) and 0xF
        if (version != 4) return null // IPv6: TODO
        val ihl = (pkt[0].toInt() and 0xF) * 4
        if (ihl < 20 || len < ihl) return null
        val proto = pkt[9].toInt() and 0xFF
        val src = ip(pkt, 12); val dst = ip(pkt, 16)
        var srcPort = 0; var dstPort = 0; var payloadOff = ihl; var name = "IP$proto"
        when (proto) {
            6 -> { if (len < ihl + 20) return null; name = "TCP"
                srcPort = u16(pkt, ihl); dstPort = u16(pkt, ihl + 2)
                val tcpHl = ((pkt[ihl + 12].toInt() shr 4) and 0xF) * 4
                if (tcpHl < 20) return null; payloadOff = ihl + tcpHl }
            17 -> { if (len < ihl + 8) return null
                srcPort = u16(pkt, ihl); dstPort = u16(pkt, ihl + 2); payloadOff = ihl + 8
                name = if (srcPort == 53 || dstPort == 53) "DNS" else "UDP" }
            else -> return Parsed(SessionEntity(protocol = name, srcIp = src, dstIp = dst, bytes = len), ihl, ihl, ihl, len - ihl, proto)
        }
        var host = ""
        if (name == "DNS" && dstPort == 53) host = parseDnsQuestion(pkt, payloadOff, len) ?: ""
        // TLS SNI / HTTP Host parsing intentionally not done: HTTPS content is encrypted.
        val s = SessionEntity(protocol = name, host = host, url = host, srcIp = src, srcPort = srcPort,
            dstIp = dst, dstPort = dstPort, bytes = len)
        return Parsed(s, ihl, ihl, payloadOff, (len - payloadOff).coerceAtLeast(0), proto)
    }
    fun ip(b: ByteArray, o: Int) = "${b[o].toInt() and 0xFF}.${b[o+1].toInt() and 0xFF}.${b[o+2].toInt() and 0xFF}.${b[o+3].toInt() and 0xFF}"
    fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o+1].toInt() and 0xFF)

    /** First DNS question QNAME, e.g. api.example.com ; null if malformed/compressed. */
    fun parseDnsQuestion(b: ByteArray, off: Int, len: Int): String? {
        if (off + 12 > len) return null
        if (u16(b, off + 4) < 1) return null // QDCOUNT
        var i = off + 12; val sb = StringBuilder()
        while (i < len) {
            val n = b[i].toInt() and 0xFF; if (n == 0) break
            if (n > 63 || i + 1 + n > len) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(b, i + 1, n, Charsets.US_ASCII)); i += 1 + n
        }
        return sb.toString().ifEmpty { null }
    }
}
