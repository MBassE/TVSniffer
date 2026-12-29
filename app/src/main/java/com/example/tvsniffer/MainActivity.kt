package com.example.tvsniffer

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tvsniffer.capture.CaptureStore
import com.example.tvsniffer.capture.CaptureVpnService
import com.example.tvsniffer.data.model.SessionEntity
import com.example.tvsniffer.har.HarCodec
import com.example.tvsniffer.stats.SessionStats
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.*

/* ------------------------------------------------------------------ */
/*  TVSniffer visual identity: a dark cinema room, a glowing TV, and   */
/*  cyan/violet signal ripples. Designed to read from the sofa and to  */
/*  be driven entirely with a TV remote (visible focus everywhere).   */
/* ------------------------------------------------------------------ */

private val Ink = Color(0xFF0B1020)          // page background
private val InkSoft = Color(0xFF111A33)      // card background
private val InkLine = Color(0xFF24304F)      // hairlines
private val Cyan = Color(0xFF22D3EE)
private val Violet = Color(0xFF8B5CF6)
private val VioletSoft = Color(0xFFA78BFA)
private val Pink = Color(0xFFF0ABFC)
private val TextMain = Color(0xFFF4F7FF)
private val TextDim = Color(0xFF9AA7C7)

private val BrandGradient = Brush.linearGradient(listOf(Cyan, Violet))
private val PageGradient = Brush.verticalGradient(
    listOf(Color(0xFF160F38), Ink, Color(0xFF06222E))
)

private val TvSnifferColors = darkColorScheme(
    primary = Cyan,
    onPrimary = Ink,
    secondary = VioletSoft,
    onSecondary = Ink,
    background = Ink,
    onBackground = TextMain,
    surface = InkSoft,
    onSurface = TextMain,
    surfaceVariant = Color(0xFF182444),
    onSurfaceVariant = TextDim,
    outline = InkLine,
    error = Pink
)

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
            MaterialTheme(colorScheme = TvSnifferColors) {
                val running by CaptureStore.running.collectAsStateWithLifecycle()
                val sessions by CaptureStore.sessions.collectAsStateWithLifecycle()
                var filter by remember { mutableStateOf("") }
                var notice by remember { mutableStateOf("") }
                onHarImported = { n -> notice = "已导入 HAR：$n 条" }
                harToExport = { HarCodec.export(sessions) }
                val shown = remember(sessions, filter) { SessionStats.filterByHost(sessions, filter) }
                val summary = remember(shown) { SessionStats.summarize(shown) }

                Box(Modifier.fillMaxSize().background(PageGradient)) {
                    SignalRipples(Modifier.align(Alignment.TopEnd))
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Header()
                        StatusCard(running, summary.totalSessions)
                        Controls(
                            running = running,
                            hasSessions = sessions.isNotEmpty(),
                            onStart = {
                                val prep = VpnService.prepare(this@MainActivity)
                                if (prep != null) vpnConsent.launch(prep)
                                else startService(Intent(this@MainActivity, CaptureVpnService::class.java))
                            },
                            onStop = {
                                startService(
                                    Intent(this@MainActivity, CaptureVpnService::class.java)
                                        .setAction(CaptureVpnService.ACTION_STOP)
                                )
                            },
                            onClear = { CaptureStore.clear() },
                            onImport = { importHar.launch(arrayOf("application/json", "*/*")) },
                            onExport = { exportHar.launch("tvsniffer.har.json") }
                        )
                        if (notice.isNotEmpty()) NoticeBar(notice)
                        FilterField(filter) { filter = it }
                        StatsRow(summary)
                        if (summary.byHost.isNotEmpty()) HostRanking(summary.byHost)
                        if (shown.isEmpty()) {
                            EmptyState(running, Modifier.weight(1f))
                        } else {
                            LazyColumn(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                items(shown) { s -> SessionRow(s) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Concentric signal arcs drifting off the top-right corner. */
@Composable
private fun SignalRipples(modifier: Modifier = Modifier) {
    Canvas(modifier.size(340.dp)) {
        val center = Offset(size.width * 0.92f, size.height * 0.06f)
        listOf(70f, 130f, 195f, 265f).forEachIndexed { i, r ->
            drawArc(
                color = if (i % 2 == 0) Cyan else Violet,
                startAngle = 90f, sweepAngle = 95f, useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2, r * 2),
                alpha = 0.16f - i * 0.03f,
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }
        drawCircle(Pink, radius = 5f, center = center, alpha = 0.8f)
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Mini TV badge with the TV letterforms, echoing the launcher icon.
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B1140), Color(0xFF062A3A))))
                .border(1.5.dp, Cyan.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Cyan)) { append("T") }
                    withStyle(SpanStyle(color = VioletSoft)) { append("V") }
                },
                fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp
            )
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Cyan)) { append("TV") }
                    withStyle(SpanStyle(color = TextMain)) { append("Sniffer") }
                },
                fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp
            )
            Text(
                "电视端抓包与流量分析 · 看看你的电视在连什么",
                color = TextDim, fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun StatusCard(running: Boolean, count: Int) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(InkSoft.copy(alpha = 0.85f))
            .border(1.dp, InkLine, RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(14.dp).clip(CircleShape)
                .background(if (running) Cyan.copy(alpha = pulse) else TextDim.copy(alpha = 0.5f))
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (running) "正在抓包" else "未运行",
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextMain
            )
            Text(
                if (running) "DNS 安全模式 · 不影响播放 · HTTPS 仅记录元数据"
                else "点「开始抓包」，同意 VPN 授权后即可记录域名与流量",
                color = TextDim, fontSize = 13.sp
            )
        }
        Text(
            "$count 条记录", color = if (running) Cyan else TextDim,
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Remote-friendly button: grows and glows when the D-pad lands on it,
 * so focus is obvious from across the room.
 */
@Composable
private fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && enabled) 1.07f else 1f, label = "btnScale")
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .then(
                when {
                    !enabled -> Modifier.background(InkSoft.copy(alpha = 0.5f))
                    primary -> Modifier.background(BrandGradient)
                    else -> Modifier.background(InkSoft)
                }
            )
            .border(
                width = if (focused && enabled) 2.5.dp else 1.dp,
                color = when {
                    focused && enabled -> Color.White
                    primary -> Color.Transparent
                    else -> InkLine
                },
                shape = shape
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled = enabled)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = when {
                !enabled -> TextDim.copy(alpha = 0.5f)
                primary -> Color.White
                else -> TextMain
            },
            fontSize = 17.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun Controls(
    running: Boolean,
    hasSessions: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit
) {
    val startFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { startFocus.requestFocus() } }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (running) {
            TvButton("■ 停止", onStop, primary = true, focusRequester = startFocus)
        } else {
            TvButton("▶ 开始抓包", onStart, primary = true, focusRequester = startFocus)
        }
        TvButton("清空列表", onClear, enabled = hasSessions)
        TvButton("导入 HAR", onImport)
        TvButton("导出 HAR", onExport, enabled = hasSessions)
    }
}

