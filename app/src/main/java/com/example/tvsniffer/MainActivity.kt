package com.example.tvsniffer
import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tvsniffer.capture.CaptureStore
import com.example.tvsniffer.capture.CaptureVpnService
import com.example.tvsniffer.har.HarCodec
import com.example.tvsniffer.stats.SessionStats
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.*

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) startService(Intent(this, CaptureVpnService::class.java))
    }
    // Set from Compose before launching the document pickers.
    private var onHarImported: (Int) -> Unit = {}
    private var harToExport: () -> String = { "" }

    private val importHar = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Thread {
            runCatching {
                val text = contentResolver.openInputStream(uri)!!.bufferedReader().readText()
                val rows = HarCodec.import(text)
                CaptureStore.addAll(rows)
                rows.size
            }.onSuccess { n -> runOnUiThread { onHarImported(n) } }
        }.start()
    }
    private val exportHar = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) Thread {
            runCatching {
                contentResolver.openOutputStream(uri)!!.bufferedWriter().use { it.write(harToExport()) }
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val running by CaptureStore.running.collectAsStateWithLifecycle()
                val sessions by CaptureStore.sessions.collectAsStateWithLifecycle()
                var filter by remember { mutableStateOf("") }
                var notice by remember { mutableStateOf("") }
                onHarImported = { n -> notice = "已导入 HAR：$n 条" }
                harToExport = { HarCodec.export(sessions) }
                val shown = remember(sessions, filter) { SessionStats.filterByHost(sessions, filter) }
                val summary = remember(shown) { SessionStats.summarize(shown) }
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text("TVSniffer", style = MaterialTheme.typography.headlineMedium)
                    Text(if (running) "抓包中（DNS 安全模式，HTTPS 仅元数据）" else "未运行")
                    Row {
                        Button(onClick = {
                            val prep = VpnService.prepare(this@MainActivity)
                            if (prep != null) vpnConsent.launch(prep)
                            else startService(Intent(this@MainActivity, CaptureVpnService::class.java))
                        }, enabled = !running) { Text("开始") }
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { startService(Intent(this@MainActivity, CaptureVpnService::class.java)
                            .setAction(CaptureVpnService.ACTION_STOP)) }, enabled = running) { Text("停止") }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = { CaptureStore.clear() }) { Text("清空列表") }
                    }
                    Row {
                        OutlinedButton(onClick = {
                            importHar.launch(arrayOf("application/json", "*/*"))
                        }) { Text("导入 HAR") }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = { exportHar.launch("tvsniffer.har.json") },
                            enabled = sessions.isNotEmpty()) { Text("导出 HAR") }
                    }
                    if (notice.isNotEmpty()) Text(notice)
                    OutlinedTextField(
                        value = filter, onValueChange = { filter = it },
                        label = { Text("按域名筛选") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("共 ${summary.totalSessions} 条 · 总流量 ${SessionStats.formatBytes(summary.totalBytes)}")
                    summary.byHost.forEach { h ->
                        Text("  ${h.host}  ${h.sessions} 条  ${SessionStats.formatBytes(h.bytes)}")
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyColumn {
                        items(shown) { s ->
                            val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(s.timestamp))
                            Text("$t  ${s.protocol}  ${SessionStats.hostKey(s)}:${s.dstPort}  ${s.bytes}B")
                        }
                    }
                }
            }
        }
    }
}
