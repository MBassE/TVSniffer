# TVSniffer

**电视端抓包与流量分析工具** — 在 Android TV / 电视盒子上记录域名、IP、端口与流量，支持 HAR 导入导出与流量统计。

**Packet capture & traffic analysis for Android TV** — record domains, IPs, ports and traffic volume on your TV box, with HAR import/export and traffic statistics.

> 状态 / Status: 重建中的 MVP（rebuilt MVP）。核心 VPN 抓包骨架已就绪，**尚未实际编译验证**（开发环境无 Java/Android SDK），全量 TCP 转发未完成。详见下方「重要限制」。

## 功能 / Features

- **VPN 抓包（DNS 安全模式）**：通过 `VpnService` 建立 TUN，默认只记录 DNS 域名，不影响电视播放。
- **流量元数据记录**：域名 / IP / 端口 / 字节数 / 时间，存入 Room 数据库，界面实时列表。
- **HAR 导入 / 导出**：导入 HAR 1.2 文件为会话记录，导出当前会话为最小合法 HAR（仅元数据）。
- **筛选与统计**：按域名 / IP 子串筛选，显示总条数、总流量与域名流量排行（前 5）。
- **Web 控制台（伴随服务）**：`server/` 下的 Go 最小控制台，`GET/POST /api/sessions`，浏览器查看会话列表。
- **电视界面**：Jetpack Compose + Leanback 入口，开始 / 停止 / 清空、导入 / 导出 HAR。

## 截图 / Screenshots

<!-- TODO: 在电视上实测后补截图。建议：1) 主界面会话列表 2) 域名排行统计 3) Web 控制台 -->
_截图待补：需先在 Android Studio 编译并在电视/盒子上实测后添加。欢迎贡献截图。_

## 快速开始 / Quick Start

需要 JDK 17 + Android SDK（compileSdk 34）。

1. 用 Android Studio 打开本目录，等待 Gradle 同步（Gradle 8.7）。
   若提示缺 `gradle-wrapper.jar`，用 Studio 同步生成，或本机装 Gradle 后在根目录运行 `gradle wrapper`。
2. 连接电视 / 盒子（开 USB 调试）或模拟器，Run `app`。
3. 点「开始」，在电视上同意系统 VPN 授权后开始记录 DNS 域名。
4. 可选：导入 `samples/live-capture-living-room.har.json` 验证筛选与统计。
5. 可选 Web 控制台：`cd server && go run .`，浏览器打开 http://localhost:8080

## 重要限制 / Limitations（先看）

- **未实际编译验证**：本机环境无 Java/Android SDK/Go，代码仅做完整性检查；请在 Android Studio 编译实测。
- **HTTPS 只能看元数据**：域名（来自 DNS）、IP、端口、流量、时间。没有证书信任配合，看不到明文请求/响应内容。
- **默认 DNS 安全模式**（`CAPTURE_ALL=false`）：只有 DNS 流量进 TUN 并转发应答，其他流量不受影响。
- `CAPTURE_ALL=true` 会导入全部流量：TCP/UDP 元数据可解析、UDP 会转发，但 **TCP 转发/NAT 尚未实现**，TCP 应用会卡住。补完前不要在常用电视上开启。
- IPv6 未解析；TLS SNI、HTTP Host 未实现。HAR 导入只保留 method/url/status/大小，不保存 headers/cookies/正文；导出同样只有元数据。
- 安卓端尚未实现向 `server` 上报会话；Web 控制台目前独立运行。

## 技术栈 / Tech Stack

Kotlin · Jetpack Compose · Room · Hilt · VpnService · Go（控制台）

## 项目结构 / Structure

- `app/` — Android TV 应用（Compose UI、VPN 抓包、HAR、统计）
- `server/` — Go Web 控制台（纯标准库）
- `samples/` — HAR 测试样例（15 条 example IPTV 记录）

## 还缺什么 / Roadmap

1. TCP 转发（用户态 TCP 状态机或集成 tun2socks 类库）——全量抓包的前提。
2. IPv6、TLS SNI 解析、按应用归属（UID）统计。
3. HAR 分析页（详情 / 瀑布图）；导入导出已完成。
4. 安卓端向 `server` 上报会话、WebSocket/SSE 实时推送。
5. 前台服务通知、开机自启、电视遥控器焦点优化。

## 贡献 / Contributing

欢迎 Issue 与 Pull Request。特别欢迎：在真实电视上编译实测的反馈、截图、TCP 转发实现。

---

原仓库 MBassE/TVSniffer 只有零散骨架、无法编译，断点在 VPN 抓包；本版为干净重建，数据模型沿用原设计并已归位修复。

## 仓库清理说明 / Repo cleanup notes

仓库根目录仍残留重建前的旧骨架文件，已被 `app/`、`server/` 下的新版本取代，保留未删（等维护者确认后再清理）：
`AppDatabase.kt`、`SessionDao.kt`、`SessionEntity.kt`、`DatabaseModule`（无后缀）、
`TVSnifferApp kt`（文件名带空格）、`main.go` / `go.mod`（旧 Go 空壳，新版在 `server/`）、
`settings.gradle`（旧写法，新版 `settings.gradle.kts`）、`gradle` / `gradle.bat`（旧启动脚本）、
`Live-capture-·-Living-room.har.json`（样例已拷入 `samples/`）。
CI 已更新为 JDK 17 + Gradle 8.7（`.github/workflows/android.yml`）；仓库尚无 `gradle-wrapper.jar`，CI 暂用 setup-gradle 提供的 Gradle，生成 Wrapper 后可切换为 `./gradlew`。
