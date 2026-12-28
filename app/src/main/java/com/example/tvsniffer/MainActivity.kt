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
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.*

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) startService(Intent(this, CaptureVpnService::class.java))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val running by CaptureStore.running.collectAsStateWithLifecycle()
                val sessions by CaptureStore.sessions.collectAsStateWithLifecycle()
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
                    Spacer(Modifier.height(12.dp))
                    LazyColumn {
                        items(sessions) { s ->
                            val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(s.timestamp))
                            Text("$t  ${s.protocol}  ${s.host.ifEmpty { s.dstIp }}:${s.dstPort}  ${s.bytes}B")
                        }
                    }
                }
            }
        }
    }
}
