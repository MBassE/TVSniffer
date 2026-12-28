# TVSniffer

**电视端抓包与流量分析工具** — 在 Android TV / 电视盒子 / 安卓手机上，看看你的设备到底在连接哪些域名、IP，跑了多少流量。支持 HAR 导入导出、域名筛选与流量统计。

**Packet capture & traffic analysis for Android TV** — see which domains and IPs your TV box (or Android phone) is talking to, and how much traffic it uses. HAR import/export, domain filtering and traffic statistics included.

> ✅ **已成功编译 / Build verified**: GitHub Actions (Android CI) 已成功构建 debug APK（约 8.3 MB），可直接下载安装，见下方「下载安装」。
> ⚠️ 仍是早期 MVP：默认只记录 DNS 域名（安全模式），全量 TCP 转发未完成，详见「重要限制」。

---

## 📥 下载安装 / Download & Install

无需自己编译，直接下载现成 APK：

1. 打开本仓库的 **[Actions](https://github.com/MBassE/TVSniffer/actions)** 页面
2. 点开最新一次绿色的 **Android CI** 运行（绿色 ✓ = 编译成功）
3. 拉到页面底部 **Artifacts** 区域，点击 **`app-debug-apk`** 下载（zip，解压后是 `.apk` 文件）
4. 把 APK 传到电视盒子 / 安卓手机上，点击安装（首次安装可能提示「允许未知来源」，点允许即可）
5. 打开 TVSniffer，点「开始」，在系统弹窗里同意 VPN 授权，即可开始记录

> Download the ready-made APK: go to **[Actions](https://github.com/MBassE/TVSniffer/actions)** → latest green **Android CI** run → **Artifacts** → **`app-debug-apk`** → unzip → install on your TV box / phone → tap Start and allow the VPN permission.

也可以自己编译：用 Android Studio 打开本目录（JDK 17，Gradle 8.7），Run `app` 即可。仓库已配置 GitHub Actions，每次推送到 `main` 会自动编译并上传 APK artifact。

## 🎯 能用来做什么 / Use Cases

- **电视盒子偷偷连了什么？** 看 IPTV / 影视 App 实际连接的域名和服务器，排查播放卡顿是不是 CDN 问题
- **流量去哪了？** 域名流量排行，一眼看出哪个域名吃流量最多
- **隐私自查**：家里智能电视、盒子有没有在连接陌生的广告 / 统计域名
- **抓包记录带走分析**：导出 HAR 文件，用浏览器 DevTools 或其他 HAR 工具打开分析；也可导入已有的 HAR 文件回看
- **学习网络**：直观理解 DNS、域名解析在电视上是怎么工作的

- See which domains / CDNs your IPTV or streaming apps actually connect to, and debug buffering
- Find out where the traffic goes with per-domain ranking
- Privacy check: spot unfamiliar ad / tracking domains your smart TV contacts
- Export sessions as HAR for analysis in browser DevTools; import existing HAR files to review
- Learn how DNS works on a real device, visually

## ✨ 功能 / Features

- **VPN 抓包（DNS 安全模式）**：通过 `VpnService` 建立 TUN，默认只记录 DNS 域名并转发应答，不影响电视正常播放
- **流量元数据记录**：域名 / IP / 端口 / 字节数 / 时间，存入 Room 数据库，界面实时列表
- **HAR 导入 / 导出**：导入 HAR 1.2 文件为会话记录；导出当前会话为最小合法 HAR（仅元数据）
- **筛选与统计**：按域名 / IP 子串筛选，显示总条数、总流量与域名流量排行（前 5）
- **Web 控制台（伴随服务）**：`server/` 下的 Go 最小控制台，`GET/POST /api/sessions`，浏览器查看会话列表
- **电视界面**：Jetpack Compose + Leanback 入口，开始 / 停止 / 清空、导入 / 导出 HAR

## 🖥️ 使用方法 / How to Use

1. 安装并打开 TVSniffer，点「开始」
2. 系统弹出 VPN 授权，点「确定 / 允许」（这是安卓系统要求，本工具不把流量发到任何服务器，所有记录只存在本机）
3. 打开你想观察的 App（比如 IPTV 播放器），回到 TVSniffer 就能看到它查询的域名列表
4. 在顶部输入框按域名筛选；统计区显示总流量和域名排行
5. 需要带走分析时点「导出 HAR」；想回看旧记录点「导入 HAR」，可选仓库 `samples/` 里的样例试一试
6. 点「停止」结束记录，「清空」删除本地记录

## ❓ 常见问题 / FAQ

**为什么只能看到域名，看不到视频内容 / 请求内容？**
绝大多数流量是 HTTPS 加密的。没有证书信任配合，任何抓包工具都看不到明文内容。本工具记录的是元数据：域名、IP、端口、流量、时间——这对排查连接问题和隐私自查已经够用。

**开启后电视会不会变卡？**
默认 DNS 安全模式只有域名查询走本工具，其他流量直连，不影响播放。全量模式（`CAPTURE_ALL=true`）尚未完成 TCP 转发，不要开启，见下方限制。

**数据会上传吗？**
不会。记录只存在设备本地数据库里，导出 HAR 也是存到你自己选的位置。

**手机能用吗？**
能。APK 是普通安卓安装包，手机和电视盒子都能装；界面针对电视遥控器做了 Leanback 入口，手机触屏同样可操作。

## ⚠️ 重要限制 / Limitations（先看）

- **HTTPS 只能看元数据**：域名（来自 DNS）、IP、端口、流量、时间。看不到明文请求/响应内容。
- **默认 DNS 安全模式**（`CAPTURE_ALL=false`）：只有 DNS 流量进 TUN 并转发应答，其他流量不受影响。
- `CAPTURE_ALL=true` 会导入全部流量：TCP/UDP 元数据可解析、UDP 会转发，但 **TCP 转发/NAT 尚未实现**，TCP 应用会卡住。补完前不要在常用电视上开启。
- IPv6 未解析；TLS SNI、HTTP Host 未实现。HAR 导入只保留 method/url/status/大小，不保存 headers/cookies/正文；导出同样只有元数据。
- 安卓端尚未实现向 `server` 上报会话；Web 控制台目前独立运行。
- 目前提供的是 debug APK，适合自用和测试；尚未上架应用商店。

## 🛠️ 技术栈 / Tech Stack

Kotlin · Jetpack Compose · Room · Hilt · VpnService · Go（控制台）· GitHub Actions 自动编译

## 📂 项目结构 / Structure

- `app/` — Android TV 应用（Compose UI、VPN 抓包、HAR、统计）
- `server/` — Go Web 控制台（纯标准库），`cd server && go run .` 后打开 http://localhost:8080
- `samples/` — HAR 测试样例（15 条 example IPTV 记录）

## 🗺️ 还缺什么 / Roadmap

1. TCP 转发（用户态 TCP 状态机或集成 tun2socks 类库）——全量抓包的前提
2. IPv6、TLS SNI 解析、按应用归属（UID）统计
3. HAR 分析页（详情 / 瀑布图）；导入导出已完成
4. 安卓端向 `server` 上报会话、WebSocket/SSE 实时推送
5. 前台服务通知、开机自启、电视遥控器焦点优化
6. 正式签名 Release 版 APK 与应用商店上架

## 🤝 贡献 / Contributing

欢迎 Issue 与 Pull Request。特别欢迎：在真实电视上实测的反馈、截图、TCP 转发实现。
用得顺手的话，点个 ⭐ Star 让更多人看到它。

Issues and PRs welcome — real-device test reports and screenshots especially. A ⭐ helps others find this project.

---

原仓库 MBassE/TVSniffer 只有零散骨架、无法编译，断点在 VPN 抓包；本版为干净重建，数据模型沿用原设计并已归位修复，现已通过 GitHub Actions 自动编译出可用 APK。
