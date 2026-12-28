package com.example.tvsniffer.capture
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.room.Room
import com.example.tvsniffer.data.database.AppDatabase
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * VPN capture skeleton.
 * SAFE default (CAPTURE_ALL=false): only DNS server route enters the TUN, DNS is
 * forwarded and answered, other TV traffic is untouched so playback keeps working.
 * CAPTURE_ALL=true routes 0.0.0.0/0: TCP/UDP metadata is parsed, UDP is forwarded,
 * but TCP NAT/forwarding is NOT implemented yet, so TCP apps will stall. Do not
 * enable it on a TV you rely on until TCP forwarding is added.
 * HTTPS: only metadata (host from DNS, IP, port, bytes, time). No plaintext.
 */
class CaptureVpnService : VpnService() {
    companion object { const val ACTION_STOP = "com.example.tvsniffer.STOP"; const val CAPTURE_ALL = false
        const val DNS_SERVER = "8.8.8.8" }
    private var tun: ParcelFileDescriptor? = null
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopCapture(); return START_NOT_STICKY }
        if (job?.isActive == true) return START_STICKY
        val builder = Builder().setSession("TVSniffer").setMtu(1500)
            .addAddress("10.0.0.2", 32).addDnsServer(DNS_SERVER)
        if (CAPTURE_ALL) builder.addRoute("0.0.0.0", 0) else builder.addRoute(DNS_SERVER, 32)
        tun = builder.establish() ?: run { stopSelf(); return START_NOT_STICKY }
        CaptureStore.setRunning(true)
        job = scope.launch { loop(tun!!) }
        return START_STICKY
    }

    private suspend fun loop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val dao = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "session_database")
            .fallbackToDestructiveMigration().build().sessionDao()
        val buf = ByteArray(32767)
        while (currentCoroutineContext().isActive) {
            val len = try { input.read(buf) } catch (e: Exception) { break }
            if (len <= 0) continue
            val pkt = buf.copyOf(len)
            val parsed = PacketParser.parse(pkt, len) ?: continue
            // Skip DNS replies we inject (src port 53) to avoid double counting.
            if (parsed.session.srcPort != 53) {
                CaptureStore.add(parsed.session)
                scope.launch { runCatching { dao.insertSession(parsed.session) } }
            }
            if (parsed.protocolNum == 17 && parsed.payloadLen > 0) {
                scope.launch { forwardUdp(pkt, parsed, output) }
            }
            // TCP: metadata recorded above; forwarding TODO (see class doc).
        }
    }

    /** Forward one UDP payload via a protected socket and write the reply back into TUN. */
    private fun forwardUdp(pkt: ByteArray, p: PacketParser.Parsed, output: FileOutputStream) {
        try {
            DatagramSocket().use { sock ->
                protect(sock) // bypass our own VPN, otherwise loop
                sock.soTimeout = 5000
                val payload = pkt.copyOfRange(p.payloadOffset, p.payloadOffset + p.payloadLen)
                sock.send(DatagramPacket(payload, payload.size,
                    InetAddress.getByName(p.session.dstIp), p.session.dstPort))
                val rbuf = ByteArray(32767); val resp = DatagramPacket(rbuf, rbuf.size)
                sock.receive(resp)
                val reply = buildUdpReply(pkt, p, rbuf.copyOf(resp.length))
                synchronized(output) { output.write(reply) }
            }
        } catch (_: Exception) { /* timeout/refused: drop, capture already recorded */ }
    }

    /** Swap src/dst, rebuild IPv4+UDP headers with correct checksums. */
    private fun buildUdpReply(req: ByteArray, p: PacketParser.Parsed, payload: ByteArray): ByteArray {
        val ihl = p.ipHeaderLen; val total = ihl + 8 + payload.size
        val out = ByteArray(total)
        System.arraycopy(req, 0, out, 0, ihl)
        put16(out, 2, total); put16(out, 4, 0); out[6] = 0x40; out[7] = 0 // DF, no frag
        out[8] = 64; put16(out, 10, 0)
        System.arraycopy(req, 16, out, 12, 4); System.arraycopy(req, 12, out, 16, 4)
        put16(out, 10, checksum(out, 0, ihl))
        put16(out, ihl, p.session.dstPort); put16(out, ihl + 2, p.session.srcPort)
        put16(out, ihl + 4, 8 + payload.size); put16(out, ihl + 6, 0)
        System.arraycopy(payload, 0, out, ihl + 8, payload.size)
        put16(out, ihl + 6, udpChecksum(out, ihl, 8 + payload.size))
        return out
    }
    private fun put16(b: ByteArray, o: Int, v: Int) { b[o] = (v shr 8).toByte(); b[o+1] = v.toByte() }
    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L; var i = off
        while (i + 1 < off + len) { sum += PacketParser.u16(b, i); i += 2 }
        if (i < off + len) sum += (b[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
    private fun udpChecksum(b: ByteArray, udpOff: Int, udpLen: Int): Int {
        var sum = 0L
        for (i in 12 until 20 step 2) sum += PacketParser.u16(b, i) // src+dst
        sum += 17L + udpLen
        var i = udpOff
        while (i + 1 < udpOff + udpLen) { sum += PacketParser.u16(b, i); i += 2 }
        if (i < udpOff + udpLen) sum += (b[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        val c = (sum.inv() and 0xFFFF).toInt(); return if (c == 0) 0xFFFF else c
    }
    private fun stopCapture() { job?.cancel(); job = null; runCatching { tun?.close() }; tun = null
        CaptureStore.setRunning(false); stopSelf() }
    override fun onDestroy() { stopCapture(); scope.cancel(); super.onDestroy() }
    override fun onRevoke() { stopCapture(); super.onRevoke() }
}