@Composable
private fun NoticeBar(text: String) {
    Text(
        text, color = Cyan, fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(12.dp))
            .background(Cyan.copy(alpha = 0.12f))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun FilterField(value: String, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text("按域名筛选，如 iptv / cdn") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Cyan,
            unfocusedBorderColor = InkLine,
            focusedLabelColor = Cyan,
            unfocusedLabelColor = TextDim,
            focusedTextColor = TextMain,
            unfocusedTextColor = TextMain,
            cursorColor = Cyan,
            focusedContainerColor = InkSoft.copy(alpha = 0.85f),
            unfocusedContainerColor = InkSoft.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { val s = if (focused) 1.01f else 1f; scaleX = s; scaleY = s }
    )
}

@Composable
private fun StatsRow(summary: SessionStats.Summary) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("总记录", "${summary.totalSessions} 条", Cyan, Modifier.weight(1f))
        StatCard("总流量", SessionStats.formatBytes(summary.totalBytes), VioletSoft, Modifier.weight(1f))
        StatCard("域名排行", "Top ${summary.byHost.size}", Pink, Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(InkSoft.copy(alpha = 0.85f))
            .border(1.dp, InkLine, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Text(label, color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun HostRanking(hosts: List<SessionStats.HostStat>) {
    val maxBytes = hosts.maxOfOrNull { it.bytes }?.coerceAtLeast(1) ?: 1
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(InkSoft.copy(alpha = 0.85f))
            .border(1.dp, InkLine, RoundedCornerShape(20.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("流量去向 · 域名排行", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextMain)
        hosts.forEach { h ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        h.host, color = TextMain, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${h.sessions} 条 · ${SessionStats.formatBytes(h.bytes)}",
                        color = TextDim, fontSize = 13.sp
                    )
                }
                Box(
                    Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(InkLine.copy(alpha = 0.6f))
                ) {
                    Box(
                        Modifier.fillMaxWidth(h.bytes.toFloat() / maxBytes)
                            .fillMaxHeight().clip(RoundedCornerShape(3.dp))
                            .background(BrandGradient)
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionRow(s: SessionEntity) {
    val time = remember(s.timestamp) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(s.timestamp))
    }
    val proto = s.protocol.ifEmpty { "—" }.uppercase()
    val protoColor = when (proto) {
        "DNS" -> Cyan
        "UDP" -> VioletSoft
        "TCP" -> Pink
        else -> TextDim
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(InkSoft.copy(alpha = 0.7f))
            .border(1.dp, InkLine.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(time, color = TextDim, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(14.dp))
        Text(
            proto, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                .background(protoColor)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            "${SessionStats.hostKey(s)}:${s.dstPort}",
            color = TextMain, fontSize = 15.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            SessionStats.formatBytes(s.bytes.toLong()),
            color = Cyan, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun EmptyState(running: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(120.dp)) {
            val center = Offset(size.width / 2, size.height * 0.78f)
            listOf(26f, 48f, 70f).forEachIndexed { i, r ->
                drawArc(
                    color = if (i % 2 == 0) Cyan else Violet,
                    startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2, r * 2),
                    alpha = if (running) 0.85f - i * 0.22f else 0.4f - i * 0.1f,
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }
            drawCircle(Pink, radius = 7f, center = center)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (running) "正在聆听信号…" else "还没有记录",
            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextMain
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (running) "打开电视上的应用，这里会实时出现它连接的域名"
            else "点「开始抓包」，或导入一份 HAR 文件看看",
            color = TextDim, fontSize = 14.sp
        )
    }
}
