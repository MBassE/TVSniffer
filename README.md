# TVSniffer (rebuilt, lightweight)

电视端抓包/流量分析工具的本地重建版。原仓库 MBassE/TVSniffer 只有零散骨架、
无法编译，断点在 VPN 抓包；本目录是干净重建，已推送到 MBassE/TVSniffer 的 main。

## 现状
- 标准 Android 工程：`app` 模块、Manifest、Compose `MainActivity`、Gradle 配置。
- 原有数据模型已归位修复：Room `SessionEntity/SessionDao/AppDatabase`、
  Hilt `DatabaseModule`、`TVSnifferApp`（文件名/包路径/DAO 暴露已补）。
- VPN 抓包骨架 `capture/CaptureVpnService.kt`：建立 TUN、解析 IPv4 TCP/UDP/DNS
  元数据（域名/IP/端口/字节/时间），写入 Room 并同步到 UI 列表。
- `capture/PacketParser.kt`：纯 Kotlin 解析器，可单独写单元测试。
- HAR 导入/导出 `har/HarCodec.kt`：导入 HAR 1.2 的 entries（method/url/status/
  时间/大小）为会话行；导出当前会话为最小合法 HAR（仅元数据，无头/正文）。
  界面有“导入 HAR / 导出 HAR”按钮（系统文件选择器）。
  测试数据 `samples/live-capture-living-room.har.json`：原仓库 HAR 样例
  （15 条，example IPTV 域名），可导入验证筛选与统计。
- 筛选与统计 `stats/SessionStats.kt`（纯 Kotlin）：会话列表按域名/IP 子串筛选，
  显示总条数、总流量与域名排行（按字节降序，前 5）。
- `server/main.go`：修复语法后的最小 Web 控制台（纯标准库，无第三方依赖），
  `GET/POST /api/sessions`，浏览器打开 `/` 看列表。注意它只是伴随控制台，
  不是抓包引擎；安卓端尚未实现向它上报。

## 重要限制（先看）
- **HTTPS 只能看元数据**：域名（来自 DNS）、IP、端口、流量、时间。
  没有证书信任配合，看不到明文请求/响应内容。不要期待抓到 HTTPS 正文。
- **默认 DNS 安全模式**（`CAPTURE_ALL=false`）：只有 DNS 流量进 TUN 并被转发应答，
  电视其他流量不受影响，所以能看到域名列表且不影响播放。
- `CAPTURE_ALL=true` 会把全部流量导入 TUN：TCP/UDP 元数据能解析、UDP 会转发，
  但 **TCP 转发/NAT 尚未实现**，TCP 应用会卡住。补完 TCP 转发前不要在常用电视上开。
- IPv6 未解析；TLS SNI、HTTP Host 未实现。HAR 导入只保留 method/url/status/大小，
  不保存 headers/cookies/正文；导出同样只有元数据。

## 如何编译
需要 JDK 17 + Android SDK（compileSdk 34）。本机环境无 Java/Android SDK/Go，
**本次未实际编译验证**，请在 Android Studio 打开本目录：
1. Studio 会按 `gradle/wrapper/gradle-wrapper.properties` 下载 Gradle 8.7；
   若提示缺 `gradle-wrapper.jar`，用 Studio 的 Gradle 同步生成，或在本机装 Gradle 后
   在根目录运行 `gradle wrapper` 生成 Wrapper 再同步。
2. 连接电视/盒子（开 USB 调试）或模拟器，Run `app`。
3. 点“开始”后系统会弹 VPN 授权，**必须由用户在电视上同意**；同意后开始记录 DNS。
4. Go 控制台（可选）：`cd server && go run .`，浏览器开 http://localhost:8080

## 还缺什么 / 下一步
1. TCP 转发（用户态 TCP 状态机或集成现成 tun2socks 类库）——全量抓包的前提。
2. IPv6、TLS SNI 解析、按应用归属（UID）统计。
3. HAR 分析页（详情/瀑布图）；导入导出已完成，样例在 samples/。
4. 安卓端向 `server` 上报会话、WebSocket/SSE 实时推送。
5. 前台服务通知、开机自启、电视遥控器焦点优化。
