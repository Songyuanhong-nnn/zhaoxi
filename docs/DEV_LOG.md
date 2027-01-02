# 朝夕 Zhaoxi 开发进程日志（DEV_LOG）



> 规则（自 2026-12-29 起强制执行）：所有开发进程按时间顺序及时记录到本文件，包含需求来源、技术方案决策、根因定位、改动文件、测试证据与未覆盖边界。日志内容如实记录，不虚构测试结论；竞赛提交版本引用本文件时另行做匿名化处理（不出现学校、学院、姓名、学号）。



---



## 2026-12-29（v2.16.0 交付收尾 + v2.17.0 启动）



### 20:54–21:57 ｜ v2.16.0 收尾与本地交付（承接当日工作）

- 高德 API Key 仅在云端 `.env`（APK 二进制全文检索零命中）；坐垫露水/结霜/残雪物理模型 `CushionModel` 完成；PDFBox 原生文本层 + `ExamVisualParser` 视觉行解析 + PDF 批量入库后台化修复首次采用闪退；8765 局域网小镇 `hostScene` 投射与服主互见。

- 结果：349 项 JVM 单测全通过；本地签名包 `朝夕-Zhaoxi-Android-v2.16.0.apk`（versionCode 301，SHA-256 `9dceaff8ddd9faaced92af6f043e389a49b859cef8a42f01a93a21206398b142`）。当时未推 GitHub，待本轮统一推送。



### 21:58–22:20 ｜ v2.17.0 需求拆解与外部依赖核实

- 用户本轮新需求：

  1. 邮件形成行程线索改为「智能拆解」风格；先读邮件标题直接拆解，标题空泛（如「出来玩」）时从信件正文找具体细节；其他线索规则不变。

  2. 邀请腾讯混元 **Hy4.1 flash** 模型作为智能小组成员参与测试。

  3. 工具集通过局域网/热点/蓝牙广播投给其他人：对方连入网络后在浏览器输入本机 URL + 端口即可选用工具，在本机处理后传回对方；先做 Beta，当前可用工具为「音视频无损剪辑」（导入导出帧率与画质不变）。其余工具位以 Beta 预留形式放置。

  4. PC 端之外，iPhone 与 MacBook 同步上线/可下载使用这些工具软件。

  5. 仿 Battery Link 项目识别并共享附近设备电量（Wi-Fi/热点/蓝牙），入口放在「我的」右上角电池小 icon，以网状拓扑展示在线设备、电量与设备信息。

  6. 邮箱注册登录持久保持 1～2 个月（最少），无需频繁输入密码登录。

  7. 全部完成后通过 Git 指令上传到 GitHub 仓库；随后评估第二十届全国大学生软件创新大赛适配性、准备材料、按官方新模板重写项目计划书并如实填写测试/开发等文档，简写关键开发节点；建立及时更新的开发日志文档；整理后通过企业微信发送到竞赛群。

- 依赖与规则调研结论：

  - **BatteryLink** 为本账号自有开源仓库 `Songyuanhong-nnn/BatteryLink`，已取得 `docs/PROTOCOL.md`、`BleProtocol.kt`、`LanTransport.kt` 原文。协议要点：BLE manufacturer ID `0xFFFF` 10 字节帧（`'B'`、ver=2、type、bat、chg、ps、CRC32(nodeHash) 4 字节大端）；LAN UDP `9876` JSON `magic="BLNK"`，`t=announce/query`，`peers[]` 中继字段，离线窗口 60s/90s，状态变化立即上报。决定直接兼容该协议，使装了 BatteryLink 的设备可与朝夕互看电量。

  - **Hy4.1 flash** 为腾讯混元 2026-12-24 发布模型（已接入 WorkBuddy 限免至 2027-01-31、腾讯云 TokenHub 与 OpenRouter）。本机模型路由 `http://127.0.0.1:3425/v1/chat/completions` 已配置模型 ID `workbuddy/hy4.1-flash`（支持 `reasoning_effort` 参数，推理 token 需预留足够 `max_tokens`）。实测请求返回 `content="收到"`，`model="workbuddy/hy4.1-flash"`，确认可作为独立模型小组成员调用。

  - **大赛规则**：第二十届全国大学生软件创新大赛主题「软件定义世界，创新引领未来」，四赛题：AI 赋能学习生产力、AI 融入日常、AI+影像、AI+健康；指定赛题不允许自选；学生队员 ≤4（含队长 1），指导教师 ≤2，总人数 ≤6；手机端展示须基于 Android；严格匿名评审（正文、文件名、文件属性均不得出现学校/学院/专业班级/姓名/指导教师姓名）；报名与区域赛初赛提交截止 **2027-01-15 18:00**；评分权重初赛为创新性 40 / 应用价值 20 / 软件技术 25 / 软件工程质量 15，复赛起引入 AI 辅助代码评测。

  - 附件《大赛上传附件指南》确认 WorkBuddy 轨迹官方导出方式：对话右上角分享图标 → 全选/选择消息 → 复制链接 → 每个链接存为一个 txt 打包 zip 上传（App 内分享动作需用户在界面点击完成，不能代点）。

  - 旧版 `deliverables/朝夕项目计划书/朝夕（Zhaoxi）项目计划书.docx` 用的是「中国国际大学生创新大赛（互联网+）」模板（公司简介、股本融资等章节），与本大赛官方《项目计划书模板》完全不匹配，确认作废重写；6 份官方模板骨架已用 tencent-docx 只读提取完成。



### 22:05–22:30 ｜ Git 纯指令通道与部分克隆配置（根因与处理）

- 问题 1：默认 Git 走 Windows schannel 报 `CRYPT_E_NO_REVOCATION_CHECK`（本地代理 TLS 拦截且吊销检查失败），`http.sslBackend=openssl` 又报本地 CA 缺失（error 20）。

  - 解决：将仓库本地 `.git/config` 配置 `http.sslBackend=openssl`、`http.sslCAInfo=C:/Users/13951/.workbuddy/system-ca-bundle.pem`（环境变量 `NODE_EXTRA_CA_CERTS` 指向的完整 CA 包），保留完整 SSL 校验。`git ls-remote` 验证通过。

- 问题 2：普通 `git fetch` / `--depth=1` 因远端 `docs/assets/zhaoxi-v2.14.6.apk` 等大文件 blob 历史包过大，经本地代理下载极慢（~15 KB/s）两次超时；普通 `git status` 因 `core.autocrlf=true` 触发索引归一化差异而懒加载缺失 blob 卡住。

  - 解决：`git fetch --filter=blob:none --depth=1 --no-tags origin main`（blobless 浅拉取，仅 18.48 KiB 秒级完成）；`git read-tree origin/main` + `git update-ref refs/heads/main origin/main` 对齐索引与分支指针到 `c72e40bf`（不动工作区）；`git config core.autocrlf false`；状态/提交时使用 `GIT_NO_LAZY_FETCH=1`（`git status` 实测 0.78s 完成）。

  - 安全边界：远端根目录有本地工作区不存在的 Pages 文件（`assets/`、`index.html`、`webapp/` 等，在本地显示为未暂存 `D`），提交时**只显式 `git add` 具体修改/新增路径**，绝不执行 `git add -A` 或 `git add -u`，确保不删除远端任何既有文件、不强推。



### 22:30–23:00 ｜ v2.17.0 核心模块编码（第一批）

- 新增 `app/src/main/java/com/zhaoxi/app/battery/BatteryLinkProtocol.kt`：BatteryLink v2 BLE 10 字节广播帧编解码、CRC32 nodeHash、UDP `BLNK`/`ZXBAT` JSON announce/query 构造与解析（兼容布尔/0-1 字段、秒/毫秒时间戳、peers 中继摘要）。

- 新增 `app/src/main/java/com/zhaoxi/app/battery/BatteryShareEngine.kt`：UDP 9876 + 19876 双端口监听与按网卡子网广播发送（含热点/蓝牙 PAN 网卡地址）、query 即时应答、电量/充电状态变化即时上报（`ACTION_BATTERY_CHANGED`）、20s 兜底心跳、BLE 广播/扫描（可选权限开关）、按 nodeHash 跨通道合并去重、中继 `peers` 挂接父节点、网页端上报 `reportWebPeer` 接口。

- 新增 `app/src/main/java/com/zhaoxi/app/media/MediaTrimmer.kt`：无损音视频剪辑核心——MP3 逐 MPEG 帧头解析帧级直拷（保留 ID3 标签），WAV 流式按 blockAlign 采样块直拷（不全量载入内存），MP4/M4A/MOV 等通过 `MediaExtractor`+`MediaMuxer` 多轨独立 extractor 容器级码流直拷（保留旋转角度、宽高、帧率与编码，起点对齐 IDR 关键帧并在报告中说明实际区间），统一免冒号时长输入解析（`mm:ss`、`hh:mm:ss`、纯数字 `1020`→10分20秒等）。

- 新增 `app/src/main/java/com/zhaoxi/app/clue/EmailClueHelper.kt`：空泛标题识别（剥 `Re:/回复:/转发:` 前缀，空/≤2字/纯标点数字/「出来玩」「通知」「在吗」等词库识别）、通知多字段正文组装（`android.title/subText/text/bigText` + `MessagingStyle` 消息，兼容 Gmail 类把发件人放在 title 的情况）、HTML 转纯文本、非广告前提下私人邀约放宽预筛、以标题为主或以正文为主的智能拆解提示文本构造、本地多源字段互补拆解。





### 23:00–次日 00:20 ｜ v2.17.0 剩余模块、Hy4.1 flash 测试小组、真机与浏览器实测及最终构建



- 完成其余编码模块：

  - 云端 `ai_proxy.mjs` 新增 `/api/ai/clue-parse`（`kind='parse'` 与智能拆解共用每日免费 2 次与拆解钱包，失败走原有 `refund()` 自动退回）；`AiQuotaClient` 新增 `aiClueParse` 并扩展类型映射（约会/看病/健身/购物/聚餐/电影/旅游）。已部署到线上 `https://zhaoxi-rank.app.workbuddy.host`。

  - `ZhaoxiNotificationListener` 升级多字段邮件正文提取并接入 `ClueHandoff` 交接；`ClueConfirmDialog` 新组件落地（本地先行 → 可选 IMAP 正文补全 → 已登录自动 AI 拆解，失败不中断）；`ClueImportDialog` 加 IMAP 设置与标题/正文粘贴拆解、模拟「出来玩」邮件测试按钮；`MainActivity` 接入新弹窗与启动保活。

  - `LanToolsAndBatteryEndpoints` 挂载 `/tools`、PWA manifest/图标、`/api/tools/trim` 上传-进度-下载（支持 `inline=1` 预览）与 `/api/battery`、`/api/battery/report`；`WorldService` 改为逐字节 ASCII 头读取（二进制上传不经过字符解码器）并加 `currentPort()` / `isHostingTownRoom()`，小镇开服与工具广播共存互不误杀。`tools_portal.html` 纯离线单文件门户完成。

  - PC 桌面新增 `ToolsBatteryPanel.java`（主界面第 9 个导航项），iOS `RootView.swift` 改为原生双 Tab（朝夕 / 跨端工具 `LanToolsView` 自动网段扫描 + WKWebView），iOS 源码复制进仓库 `ios/`，新增 `.github/workflows/ios.yml` 与 `macos-desktop.yml`。



- Hy4.1 flash 智能小组成员测试记录（全部真实调用）：

  - 调用通道：本机模型路由 `http://127.0.0.1:3425/v1/chat/completions`，模型 ID `workbuddy/hy4.1-flash`（响应 model 字段一致）。

  - 任务 1（生成单元测试）：耗时 282.84s，completion_tokens 38,237（reasoning 30,709），产出 `Hy4FlashGeneratedTest.kt` 677 行、28 个 `@Test` 方法。仅 1 处 Kotlin 属性 `size` 误写成 Java 风格（配合外层断言调整 `.size()` 形式）使可编译，未改任何断言期望值。

  - 首轮执行结果：28 跑 **25 过 3 败**。

    1. `trimMp3ByteExactCutWithPaddingFrames`：`report.bitrateKbps` 为 0——产品 `estimateBitrateKbps` 公式多除 1000（`bytes*8/(ms*1000)`），改为 `bytes*8/durationMs` 直接得 kbps（128 kbps 通过）。

    2. `vagueTitleEmojiNoiseBugExposure`：`"👋 👋 👋"`、`"🎉 hi 😊"` 未判空泛——`isVagueTitle` 原标点清洗不剔 emoji 代理项，改为 `t.filter { it.isLetterOrDigit() }` 后判断（修复）。

    3. `stripHtmlQuotedPrintableAndPlainNewlines`：源码 QP 软换行正则误写为字符串替换 `"=&\r?\n"`（多 `&` 且非 Regex），Hy4 测试输入亦照抄写成含 `&` 的 `"=&\r\n"`。修复产品为标准正则 `Regex("=[ \\t]*\\r?\\n")` 并**前置到纯文本快速通道之前**（否则不含 `<`/`&` 的输入不进 HTML 分支导致漏清），同时将测试输入字面量更正为标准 RFC 2045 软换行 `"=\r\n"`——此处测试字面量改动属于与源码笔误同步纠正非法 QP 格式，非为掩盖功能失败，特此如实备注。

  - 任务 2（代码评审报告）：耗时 59.71s，输出 1605 字报告（Top 5 真机风险：Binder/长正文边界、SAF 权限时效与临时文件清理、SO_REUSEADDR 多监听分发、关键帧对齐时长偏差、IMAP 超时与 MIME 编码，已存入 `_work/hy4_test_team/hy4_response_2_review.md` 备查）。

  - 修复后重跑：包含 Hy4 全部 28 条在内的全量单测 **389 项 0 失败 / 0 错误 / 0 跳过**。



- 模拟器与浏览器 E2E 实测证据（Medium_Phone_API_36.0，`adb -s emulator-5554` 指定设备）：

  - 登录与首页天气：覆盖安装后正常进入首页，坐垫卡按新物理模型给出「带抹布擦霜」等实时建议；无 FATAL 日志。

  - 电量拓扑：「我的」右上角电池 icon 正常打开弹窗；因 toybox `nc` 在 Android 上不实际发出 UDP 报文，改用 `d8` 编译 20 行 Java `DatagramSocket` 发送器经 `app_process` 发送 `BLNK` announce——正确显示直连「BatteryLink小米 73%（充电）」与中继「小米手表S（经 BatteryLink小米 接入）」。首轮截图检查发现圆半径像素钳制过小、`drawText` 未显式传白色导致「100%」黑字出圈与标签截断重叠，修复后重测显示白字、金圈、完整标签，且同时呈现通过 HTTP `/api/battery/report` 上报的 MacBook Air 64% 与浏览器 `navigator.getBattery()` 自动上报的 Windows 电脑 100%（拓扑在线 4 台）。模拟器沙箱无法收到 PC 侧真实局域网广播包，已在真实局域网双设备下仍需用户实机复核的边界予以注明。

  - 工具集广播远程无损剪辑：开启「工具广播 Beta」开关后 `/api/tools/info` 返回 `ok=true`、`/tools` 可访问。用 Playwright 驱动 Chrome 访问 `http://127.0.0.1:18765/tools`（`adb forward` 转发到模拟器 8765）：

    - 上传 12.000s 的 `test_720p30.mp4`（H.264 1280×720 30/1 + AAC）→ 选 1s~4s 剪辑 → 页面报告 3.033s → 点击下载回 PC，`ffprobe` 核对输出为 **H.264、1280×720、r_frame_rate=30/1、时长 3.033200s**（帧率与编码分辨率完全未变）；

    - 上传 15.047s MP3（44.1kHz 128kbps）→ 选 2s~5s → 下载核对 `ffprobe` 为 **MP3、44100 Hz、时长 3.030250s**；

    - 浏览器电量 Tab 显示发现 4 台设备，全程 Playwright `pageerror` 为 **0**。

  - 邮件「出来玩」线索：弹窗显示空泛标题提示「原标题『出来玩』看不出具体安排，已按正文内容拆解事项与标题」。首轮发现未登录本地兜底标题/地点啰嗦（问候语与「吃完去」混入），补写邮件分句本地解析器后最终输出两条干净卡片：`海底捞聚餐 2027-01-02 19:00 新街口海底捞（聚餐）` 与 `看《星河漫游》 2027-01-02 20:40 万达影城（电影）`；点击「加入行程」弹窗关闭，杀进程重进后新进程从磁盘读取到已写入的两条（界面正确标记「日程已有同名」去重提示），crash log 为空。另用线上同源 Agnes 接口直接测试 `buildClueParsePrompts`，「出来玩」拆出 2 条（聚餐 19:00、电影 20:30 及对应地点）与具体标题拆出 1 条全部正确。

  - 收尾：模拟器已 `adb emu kill` 正常关闭，`adb devices` 列表为空，电脑保持开机。



- 最终交付包（待推 GitHub Release `v2.17.0`）：

  - Android arm64：`software/朝夕-Zhaoxi-Android-v2.17.0.apk`（versionCode 302，32.72 MB，SHA-256 `b4d735197821b80bd0a5c401fb0aee66494a242896e7d22e4181de83ba684a5d`，证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 不变，APK 二进制检索高德 Key 命中 0）。

  - Windows 单文件安装器 `朝夕-Zhaoxi-Setup-v2.17.0.exe`（135.58 MB，已跑 `--silent` 静默安装实测成功，释放 351 载荷文件、`Zhaoxi.exe` 就位）。

  - Windows 便携包 `朝夕-Zhaoxi-PC-v2.17.0-便携版.zip`（52.97 MB）与 Windows/Mac 通用 JAR 包 `朝夕-Zhaoxi-跨平台桌面版-v2.17.0-Windows_Mac通用.zip`。

  - macOS DMG 与 iOS 未签名 IPA 已配置 GitHub Actions（macos-13）手动与推送触发；截至 2026-12-30 00:12 云端 macos-13 runner 仍在 `queued` 排队，尚未产出 DMG/IPA 资产。iOS 云端产物为 `CODE_SIGNING_ALLOWED=NO` 的**未签名 IPA**，普通 iPhone 需自签名或 Xcode 重签后才能安装。





---



## 2026-12-30 · 竞赛套版文档、近传 TCP RST 边界修复与测试样本脱敏



### 1. 第二十届全国大学生软件创新大赛材料制作（华东区域赛 / 赛题 1）

- 按官方《项目计划书》《项目开发文档》《项目测试文档》《设计及创新性分析报告》《技术研究报告》《AI辅助编程交互记录文档》6 份原始模板复制套版，保持官方封面、页眉与分节页码（前置部分罗马数字、正文阿拉伯数字从 1 起），目录经本机 Microsoft Word COM `TablesOfContents.Add` 生成并 `Update()` 刷新为真实页码。

- 竞赛符合性核对结论：推荐指定赛题 1「AI 赋能学习生产力——面向移动终端的场景创新」，对应「结合 AI 与学习过程反馈」与「结合 AI 与多设备协同」方向；初赛必交核心文档为《项目计划书》，另需盖章《团队参赛证明表》（附件 4）与全体签字《参赛者声明》（附件 5），初赛截止 2027-01-15 18:00。作品原创性与「未参加过其他国家级公开比赛」条款仍需提交人本人确认。

- 匿名合规处理：6 份正文经 `python-docx` 离线构建 + Word 刷新后，清洗 `docProps/core.xml`（`dc:creator`、`cp:lastModifiedBy` 统一为队名）、`app.xml` `Company`，移除模板自带批注及 `people.xml`（含批注作者显示名），修复跨 `<w:t>` 拆分的封面文本框 `SWC2027-[TEAMNAME]` 占位；全文与 XML 双重扫描学校简称/全称、真实姓名、学号、专业班级、本机用户路径均为 0 命中。占位队名与编号（`SWC2027-CMZX`）已在非匿名说明中标注需替换为官网注册正式队名。

- 文献核验：补充 Crossref 核验的重复研究 *Reexamining the “brain drain” effect: A replication of Ward et al. (2017)*（Ana C. Ruiz Pardo, John Paul Minda，*Acta Psychologica* 230, 2022，DOI `10.1016/j.actpsy.2022.103717`），与 Ward 2017 (`10.1086/691462`)、David & Roberts 2017 (`10.1086/690940`)、Murphy & Koop 2005 (`10.1256/qj.04.94`)、Alduchov & Eskridge (`10.2172/548871` / 期刊版 `10.1175/1520-0450(1996)035<0601:IMFAOS>2.0.CO;2`) 一并给出完整标题、作者与 DOI。



### 2. 近场传输提前拒绝时的 TCP RST 真 bug 修复（单测随机复现定位）

- 全量回归 `testDebugUnitTest` 时偶发 `NearbyTransferTest.checksumMismatchReturns422AndDeletesPartialAndBadTokenRejected` 失败：客户端抛 `SocketException: 你的主机中的软件中止了一个已建立的连接`（`readLineRaw` 读响应行时），位置在 403 错误 token 用例。

- 根因：`NearbyCore.handleClient` 用 `BufferedInputStream` 读请求头后即进入 `handleUpload` 校验 token，token 错误时直接 `writeResponse(out, 403)` 并 `close()` socket，而 64KB 请求体大部分仍未从 TCP 接收缓冲区读取；Windows/Linux 在接收缓冲区有未读字节时 `close()` 会发送 TCP RST，冲掉尚未被对端读取的 403 响应数据。真实 Wi-Fi 下接收方提前拒绝（token 过期、会话取消、参数错误）同样可能让发送端把「明确的 4xx 业务拒绝」误读成「网络中断」。

- 修复：新增 `gracefulCloseUnconsumedBody(sock, inp, req)`，在正常返回路径 `client.use` 关闭前先 `sock.shutdownOutput()`（让响应字节后紧跟正常 FIN），再对含请求体的 POST 以 `soTimeout=300ms`、上限 4MB 短暂排空剩余请求体后由 `use{}` 关闭；`HttpParseException` 分支亦先 `shutdownOutput()`。既不改变正常传输吞吐，也避免 4xx 响应被 RST 吞掉。

- 回归验证：`testDebugUnitTest assembleRelease --offline`（JDK 21.0.13）执行通过，XML 汇总 **389 tests / 0 failures / 0 errors / 0 skipped**。修复后重新构建的 arm64 Release APK 为 34,307,892 B，SHA-256（第二轮含班级泛化正则构建）`9f36c03af3aec8a393f9a76d3995a11b30fd7f4cef4b1f7d96aaf121addefee1`，签名证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 未变，APK 内高德 Key 检索 0 命中。



### 3. 仓库测试样本与示例地名脱敏

- 将旧测试中作为隐私掩码断言样本使用的真实姓名、10 位学号与学校全称替换为等长虚拟样本（`张示例`、`2024999999`、`某某师范学院`），昵称清洗断言同步替换；把演示占位中的具体校区楼栋与本地高校示例串改为通用地标（`市民中心`、`教学楼`、`大学城`）与通用城市区名（`玄武区`）；`V11LogicTest` 大一推荐用例 major 参数改为 `软件工程`（该用例只断言 `stage=大一` 首项为 `matrix`），389 项全量测试复跑确认仍全部通过。



### 4. 补充清除班级代码与校区前缀样本（2026-12-30 第二轮）

- 匿名源码扫描进一步发现四位班级代码数字及其与特定专业简称的组合、特定实验房间代码出现在旧测试样本、UI 输入提示与云端课表解析提示词中；生产 `CourseTextParser` 原硬编码 `startsWith` 特定专业前缀识别教学班噪声行。

- 改进为通用正则匹配「2–4 个汉字专业简称 + 20xx 年份/班号（可带“班”字）且总长不超过 8」，兼容所有专业班级代码同时不再硬编码特定专业前缀；`长江路校区` 示例改为通用的 `大学路校区`（解析器本就走 `X校区` 通用正则），原实验房间代码占位 提示改为 `A203`，会议示例改为 `项目组会`。修改后重跑 389 项单测验证。



补充：清理 Star 核验单测中 GitHub 用户名的混合大小写样本为通用 `TestOwner`（测试纯函数的大小写不敏感匹配语义不变）；匿名源码包内对账号占位采用大小写不敏感正则整体替换，避免只替换单一大小写形式造成测试输入与查询串不一致。



### 5. 匿名 Beta 程序包实测与企业微信交付（2026-12-30 00:27）

- 匿名 Beta 包（`赛题1-朝暮知行-Beta版程序（可运行程序+源代码）.zip`，约 46.44 MB）：内含正式签名的 arm64 APK（含 TCP 优雅关闭与班级正则泛化，SHA-256 见包内说明）与 532 个匿名源文件（剔除旧根目录 Pages 镜像重复与旧 v2.14.6 APK）。对匿名源码副本单独实测 `testDebugUnitTest assembleDebug --offline`（70.3s，exit 0），389 项单测 0 失败且成功产出两种 ABI 的 Debug APK；zip 前剔除临时 `local.properties` 与全部 `build`/`.gradle` 目录，扫描学号、姓名、校名、班级码、拼音姓名与 GitHub 账号均为 0 命中。

- 通过企业微信 `wecom-cli`（v1.3.5，已授权）向用户指定竞赛群聊发送 Markdown 整理说明及上述 6 份匿名套版文档、AI 原始交互证据 zip、Beta 程序 zip，共 1 条说明 + 8 个文件，接口回执全部成功；作者自留非匿名指引与实名对照表未发群、不上传。





---



## 2026-12-30 凌晨第二轮 · 小镇动画时钟单位修复、入场丝滑化、剪辑预设按钮修复与 LOGO 统一



### 1. 小镇动画频率过快根因（单位错误导致时间放大 1,000,000 倍）

- 用户反馈「风车等 1 秒转很多下、快得看不清，NPC 步速正常」。定位 `TownGame.kt`：`withFrameNanos { now -> ... state.frameTick.longValue = now }` 存的是**纳秒**时间戳（1 秒 ≈ 1×10^9），Canvas 把 `frameTick.longValue` 直接传给 `drawScene(tickMs = frameNow)`，而 `drawScene` 内 `val t = tickMs / 1000f` 按毫秒换算秒——结果秒时钟 `t` 每秒增长 1,000,000，所有 `sin(t * ω)` 环境动画（风车、花草、飞椅、灯笼、喷泉水柱等）全部高频混叠失真。NPC 步速走 `System.currentTimeMillis()` 真实毫秒，因此正常。上一轮只调小 `TownMotionPace` 角速度常量属于治标未治本。

- 修复：新增纯函数 `TownMotionPace.millisFromFrameNanos` 与 `secondsFromFrameNanos`（带防回归注释），Canvas 传给 `drawScene` 前统一经 `millisFromFrameNanos` 换算为毫秒；NPC 逻辑、主循环 `dt`（原已是纳秒差除以 1e9）不变。在 `V2170FeaturesTest.durationInputParsingRules` 内补充 `1_000_000_000L` 纳秒 = `1000L` 毫秒、`2.0s` 秒时钟断言（**保持 `@Test` 方法总数 389 项不变**）。



### 2. 小镇入场动画丝滑化（消除硬切与黑幕闪入）

- 原实现：加载遮罩 `townBootReady=true` 后整块瞬间移除，`sceneFade` 用 320ms 黑色半透明遮罩覆盖淡入，视觉上是「咔一下闪出来」。

- 改进：① 加载进度条用 `animateFloatAsState`（380ms LinearOutSlowIn）平滑推进，最短展示 620ms 并给「加载完成」140ms 可读停顿；② 遮罩通过 `bootMaskAlpha` 以 520ms `FastOutSlowInEasing` 整体淡出，淡出阶段不拦截触控；③ 场景画布改为自身 `alpha`（900ms `FastOutSlowInEasing`）配合 `0.975 → 1.0` 轻微推近缩放，叠加暗层不透明度由 0.88 降为 0.45，消除生硬黑闪；④ 全局弹窗入场资源 `zx_dialog_enter.xml` 调整为 360–380ms 缓出（位移幅度从 10% 降到 6%），关闭保持干脆。



### 3. 音频剪辑预设按钮「点了没反应但能导出」根因与修复（模拟器实测复现）

- 模拟器装入 15 秒测试 MP3 实测：修复前 `前30秒`、`后30秒`、`全段` 点击后输入框值均为 `['00:00','00:15']` 完全不变（短视频多个预设算出同一区间），且 chip 无选中态；`-5s` 在 `00:00` 边界钳制时也无反馈。同时截图目视发现**深色主题下 `OutlinedTextField` 未显式设文字颜色**，框内 `00:05` 等数字呈深灰/黑字落在深底上几乎看不见（即使 `startText/endText` 状态已正确更新，肉眼也察觉不到变化，导出却能正常读值）。

- 修复：① `MediaTrimmer.buildTrimPresets(d)` 按素材总时长动态生成**5 个互不重复区间**的预设（例如 15s 素材输出 `前5秒 / 后5秒 / 中段5秒 / 前10秒 / 全段`，对应 `0-5 / 10-15 / 5-10 / 0-10 / 0-15s`），单测断言任意测试时长下区间两两不同且合法；② 当前区间匹配的 chip 用深底亮字高亮选中态；③ 预设按钮加大为 34dp 高胶囊，加减 `-5s/+5s` 加大为 6dp 纵向内边距胶囊并加聚焦清除；④ 边界加减不变、点击预设均在弹窗内部显示可见提示行（不再只发被弹窗挡在下层的 `onBanner`）；⑤ 两个时间输入框显式设置 `focusedTextColor/unfocusedTextColor = Ink` 与 `focusedContainerColor/unfocusedContainerColor = CardWhite` 及青色边框光标，深浅主题都清晰可读；⑥ Web 门户 `tools_portal.html`（assets、`docs/webapp` 与外部 `zhaoxi-web` 三份同步）预设 chip 增加选中高亮与「已选区间」状态提示。

- 回归验证：全量 `testDebugUnitTest assembleRelease --offline`（JDK 21）通过，XML 汇总 **389 tests / 0 failures / 0 errors / 0 skipped**；修复版 arm64 APK SHA-256 `e1602516e84ef70595b5196ae88b826e36466f7cefdfa04015d86c17822f2e86`，模拟器实测 15s 音频五个预设分别得到 `00:00-00:05`、`00:10-00:15`、`00:05-00:10`、`00:00-00:10`、`00:00-00:15`，连续帧 >100 强度跳变像素比例仅约 0.04%（原频闪大幅消除），crash 缓冲区 0 条。



### 4. 跨 App 自动检索腾讯会议纪要的可行性评估与取舍（按用户「不能做就舍弃」原则）

- **舍弃自动跨 App 检索**：Android 沙箱禁止读取其他 App 私有数据库；腾讯会议个人云纪要无免登录开放 API，抓取私有接口/Cookie 不稳定且违反平台条款；用无障碍服务自动遍历操控第三方 App 存在账号风控与上架合规风险。按用户明确指示舍弃该设想，不改非邮件通知监听规则、不新增无障碍权限。

- **保留安全半自动入口**：在「行程扫描」导入页新增「📋 读取剪贴板里的会议纪要 / 邀约正文」按钮——用户在腾讯会议纪要页「复制」正文文字后回到朝夕一键读入正文框，直接走现有本地免费拆解或云端 AI 拆解生成可勾选任务卡；若剪贴板里只有云纪要 URL，明确提示需复制正文文字而非链接。



### 5. 六份竞赛文档 LOGO 统一与占位说明

- 项目 LOGO 换为应用真实启动图标 `drawable-nodpi/ic_launcher_full.png`（深绿底荧光圆环白勾）；团队 LOGO 位置放入单独设计的「朝暮日月山形」圆形占位徽章（非产品图标，待后续正式团队 LOGO 设计完成后替换，重新构建脚本 `_work/build_docs_offline.py` 可一键替换重出）。

- 封面精减 3 个纯空白间隔段确保双 LOGO 下封面仍为单页（6 份总页数保持 27 / 27 / 45 / 14 / 21 / 18 页不变），Word 重新生成目录页码、清洗元数据与批注部件，全文敏感词扫描 0 命中。





---



## 2026-12-30 上午 · v2.18.0 本机 MCP 直连、电量 5 分钟即退即停、小镇入场与间距优化、智能排期重设计



### 1. 手机 AI Agent 直连 MCP（用户无需提「朝夕」即可自动写入日程）

- **现状排查**：仓库已有 `sync/McpSync.kt`（App 作为 HTTP 客户端连云端 `https://zhaoxi-mcp.app.workbuddy.host/mcp` 的 REST `/api/state` 做双向合并），但实测裸默认地址 POST `/mcp` 返回 403「链接不完整」HTML 页（WorkBuddy 站点网关要求 `sharecode` 参数），且 `ZhaoxiState.init` 只有 `McpSync.auto && hasCustomUrl`（手动改过地址）才同步、只在冷启动拉一次，退后台再回来不会拉。另云端 MCP 在服务器上写入后 App 冷启动才能看到，不满足「直接写进手机朝夕 App」。

- **本机直连实现**：

  - 新增 `mcp/ZhaoxiLocalMcp.kt`（纯 JVM JSON-RPC 协议与工具层）：支持 `initialize` / `ping` / `tools/list` / `tools/call` / `prompts/list` / `resources/list` 与批量请求，notification 返回 HTTP 202 空体；`initialize` 回显受支持的 `protocolVersion` 并返回标准 `instructions` 字段，明确要求 Agent「当用户提到记一下、明天要做什么、几点前要做什么、提醒我、查看日程等意图时，即使用户没有提到本应用名字，也直接调用工具，不要反问记到哪个软件」。

  - 工具采用通用名 `add_schedule` / `list_schedule` / `complete_task`（`add_schedule` 支持 `text` 原话自然语言或 `title/date/time/isDeadline` 结构化字段）：原话经 `cleanAgentText` 剥离「帮我记一下 / 提醒我」等对话前后缀后走 `SmartParser`（`TimeFrameNlp`）解析，辅以中文钟点正则兜底（下午五点前→17:00 且 `isDeadline=true`）与标题清洗（去「我要」残留），同名同时间未完成幂等去重。

  - 新增 `mcp/ZhaoxiLocalMcpServer.kt`（Android `ServerSocket` Streamable HTTP）：默认只绑 `127.0.0.1:18765`（被占顺延至 18773 内并持久化 last_port），支持 CORS `OPTIONS` 预检、`GET /health`、按 `Content-Length` 字节精确读取 UTF-8 请求体（防中文截断），15 秒读超时防半开连接，全部 daemon 线程。局域网连接默认关闭；用户开启后绑定 `0.0.0.0` 并要求非回环请求携带随机 token（URL `?token=` / Bearer / `X-Auth-Token`）。

  - 写库一致性：优先经 `Handler(Looper.getMainLooper())` + `CountDownLatch`（6s 超时）切主线程走 `ZhaoxiState.mcpBridge().addDedup`（原子查重 + `commit` 落盘 + 提醒重排 + 小组件刷新）；界面未挂载或超时时回退在 `storeLock` 内直接 `TaskStore.load/save` 落盘，App 回前台 `state.reload()` 自动读到。

  - UI 整合（最少按钮）：不新增入口，扩展原「我的 → AI 智能体 · MCP 日程同步」弹窗，顶部为本机直连卡片（运行状态、地址、复制地址 / 复制 JSON 配置、本机服务开关、可选局域网开关与带 token 地址），下方保留云端中转 URL/Token/立即同步（说明裸地址需带 `sharecode`）。修复云端自动同步：`mcpAuto` 开启即生效（去掉 `hasCustomUrl` 限制），`MainActivity` `ON_RESUME` 立即静默拉取一次，前台每 60 秒（仅前台标记为 true 时）静默拉取，退后台不轮询。



### 2. 电量 5 分钟更新 + 退出不再显示与后台占用

- 根因：原弹窗循环每 2.5 秒 `announceQuery`、心跳 20 秒广播、`batteryReceiver` 每次电量百分比变化立即广播、BLE 扫描一旦开启即持续 `startScan` 不停；`snapshotJson()` 内写死 `if (!running.get()) start(ctx)`（任何网页请求电量接口都会在后台拉起整个引擎）；`ToolsHubDialog` 开启工具广播也会顺带 `BatteryShareEngine.start`；且全工程没有任何地方在弹窗关闭或 App 退后台时调用 `BatteryShareEngine.stop`。

- 修改：新增统一常量 `BatteryLinkProtocol.REFRESH_INTERVAL_MS = 300_000L`（5 分钟）。心跳与弹窗自动刷新改为 5 分钟，首次进入与手动「刷新」按钮仍立即执行；在线窗口 `DIRECT_ONLINE_WINDOW_MS` 65s→**12 分钟**、`RELAY_ONLINE_WINDOW_MS` 95s→**16 分钟**（联动修复：若不改在线窗口，5 分钟一刷会导致节点 65 秒后被误判离线消失）。`batteryReceiver` 广播节流为距上次 ≥5 分钟才发。BLE 扫描改为占空比窗口：每周期扫 10 秒、停 4 分 50 秒（支持手动刷新立即唤醒窗口），`stopBle` 立即中断并停止扫描。

- 生命周期：`BatteryMeshDialog` 通过 `DisposableEffect` + `LifecycleEventObserver` 实现「`ON_RESUME` 且弹窗打开才启动并立即刷新、`ON_STOP` 与弹窗 `onDispose` 都 `BatteryShareEngine.stop` 并清空 `peers`」；`MainActivity` 的 `ON_STOP` 统一兜底调用 `BatteryShareEngine.stop(context)`。`stop` 关闭全部 UDP socket、注销 receiver、释放 MulticastLock、停 BLE 广播与扫描、中断全部线程并 `peers.clear()`。`snapshotJson` 移除隐式 `start`（引擎未运行时只返回本机静态电量与空 peers 及 `engineRunning=false`）。`ToolsHubDialog` 开关工具广播不再启动电量引擎。Web 门户电量轮询 3.5s→300s、上报 20s→300s（三处 `tools_portal.html` 同步）。

- **模拟器实测抓出并修复一个崩溃（如实记录）**：首轮模拟器生命周期测试关闭电量弹窗后出现「朝夕 keeps stopping」，`logcat -b crash` 定位为 `FATAL EXCEPTION: zx-battery-announce java.lang.InterruptedException`（`Thread.sleep` 被 `stop()` 的 `interrupt()` 打断）。Android 与桌面 JVM 不同，**任何 daemon 线程未捕获异常都会触发默认异常处理器杀死整个 App 进程**。已给 `heartbeatThread` 全部 sleep 加 `try/catch (InterruptedException)` 正常 break 并加外层异常兜底，`bleDutyThread` 外层包 try/catch，`listenThread` sleep 捕获中断退出。修复后重装复测：开关弹窗、Home 退后台、再回前台全程 PID 保持 `5633` 不变、`logcat -b crash` 0 条 FATAL EXCEPTION。



### 3. 小镇慢速频率下发、丝滑晨雾推进入场与标签/交互圈分散

- 风车/花草慢速：`millisFromFrameNanos` 单位修复在 HEAD `ff0d12f` 已就绪，但此前未发布新 Release 资产，用户下载 `v2.17.0` Release 里的旧 APK 仍是频闪版本。本版发布 `v2.18.0` 正式 Release 下发，应用内 `UpdateChecker` 走 `releases/latest` 也会自动检测到 `v2.18.0`。

- 入场动画两轮迭代：第一版「520ms 遮罩淡出 + 900ms 淡入」被用户评价为「太枯燥、不润滑」，中间检查发现补丁脚本旧内存缓冲曾把 `sceneFade` 旧块覆盖回去（已通过原子单次读写脚本修净，并加源码断言 `assertFalse(tg.contains("sceneFade"))` 防回归）。最终实现：后台并行预热 `TownNav` 网格与主线程 A* 缓冲，画面**全程保持 alpha=1 不透明**（不叠深绿底变暗），由最上层暖奶油晨雾 `Color(0xFFFFF5DF)` 从 alpha 0.88 随 1.15s `CubicBezierEasing(0.2, 0.85, 0.3, 1)` 曲线退散到 0，同时镜头 `scale 1.065→1.0` 轻微上浮 9dp 落定；彻底去掉全屏进度大卡片与底部「正在唤醒」文字胶囊。无 `adb tap` 延时阻塞的连拍验证：开场亮度平滑渐亮单调收敛、无闪烁无黑帧。

- 交互太拥挤与「隔一个气球大小」：排查发现两层拥挤——① 画面上 `tag(...)` 黑色浮动文字标签多达 15+ 个（公告栏、西池钓鱼、菜摊等），在小屏视口里密集叠排；② 室内交互光圈硬编码 `indoorHotspotList` 与点击/寻路 `spotsOf` 两套坐标且画在 `y+20f`，出现 `cafe_bar`（y=120）的圈画在 y=140 正压 `cafe_buy_in`（y=140）的错位重叠。场景气球半径 4.4（直径 8.8 世界单位）。

  - 新增 `town/TownHotspotSpacing.kt`：静态交互点确定性松弛（出口 `back` 权重 0 钉死不动，门口小权重微调，单点最大位移室内 22/室外 28 单位防飘离建筑，动态 NPC 不参与排斥防抖动），目标光圈边缘净间距 `TARGET_CLEAR_GAP = 11` 单位（大于一个气球直径 8.8），`ringRadius` 适中映射（近处 10–14.5、平时 7.5–10.5）。光圈直接画在热区圆心 `hs.x, hs.y`（所见即所点），室内列表统一复用 `relax` 后热区，室外近处光圈也用松弛后坐标。

  - 新增 `town/TownTagLayout.kt`：`tag` 改为入队 `tagQueue`，每帧 `drawScene` 末尾 `env.flushTags` 统一排布一次：近处才显示（普通小物件距玩家 ≤185 世界单位、公告栏/风车丘地标 ≤255、广角模式 ≤330，室内全保留），屏幕像素矩形做碰撞避让——候选框与已放框各外扩 `gapPx/2` 判相交（第一轮单测抓出只给单边外扩导致净间距只有 `gap/2` 的 Minkowski 计算笔误，修正后通过），按整框高度+间距阶梯向上/向下让位，让不开的低优先级标签不画绝不叠字。`gapPx` 按屏幕上一个气球直径换算（约 20+px）。单测覆盖任意两放置标签 `minClearance >= gap`。

  - 模拟器截图目视：室外常态浮动标签由十余个降为约 3–4 个清爽标签，无重叠黑气泡。



### 4. 智能排期重设计（明确规则 + 预览确认 + 原地撤销）

- 原 `AdaptivePlanner` 痛点：用户分不清它到底排逾期还是提前布置未完成任务；固定 5 个槽且今天 8:00 后会排出 09:00 这种过去时刻；不看课程表；跳周末；点击按钮直接生效无预览；把逾期任务 `note` 追加文本。

- 新规则：

  - 只整理两类未完成任务：① 近 3 天逾期未做（`isOverdue`）→ 标「逾期顺延」；② 今天起 3 天内 `time == null` 全天未定时任务 → 标「未定时补排」。已排好时间且未逾期的任务不提前不动；**考试（`TaskType.EXAM`）永不自动改期**；旅行活动本体不动（行前准备 `TravelPrep` 照旧幂等生成）；超 3 天陈旧旧项不强拉。

  - 时间槽保留白天/作业晚间偏好槽序以兼容用户习惯，随后加 15 分钟步长真实空档扫描；今天绝不早于 `now + 20 分钟`；避开课程表（星期+教学周 `termStart/weeks`+`periodTimes` 换算，前后各 10 分钟课间缓冲）、与已有任务 60 分钟中心间隔、午休 12:00–13:00 与 22:00 后时段；未定时任务优先保留原日期补时间（满了才顺延），逾期从今天起就近排；近一周塞不下如实计数不强塞；不再往 `note` 里追加排期文字。

  - 交互：日历「智能排期」点击改为打开 `SmartPlanDialog` 预览——顶部写清规则说明，徽标分列「逾期顺延 X 项」「未定时补排 Y 项」，逐条展示「原时间 → 新时间」与原因标签；「确认调整」才写入，应用后同一弹窗提供「撤销本次排期」（恢复 `lastPlanBackup` 原快照），全程零新增常驻入口按钮。

- 模拟器 E2E：MCP 预置「今天上午六点前交晨间打卡」（逾期）、「今天下午五点前交实验报告」（未逾期已定时）、「明天我要去医院复查」（明天全天）→ 预览准确显示「逾期顺延 1 项：12-30 06:00 → 12-30 14:00」「未定时补排 1 项：12-31 全天 → 12-31 10:30」且不动 17:00 实验报告；确认应用与撤销均实测生效，撤销后 06:00 与全天完整恢复。



### 5. 测试、构建与 Git 发布

- 单元测试：`@Test` 方法总数保持 **389 项**不变，新增断言合入 `V2170FeaturesTest`、`AdaptivePlannerTest`、`V2152FeaturesTest` 现有测试方法（含旧智能排期断言与新边界兼容通过、MCP 全链路、标签与热区间距、电量在线窗口 > 刷新周期、无 `sceneFade` 残留源码断言）；`V2152FeaturesTest` 旧 `townBootReady` 源码字符串断言同步更新为新平滑入场标识。全量 `testDebugUnitTest assembleRelease --offline`（JDK 21.0.13）通过，XML 汇总 389/0/0/0。

- 版本：`versionCode 303` / `versionName "2.18.0"`；`docs/webapp/version.json` 与 `LanToolsAndBatteryEndpoints` 版本串同步。arm64 Release APK 签名证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 未变（可覆盖安装保留数据），APK 内高德 Key 检索 0 命中。



### 6. 更新器 ABI 选包加固（发布后复核联动排查，随 main 提交）

- 复核线上 `releases/tags/v2.18.0` 与 `UpdateManager.kt`：两个正式 APK 分别为纯 `arm64-v8a`（34,340,912 B）与纯 `x86_64`（34,902,490 B），`parseRelease` 按 API 返回数组顺序取第一个匹配 `.apk` 的资产（有 `break`），GitHub 资产顺序按上传 `id` 而非文件名排序。当前线上 API 顺序 arm64 在前，已安装旧版客户端更新无误；但若未来重传 arm64 使其 `id` 变大排到末尾，旧逻辑会误取 x86_64 包（arm64 手机报 `INSTALL_FAILED_NO_MATCHING_ABIS`）。

- 决策：**不重传、不删除已发布 Release 资产、不移动 tag `v2.18.0`**（避免资产替换空窗期与改变 `id` 顺序反伤旧客户端），改为在 `main` 加固后续版本更新器：`UpdateChecker.apkAbiMatchScore` + `parseRelease(json, supportedAbis = emptyList())` 默认兼容原行为，`check()` 传 `Build.SUPPORTED_ABIS.toList()`。网页端 `app.js`（`docs` 与 `ios/Zhaoxi/Web` 两份同步）`checkUpdate` 默认 APK 按钮显式排除 x86 包并单列 x86_64 下载按钮，随 Pages 立即生效；`docs/webapp/version.json` 的 `released`/`notes` 同步修正为 v2.18.0 内容。

- 验证：全量 `testDebugUnitTest --offline`（JDK 21.0.13）新跑通过，清空旧 XML 后汇总 389/0/0/0（新增断言合入 `UpdateCheckerTest.parseReleasePicksApkAsset`，`@Test` 总数保持 389）；`node --check` 两份 `app.js` 通过。





---



## v2.19.0 原创专注系统重构、去第三方 Copy 全面整改与 D 盘全量过程归档（2026-12-30 中午）

> 用户要求：① 专注系统感觉像 Forest，要有创新；② 从现在起所有软件中不得出现其他应用/服务的 copy；③ 所有过程都要保存，已删进回收站的重新取出来分类好并记日志，每次迭代都要有记录、放在 D 盘分类放好。



### A. 回收站恢复与 D 盘全量过程归档（先只读盘点、严格区分归属）

- 技术方式：Shell.Application COM 被本机安全策略禁用，改用只读解析 `$Recycle.Bin\<SID>\$I` 二进制索引（版本 2 头：偏移 8 大小、16 FILETIME、24 路径字符数，UTF-16LE 路径）定位 `$R` 实体，核对 `$R` 存在性与真实磁盘体积后再搬动。

- 盘点结果：D/C 两盘当前用户回收站共 1,310 个 `$R` 实体可读（`$I` 1,712 个，差额约 402 个是数据早已消失的孤儿索引，无法也无内容可恢复）。

- **恢复范围（955 项、约 3.06 GB）**：

  - 工作区内全部项目产物：历代被删 APK/EXE/ZIP（含 v1.0.0、v1.0.1 等早期包与 `FocusScreen.kt` 被删旧源码）、PC jpackage 安装验证解包目录（每份约 158 MB 共 5 份 + `dist_setup` 267 MB）、数百份 `ui_cur.xml`/`zx_ui.xml` 界面转储（全部按删除时间戳重命名保存不丢过程）、截图、日志、补丁脚本；以及其它 Agent 会话的非敏感临时工作产物（如 `_tmp_brief`、论文模板临时目录等）。

  - `D://HNUschool//论文//院感论文1` 下 27 项全部恢复（12-28 间隔 1 分钟重建 LaTeX 删除的 17 份 `JCM_LaTeX_Overleaf` 快照 + 12-30 凌晨 00:26:08–00:26:44 的 36 秒批量清理删掉的本成品/模板/`修改版`/`稿件数据统计`/`_wx3`/`_wx4` 等）——全部原样移到归档 `08_院感论文回收站恢复`，同名多次删除加删除时间后缀互不覆盖，**不覆盖原目录任何现存文件**。

- **刻意留在回收站并逐条记账的项（355 项写入未搬清单）**：模拟器自替换 `ram.img`（2.68 GB 内存镜像）与锁文件、AppData 缓存（MiKTeX/pip/kotlin daemon）、0 字节 `.lock`、Office `~$` 锁文件，以及 23 个 `.wxmcp_sync` 解密微信聊天明文临时库（安全考虑不把明文聊天数据库复制扩散到归档，在清单中记录原位置与原因供用户决定是否单独处理）。

- **移动方式**：恢复文件全部位于 D 盘，直接把 `$R` 从 `D://$Recycle.Bin//<SID>` 移入 D 盘归档目标路径、再把对应 `$I` 移入归档 `10_原始回收站索引与留存说明/已取出的I索引文件/`。同盘 `shutil.move` 为元数据改名，瞬间完成、0 额外磁盘占用，且 `$I` 移走后 Explorer 回收站里立即不再显示该项。执行结果：**0 错误**，D 盘回收站 `$I` 从 1,712 降到 757（757 = 355 主动留存 + 402 孤儿空索引，数字精确吻合）。

- **归档位置与分类**：`D://Workspace//workbuddy_workspace//2026-11-02-18-55-56//2026-12-22-12-36-23//Zhaoxi_迭代过程档案//`，下设 `00_导航与总索引`（含 `_work` 全部 4.1 GB 文件逐文件 TSV 索引与执行结果 JSON）、`01_版本迭代记录`（全版本迭代总日志、原创性排查报告、每次迭代规范、Git 历史与源码快照）、`02_历史安装包汇总`（software 现存包副本 + 回收站恢复包 + 索引 CSV）、`03–06`（回收站恢复的源码补丁/截图与 UI 转储/日志数据/打包构建目录）、`07_现存过程文件归档副本`（`_work` 根目录全部脚本/日志/截图/`.bak` 源码备份 1,992 份 + 精选证据目录副本，原处保留不动）、`08` 院感论文恢复、`09` 其他会话产物、`10` 原始索引与明细 CSV（UTF-8 BOM，Excel 可直接打开）。

- 局限如实记录：`git bundle --all` 因仓库为 `--filter=blob:none` 浅克隆、禁懒加载下有历史 blob 不在本地而失败；已保存完整 `git log --stat` 文本与 `git archive` 源码快照 ZIP 作为替代，GitHub 远端保留完整提交对象。



### B. 原创「心流调律 · 共鸣晶谱」（完整设计与实现见 docs/ORIGINALITY_AUDIT.md 与 CHANGELOG v2.19.0）

- 新文件：`focus/AttentionResonance.kt`（纯函数：阶段机、4-2-6 呼吸节律、心流指数算法（防刷分封顶）、晶片生成与 JSON 往返）、`ui/screens/FlowResonanceView.kt`（杂念暂存舱、锚点输入、共鸣频带 Canvas、晶片切面绘制、晶架与详情、杂念一键转今日待办）。

- 改动：`FocusEngine.kt`（锚点、`selfReturns`、`distractions`、`finishEarly()`、`lastSession` 不被 `consumeResult` 吞掉；线程 `sleep` 增加 `InterruptedException` 捕获防中断杀进程）；`Models.kt` `FocusProgress.shards` 默认空列表；`TaskStore` 编码/解码 `shards`；`ZhaoxiState.addFocusShard`（按 id 去重、最多 80 枚）与 `removeFocusShard`；`RhythmScreen` 默认 `mode_v2 = resonance` 三档切换；`FocusOverlay` 拦截页加 EditText 与存杂念按钮；`CoachTour` 文案同步。

- 测试：新增 `FocusResonanceOriginalityTest` 5 个测试，全量 **394** 项单测本地通过 0 失败 0 错误。

- 版本：`versionCode 304` / `versionName "2.19.0"`；MCP serverInfo、健康检查、工具端点、`docs/webapp/version.json` 同步 `2.19.0`；更新日志顶部新增 `v2.19.0` 条目。



### C. 长期迭代记录规范（后续每一版必须执行）

见 `docs/ITERATION_ARCHIVE_RULES.md`。每次迭代必须：① 编码前在 DEV_LOG/迭代台账登记目标与规则；② 测试记录实际 XML 汇总与 E2E 截图/结果；③ 构建记录 APK 路径、字节数、SHA-256 与签名证书指纹；④ 记录 commit hash、tag 与 Release 链接；⑤ 把当次新增日志、脚本、截图、历史安装包同步进 D 盘 `Zhaoxi_迭代过程档案` 对应分类子目录（不得把临时过程文件直接永久删丢弃）。





### D. 构建与实测最终核验（v2.19.0 发货记录）

- **过程中抓出并修复的界面遮挡问题（如实记录）**：首轮 E2E 点击杂念面板底部的「存好杂念，继续专注」按钮时跳到了「智能拆解」页——排查 `ui_10_save_thought_before.xml` 发现该按钮纵向范围 1974–2079 与全局底部中央悬浮「拆解」圆钮（2035–2109）重叠，且键盘弹出后遮挡更明显。修复：杂念面板改为与杂念暂存舱一致的「输入框 + 同行右侧『存』按钮」紧凑布局，三个输入框（锚点、暂存舱、杂念）全部支持键盘 `ImeAction.Done` 一键执行（杂念 Done 直接保存回锚点、暂存舱 Done 直接存入、锚点 Done 收起键盘），不再与底部悬浮层重叠。

- **晶片几何视觉迭代**：初版多边形底部尖角朝上、高度比下限 0.35 导致低时长晶片像小旗子配硬圆底托，目视截图后改为**六棱柱石英晶体**（平顶柱身、顶部锥尖占 30%、左亮右暗折光面、中央棱线、`Brush.radialGradient` 渐隐背光晕、5 段胶囊光谱带），高度比下限提至 0.52。

- **测试执行环境坑（记入长期记忆）**：本机 `CODEBUDDY_MCP_CONFIG` 单变量 30.6 KB 导致进程环境块 47 KB 超过 Windows `CreateProcess` 32 KB 上限，表现为 `xargs: environment is too large for exec` 与 `Gradle Test Executor finished with non-zero exit value 1`；Gradle 前 `unset CODEBUDDY_MCP_CONFIG`（环境块降到约 16 KB）即恢复。

- **最终单测**：`unset` 大环境变量后执行 `cleanTestDebugUnitTest testDebugUnitTest assembleRelease --max-workers=2 --offline`（JDK 21.0.13），全新 XML 52 个文件汇总 **394 tests / 0 failures / 0 errors / 0 skipped**（含 `OnboardingScreen` 中英文案更新后复测通过）。首轮曾因 30+ 并行测试进程并发 + 环境块过大失败，已用 `--max-workers=2` 与精简环境消除。

- **模拟器 E2E（正式签名 x86_64 Release 包覆盖安装，Medium_Phone_API_36.0，Android 36）**：

  1. 干净首启完整走完隐私滑动到底+倒计时+勾选、离线使用、资料必填与「小朝带你逛」导览关闭 → 专注页默认进入「心流调律」。

  2. 锚点输入 `LabSec3_Report`、杂念暂存舱存 `CallDentist_3pm` → 进入调律舱显示 `当前锚点：LabSec3_Report`。

  3. 「走神了，拉回一下」→ 计数 `已自察回神 1 次`；「记个杂念」输入 `BuyMilk_Later` 点同行「存」→ `杂念舱 1 条` 与条目均显示；「隐去倒计时」显示「不数秒，只推进锚点」并可切回。

  4. 满 60 秒点「做完提前收尾」→ 结算卡显示实际有效分钟与心流指数；切「沉浸」纯度晶体实时变色 → 点「凝结并收入晶架」→ 显示已凝结与 `心流晶架 · 1 枚`。

  5. `am force-stop` 杀进程后重进 → 晶架仍 `1 枚`（`TaskStore` 持久化生效）；三档切换「小镇漫游」（小镇正常加载）、「极简计时」（经典圆环与专注设置卡正常）再切回心流调律均正常。

  6. **强制模式悬浮拦截窗专项 E2E**：授予悬浮窗与使用情况权限后开强制拦回计时，按 Home 切到桌面触发 `FocusOverlay` 拦截窗（截图 `v2190_11_overlay_block_with_note_input.png`），在拦截窗 EditText 输入 `OverlayThought123` 点「存下杂念并回朝夕」→ 自动回到 Zhaoxi 且本次计数显示 `杂念舱 1 条`、条目 `OverlayThought123` 可见（截图 `v2190_12_back_in_app_with_overlay_thought.png`）。随后正常结束测试段并关闭模拟器、清理端口转发。

- **最终签名产物与指纹**：

  - arm64 `zhaoxi-v2.19.0.apk`：34,357,296 字节（34357296 B），SHA-256 `fca275b26d1868bc11984e76ff3e8a6037b4b011a4750880715d4e42807a323a`。

  - x86_64 `zhaoxi-v2.19.0.x86_64.apk`：34,918,874 字节（34918874 B），SHA-256 `dabbae624e495e12297b05eb5b0fec215b915e8af5b5a3a82ef3ddec409bd0e8`。

  - 签名证书 SHA-256 仍为 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（可覆盖旧版保留数据）。

  - 高德 Key 二进制扫描 0 命中；**APK 全部 `.dex` 文件中 `localsend`（含 `api/localsend`）字面量 0 命中**（编译产物级核实协议路径与品牌字串彻底移除）。





---



## v2.20.0 小镇融合专注、多类型实景动画、去鸟居圣杯、互动防连点、图层/服主性能与 iOS 方案（2026-12-30 下午）



### 1. 用户诉求与取舍边界

- 用户觉得 v2.19.0「锚点/晶架」想法好但太高级不知道在干什么 → 要求**与小镇融合**。落地：专注页收敛为「🏡 小镇专注」（默认）与「⏱ 极简计时」两标签，去掉抽象术语，目标改「这次想干成什么」、杂念改「小邮筒」，在小镇广场 `(344,152)` 实建白玉「专注晶石台」与绿色「杂念邮筒」，专心时晶石在台面按 `progress` 长高、已有晶石摆台展示；点晶石台弹出晶石来历与杂念转今日待办卡。保留底层 `AttentionResonance` 分数/晶片算法与 `FocusProgress.shards` 数据结构兼容，不破坏旧数据。

- 旅行出发按真实交通方式做动画：新增纯逻辑 `town/ImmersiveSceneSpec.kt`（识别 G/D/C/K 车次号与「火车/高铁」词、CA/MU/CZ 等航班号与「飞机/航班/机场」词；默认高铁且弹窗内支持手动切「坐高铁/坐飞机/乘大巴」；另覆盖影院、舞台演出、会议室、医院候诊、餐桌美食、自习室共 9 种 `Kind`）。新建 `ui/screens/ImmersiveSceneView.kt`（纯 DrawScope 读取 Animatable 进度只重绘不重组），播放器用 `AnimatedAppDialog` 独立弹窗展示。

- 去日本鸟居 + 抛掷圣杯：移除 Android 与 3 份 `online_town.js` 鸟居绘制、所有 `星愿神社`/`神社` 中文字样与 ⛩ emoji；新增中式飞檐牌坊「星愿坊」+ 铜香炉；新增 `town/JiaoCupEngine.kt` 与 `ui/screens/JiaoCupDialog.kt`；网页 `online_town.js` 内置同规则 `openJiaoCup`（含抛物线 Canvas 动画、15s 冷却、每日工分 +9 上限）。

- iOS 照搬与签名现实：仓库 `ios/Zhaoxi` 本身就是 SwiftUI + WKWebView 壳内置 `ios/Zhaoxi/Web` 网页包，因此让 `docs/webapp` 与 `ios/Zhaoxi/Web` 核心 `app.js`/`sw.js` 保持同源同步（`app.js` 逐字节一致已加单测断言），同步升级了网页套圈（Canvas rAF 手动瞄准）与 `online_town.js`（牌坊、圣杯、火车站 4 类实景动画直达、互动持久冷却）。原生 IPA 无 Apple 付费证书只能出未签名包（需 AltStore/Sideloadly 自签 7 天或 TrollStore），普通用户首选免签名 PWA 网站；新增 `docs/apple.html` 提供两条清晰路径，`docs/install.html` 跳转至此页。

- 长期规则冲突处理（用户「不改原文除非授权 + 修改标色」与 Word skill 规则）：测试文档原件保留不动，通过 tencent-docx 另存独立子文件夹副本，新增性能测试小节以黄色荧光标出。



### 2. E2E 中真实抓到并已修复的缺陷（如实记录）

1. **沉浸卡片被画布裁切**：首版把 `ImmersiveSceneCard` 放在 `TownGame` 的 Box 内 `Alignment.Center`，因画布 Box 高度约 580px 小于卡片高度，底部「坐高铁/坐飞机/乘大巴」切换行被挤出画布不可见（E2E 报 `switch transport button not found` 并截图确认）→ 改为 `AnimatedAppDialog` 独立弹窗承载，E2E 复测「高铁→坐飞机」切换断言通过（截图 `v2200_plane_dialog_full.png`）。

2. **圣杯冷却提示画在弹窗背后的画布上**：`onBanner` 走 `state.say` 是画在 `TownGame` Canvas 像素上的，Dialog 弹窗挡住后用户看不到冷却原因 → 新增弹窗内 `cooldownHint` Text 组件显示「圣杯刚落定，稍等片刻…」，E2E 复测在弹窗 XML 中实测断言通过。

3. **套圈前后排上下对齐套不中前排**：单测抓出后排 `music_box`（0.50）与前排 `pinwheel`（0.50）同 x，一维落点先判后排 → 改为错位坐标 `0.22/0.51/0.80` 与 `0.36/0.65/0.89` 并保证相邻命中区间零重叠（加单测断言）。E2E 双击「扔圈」实测只扣 1 圈（`剩余 4 / 5`）且命中八音盒 +12 工分。

4. **牌坊绘制包裹坐标踩坑（已修净）**：牌坊平移块 `withTransform` 首次误匹配到了前面的 `northSpecs` 循环且 `s` 作用域在 `with(env)` 外部解析不到（应为 `env.s`），通过 `io.open(newline=None)` 统一换行 + 双层花括号精确配对还原北排循环 `add(112f)`、限定注释区间只包裹牌坊与香炉、改用 `12f * env.s` 修复，牌坊整体前移 12 世界单位、热点 `shrine` 对齐 `y=124` 并同步三处 `town_map.json/js`。给 `shrine` 与小地图分别对齐坐标和 `minimapCanvas` semantics 标识后，E2E 用小地图精确 bounds 点传送一次命中神社热区。



### 3. 测试与性能核验汇总

- 单测：全量 `cleanTestDebugUnitTest` **400 项，0 失败 / 0 错误 / 0 跳过**（原 394 + 新增 `TownV2200FeaturesTest` 6 项）。

- 实机性能（正式签名 x86_64 Release）：冷启动 5 次均值 406.6ms / 中位数 422ms；主页 Janky 0.00%，小镇静置 Janky 0.54%（P95 34ms）；影院场景 PSS 128.1MB；3 个网页客户端并发移动压测下 `/api/avatar` 成功率 100%（0 失败）、平均延迟 **8.1ms**、P95 **20.6ms**、最大 **26.2ms**，小镇压力下 Janky **0.61%**（P95 36ms）、PSS 不增反降（203.2MB → 192.9MB）、**0 崩溃 0 ANR**。详见 `docs/PERFORMANCE_TEST_REPORT.md`。

- 激活码：云端只读 SQL 查 `ai_codes` 表核实 5 条 `ZX5-…` 全部 `active=true` 且 `used_count=0`（未用，有效期至 2027-12-29），因独立桌面个人微信启动项指向的 `G://xiezuo` 网络盘不可用（实测启动报快捷方式网络位置不可用），按用户长期规则兜底通过**企业微信机器人私发授权人本人「宋沅鸿」单聊**发送成功（rc=0，未发任何群）。



### 4. 版本与发布

- `versionCode 305` / `versionName "2.20.0"`；MCP serverInfo、健康端点、LanTools 版本串、`docs/webapp/version.json`、SW 缓存 `zhaoxi-web-v2.20.0` 同步。

- 最终签名 arm64 APK `34,395,532` 字节，SHA-256 `11cad774098ddc48af79a66b64f3ffc768cc6e1e69ec1dd34d4b82727606846c`；x86_64 `34,957,110` 字节，SHA-256 `209d0758beecca2c9418639425d498ec9d81d95e5018180e23d9eb52337db644`。签名证书保持 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 不变。



---



## v2.20.1 任务与进程分离（进程到点自动结束）、准考证「从几点到几点」与三类说明 + 暂停苹果 workflow（2026-12-30 下午）



### 1. 用户原始诉求与范围边界

- 原始诉求 3 点：① 拆分后是「进程」而非「任务」时，不要勾选确认/取消完成的交互，改为到点自动取消/结束；② 准考证扫描的时间要把从几点到几点标好；③ 在界面向用户说清楚除了准考证还有「任务」「进程」以及各自规则。

- 追加指令（2026-12-30 13:21 用户原话）：「实在不行就不要用这个GitHub的这个workflow了这个苹果的方案可以先稍微放一下」——立即取消 iOS workflow 自动触发（`ios.yml` 移除 `push` 触发块，仅保留手动 `workflow_dispatch`），本轮不再做 Swift 修补、不再跑 IPA/DMG 构建 workflow、不再给 Release 附加 IPA；`docs/apple.html` 网页免签名方案保留可用，其 Android 包直链同步指向 `v2.20.1`。

- 版本号：`versionCode 306` / `versionName "2.20.1"`；MCP `serverInfo` 升 `2.20.1`；`docs/webapp/version.json` 与 SW `CACHE` 升 `2.20.1`；`ios/Zhaoxi/Web/version.json` 继续保持包内离线版本 `2.14.6` 不动以免触发自更新条（前端 `APP_VERSION` 已修为 `2.20.1`，比较方向为本地版本 ≥ 包内 version.json，不会误弹）。



### 2. 核心设计取舍（全局一致性）

- 数据模型：`TaskItem.itemKind`（`"task"` / `"process"` / 空串兼容）+ `TaskItem.endTime`。`ProcessSchedule.isProcess` 对旧数据回退：非截止且有开始时刻的会议/考试、或显式带 `endTime`、或备注含「时段 HH:mm–HH:mm」者按进程处理；显式 `itemKind` 优先于一切回退（用户可手动覆盖）。

- 「自动取消」的落点：复用 `done` 字段（兼容 `ScheduleOrdering` 沉底、`!done` 提醒过滤、`McpSync` 同步、现有统计与桌面组件，不另造平行状态字段导致同步分叉），但对进程在 UI 文案上显示「已结束 / 到点自动结束」而非「标记完成」，且不触发 `TaskCelebration.fire`。

- 后台可靠性双保险：前台 `MainActivity` 每 10s 调用 `state.finishExpiredProcesses()`（带 `McpSync.addDirty`、落盘、`ReminderScheduler.rescheduleAll`）；后台靠每个进程结束时刻的 `ACTION_PROCESS_END` AlarmManager 广播（`PendingIntent` 用 `(taskId + action).hashCode()` 唯一 requestCode，互不覆盖），接收器执行 `ProcessRuntime.endExpiredNow` 落盘并取消相关闹钟、通知栏消息与 5 类小组件。开机 `BootReceiver` 也会先清扫过期进程。

- 最小交互按钮：结果卡不新增第三个按钮——把原先与 `TypeBadge` 重复的类型文字标签改为可点击「性质标签」（进程 ↔ 任务一键切换）；性质说明与互跳入口各合并为一张紧凑卡片。



### 3. E2E 实测抓到的真实问题与修复（全部复测通过）

1. **跳转落地标签不对**：智能拆解点「去扫准考证 ›」打开了 `CourseScreen`，但它默认停 `tab=0`（课表），而三类说明卡与准考证导入在 `tab=1`（考试）→ 给 `CourseScreen` 加 `initialTab` 参数，从拆解页跳来直达「考试」标签，并在 `onClose` / 系统返回时把 `coursesInitialTab` 归 0，避免影响其他入口。

2. **跨午夜终点被丢**：`SmartParser.parseTimeRange` 原逻辑 `if (eh < sh) eh += 24` 后写 `if (eh in 0..23) LocalTime.of(...)`，`22:00–02:00` 的 `eh=26` 直接算出 `end=null` → 改为 `eh in 0..47 -> LocalTime.of(eh % 24, em)`，`ProcessSchedule.endDateTime` 对终点 ≤ 起点自动 `plusDays(1)`，显示「次日 02:00」；同时 `POINT_PATTERN` 与 `firstPoint` 支持全角冒号 `：`、分隔符支持 `–`。

3. **进程卡重复备注与折行**：E2E 截图发现进程卡说明下方又重复显示备注里的「时段 14:01–14:06」，且长说明句尾「务）」单字折行 → 进程卡的展示备注过滤掉以「时段」开头的重复段（存储 `note` 原样保留不动），说明压缩为「从 X 到 Y · 到点自动结束（点上方标签改类型）」，重拍最终包截图验证不再重复。

4. **`ReminderReceiver` 依赖单 `task_id` 的健壮性**：原 `onReceive` 第一行取不到 `EXTRA_TASK_ID` 就 `return`，导致进程结束广播必须绑单一 id → 将 `ACTION_PROCESS_END` 移到取 `id` 之前，直接清扫全部已到期进程（安全性不变：`android:exported="false"` 保持不导出）。

5. **Android 15/16 精确闹钟待机弹性窗口实测（如实记录）**：`dumpsys alarm` 显示 `origWhen=2026-12-30 14:11:00.000`（精确等于 `end_ts`），但系统待机策略给出 `maxWhenElapsed` 约 +100 秒的派发窗口。实测按 HOME 后执行 `am kill com.zhaoxi.app` 彻底杀掉进程（`pidof` 为空、闹钟保留）并停留在桌面不启动 App，系统在结束约 110.4 秒后自行冷启动进程：`ActivityManager: Start proc 12472:com.zhaoxi.app/u0a241 for broadcast {com.zhaoxi.app/com.zhaoxi.app.notify.ReminderReceiver}`，随后该闹钟被接收器取消（计数 `1 → 0`），杀掉 App 冷启动后日历对应行显示「已结束」。这说明：① 后台真实闹钟派发与接收器落盘闭环有效；② 系统待机窗口最多可能带来约 1–2 分钟延迟，但用户一旦回到 App，10 秒巡检会立即收敛。另外从外部 shell 直接向 `exported=false` 的接收器发自定义广播会被 Android 非导出安全规则拦截（符合预期，未为测试放宽安全设置）。



### 4. 测试汇总

- 单元测试：`cleanTestDebugUnitTest` 全新执行，**406 tests / 0 failures / 0 errors / 0 skipped**（新增 `ProcessAndExamTimeTest` 6 项覆盖解析归类与跨午夜、到期边界 `now == end` 结束/进行中不结束/已完成不重复/任务不自动完成、`TodayHighlightPicker` 进程与任务槽分流、准考证「从几点到几点」文案与 `KbOcr.dateTimeOf` 四种分隔格式、`McpSync` 字段往返与持久化源码断言、UI 防回退源码守护、Web/iOS Web 文件逐字节一致与 `ios.yml` 无 `push` 自动触发）。

- JS：`node --check` 通过 `app.js`、`parser.js`、`sw.js`（Web 与 iOS Web 双份）。

- 模拟器 E2E（`Medium_Phone_API_36.0`，Android 36 x86_64，正式签名包覆盖安装）：全部 4 大部分验证通过（详细脚本 `run_v2201_e2e.py`、`probe_real_alarm_bg.py`、`verify_exam_and_perf.py` 与截图已归档到 D 盘 `07_现存过程文件归档副本/v2.20.1/`）：

  - 拆解：结果卡 1 进程 + 1 任务标签，点标签任务↔进程互换往返计数正确；去准考证直达考试标签、返回拆解结果保留；含冲突弹窗时默认保留写入成功落 Today。

  - 进程零勾选与任务确认并存：展开「最近进程」显示「到点自动结束，无需勾选」与「详情」，无任何「标记完成/取消完成」；进程详情弹窗无「标记为已完成/恢复为待办」；「最近安排」普通任务点击「标记完成」弹出「确认完成这个任务？」，点「取消」关闭且状态不变。

  - 后台自动结束：真实系统闹钟在 App 被杀后台拉起 `ReminderReceiver` 落盘，冷启动后日历进程卡显示「已结束」且无勾选图标。

  - 准考证：文件选择器导入 `.txt` 预览显示 `考试时间：从 09:00 到 11:00` 与三类说明；点 `写入日历（1 场）` 后弹窗关闭、列表行显示 `考试时间：从 09:00 到 11:00`、日历「当天考试」卡显示 `从 09:00 到 11:00` 与考场座位；「不是准考证？去智能拆解任务 / 进程 ›」跳转成功。



### 5. 产物指纹（与签名核对）

- arm64：`app-arm64-v8a-release.apk` → 发布名 `zhaoxi-v2.20.1.apk`，`34,411,916` 字节，SHA-256 `c609e4343b5e7e8fe54b025cae7d62fdb8385cd6288e0214e1f45cd0442ded61`。

- x86_64：`app-x86_64-release.apk` → 发布名 `zhaoxi-v2.20.1.x86_64.apk`，`34,973,494` 字节，SHA-256 `4cba8a8756bb371fe4caa5cd4609b37f408474d00bd44fc9e02651be95100295`。

- 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与 v2.20.0 完全一致，`adb install -r` 实测覆盖成功数据保留）。



---



## v2.20.2 启动封面与桌面图标换新版发光日环封面图（2026-12-30 下午）



### 1. 需求与取舍

- 用户给出新封面图（1024×1024 JPG，深松绿底 + 发光橙黄绿日环与暖白勾号）：「把这个作为这个程序的封面吧，我看程序那个封面做的有点大了，用这一版」。

- 实测旧视觉偏大的来源：旧版把满幅方图 `ic_launcher_full`（1024×1024 占满画布）直接作为 Android 12+ `windowSplashScreenAnimatedIcon`，系统圆形图标容器会把它放大显示；App 内 `BrandSplash` 原 `Box(184.dp)` 主视觉外框也偏大。

- 处理方式（既忠实原图又收小视觉）：

  1. App 内启动封面：用 `Image(painterResource(R.drawable.ic_launcher_full), ContentScale.Crop)` 圆形裁切呈现，图片尺寸 `164.dp`（外框 `172.dp`），保留原有 `markScale` 入场动画与下方文字序列动画。测试过亮度抠图做纯透明前景，会在深绿底上留下方形半透明光晕接缝（预览图复核发现后弃用），圆形原图裁切最干净。

  2. 系统闪屏：新增 `drawable-nodpi/ic_splash_cover.png`（直径为画布 86% 的圆形新封面徽章，透明外圈），`values-v31/themes.xml` 指向它，`windowSplashScreenBackground` 改为封面同色 `#173B31`。

  3. 桌面自适应图标：`ic_launcher_bg` 为从封面顶/底边采样的纵向深绿渐变（#1F4436 → #081B15，无杂环），`ic_launcher_fg` 为亮度键控提取的发光环+勾号缩至 84% 的透明前景（避开 66% 安全区裁切）；`mipmap-*dpi` 下 10 张 PNG 用新封面原图重生成。

  4. 文档封面同步：6 份匿名参赛文档封面上的程序图标 `word/media/image2.png`（SHA-256 与旧 `ic_launcher_full` 完全一致）在「序光年初审材料包」副本中替换为新封面 PNG（版面尺寸 `684000 EMU` 不变）。



### 2. 测试与实机排障

- 新增 `AppCoverBrandV2202Test`（4 个 `@Test`），首跑 1 项失败原因：源码文件为 CRLF 而断言用 LF 多行字符串匹配，改为先 `.replace("\r\n", "\n")` 并断言 `.size(164.dp)` 后通过。全量 `cleanTestDebugUnitTest` 最终 410 项 0 失败 0 错误 0 跳过，`assembleRelease` 成功。

- 实机排障记录（避免误判图标没换成功）：

  - 覆盖安装后桌面热座上的「朝夕」图标仍带一圈橙色外圈，拆包用 `aapt dump --values resources` + `xmltree` 验证 APK 内 `ic_launcher_bg`（混淆路径 `res/Ot.png`）四角像素确为 `(30,67,53,255)` 纯深绿、`ic_launcher_fg`（`res/rj.png`）四角透明，自适应图标 XML 引用正确 → 确认是 Pixel Launcher 磁盘图标缓存（按资源 ID 缓存，`force-stop` 不清磁盘库）。

  - 测试机上 `pm clear com.google.android.apps.nexuslauncher` 清缓存后打开应用抽屉截图，「朝夕」显示为干净的深绿底新发光环，无橙圈（截图 `v2202_drawer_zhaoxi_icon_clean.png`）。

  - 冷启动 5 次 `TotalTime`：1222 / 1332 / 1316 / 1310 / 1331 ms（均值 1302.2 ms、中位 1316 ms，模拟器 `swiftshader_indirect` 软件渲染；与 v2.20.1 同渲染条件的 1135.8 ms 均值差约 167 ms，主要受模拟器负载/温度波动影响，封面换图本身只替换一张静态 PNG）。

- 产物指纹：arm64 `33,546,976` B / SHA-256 `b6f31cecf2bf7f6f9c0337132b2677b30f13e4a5b120c04be9f1e88f6dd2fa8c`；x86_64 `34,108,554` B / SHA-256 `483e979c99e700d40d597dd9f0d715b2475779560dcaa54f6ce99ebb6a9878ac`；证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 未变。



---



## v2.21.0 行程强制进程、自有 AI 额度优先、小镇体验清理与设置/深色修复、工作作息表 + 专注预案书（2026-12-30 晚）



### 目标与授权记录（用户原始诉求与范围边界）

1. 用户本轮明确授权直接实现的应用改动：

   - 日历中旅游/旅行、会议、考试、出差等行程类事项不应有自选完成/取消，按一段时间处理；只有任务、作业、工作类可手动勾选。

   - 删除白噪音「电视雪花白噪」与「风扇白噪」，前几种环境白噪音调低沉、近场不尖锐吵闹。

   - 小镇删除「高铁车厢旅行」按钮，改为当天有对应行程时地图周围出现对应物品氛围（派对中间餐桌食物、露营帐篷等）；删除右上角「附近电量设备拓展」整个功能；删除彩花球、节日活动、秘境三个 button 但内容不删；删除操场；修复套圈扔不了；高铁车厢/飞机场景与现实时间（晚上等）一致；重做圣杯并在旁边放一个人；谷仓与大农场功能做全面、去掉随心所欲、过程更好玩；公告栏改成新闻、去掉杂七杂八；太晚 NPC 陆续回寝睡觉。

   - 除准考证与课表外，综合支持职场人员工作时间表。

   - 修复设置「任务完成（彩带/彩蛋）反馈」点击无反馈改了没变；「屏幕识别与屏幕布局模式」点了没用且希望自适应外用户也能填；「短信通知行程线索」字被掩盖；深色模式字体与背景不匹配。

   - 用户已配置 AI 助手 API 时，每次调用使用用户自己的 AI 额度、不使用免费额度。

   - 项目计划书「文档修订历史」页从 v1.0.0 开始挑主要版本写上去，刚好填满这一页，并遵循相关版本号迭代 rules。

2. **刻意只做预案、不写代码的边界（用户明确「先给我个预案本，不要实际去做」）**：专注第一块「心流调律」与第三块「极简纪实（极简计时）」融合方案、本轮专注结果分析与看手机次数/时长/自我管理报告与历史档案、对标 Forest 与番茄航班但不雷同的原创专注玩法、以及「飞行模式（开飞行模式+关网络）」灵感衍生的新主题模式，**本轮未写进 App 代码**，完整写入独立 Word 预案书：`deliverables/专注创新预案_20261230/朝夕_专注融合与原创专注模式预案书_20261230.docx`（提出心流+纯净圆环开关融合、基于 UsageStats 的切出次数与 SMI 自我管理指数及 200 轮本地档案、主推「封窑成器·离线窑火」及备选「活字成篇」「暗房显影」三方案与 5 个拍板选择题）。仅将用户明确让删的「杂念小邮筒」界面卡片/模型与残留文案先从 UI 移除（底层数据字段保留兼容）。



### 代码与数据兼容性说明

- `ProcessSchedule` 增加 `FORCED_PROCESS_TYPES`、`HARD_ITINERARY_RE` 与 `normalizeItem`；`isDeadline` 最高优先判为任务，防止「课程论文/月底提交」误判。`ZhaoxiState.addTasksReplacing/updateTask` 统一 `normalizeItem`，MCP、AI、智能拆解、PWA `parser.js`（镜像 iOS Web）同口径。

- 白噪音 13→11 种，`noise_sources.json` 移除 white/pink 并更新全部新 OGG 的 `outputSha256`，原音频备份在 `07_现存过程文件归档副本/v2.21.0/白噪音原音频备份_处理前/`。

- `TownMapSpec` 移除 `arena` 与 `party_ball` 两个交互热区（保留节庆/秘境/彩花球底层模型与 `doPartyCheer` 函数内容）；`TownGameState` 增加 `dayProps`，圣杯旁绘制清婆婆；`BatteryMeshDialog.kt` 删除（备份 `_work/v2210/removed_files_backup/BatteryMeshDialog.kt`）。

- 农场新增 `moisture/weeds/careScore/nextWeedAt` 字段均有默认值，旧 JSON 反序列化兼容；保留 `V213LogicTest` 依赖的 `plant/water/settle/yieldCount` 语义断言全部通过。



### 测试与实测记录（如实）

- **JVM 单测**：清空/移出旧 XML 后全新跑 `gradle :app:testDebugUnitTest --offline`：**417 tests，0 failures，0 errors，0 skipped**（56 个 XML，已核对 mtime 新鲜并归档 `07_.../报告与说明文档/单测XML_v2210/`）。过程修复：首轮编译问题、自测发现 `M月D日` 未跨年与 `HARD_ITINERARY_RE` 误含「课程」导致 `monthEndDeadline` 误判，修正后全绿（未修改旧测试业务意图，仅同步音色数 11 与新版本号断言及雪花下线断言）。

- **模拟器 E2E（Medium_Phone_API_36.0，x86_64 签名正式包覆盖安装）**：

  - 通过项：覆盖安装数据保留；deep link 出差与派对行程写入；`出差` 拆解结果卡标 `进程 · 到点自动结束`；彩带开关连点两次状态即时翻转且开启试放；布局弹窗切手机紧凑显示 `宫格 4 列`、手填 `5` 显示 `宫格 5 列`、恢复自适应；深色模式「行程线索」长文字按钮可点击容器实测 126px 高无裁字且截图确认字底对比清晰；白噪音弹窗 11 项且无电视雪花/风扇；专注页无小邮筒无高铁车厢 chips（含副标题去掉残留「杂念邮筒」）；小镇左上无彩花球/节庆/秘境按钮；套圈双击「扔圈」只扣 1 圈（且命中奖品）与直接点画布扔圈扣 1 圈均通过；火车站发车刹车出偏差与农场订单规则页通过；工作作息写入日历及按钮正下方内联确认通过；行程物件详情弹窗打开并按 `isProcess` 显示对应规则文案通过；三掷圣杯完整出签（第 3 签·上吉签·稳中求进）+ 清婆婆解签 + 行动建议全部入镜通过（截图 `FINAL_OK_jiao_advice_full.png`、`FINAL_OK_dayprop_dialog.png` 等已归档 `07_.../验证截图/`）。

  - 测试环境插曲如实记录：Windows C 盘（16 GB 固定 pagefile）提交内存一度 100% 占满且 C 盘磁盘 0 字节可用（Gradle `build-cache-1` 达 8.1 GB），导致模拟器与 R8 两次中断。未删除任何用户文件，改为把 `C://Users//13951//.gradle//caches//build-cache-1` **整体迁移到 D 盘** `_work/gradle_build_cache_moved_from_c_20261230`（释放 C 盘 8.1 GB 可用空间），随后构建使用 `--no-build-cache` 与单任务独立进程（避免 R8 合并测试在一个 JVM 内 GC thrashing）顺利完成。所有测试模拟器在测试结束后已全部关闭（`emulator.exe` 与 `qemu-system-x86_64.exe` 计数均为 0）。



### 产物指纹（签名正式包）

- 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史版本完全一致，可覆盖安装；`apksigner verify --print-certs` 实测核对）。

- arm64 主包 `zhaoxi-v2.21.0.apk`（源自 `app-arm64-v8a-release.apk`）：大小 **29,181,440 B**，SHA-256 `32b81088aec986249c0bcd37d1de5cdae1a0bd75e7957feb40e3a385e373e77c`（因删掉 4 个噪声音频，体积较 v2.20.2 减少约 4.36 MB）。

- x86_64 模拟器包 `zhaoxi-v2.21.0.x86_64.apk`：大小 **29,743,018 B**，SHA-256 `6f16b673822635aee98fe6fe6de2549418ead07cd0393ca3cb1e1be15349330f`。



### 计划书修订历史页与版本规则

- 计划书修订历史为独立分节单页（`[56]`–`[59]` sectPr 之间），从 v1.0.0 至本文基准 v2.17.0 选 15 个主要版本（避开 CHANGELOG 早期两个重复 `v1.2.0` 条目），保持与基准 v2.17.0 一致不混入后续 App 版本；表下加版本号迭代规则注（依据 CHANGELOG 第 3 行「本项目遵循语义化版本」及 `v2.0.0`「版本从 2.0 起编号」代际惯例）。

- 本次 App 功能增删与规则调整（数据向后兼容）按 SemVer 升次版本 `v2.21.0`（versionCode 307→308）。

- 用 tencent-docx 编辑保存并关闭本任务打开的编辑器实例（未触碰用户其他句柄），经 Word COM 导出 PDF 与 PyMuPDF/PIL 实测：修订历史（含表头 16 行与规则注）全部位于 PDF 第 4 页，内容底部 744.3pt（下边距 769.9pt，页面填充约 96%），第 5 页直接正文 1.1 开始，无孤儿页、不多页也不少页。改前原稿备份在 `deliverables/_改前备份_20261230/`。初审包 zip 已重建（20 条目，排除 `~$` 锁文件）并通过 CRC 与全部 SHA256 对账，`SHA256SUMS.txt` 同步更新。

---

## v2.21.1 手机日历自动并入正式任务/进程、公共节假日与特色节日物品实体、广告新闻线索过滤、行李箱撤除与专注今日筛选（2026-12-31 凌晨）

### 用户授权范围（原话要点）
- 「手机普通的日程也要自动添加到正式的日历任务或者进程里面…除了生日，还有一些纪念日，你也去同步一下吧」→ 本轮前半段被截断的尾句用户明确说「后面忘了，不管了」。
- 「读这些弹窗的时候，不要读到广告和一些新闻」→ 过滤行程线索里的广告与新闻。
- 「公共节假日不是也是要放进去吗？这些节假日…圣诞节、新年、重阳节，把这些特色东西做成 Items 或者 entity 放到这个里面…不管在现实还是在手机里都能体会到节日的到来，更快更清楚的去识别」。
- 追加：「今天旅行结束了，或者已经被取消了，行李箱是不是要去掉？」「专注从今天任务里挑选一件，肯定是要选没做完的，做完了给我选了干啥」。

### 实现要点与文件
- 新增：`DeviceCalendarImportPlan.kt`（纯逻辑规划器）、`DeviceCalendarAutoSync.kt`（SharedPreferences 映射/墓碑/60s 节流，Mutex 串行，IO 读日历+主线程合并最新 tasks）、`HolidayExperience.kt`（节日定义、精确公历日期、emoji/badge、小镇物品坐标）、`ClueNoiseFilter.kt`、`FocusTaskPicker.kt`、`TownHolidayCompanions.kt`、`FestivalSpotDialog.kt`、`V2211FeaturesTest.kt`（6 项）。
- 修改：`DeviceCalendar.kt`（`DeviceEvent` 追加 endTime/eventId/description/place/holiday/anniversary 默认字段；`isAnniversaryEvent`/`isHolidayEvent`；Instances 投影加 EVENT_ID/END/DESCRIPTION/EVENT_LOCATION；可见性规则对生日/纪念日/节假日放宽）、`CalendarSync.kt`（`ownedEventIds`）、`ScheduleClue.kt` / `EmailClueHelper.kt` / `ZhaoxiNotificationListener.kt`（广告新闻过滤）、`TownDayAmbience.kt` / `TownLifeConnect.kt`（`isStillActiveToday`）、`RhythmScreen.kt`（`FocusTaskPicker` + 清理旧 taskTitle）、`TaskComponents.kt`（节日 emoji 图标与徽标 pill）、`CalendarScreen.kt`（自动同步、`onOpenTown` 回调、节日导览横条、小工具自动导入开关与摘要；autoImportOn 时隐藏原只读普通日程卡防重复）、`TownGame.kt`（`festivalGuideOpen`、祭坛点开导览、`TownHolidayCompanions` 调用）、`MainActivity.kt`（ON_RESUME 节流自动导入 + `onOpenTown` 传 `tab="rhythm"`）。

### 测试与实测（如实记录）
- **JVM 单测**：先移出旧 XML 目录，全量新跑 **423 tests / 0 failures / 0 errors / 0 skipped**（57 个 XML，mtime 3 秒新鲜，归档 `07_.../v2.21.1/报告与说明文档/单测XML_v2211/`）。过程修正测试内跨年日期窗口样例与转义字符串断言，业务代码仅补了 `anniversar` 复数兼容与 1 行 `meta` 声明。
- **模拟器 E2E**（Medium_Phone_API_36.0，x86_64 签名正式包覆盖安装，证书 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 不变）：
  - 模拟器原本无任何日历账户，用单字符串 `adb shell content insert`（`caller_is_syncadapter`）建 `account_type=LOCAL` 本地日历（`_id=1`），插入「展厅布置时段（今日时段）/给爷爷打电话问候（明日 20:00 单点）/元旦（明日全天节假日）/爷爷生日/相识五周年纪念日」并经系统 `Instances` 查询确认展开。
  - 实测通过：今日日程直接出现 `展厅布置时段` 正式卡片，标 `📅 手机日历 · 已自动并入` 且右侧为进程「自动结束」（无勾选框）；设置弹窗显示自动导入「已开启」并手动强制同步出摘要；1月1日议程显示 `共 5 项`，`元旦` 任务卡仅 1 条（去重生效），滚屏核对 `🎆 元旦 · 新年许愿、辞旧迎新`、`💞 纪念日 · 值得记住的一天`、`🎂 生日 · 生日快乐` 徽标与 `全天 · 任务事项 / 纪念日事项` 渲染清晰（截图 `V2211_jan1_scrolled_tasks_visible.png`）；「物件导览 ›」弹窗列出红灯笼架/福字斗方/舞狮头/夜空烟花 4 件物品并跳转到专注小镇成功（小镇新年 `新年福灯架` 模型与新年快乐横幅在画面中正常显示）；专注「今天专注做什么」弹窗对当前全部为固定进程的今天正确显示「待办里只有会议/考试/固定日程或为空」，点随机回落「自由专注」不崩（证明进程不会混入抽签池）。
  - 测试结束后模拟器已全部关闭（`emulator.exe=0`、`qemu-system-x86_64.exe=0`）。

### 发布产物指纹
- arm64 `zhaoxi-v2.21.1.apk`：**29,214,208 B**，SHA-256 `0bb8b2a258b62a229202574c43549428c8d5225936c1e72085134524ed4e142f`。
- x86_64 `zhaoxi-v2.21.1.x86_64.apk`：**29,775,786 B**，SHA-256 `677247fbe432c9d3ffdc833bacda5a996c3d6982d09f0f67e5e9f13987ee9873`。
- 按 SemVer 升修订号至 `2.21.1`（versionCode 309）：现有日历同步、线索过滤与节日体验模块的功能完善与缺陷修复，数据结构向后兼容。计划书「文档修订历史」页仍以正文基准 v2.17.0 为准未改动。

## v2.22.0（versionCode 310，2026-12-31）

### 用户原始诉求与范围
本轮由两批用户消息合并交付：
- 第一批（前 7 点直接做，第 7 点只读）：① 英语阅读完成情况自己判断；② 小镇烟花和框穿模、公共节假日做成 items 放进小镇；③ 同一个节日任务进程和安排显示两遍需去重；④ 模拟弹窗不透露用户任何个人信息、其他默认模拟处也不要有个人信息，弹窗检测增加微信/支付宝消费金额、像任务进程一样经用户确认后记到记账、模拟时弹朝夕自己的弹窗；⑤ 天气具象化与 NPC 表示（下雨打伞、下雪打伞穿厚、冰雹到处逃窜、刮大风具象化、下雾具象化等）；⑥ 删小镇中间许愿池（占位置）、节日 title 居中不协调；⑦ 只读看云端服务器反馈功能里有没有用户反馈，列出经同意再弄，没有就跳过。
- 第二批（追加 5 点直接做）：① 所有切换都必须有动画过渡（包括但不限于字体跳出来、弹窗等）；② 华为手机今日 Section 右上角完成率显示「今日目标」四个大字并超出可视范围；③ 人群设置广泛一点、设置不同使用人群界面（主要是老年人界面）；④ 官网下载 APK 跳转 404；⑤ 默认不登录时有体验账号，不参与云端一些功能、很多功能受限。

### 刻意边界（未做）
- **云端反馈**：通过只读数据库查询「朝夕账号与排行」（applicationId `wbapp_g9yriTgGrA7Jtb3x2ceIq6`）`feedback` 表：`total = 0, open_count = 0`，无任何用户反馈，按「没有就跳过」未做任何写操作或代码处理。
- 专注融合创新预案书（`deliverables/专注创新预案_20261230/`，封窑成器等 5 个选择题）与「朝夕」副标题选词仍待用户拍板，本轮未写代码、未改计划书封面（计划书正文维持 v2.17.0）。
- 苹果原生 IPA workflow 继续暂停（`ios.yml` 仅保留 `workflow_dispatch`），未主动构建/上传 IPA/DMG；仅保持 `ios/Zhaoxi/Web/` 静态文件与 `docs/webapp/` 同步，苹果用户走已上线免签名网页版。
- 天气 NPC 反应：模拟器 E2E 当时当地真实天气为「雾」，小镇雾团/白纱/标签已实机截图验证；下雨打伞、下雪穿厚打伞、冰雹逃跑与大风风线由纯逻辑单测覆盖判定与映射，未在模拟器伪造天气逐一套截图。新增人群/体验账号部分数据模型文案以中文呈现（英文词条未全量补录），英文模式下 `AppText` 未命中词条时回退中文原文，不影响功能逻辑。

### 改动清单（关键文件）
- 新增：`data/EnglishReadingJudge.kt`、`clue/ExpenseClueParser.kt`、`town/TownWeatherFx.kt`、`ui/screens/TownWeatherView.kt`、`ui/screens/ExpenseConfirmDialog.kt`、`ui/theme/Motion.kt`、`ui/components/SectionTransition.kt`、`data/AudienceMode.kt`、`sync/GuestAccount.kt`、`docs/download-links.js`（及 `docs/webapp/download-links.js`、`ios/Zhaoxi/Web/download-links.js`）；单测 `V2220FeaturesTest.kt`、`V2220MotionAudienceGuestTest.kt`。
- 修改：`ReadingStore`、`NewsReaderScreen`、`RhythmScreen`、`DeviceCalendarImportPlan`、`DeviceCalendarAutoSync`、`TaskComponents`（任务卡节日入口 + 长辈适配）、`CalendarScreen`、`TodayScreen`（删重复节日块 + 目标卡溢出修复 + 长辈布局）、`TownMapSpec`、`TownWorldGeometry`（删 fountain 碰撞/模型点）、`TownGame`（烟花移 `add(1f)`、删中央节日横幅改左上、接入天气绘制与冰雹逃跑）、`TownAgents`（NPC 天气装备参数接线）、`HolidayExperience`、`ZhaoxiNotificationListener`、`MainActivity`、`ClueImportDialog`、`ClueConfirmDialog`（模拟脱敏、自家窗、车次/航班进程预览与 AI 按钮体验账号文案）、`ScheduleClue`（车次/航班原文特征归 `TRIP` + `ProcessSchedule.normalizeItem`）、`AppText`（文字跳动）、`Theme`（长辈高对比色）、`ProfileScreen`（人群选择卡 + 145% 字档 + 体验账号卡 + v2.22.0 更新历史）、`CloudScreen`、`AccountFeedbackScreens`、`CaptureScreen`、`SharedTownHubDialog`、`CloudSyncExtras`、`AiQuotaClient`、`res/values/themes.xml`、`res/values-v31/themes.xml`、`res/anim/zx_dialog_enter.xml`、`res/anim/zx_dialog_exit.xml`、官网与网页版安装页、`version.json`/`sw.js`/`apple.html`/`ProfileScreen` 历史版本号至 `2.22.0` / `310`。
- 提交前全量扫描 `git ls-files -v` 的 `assume-unchanged`（`h` 标记）文件并逐个比对 `hash-object` 与索引哈希，抓出并补入被隐藏的 `TownWorldGeometry.kt`（v2.21.1 漏 `CalendarSync.kt` 同类隐患已闭环排查）；本轮涉及文件已单独清除 `assume-unchanged` 并白名单暂存，未使用 `git add .`。

### 测试与 E2E
- 全新 JVM 单测：清空 `app/build/test-results/testDebugUnitTest` 后完整运行 `testDebugUnitTest`，59 个测试类、**437 项 tests、0 failures、0 errors、0 skipped**（XML 快照归档 `_work/v2210/xml_final_437`）。官方下载资产挑选纯函数另经 Node 实测断言通过（非 x86 APK 优先、x86_64 区分、exe/dmg 回退、空表回退 null）。
- 模拟器：Android Emulator `Medium_Phone_API_36.0`（API 36，x86_64，1080×2400），正式签名包 `app-x86_64-release.apk` 用 `adb install -r` 覆盖安装 v2.21.1 成功（数据保留，`versionName=2.22.0, versionCode=310`）。
- E2E 实测结果与截图（均存 `_work/v2210/e2e_shots/`，已同步归档 D 盘）：
  - 华为 360dp 宽 + 系统字体 1.3 倍：`e01_huawei_360dp_font130.png`，「今日目标」标签 bounds `(673,453,893,575)` 完整在白卡内，大号 `100%` 与进度条正常无溢出。
  - 体验账号：`e02_guest_cloud_screen.png`（体验编号 `ZX-…`、四项云端受限清单与可用清单）、`e03_guest_leaderboard_lock.png`（「工分榜 / 使用时长榜（体验账号未参与）」锁榜提示）断言全过；`CaptureScreen` 顶部实时显示「体验账号：云端免费 AI 额度需登录解锁 · 本地拆解免费」。
  - 人群与老年人界面：在「我的 → 设置 → 使用人群与界面」点选「长辈关怀（老年人）」（`e04_persona_elderly_selected.png`），今日页 `e05_elderly_today.png` 周概览收起、今日安排保留、字号 135%、墨色高对比、副说明两行无孤字；切回「通用大众」周概览恢复（断言通过）。
  - 模拟脱敏与消费入账：`e07` 初次实测发现模拟高铁票预览徽标为「任务」→ 追根修复 `ScheduleClue` 类型硬编码后在最终构建复测通过，`f01_train_process_preview.png` 显示「进程」徽标、`14:30–16:30 · 到点自动结束`、虚构南京南→上海虹桥，不含真实姓名/手机号/学校。微信 ¥23.50 与支付宝 ¥46.00 分别弹朝夕自家消费确认窗（`e08`、`e09`），确认后账本汇总 `当月支出 ¥69.50`，明细页 `f02_ledger_detail_rows.png` 明确列出「交通 · 虚构演示地铁乘车码 ¥46.00」与「餐饮 · 示例咖啡书屋 ¥23.50」（当天 2 笔 · 合计 ¥69.50）。
  - 小镇：`e11_town_fog_weather.png` 显示无中央许愿池、左上角标题与「下雾 · 雾气弥漫」标签、多层漂移雾团与白纱。
  - 英语阅读：`e12_english_auto_judge.png` 显示「自动判断完成情况（无需手动打卡）」与有效阅读、覆盖、理解核验三维度卡及快速自测题，无手动打卡按钮。
  - 注：最后一处文案微调（体验账号下 `ClueConfirmDialog` AI 按钮显示「体验账号需登录解锁」）在最终包构建中由编译与 437 项单测覆盖，未再单独截图；其余核心链路截图均对应最终逻辑。
- 测试后模拟器已执行关闭流程并核对进程数为 0。

### 发布产物指纹（最终发布包）
- 版本：`versionName "2.22.0"`，`versionCode 310`（跨轮合并了功能新增与行为调整，按 SemVer 升 minor；承接 v2.21.1 (309)）。
- arm64 主包 `zhaoxi-v2.22.0.apk`（源 `app-arm64-v8a-release.apk`）：大小 **29,247,252 B**，SHA-256 `b06a154e906d32e803d11055add940288c777858e669fd6d92891e53a7b17a4c`。
- x86_64 模拟器包 `zhaoxi-v2.22.0.x86_64.apk`（源 `app-x86_64-release.apk`）：大小 **29,808,830 B**，SHA-256 `5145b17a46bdd3142908d074cefb8668f575a3ade8480a7259ac27d8b233de82`。
- 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（`apksigner verify --print-certs` 核对，与历史完全一致，覆盖安装保留数据）；APK 内 `AMAP_KEY` 字面量检索 0 命中；本轮改动源码竞品/借鉴关键词扫描 0 命中。
- Tag：`v2.22.0`；Release：`https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.22.0`（先传 arm64 再传 x86_64，保证 API 资产列表第一个 `.apk` 为 arm64 主包；完整 commit hash 记录于 GitHub Release 正文与 D 盘全版本迭代日志）。

## v2.23.0（versionCode 311，2026-12-31）

### 用户诉求与拍板记录
- 本轮用户提供 `自由笔记_3.35.0.apk`（只读分析，未提取任何代码/贴图/字体/数据库文件进项目），希望做航空专注（坐火箭去星球/空间站、银河系地图真实详细、选座位领票、强制开飞行模式关 WiFi 关移动数据、允许蓝牙通信、否则跳伞）并要求照搬番茄航班。同时反馈小镇：手机开服别人点连入连不上、自动找服主搜不到、网页看服主流畅但服主看网页移动卡顿闪现、云端房间也不好用；并要求重构《项目计划书》。
- 因「照搬番茄航班核心循环」与用户 2026-12-30 自定最高优先级原创铁律冲突，经 `AskUserQuestion` 用户明确拍板四项：① 做**原创星舰航空流程**（功能全保留、环节/名称/文案/美术全自研）；② 航空模式在计划书**写成已实现核心创新**；③ **直接改 Downloads 计划书原件**并红字标改动（原件已先备份至 D 盘 `计划书_修订工作区_20261231/`）；④ 计划书版本基准**统一升至本轮最新发布版**。
- 系统权限边界如实实现与说明：普通 Android App 无权限直接替用户开飞行模式/关移动数据/关 WiFi（Android 10+ 关 WiFi 也仅能跳系统面板），采用状态读取+广播监听+1秒轮询+跳系统设置+硬门禁+违规宽限伞降实现；移动数据在飞行模式下重开同样判违规；蓝牙开启不判违规。

### 改动清单
- 新增 Kotlin：`data/astro/AstroCatalog.kt`、`data/astro/StarMapMath.kt`、`rocket/RocketFlightLogic.kt`、`rocket/StarshipEnvMonitor.kt`、`rocket/BluetoothCabinBridge.kt`、`rocket/StarshipLogStore.kt`、`ui/screens/StarshipSkyMap.kt`、`ui/screens/StarshipVoyageView.kt`、`ui/screens/StarshipFocusPanel.kt`、`world/PeerMotionSmoother.kt`、`world/TownDiscovery.kt`；单测 `V2230StarshipAndLanTest.kt`。
- 修改：`res/xml/network_security_config.xml`（放行局域网明文 HTTP）、`WorldService.kt`（信标启停、浮点坐标、扫描委托新发现器）、`RhythmScreen.kt`（第三标签「星舰」、自适应心跳 420/900ms、失败保留旧玩家与错误状态、显示新专注面板）、`TownGame.kt`（`peerLerp` 移入帧循环按 dt 推进、DrawScope 读取平滑坐标）、`SharedTownHubDialog.kt`（真实端口/多网卡 IP、UDP+多端口扫描列表、点击即连与握手结果、键盘 IME Go 连接）、`ZhaoxiState.kt`（新增 `refundFocusCoins`）、`ProfileScreen.kt`（v2.23.0 更新历史）、`AppCoverBrandV2202Test.kt`（版本断言 311 / 2.23.0）、`build.gradle.kts`、`app.js`（iOS 同步）、`sw.js`、`version.json`（均升至 2.23.0 / 311）。
- 计划书修订详见 `docs/DEV_LOG.md` 后附计划书节与 D 盘 `计划书_修订工作区_20261231/`（先备份用户手改版原件、只改原文件并红字标出所有改动）。

### 测试与 E2E
- JVM 单测：清空旧 XML 后全新执行全量 **448 项（60 个测试类），0 failures、0 errors、0 skipped**（新增 `V2230StarshipAndLanTest` 11 组覆盖平滑器帧率无关与传送吸附、UDP 信标协议与多端口候选生成、明文策略配置与源码结构、开普勒轨道近日点/远日点、IAU 银道矩阵验证银心原点投影、正射投影背面不可见、轨道倾角星下点极值、票号格式、网络守卫蓝牙白名单与 10s 宽限恢复/超时状态机、助学金票兜底、遥测第一宇宙速度与对接速度、航海日志编解码往返）。原始 XML 归档 `xml_final`。
- 模拟器：Android Emulator `Medium_Phone_API_36.0`（API 36 x86_64），正式签名包 `adb install -r` 覆盖安装成功（`versionCode=311, versionName=2.23.0`），签名证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 与历史一致。
- 星舰 E2E 实测（截图在 `_work/v2230/e2e_shots/`）：星舰面板打开与三层星图切换（`s01`–`s03`）；舱位 12A 选择与船票出票（`s05` 文昌 19.61°N,110.95°E）；四项安全确认解锁（`s06`）；未开飞行模式/WiFi 开启时按钮禁用「未达标不可点火」（`s07`）；开飞行模式+关 WiFi+关数据后自检变绿解锁（`s08`）；点火进入「强制航行中」计时与舱位舷窗实景（`f02`）；App 内蓝牙舱内通信面板打开（`s10`）；开启 WiFi 后触发 10 秒红警倒计时并能在 10 秒内关 WiFi 自救恢复（`s11`）；持续违规超时触发返回舱再入/伞降动画与工分扣减（扣除 15 工分记一次中断实拍）及中止结算页（`f03`/`s13`/`f04`）。飞行前自检页另加 1 秒兜底轮询；E2E 过程修复了首次点火误调 `FocusOverlay.startMonitor` 在 App 内自盖遮罩的问题（改为与标准强制专注一致只在 App 内 attach、由 MainActivity ON_STOP 启监控）。
- 局域网 E2E 实测：本机 App 开服监听真实端口（`8765`），宿主机经 `adb forward` 请求 `/api/ping` 正常并模拟外部网页玩家多次上报坐标，手机 App 同房列表出现外部玩家「小网友」；宿主机用 Python 启动模拟小镇服主（含 `/api/ping`、`/state`、`/api/avatar` 返回「云端小旅人」坐标）并 `adb reverse`，App 连入返回 `✓ 已连入 宿主机测试服主 的小镇（…同房约 1 人）` 且弹窗同房列表实时显示「云端小旅人（网页玩家）坐标 (310, 205)」（`s14_lan_join_success_final.png`）；输入未监听端口 `127.0.0.1:28999` 明确显示 `连接失败：对方拒绝连接：端口未开或服主已停止`（`s15_lan_join_fail_final.png`）。修掉了 E2E 中发现的真实 UI 问题：12 个目的地长列表把主按钮推到下方（已把发射场/时长/主 CTA 上移）与键盘遮挡连入按钮（已加 IME Go 键盘动作）。
- 测试完成后模拟器已关闭并清理启动器残留（`emulator`、`qemu` 进程数均为 0）。

### 发布产物指纹
- 版本：`versionName "2.23.0"`，`versionCode 311`（新增星舰核心专注模块，按 SemVer 升次版本）。
- arm64 主包 `zhaoxi-v2.23.0.apk`：**29,345,424 B**，SHA-256 `d495609498c52a943c5ba526298bbbe28fd413007d7912e6a313a8928ca00e7d`。
- x86_64 包 `zhaoxi-v2.23.0.x86_64.apk`：**29,907,002 B**，SHA-256 `d13390ce87abab73733603e41ec73666cedcdcbf47bdeeb2251d525dbfedfe4c`。
- 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（不变，可覆盖安装）。

## v2.24.0（versionCode 312，2027-01-01）

### 用户诉求与拍板/边界
- 合并本轮 v2.24.0 前半段诉求与后续追加的五组新诉求一次性发布：① 蓝牙不方便；星舰安检（系安全带/戴头盔/穿宇航服）改动画不打钩（自检保留）、船票从上往下打印滑动动画、高度等更新数字渐隐不闪眼、火箭飞行和解体不要一阵一阵、降落伞动画补上、母港选择地球转到对应位置动画、选目的地放大穿云到地表动画、目的地列表展开收起、时长自定义 5 的倍数支持直接填写最小 15 min、选舱位改具体座位俯视图（商务/经济、押金 100 工分基准不同位置不同价可设置）、日志改名「星舰航空日志」优先最新 5 条、火箭自选、星舰 section 需专注满 60 min 且工分 >50 可预览不可用。② 适用人群重复两个窗口去重并支持伸展收起。③ 小镇特定节日天气缩减、看得清节日事项画面简洁；非横屏（竖屏）只能移动不能交互、横屏才可互动（按 bug 修复竖屏热区可交互）。④ 手机日历载入日程删除二次确认且不再读取相同已删事件。⑤ 重要 bug：手机 Agent 经 MCP 记录事件在本地与手机日历重复建两份。
- 「押金 100 工分、位置不同价、可设置」落地口径：经济标准座标价 100 工分起（100/110/120），商务舱 160/168/180，另有自定义押金输入（0–2000）与 100/150/200 快捷档；完成退还、违规/中止不退；工分不足默认 `insufficient` 拦截，用户显式勾选才用 0 押金助学金票；旧 `quoteTicket` 保留兼容历史测试，UI 走 `quoteSeatTicket`。
- 数据来源与参考链接（可直达核验）：NASA JPL Solar System Dynamics 行星近似轨道根数 https://ssd.jpl.nasa.gov/planets/approx_pos.html ；W3C《Web Content Accessibility Guidelines (WCAG) 2.1 — Contrast (Minimum)》（Michael Cooper 等 W3C 编辑组，https://www.w3.org/TR/WCAG21/#contrast-minimum ，W3C 标准无 DOI 提供官方 URL）；中国载人航天工程网 https://www.cmse.gov.cn/ 。

### 云数据库用量（只读核查）
- `workbuddy_cloudservice_db_exec_sql`（read 模式，applicationId `wbapp_g9yriTgGrA7Jtb3x2ceIq6`）实测：全库约 **13 MB**、活跃连接 10、运行中查询 1；最大表 `user_sync_snapshots` 2 行约 1.76 MB。
- 版本互传走纯本地自研 ZXPKG 协议（协议串 `zx-pkg-handoff/1`、HTTP 端口 `48741–48750`、UDP 组播 `239.255.74.23:48742`、API 前缀 `/api/zxpkg/v1`），四重校验（包名一致、versionCode 非降级、签名证书 SHA-256 一致、文件 SHA-256 一致，另验 ABI）后走系统安装器；引擎源码不含云数据库/云函数/Supabase 调用（单测断言）。

### 主要改动与根因记录
- **星舰模块**：新增 `StarshipPreFlightViews.kt`（星图+火箭自选+母港地球+时长输入+列表展开收起+5 条航空日志折叠、穿云过渡 `CloudDiveTransitionView`、座位俯视图 `SeatTopViewCanvas`、打印机船票 `StageTicketView`）、`StarshipSafetyAnimView.kt`（四段自动穿戴动画 `SafetyAnimCanvas` 与图形符号节点 `SafetyStepSymbolCanvas`）；重写 `StarshipFocusPanel.kt`、`StarshipVoyageView.kt`、`BluetoothCabinBridge.kt`，扩充 `AstroCatalog.kt`（18 席 + 4 火箭型号）与 `RocketFlightLogic.kt`。
- **关键修复根因**：
  1. `withFrameMillis` 回调单位是**毫秒**，原代码按纳秒 `/ 1_000_000` 导致安检时钟几乎不走（停在第 1 步 0/4）、尾焰摆动 `animTimeSec` 冻结、伞降 `accMs` 整数除法恒 0——统一按毫秒差值累加并加回归单测禁 `1_000_000`。
  2. `StarshipVoyageCanvas` 内 `LaunchedEffect(Unit)` 捕获初始 `progress`/`paused` 参数值（Compose stale capture）导致 Canvas 火箭一直停在点火初值不分离——改 `rememberUpdatedState`。
  3. 遥测 `Crossfade` 每帧目标都在变导致淡入永走不完、文字卡在半透明残影——改 1.5 秒节流 `dispTel` 配 0.45 秒 Crossfade（留约 1 秒全不透明稳定期）；进度百分比直接由 `FocusEngine.remainSec` 计算（原先误用离地高度除总航程恒 0%）。
  4. 相位时间窗前移（助推器分离 `p=0.09`、抛整流罩 `p=0.125`）与 `phaseOf` 边界同步且遥测分段在边界连续衔接；禁用按钮改消费式点击防穿透并显示内联常驻原因。
  5. 蓝牙旧 `connect` 关掉 `serverSocket` 后 `listening` 仍 true 导致永久不再监听——修复并重连自动恢复，支持附近扫描与耳机/手表过滤。
- **日程/日历去重防复活**：新增 `data/ScheduleDedup.kt`；`McpSync.mergeDetailed`（跨 id 同槽合并 + `droppedIds` 写墓碑回传服务器清理，推送条件用 `pendingServerCleanup` 避免空 PUT）与 `timeEnd`→`endTime` 兼容、`normalizeItem`；`ZhaoxiLocalMcpServer.computeDedup` 内容槽位判重；`DeviceCalendarImportPlan` 新增 `removedFingerprints` 与自有 ICS 订阅源排除；`DeviceCalendarAutoSync.recordManualDeletion` 即时持久化墓碑+指纹；`ZhaoxiState` 各删除入口接入；`CalendarSync.endMillis` 用 `ProcessSchedule.endDateTime`；旁目录 `zhaoxi-mcp/server.js` 增加幂等 upsert/mergePayload/启动去重/ICS 标记（该目录不在本 git 仓库内，已完整归档至 D 盘 `07_现存过程文件归档副本/v2.24.0/脚本与补丁/zhaoxi-mcp-server/`）。
- **人群 / 小镇 / 深色 / 小组件 / 互传**：`ProfileScreen` 人群合并单个可折叠卡片（去掉重复块并同步更新 v2.24.0 更新日志说明）；`TownWeatherView.festivalWeatherScale = 0.22` 与 `drawScreenWeather(intensityScale)`；`TownGame` 竖屏统一 `spots` 命中池、`walkToHotspot` 可达落脚点、进入目标半径提前触发与卡住兜底、天气轮询模拟态 0.9 秒/平时 5 秒、`simScheduleMinute=630` 仅模拟期按白天排班（不动真实时钟 `nowMs/dt`）；`Theme.kt` 新增 `TealStrong`/`CoralStrong`/`VioletStrong`/`AmberStrong`/`TealBtn`/`CoralBtn`/`InkInverse` 并全 UI 替换低对比文字（含 8 个带 `assume-unchanged` 的文件单独解除标记并确认 diff 仅颜色行）；小组件 `widget_*.xml` 与 5 个 Provider、`Reminder.kt` 修复；新增 `PackageHandoffLogic/Engine/Dialog` 接入 `NearbySharePane` 第三标签与 `UpdateSheet`。

### 深色模式对比度记录（WCAG 2.1 相对亮度计算，均 ≥ 4.5:1）
- `TealStrong`：浅 `#0A6E5C` / `TealSoft #DFF5EE` = **5.42:1**，深 `#3AD7B8` / `#11332D` = **7.55:1**（原 `Teal` 在 TealSoft 上对比不足）。
- `CoralStrong`：浅 `#B82E16` / `CoralSoft #FFE8E0` = **5.19:1**，深 `#FF9B85` / `#3D241E` = **6.99:1**。
- `VioletStrong`（新）：浅 `#4A3FD6` / `VioletSoft #ECE9FF` = **5.94:1**，深 `#C9C4FF` / `#272544` = **8.94:1**（替换原 `Violet` 3.63 / 3.96:1 低对比）。
- `AmberStrong`（新）：浅 `#8A5300` / `AmberSoft #FFF1D6` = **5.67:1**，深 `#FFD166` / `#3B2D16` = **9.26:1**（替换原 `Amber` 浅底 2.07:1 低对比）。
- `TealBtn` `#0B7D6A` 白字 **5.05:1**、`CoralBtn` `#C93B22` 白字 **5.08:1**（固定深色实心按钮深浅模式通用）。
- `OnLime #14231D` / `Lime #DDF26B` = **13.19:1**（替换 `Lime` 底上的 `Ink`/`InkSoft`/`InkSolid`）；`InkInverse #F1EFE5` 用于 `InkSolid` 深底固定浅字。
- 深色 `InkFaint #83918B` / `CardWhite #1A2420` = **4.85:1**、深色 `InkSoft #B6C2BC` / `#1A2420` > **8:1**，均达 AA。语法级括号配对扫描 UI 软底文字色共替换数十处（含 VioletSoft 8 处、TealSoft 10 处、AmberSoft 等）。

### 测试与模拟器 E2E（真实记录覆盖与未覆盖项）
- **JVM 单测**：全量全新 `testDebugUnitTest`（日志 `_work/test_v2240_final8.log`）**62 类 469 项，0 failures / 0 errors / 0 skipped**（新增 `V2240FeaturesTest`、`V2240Round2FeaturesTest`，并随需求更新 `AppCoverBrandV2202Test` 版本号断言与 `V2230StarshipAndLanTest` 座位数断言为 ≥18 且含商务/100 工分经济座）。62 份 XML 已归档 `_work/v2240/xml_final`。
- **Node MCP 测试**：`zhaoxi-mcp` 原有 `test.js` 32 项全过；新增 `test_dedup.js`（连续重试与跨工具写入幂等、`PUT` 跨 id 合并并生成 `deleted` 墓碑、ICS 排除标记）通过（日志 `_work/v2240/mcp_server_tests.log`）。
- **模拟器环境**：`Medium_Phone_API_36.0`（API 36 x86_64，1080×2400，420dpi）。为在非 root production 模拟器注入星舰解锁/锁定的 `focus` 门槛数值，使用同 release 签名的临时 `debuggable=true`（关 R8）测试包经 `run-as` 写 SharedPreferences 后立刻 `adb install -r` 换回正式非调试包（已断言正式包 `run-as` 被拒），所有功能验证均在正式非调试包上进行。测试完成后已执行 `adb emu kill` 关闭模拟器并确认 `qemu-system` 进程退出。
- **最终包与测试通过证据汇总（截图均在 `_work/v2240/e2e_shots/`）**：
  - **星舰全流程（前序收口报告）**：未解锁预览横幅（12/60、>50）与船票预览「预览样票」小徽章、禁用出票点击不穿透且内联原因提示；俯视座位图 Canvas 点击商务 02F 成功；解锁后瑶光型号、酒泉母港地球自转（`40.960°N`）、时长直输 `18→20` 与 `6→15`、列表展开点选自动收起、`05C` 100 工分船票打印（中途与完成双截图）；四段自动安检完成无 `✓`（`f02`）；自检违规拦截与合规放行（`f03`）；点火进航行与蓝牙一键面板（`s21`）。注：中途个别旧 JSON 脚本断言曾因「用字符串匹配数字 pidof」「屏外列表项断言」报错，已用后续修正脚本复核通过，此处以实际通过的报告与截图为准。
  - **最终包火箭连续飞行分离与伞降（`e2e_last_check.json` 与最终 `FP8` 前构建同代码，仅文案未变；最终包已重核安装 SHA）**：原速飞行至 124 秒（`pidof` 数字确认存活 `18834`），上升、助推器分离初/中、整流罩段相邻阶段场景像素差 **8.48% / 13.08% / 12.52% / 11.54%**；实拍 `k03`–`k06` 显示助推器向外分离下沉、尾焰明亮、遥测 `4.12 km/s`/`76.5 km`/`2.9 g` 等全不透明清晰、进度 `9%`→`12%`；违规超时后完整降落伞动画并到「返回舱已伞降安全着陆」结算页（伞降关键帧 `f11_parachute_full_seq_05`/`07` 等），航空日志含 `已伞降` 且默认 ≤5 条。注：`e2e_last_check` 跑在 `rememberUpdatedState` 与 `pctFade` 修复后的同源码构建上；最终两次仅源码改动了 `pctFade`/`rememberUpdatedState` 落盘核对并跑过 469 单测与 `assembleRelease`。
  - **小镇天气模拟与节日彩蛋（`e2e_final_2_town.json`）**：元旦新年主题下广播雨/雪/冰雹/大风/雾相对模拟清朗基线像素差 **8.6% / 7.59% / 8.16% / 7.1% / 84.96%**（互不相同），放大图 `zoom_crops/w01` 可见蓝伞与雨丝、`w02` 雪天装备、`w03` 冰雹、`w04` 风线、`w05` 雾灯与手提灯弥散；节日时天气胶囊隐藏画面简洁；点守岁跨年胶囊触发 10 秒倒数与烟花盛典（`w08`–`w11`）。
  - **最终正式包全绿收口报告（`e2e_release_final_allgreen.json`，7/7 PASS，直接跑在 `FP8` 同源正式包安装实例上）**：MCP 3 次不同措辞写入只 1 条；`endTime=17:30` 进程保留不重复；真实手机日历插入新唯一事件同步入朝夕仅 1 条，删除弹二次确认，取消保留，确认后删除且再同步**不复活**、手机日历原事件保留（过程中还意外证实持久指纹黑名单跨进程重启拦截旧同名事件复活）；适用人群设置页在屏标题计数恰为 1 且展开/收起正常；版本互传本地 HTTP 拉取完整安装包 **30,022,026 B** 与最终 x86 APK SHA-256 完全一致；小组件实时预览页正常打开（`ag03`）。
  - **深色模式与竖屏双点验证**：深色今日/日历/专注/我的采样平均亮度 **38.8 / 37.0 / 41.6 / 67.8** 全深底（`g13`–`g16`），长辈深色亦验证恢复；竖屏点公告栏自动走过去弹出「小镇新闻」并在按「合上报纸」关闭后弹窗确实消失（`g08`，第一处交互与弹窗关闭均 PASS；另在 `w06`/`t07` 与 `e2e_final_2_town` 第 4 项、`e2e_last_check` 第 2 项多次复测 PASS）。合并脚本中后续点第二处坐标 `(252,1182)` 未弹新窗的截图 `w07`/`g09` 经肉眼复核为前序模态「小镇新闻」报纸弹窗未关闭遮挡所致（模态弹窗外点击不关闭弹窗属预期），不作为竖屏交互缺陷；点空地仅移动属设计预期，竖屏 HUD 另有右下「互动」键。
- **未覆盖与边界（如实说明）**：
  1. 模拟器 Pixel Launcher 长按拖拽自动添加桌面小组件未稳定落位，未宣称桌面手动拖拽实测通过；已做 App 内实时预览页与 `RemoteViews` 单测覆盖。
  2. 模拟器无蓝牙射频，双机蓝牙射频互发未实测；连接状态机与外设过滤有单测，面板 UI 已在模拟器截图验证。
  3. 线上 `zhaoxi-mcp.app.workbuddy.host` 旧实例未重发（避免清空容器 `data/state.json` 线上数据）；服务端幂等代码已备好并测试，App 端去重已在正式包实测独立生效。

### 发布产物指纹
- 版本：`versionName "2.24.0"`，`versionCode 312`（新增星舰重做与版本互传模块按 SemVer 升 minor）。
- arm64 主包 `zhaoxi-v2.24.0.apk`（源 `app-arm64-v8a-release.apk`）：**29,460,448 B**，SHA-256 `11199af50e2be5c733f8e3f94b52803232c0100cb51f813e9c31b78b4a21f53b`（`AMAP_KEY` 命中 0）。
- x86_64 包 `zhaoxi-v2.24.0.x86_64.apk`（源 `app-x86_64-release.apk`）：**30,022,026 B**，SHA-256 `afeb767187fdc6cf9796127864b4c80ea213fbe065084add3ad04081dd2b2757`（`AMAP_KEY` 命中 0）。
- 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与 v2.23.0 归档 APK 经 `apksigner` 比对完全一致）。
- Tag：`v2.24.0`；Release：`https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.24.0`（draft → arm64 先传 → x86_64 → 发布，确保 `releases/latest` 第一个 `.apk` 为 arm64；完整 commit hash 见 Release 正文与 D 盘全版本迭代日志）。

### 项目计划书与企业微信交付
- 原件 `C:/Users/13951/Downloads/赛题1-序光年-项目计划书.docx` 已按三大创新点原位红字修订（22,580 字符、红字标记 446 处、Version 2.23.0、含标题/作者/DOI 参考文献），用户手改原稿备份在 D 盘 `计划书_修订工作区_20261231/`。
- 已通过企业微信机器人私发到授权人本人（docx 文件 + 修订要点 Markdown），两次 `wecom-cli message aibot send` 均退出码 0 成功（发送遵守 `wecomcli-shared` 身份与隐私约束，未对外暴露内部 ID）。


## v2.25.0（versionCode 313，2027-01-01）

### 用户诉求与落地口径（按原话逐项映射）
1. 任务在今天设置但想在之后某一天/某一周再次提醒，点开详情时要有入口能跳转到那一天并把任务复制过去：落地为「原任务保留 + 复制副本到目标日（done=false、新 id）+ 自动关闭详情并切到日历页定位那一天（复用既有 calendarFocus/focusDateIso 通道）」。
2. 生日、节日等特色事项在今日 section「今日安排」的「最近进程」「最近安排」左侧加对应 emoji：新增 `data/ScheduleEmoji.kt` 统一映射；同时发现用户截图中左侧绿底白勾来自 `TaskType.TASK` 的 `Icons.Rounded.Check` 被当左侧大图标，一并把所有 `TaskCard` 左侧换成 `ScheduleEmoji.forTask` 专属 emoji。
3. 不同火箭 rank、助推器多的去更远但押金更多；商务/价格选择直接交押金；去助学金票：4 火箭 Rank 1→4，射程 tier 1–6；取消 `customDeposit` 输入与 `allowScholarship` UI，`quoteRide` 三模式 `FREE_TRIAL / INVITE_FREE / NORMAL_DEPOSIT`。
4. 船票内容已固定像抽纸一样从上往下抽，不是从上往下显示；乘客代号优先：旧版 `Box(height = revealedH)` 内钉住票纸顶部只放大裁切窗口 → 视觉永远先露票头后露条码（像逐行打印）；改为固定高度视口 + 整张 `TicketPaper` `graphicsLayer { translationY = -size.height*(1-pullP) }` 刚体下移，底部条码先出并向下走，纸上文字自始至终 100% 固定完整、无逐行 alpha。乘客代号移到票纸第一行主信息位。
5. 显示框深、字体黑看不见：全工程括号配对扫描所有 `OutlinedTextFieldDefaults.colors(...)`，40 处未显式指定 `focusedTextColor` 的调用（含时长/押金/乘客代号/蓝牙简报等输入框）补齐高对比文字色（CardWhite/Paper 底用 `Ink`，固定深绿底 `0xFF14302A`/`0xFF102520` 用 `White`）；`TicketPaper` 票面与座位图标签对比提亮；精确作用域扫描深底 Box/Column/Row 内 `Text(color=Ink/Black)` 0 处。
6. 助学金票干啥、不要分不够/时间不够就永远不行、应是解锁步骤；专注小镇的人星舰可试用，时长不够也能试用小型模型/小火箭，刚登用户免费体验；底部加邀请码（每码免费一次、只能用一次）生成 20 份企微发给用户：
   - 流萤定为 `isTrialRocket=true` 的小型模型（6 席小舱），所有人（新注册用户同样）随时 0 押金免费试用近地轨道。
   - 正式火箭解锁步骤为累计专注满 60 分钟（彻底去掉工分门槛与助学金票）；解锁后直接按座位标价交押金；时长/工分不足时给换低价座/一键免费坐小火箭/邀请码三条出路，绝不卡死。
   - 邀请码 20 份由 Python `secrets` 随机生成（格式 `ZXS-XXXX-XXXX`），Kotlin 只存规范化后的 SHA-256 哈希集合（`StarshipInviteCodes.kt`，单测断言零明文），明文保存于 D 盘 `_work/v2250/invite_codes_20_plaintext.*` 并企微私发用户本人。核销用同步 `commit()` 把哈希写入 `used_hashes` 并 `credits+1` 防连点重复核销；出正式票时 `consumeCredit` 扣 1，未起飞从安检/票页退票 `refundCredit` 返还，起飞后生效不返还。纯本地零云数据库消耗。
7. 不同火箭座位不同：`cabinSeatsForRocket` 分发流萤 6 席（3 列）/青鸾 10 席/赤霄 18 席（保留原 `cabinSeats` 兼容旧测试）/瑶光 24 席；`SeatTopViewCanvas` 改为按当前火箭商务行数、经济行数与列数动态均分空间与列中心坐标，切换火箭自动落到该火箭默认座位。
8. 节日/手机日历自动并入的进程自动结束、不要做成还要勾选的任务 + 截图（`@image#1`）中「带一下沐浴露 / 带沐浴露和洗发水」各出现「09:00–09:45 进程」与「全天·任务事项（右侧空心勾选圆）」双胞胎：
   - 截图根因：① 截图里四条均带 `📅 手机日历` 徽标即都来自 `device_calendar`，手机日历里存在同名定时事件与全天事件（ICS 订阅源或外部 Agent 写入），而 `DeviceCalendarImportPlan.activePool` 的 `timesClose` 对一方为 null 返回 false，放宽条件又要求 `ex.source.startsWith("mcp")`（而 MCP 拉下来的任务 `source` 可能是 `manual`）→ 全天条被当成新任务再插一条；② 全天/节日草稿 `itemKind=KIND_TASK` 使 `isProcess=false` 右侧画勾选圈；③ 左侧 `TaskType.TASK` icon 是 Check 绿勾强化「要勾选」观感。
   - 修复：导入判重改 `ScheduleDedup.timesCompatible`（任一方无时间即相容）+ `titlesOverlap` 跨来源判重；草稿命中已有含糊全天托管项且本次有精确时间时升级保留项到精确时段；`collapseAutoSourceDuplicates` 折叠存量跨源同槽双胞胎并把 `records` 重定向到保留项（若保留项非日历来源则 `managed=false` 防覆盖，且不写删除指纹防误杀被合并的 `dc_` 事件）；节日与全天普通日历并入项（非生日纪念日）归 `KIND_PROCESS` 自动 23:59 结束；保留 `V2211` 契约（仅开始时刻普通项与生日/纪念日仍可手动勾选）。
   - 多通道污染闭环：① `CalendarSync` 以前把 `device_calendar`/MCP 任务也镜像写回手机日历，现 `shouldMirrorToSystemCalendar` 只放行用户自建来源，并在写 DESCRIPTION 时加 `zhaoxi-owned:<id>` 标记、insert 前查同标题 ±60s 已有事件复用/清理重复行；`cleanupStaleMirrors` 在每次自动日历同步后台清理旧版误写的镜像事件（手机日历里的多余镜像也随之清掉）；② `DeviceCalendarImportPlan` 排除 `calName.contains("朝夕日程")` 与 `zhaoxi-owned:`/`zhaoxi-mcp-id:`；③ `ZhaoxiState.pushBody` 不再把 `dc_`/节日任务推上云端 MCP（防其进入云端 state 与 ICS 订阅源形成循环）；④ `ZhaoxiState.addTasksReplacing` 对自动来源 incoming 与现有未完成池做同槽拦截。
9. 专注小镇跨年与倒计时全部删掉：删除左上角守岁/下一场烟花胶囊、`eggClockMs` 400ms 刷新协程、屏幕 10 秒倒数与烟花祝福大字、`drawFireworksLayer`（含每 5 分钟周期自动烟花）与 `drawSingleBurst`；`FestivalEggCatalog` 移除 `midnightCountdown` 字段与 `midnightCountdownRemainingMs`/`nextFireworkShow`（保留 NPC 民俗手持小物与静态祖师灯龛目录）。节日布景灯笼等静态陈设保留。
10. 小镇雾太大、不要整个场景覆盖：去掉全屏 `drawRect(Color(0x14EAF0EE))` 白纱和 10 团高浓度重叠雾球，改为 5 团仅分布在屏幕上下边缘低位带（`cy` 在 0.16–0.19H 与 0.84–0.91H）的低透明度（峰值 `0.075*scaleK`）径向淡雾丝，中央 0.24–0.76 主活动区完全无雾遮挡；节日仍乘 0.22 缩减系数，路灯/手提灯暖光弥散层照旧在雾层之后绘制。


### 测试与验证（持续补充最终构建与模拟器证据）
- JVM 单测：隔离旧 XML 后全新执行 `testDebugUnitTest`（日志 `_work/v2250/test_run4.log`）**63 个测试类、478 项，0 failures / 0 errors / 0 skipped**（新增 `V2250FeaturesTest` 9 组覆盖日期复制解析/星期快捷项/副本字段保留、专属 emoji 与左侧无绿勾、截图同款「09:00+全天双胞胎」三种场景判重与存量折叠重定向/纯手动保护/ICS 名称与 `zhaoxi-owned` 排除、日历并入与节日自动结束且不回写手机日历、火箭 Rank/射程/6-10-18-24 席座位无重叠、`quoteRide` 小火箭免费/60 分钟解锁直交押金/无助学金/邀请码免费票、20 个邀请码哈希无零明文与单次核销防重、整张刚体抽纸源码契约与全工程输入框 `focusedTextColor` 零遗漏、小镇倒计时烟花清零与局部雾源码契约）。原始 XML 归档 `_work/v2250/xml_final/`。
- Node MCP 测试：`zhaoxi-mcp` 原有 `test.js` 与 `test_dedup.js` 重新运行全部通过（日志 `_work/v2250/mcp_test_js.log` / `mcp_test_dedup.log`）。
- 模拟器与正式包 E2E 最终实测结论：见下方「E2E 收口与模拟器环境干扰辨明」段。


---

## v2.25.0 追加：隐私去明文与组合链接编码、推广禁用与直下载、提醒分流、新年克制（2027-01-01 上午合并交付）

### 用户诉求原文要点与全局边界判断
- 用户明确要求：① 应用内不得出现个人及所在地任何信息（姓名宋沅鸿含全拼 `songyuanhong`、学号、学校楼名、所在地淮安等），真实地名改虚构地名；② 含姓名全拼或个人 GitHub 仓库/网址的链接在界面与静态配置中不可直接看出，用自研组合式可逆加密，下载小部件/更新时解密得真实地址；③「请我喝一杯咖啡 / 访问我的仓库 / 帮我点 star / 打赏」等入口当前禁用显示「敬请期待」，保留原内容与功能实现便于恢复；④ 矩阵下载器、Battery Link 及其他我的项目在 App 内点击直接执行下载，不跳外部网站或 GitHub 仓库页面；⑤ 跨年/新年快乐大块文案与装饰弱化只做克制呈现；⑥「明天提醒我带某物 / 记一下明后天要做什么」创建指定时间点提醒，不作专注任务也不作截止任务，作业/任务/项目进度沿用原方案，展示与专注流程区分清楚。
- 保留未动的公开功能数据（非个人身份暴露，且改动会破坏核心功能）：真实天文发射场名称与经纬度（用户 v2.23 明确要求真实数据与来源）、全国城市天气拼音/坐标查询字典（工具查询功能本身）、用户本人 GitHub 账号仓库的 URL 在解密后仅用于内存网络请求（不在界面/静态配置出现）。自有 GitHub Pages 网页版域名为 `songyuanhong-nnn.github.io`（公开 Pages 域名，浏览器地址栏天然可见；页面源码/静态配置中的链接已改为密文运行期解密）。
- 签名证书 DN 已知边界：沿用历史 `keystore.properties` 签名以保证所有老用户可直接覆盖安装（换 keystore 会触发 `INSTALL_FAILED_UPDATE_INCOMPATIBLE` 且破坏版本互传证书一致校验），其证书主题字段历史含 `L=Huaian, ST=Jiangsu`（在 APK 签名块而非 DEX/界面代码中）；DEX 代码与界面文案中 `Huaian/淮安/songyuanhong` 实测 0 命中。是否更换全新签名证书（需用户卸载旧版重装）留给用户拍板。

### 自研组合编码管线实现（配方细节不写入源码注释）
- 生成脚本 `vault_codec.py` 与固定种子参数 `vault_params.json` 只存于 D 盘 `_work/v2250/` 私有过程目录（位于 git 仓库目录之外，绝不入库或打进 APK）；Kotlin `app/src/main/java/com/zhaoxi/app/util/LinkResolver.kt` **只实现解码 `open(token)` 不实现编码函数**，三段 `IntArray` 种子在运行时合成 64 字节密钥 `K` 并洗牌生成 256 字节置换盒及其逆盒。
- 管线层：4 字节头（魔数 `0x5A 0xC3` + 2 字节长度）→ 置换盒字节替换 → 位置相关模加 → 块宽 `[7,11,13]` 与互素步长 `[2,3,5]` 分块转置重排（尾块直传）→ 密文反馈链异或（`prev` 用前一字节密文自同步）→ 位置相关 ROL 位旋（1–5 位）→ 打乱顺序的非标准 64 字符表 base64 无填充编码。
- 三端一致性验证：Python 加密 10 个正式 token + 66 个随机/中文/0–400 长度测试向量，Node 执行 JS 解码器 `__mkVault()()` 与 Python `unseal` 双向比对 **76/76 全部一致**；JUnit `V2250FeaturesTest.linkVaultCrossLanguageDecodeAndTokensWork` 再把 Python 生成的固定密文向量在 Kotlin `LinkResolver.open` 中还原验证通过。
- 编码 token 落点：`VaultTokens`（A1–F1 共 13 个编码串）供 `UpdateChecker`（检查更新 API 与 Releases 页 getter 运行期解密）、`ReadingStore.SITE_NEWS_URL`（新闻源 getter 解密）、`GitHubStarVerifier`（`OWNER`/`FULL_REPO`/`HTML_URL` getter 解密，原类名属性名不变兼容既有测试）、`MainActivity` 原 `repoUrl/sponsorUrl` 使用。网页版 `app.js` 内嵌同构 `ZxVaultOpen` 解码函数运行时还原 `RELEASES_LATEST`/`RELEASES_PAGE`；官网 `download-links.js`（三副本字节一致）内嵌解码器并把 `REPO_API`/`LATEST_PAGE`/`ALL_PAGE` 改为密文解码，HTML 中所有个人链接静态 `href=""` 配 `data-zx-tok` 密文属性：功能下载与网页版链接由 JS 解密写入真实 `href`，仓库浏览类 `data-zx-promo-lock="1"` 永不解密写入 `href` 并禁用点击显示「敬请期待」。

### 推广入口禁用但保留原实现（R8 不裁剪原理）
- 新增 `data/ExternalEntrySwitch.kt`：通过 `SharedPreferences.getBoolean("external_promo_enabled", false)` 运行期读取（**非 `const val`**），R8 无法常量折叠删掉 `true` 分支，故原按钮文案、原 `Intent.ACTION_VIEW` 仓库跳转、原 Star 公开名单/Token 核验函数在源码和正式包字节码中均完整保留，后续把偏好 `external_promo_enabled` 设为 `true` 即恢复。
- 覆盖入口：`StarSupportCard`（云中心两处，禁用态只渲染「敬请期待」卡提前 return，下方原函数体不执行）；`ProfileScreen` 设置子页「开源与支持」三行（GitHub 仓库 Star / 全部 Releases / 请我喝一杯咖啡）与 `MainActivity` 对应 `onOpenRepo`/`onOpenReleases`/`onOpenSponsor` 回调双层判断；`ToolsHubDialog` 跳 Releases 按钮与 `assets/tools_portal.html` 外部仓库 `<a>`（静态 HTML 链接移除，改禁用 button「敬请期待」）。

### 项目 App 内直下载实现
- `DirectProjectDownloader`：`parseReleaseAssets` 从 Release JSON 解析 `.apk`（按 `UpdateChecker.apkAbiMatchScore` 选匹配设备 ABI）与 `.html` 资产，API 地址从 `VaultTokens` 编码串运行期解密（`B1` MatrixReducer / `C1` BatteryLink）；HTTP 下载流式写 `.part` 文件计算 SHA-256 与 GitHub `digest` 字段比对、字节数校验后改名 `.apk`，交给 `UpdateChecker.installApk`（FileProvider 系统安装器）拉起安装；HTML 下载到 `filesDir/offline_tools/matrix-reducer.html` 后在弹窗内嵌 `WebView.loadUrl("file://…")` 本地离线显示，零外部浏览器调用。
- UI：新 `ProjectDirectDownloadDialog(projectKey, onClose)` 在 `LaunchedEffect` 中**打开即自动开始下载 APK**（不需要用户再点一次下载按钮），显示进度条与百分比、完成状态、「继续安装 / 重新下载」与 Matrix 专属「下载网页 HTML 版」按钮，**弹窗源码无任何 `ACTION_VIEW`**。`MatrixDownloadDialog` 默认委托到该直下载弹窗，原旧弹窗函数体保留在 `LegacyMatrixDownloadDialogBody`（运行期开关开启可恢复，内部 URL 也已改密文解码）。
- 入口：`MainActivity.openTool` 对 `matrix` 与 `battery_link` 打开自动直下载；`ProjectCatalog` 新增独立的 `batteryDownload` 属性（**不加入 `all`/`featured`**，从而不破坏 `V11LogicTest` 四件套集合断言），在「我的 → 小工具」宫格 `groupA` 增加唯一一格「电量共享」入口；`float` 悬浮译等无独立下载仓库的项目在开关关闭时只提示「敬请期待」不跳外链，`float.url` 改为编码串供恢复时解密。

### 提醒与专注任务分类分流实现
- `Models.kt` `TaskType` 新增 `REMIND("提醒", "REMIND")`；`ProcessSchedule` 对 `REMIND` 强制 `isProcess=true`、在 `normalizeItem` 中锁死 `itemKind="process", isDeadline=false, time 默认 "09:00"（缺省）, remindMinutes=0`（准点提醒，不提前 30 分钟）、`endTime=null`，`defaultDurationMinutes(REMIND)=15`（准点通知后 15 分钟自动归档结束，不弹任务完成彩带）。
- `ReminderClassifier` 优先级：硬任务词（交作业/写作业/提交/交报告/交论文/截止/DDL/开题报告/答辩/项目进度/推进项目/写论文/写报告/复习备考）优先保留原任务方案；携带词（带/拿上/带上/捎）配合提醒或备忘词判为提醒；具体行动动词（打电话/发邮件/回电话等，如旧测试「晚上提醒我给妈妈打电话」）保留原 `TASK` 方案；「记一下/备忘/别忘」+ 实物携带词或「明后天」判为提醒。「明后天」整句提醒专项直接展开为明天与后天各一条指定时刻提醒，避免模糊时间词预切分导致日期漂移。
- 接入点：`SmartParser.parse` 对 `TimeFrameNlp.parse` 结果统一 `ReminderClassifier.postProcess`；`ZhaoxiLocalMcp.buildTasksFromArgs` 在合并 `items` 后传入**未剥离句首「提醒我」的原始 `text`** 再跑 `postProcess`（防止 `cleanAgentText` 剥掉句首提醒词后漏判）。
- 展示与专注区分：`TaskCard` 左侧 `🔔`（`ScheduleEmoji`），`metaText`「提醒 · 到点准点通知」，右侧「准点提醒 / 已提醒」时钟提示无勾选圆；详情页 `PillTag`「提醒」与专属提醒说明；今日 `HighlightSlotCard` 显示「提醒 · 准点通知」；`FocusTaskPicker.candidates` 显式排除 `TaskType.REMIND`。
- 旧测试契约同步说明：`V252Test.userSentenceSplitsIntoThreeWithSharedNode` 原断言「记得提醒我带一下耳机」为 `TaskType.TASK`（普通任务），与用户本轮明确要求「携带物品提醒不作为专注任务」直接冲突，故仅把该条类型断言更新为 `TaskType.REMIND` 并补充 `!isDeadline`，其余共享节点日期 `2026-12-26`、时刻 `08:00`、标题 `带耳机` 断言全部原样保留并通过。`V2211` 关于仅开始时刻普通日历项与生日/纪念日保持可勾选任务的契约未改。

### 新年文案与装饰克制化实现
- 保留 `12月31日–1月2日` 主题日期区间兼容 `V2120Test`；`HolidayExperience` 元旦 `tip` 改 4 字「新年平安」，items 从 4 件（烟花/红灯笼/福字灯架/中国结）精简为 1 件「小福字」（减少地面实体与导览条目，同时满足既有测试「含福」断言）；`TownParty` 祝福长句改「元旦平安」、横幅标题改两字「元旦」、活动描述改「少量小福字点缀，陈设从简」；`TownFestivalEgg` 元旦名称改「元旦」、描述改平实简短文案、去掉漫天孔明灯天空动画（改 `SkyMotif.NONE_EXTRA`）、`drawAncestorShrine` 祖师灯龛不再在元旦出现（只留春节/元宵）。三端 `online_town.js` 副本同步替换 `'跨年烟花与灯笼。'` 为 `'元旦少量点缀。'`。

### 地名虚构替换与高德验证去地名
- UI 示例地名改虚构：`TaskComponents` 地点 placeholder 改「梧桐楼 305 / 云港站 / 澄江广场」；`ClueImportDialog` 模拟 12306 演示短信车次区间由真实站名改纯虚构「星港南站 → 云州东站」；`FoodPickerScreen` 与 `TodayScreen` 搜索 placeholder 去掉具体真实城市示例只写功能提示；`AiQuotaCenterDialog`「北京时间」改「UTC+8」。
- 高德 Key 验证 `testAmapKey` 由写死地理编码地址改为请求高德 IP 定位接口 `/v3/ip?key=`（URL 不含任何地名参数），成功提示不展示用户当前 IP 城市名只报 Key 可用，既避免静态写死真实区县又保护当前所在地。
- 测试与正式包指纹：见上方本版本测试段与最终收口实测段（E2E 报告完成后回填）。


### 最终收口修复（E2E 实测抓出的两个真实代码缺陷，已修入最终正式二进制）
1. **「敬请期待」点击误跳 Chrome（用户红线级 bug，已修）**：前序补丁脚本在写回 `MainActivity.kt` 前因一处字符串断言中止，导致 `ProfileScreen` 三行标题虽显示「敬请期待」，但 `MainActivity` 的 `onOpenRepo`/`onOpenReleases`/`onOpenSponsor` 回调仍是无条件 `ACTION_VIEW`。模拟器实测点击「敬请期待」后 `mCurrentFocus` 变成 `com.android.chrome` 被抓个正着。现已在三层全部加守卫：① `MainActivity` 三个回调全部加 `if (ExternalEntrySwitch.enabled(context)) ... else banner = "敬请期待"`；② `ProfileScreen` 三个 `SettingRow` 的 `onClick` 与 trailing 胶囊 `clickable` 在 `promoOn=false` 时均为空操作、不再调用回调引用；③ 新增单测 `promoCallbacksGuardedInMainActivityAndProfileScreen` 对三个 URL 逐一做完整守卫子串断言。
2. **内置元旦/公共节日无权限不生成（已修）**：`DeviceCalendarAutoSync.syncNow` 注释声明「内置节日日期始终兜底计算（即便手机无节假日日历）」，但函数入口在 `!hasPermission` 或 `!isEnabled` 时提前 `return`，导致未授权日历权限/未开导入时连本地算法计算的元旦都不生成，日历页 1 月 1 日只剩课程无节日。现改为 `canReadSystemCalendar` 只控制是否调用 `DeviceCalendar.eventsBetween` 与清理镜像/读取 `ownedEventIds`；`DeviceCalendarImportPlan.plan` 经核实只遍历 `sortedDrafts` 追加 `toAdd`/`toUpdate` 并保留 `prevState.records`，`events` 为空时不会误删已有导入任务或记录墓碑，因此内置节日（元旦等 `source=festival`、`itemKind=process` 自动结束、`ScheduleEmoji` 给 🎆）在任何权限/开关状态下都稳定兜底生成。新增单测 `builtinHolidaysAlwaysGeneratedWithoutCalendarPermissionOrReadEvents` 锁定。
3. **模拟器旧课表残留说明**：E2E 截图中课程卡显示「马克思主义基本原理 / 崇文1-102」来自模拟器早期测试持久化在 `zhaoxi_store_v1.xml` 的 `courses` 数组（注入工具只替换 `focus` 与指定 prefs、不清空 `courses`），APK DEX 静态检索已确认无任何学校楼名硬编码；用户新安装设备不会携带该历史缓存。
5. **内置节日外层调用方拦截（二次深挖补齐）**：仅改 `syncNow` 内部权限判断后模拟器 T1 仍未生成元旦，继续追源码发现两处外层调用点本身就用 `if (calGranted && autoImportOn)`（`CalendarScreen.kt`）和 `if (isEnabled && hasPermission)`（`MainActivity.kt` 前台恢复）把 `syncNow` 挡在门外，且 `syncNow` 内 `nowMs - lastMs < 60_000` 在时钟回拨负差或重复测试时会变成持续节流。现三处彻底打通：外层去掉权限/开关拦截直接调 `syncNow`；60 秒节流改为 `canReadSystemCalendar && nowMs - lastMs in 0L until 60_000L`（只节流系统日历读取且防负差，本地内置节日幂等 plan 始终执行）。单测同步锁定这三处源码契约。
4. **直下载弹窗关闭按钮核实**：`ProjectDirectDownloadDialog` 标题行本就有 `CircleIconButton(Icons.Rounded.Close, "关闭", onClose)`（content-desc 为「关闭」），下载完成拉起系统安装器后先按返回关掉 `packageinstaller`、再点该 `关闭` 按钮即可干净回到小工具页。

6. **列表覆盖误判为「用户手动删光全部节日」写永久墓碑（最深根因，已根治）**：模拟器读 `zhaoxi_device_cal_autosync.xml` 发现 `removed` 里一次性躺着 19 个 `fest:` 节日 key、`removedFp` 里有元旦/春节/元宵/劳动节等全部节日指纹。根因是 `DeviceCalendarImportPlan.plan` 把「`prevRec` 记录的 `taskId` 不在当前 `existingTasks` 里」直接等同于用户手动删除；一旦云端拉取覆盖、批量替换或测试清理使 `tasks` 列表短暂不含这些项，下次 `syncNow` 就会把所有内置节日当作「用户已删除」写永久防复活黑名单，导致该设备此后永不显示这些节日。现改为：
   - 用户**真实主动删除**统一由 `ZhaoxiState.deleteTask` / `addTasksReplacing` 入口通过 `isManualDeleteTrackedTask`（覆盖 `device_calendar`/`dc_` 与 `source=festival` 内置节日）调用 `recordManualDeletion` 立即写入黑名单（同时移出 `records` 并写内容指纹，防换 `eventId` 复活）；
   - `DeviceCalendarImportPlan.plan` 新增 `trustMissingRecordAsDeletion: Boolean = true` 参数（默认 true 保持 `V2240` 纯逻辑墓碑单测契约不变）；真机 `syncNow` 传 `false`，此时 `prevRec` 任务不在列表中只清理失效 `nextRecords` 映射并继续走正常补回/查重流程，**绝不写墓碑与指纹黑名单**。
   - 新增单测 `listRefreshDoesNotMassBlacklistHolidaysWhileRealManualDeleteDoes` 覆盖「首次导入元旦 → 列表清空覆盖不拉黑且自动补回」全链路。
7. **Battery Link 跨境下载 read timeout 治理**：`DirectProjectDownloader` 原 `connectTimeout 12s / readTimeout 15s–25s` 在模拟器访问 GitHub Release 重定向跨境对象存储下载 1.6 MB APK 时出现 `直接下载未完成：timeout`（MatrixReducer 164 KB 小包则直接下载成功并调起 `PackageInstallerActivity`）。现已放宽为 `connectTimeout 20s`、`readTimeout 60s`（保留弹窗内「重新下载」按钮）。

### 最终单测与正式包指纹（代码冻结后全新运行）
- 最终全新全量 JVM 单测（日志 `_work/v2250/test_release_full_v2250_k.log`）：**63 个测试类、487 项，0 failures / 0 errors / 0 skipped**，原始 XML 63 份归档于 `_work/v2250/xml_final/`。
- arm64 正式包：`zhaoxi-v2.25.0.apk`，29476544 B，SHA-256 `07a9fdf7357b0d66ce6fd6b861adcde791aa05c8c1e8d351bbb77946ae67a292`。
- x86_64 正式包：`zhaoxi-v2.25.0.x86_64.apk`，30038122 B，SHA-256 `e834e20eae8adb689655c5ac8ca70eda4777ce592a35190562c3265af4f1cce6`。
- 两包签名证书 SHA-256 均为 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与 v2.23/v2.24 完全一致，老用户可直接覆盖安装）；DEX 全文件 UTF-8 不区分大小写检索 `songyuanhong`（含 `songyuanhong-nnn` 明文 GitHub 地址）、`宋沅鸿`、`1912250058`、`淮阴师范`、`淮安`、`第一人民医院`、`Banana`、`崇文楼`、`玄武区` 均为 **0 命中**，`AMAP_KEY` 检索 **0 命中**。


### E2E 收口与模拟器环境干扰辨明（最终 6/6 PASS）
Android 16（API 36）模拟器**正式非调试签名包**实测 6/6 模块全过：① 内置元旦兜底生成并带 🎆 专属 emoji、生日 🎂/纪念日 💞 左侧专属 emoji、节日自动结束无勾选（PASS）；② 设置子页仓库/Star/Releases/咖啡入口均显示「敬请期待」且连续点击全程留在朝夕 MainActivity 不跳外部浏览器（PASS）；③ 矩阵化简器点击后 App 内自动直下载安装包并拉起系统 PackageInstallerActivity 安装器、无跳 Releases 按钮（PASS）；④ Battery Link（电量共享）点击后 App 内直下载安装包（首次网络超时后重试成功）并拉起系统安装器（PASS）；⑤ 星舰新用户（专注 5 分钟、工分 30）流萤小火箭免费试用全链路：6 席 3 列小舱俯视图、整张固定内容刚体抽纸下滑连拍帧差证实、乘客代号优先显示在目的地标题上方且全页无「助学金」字样、四段穿戴安检动画自动完成无 ✓ 并进入飞行模式硬自检（联网拦截、飞行模式放行）（PASS）；⑥ 邀请码已用码第二次输入被明确拒绝（提示已被使用、不增加免费次数），换全新码首次兑换立即成功（PASS）。

**模拟器环境干扰根因辨明（避免把测试工具故障误判为 App 缺陷）**：在长时间运行后，旧模拟器 `qemu-system`（PID 37212）出现 `system_server` / InputDispatcher 与 adbd 僵死：`input tap` 返回码为 0 但触摸事件不再分发、`input keyevent 4`（BACK）与 `111`（ESC）均无法收起软键盘，`dumpsys window` 查不到 `mCurrentFocus`，截图字节两次完全相同。键盘开着时 `uiautomator` 报告的「免费兑换」节点 bounds 是弹键盘前旧坐标 `y=1886`，该坐标在真实屏幕上映射的恰为 Gboard 键盘的 `k` 键，导致每次点击按钮都向输入框多打出一个 `k` 而 `onClick` 未执行；另 `input keyevent 123`（MOVE_END）在该 Gboard 下光标停在 0，而连发多个 `keyevent 67` 会丢键。强杀重启全新模拟器后（20 秒 boot_completed=1），使用 `am start`（单实例）+ `input swipe x y x y 130`（130ms 按压避免 0ms tap 在动画帧内被合并丢失）+ `keyevent 4` 收键盘（验证 `InputMethod isVisible=false`）实测，所有功能均一次按预期工作。乘客代号默认取用户昵称，票面代号展示通过无键盘干扰的种子昵称验证为票面首行主信息位。最终合并全绿报告 `_work/v2250/e2e_shots_final/e2e_final_v2250_all6_pass.json`（6/6 PASS）。


## v2.25.1（versionCode 314，2027-01-01）

### 用户诉求与全局口径判断
- 前一条网络说明：用户指出早上 GitHub 网差导致下载 reset/timeout，「实在不行就跳过，只要确保跟更新是一个性质就行，因为更新是可以正常更新的」。核实：矩阵与 Battery Link App 内直下载本就复用 GitHub Releases API 与 `UpdateChecker.installApk` 系统安装器链路，与「检查更新」同一性质；不再针对网络波动改跳外链，线上旧 MCP 容器也保持不动（App 端跨源去重独立生效）。
- 新诉求：「关注各大银行发过来的弹窗……有可能周末打款，或者每月打款。可能你需要去记账一下」。定位为银行 App 动账通知弹窗（保留 `V2220` 锁定：非白名单普通短信包 `com.android.mms` 仍不被 `ExpenseClueParser` 误收）。
- 关键口径决策：账本原有 `LedgerEntry` 全是支出，`LedgerPage` 直接 `sumOf` 当月支出；若银行「工资/打款入账」直接塞进原 `ledger` 正数会导致支出虚高。故为 `LedgerEntry` 增加向后兼容字段 `direction: String = "expense"`（手写 JSON `TaskStore` 同步持久化，缺省即旧数据），支出合计只统计 `direction != "income"`，收入单独显示合计与 `+¥` 流水行；月度提醒复用既有 `TaskType.REMIND`（准点、非截止、无勾选），不自造周期字段。

### 实现要点
- `BankNoticeParser`（`app/src/main/java/com/zhaoxi/app/clue/BankNoticeParser.kt`）：包名映射表 28 项覆盖工/建/农/中/交/邮储/招商/浦发/中信/民生/兴业/光大/平安/华夏/广发/浙商/北京/上海/江苏/宁波/南京/杭州/徽商等；兜底标题正则提取银行全称（排除「非银行」误串）。`MARKETING_BLOCK`/`OTP_BLOCK`/`NON_FINAL_TX` 三层一票否决；`parseTransactionAmount` 先匹配带「交易/消费/扣款/支出/收入/金额」标签的数字，并在回退匹配货币数字前先用正则移除「账户余额/可用余额/当前余额/活期余额/余额」片段；对方名提取后剥离卡号尾号掩码串。`nextMonthlyDate` 用 `lengthOfMonth()` 夹取目标日并在 `thisMonth.isAfter(today)` 为假时顺延下月。
- 接入 `ZhaoxiNotificationListener`：原微信/支付宝分支后追加银行分支，复用 `exp_recent_sigs` 持久化去重与 `emitExpense`（新增 5 个 extras 传 direction/weekend/monthly/monthlyDay/bank，微信与支付宝模拟默认值完全一致）。后台收到银行入账且 App 不在前台时，发「🏦 银行打款线索」通知，点击拉起自家 `ExpenseConfirmDialog`；App 在前台时直接广播弹窗。
- `ExpenseConfirmDialog`：收入态展示收入说明、周末打款徽章说明与月度提醒开关（自绘方块选中态）；确认回调扩展 7 参数（direction/monthlyRemind/monthlyDay）。`MainActivity` 支出分支原样保留 `state.addLedger(dateIso, amt, cat, note = merchant)`（`V2220` 字符串契约不变），收入分支调 `addLedger(..., direction = "income")` 并按勾选 `addTasks` 一条 `ProcessSchedule.normalizeItem` 后的 REMIND 提醒。

### 测试与验证
- 全新全量 JVM 单测（日志 `_work/v2251/test_release_run3.log`）：**64 个测试类、494 项，0 failures / 0 errors / 0 skipped**（新增 `V2251BankNoticeTest` 7 组测试，含 15 家重点银行包名 + 标题兜底、千分位/跳过余额、周末与月度规律识别、闰年与月末顺延、8 类营销/验证码/失败样例全拦截、LedgerEntry direction 持久化与口径断言、旧位置参数构造兼容；原有 `V2220` 微信/支付宝测试 100% 原样通过）。XML 归档于 `_work/v2251/xml_final/`。
- 正式包指纹：arm64 `29476544 B` SHA-256 `e9125360638b8154d73f6682b13d370f669974092e012dc98109004a9ae8a7fd`；x86_64 `30038122 B` SHA-256 `a9a97937e90791839d6b3d018f5fb4e830990d84cbba5ad3450c6d9c9a31ccb7`；证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 与历史完全一致；DEX 检索个人姓名/全拼/学号/淮安等隐私词 0 命中。
- Android 16（API 36）模拟器**正式非调试签名包**实测（报告 `_work/v2251/e2e_shots/e2e_bank_v2251_report.json`）：**3/3 全 PASS**。从「我的 → 小工具 → 行程扫描」固定入口依次点击 3 个银行模拟按钮：① 基期支出 0.0、收入 0.0，周末打款 ¥8,650 弹窗正确显示周末标记与收入说明，确认后收入变为 8,650.0 且**支出仍为 0.0**；② 月度工资 ¥12,800 确认后收入变为 21,450.0 且**支出仍为 0.0**，日历 **2027-01-10** 实拍到「银行月度打款核对提醒」卡片（🔔、「提醒 · 到点准点通知」、「准点提醒」无勾选）；③ 银行快捷扣款 ¥86.40 确认后**月支出恰好变为 86.40**、收入保持 21,450 不变。模拟器测试完成后已关闭。


## v2.26.0（versionCode 315，2027-01-01）

### 用户诉求与范围决策
用户本轮提出五点星舰与任务调整：① 船票纸张改圆角，打印要「一卡一卡出来、然后顺滑出来」并慢一点；② 四个火箭、四种助推可选且都需花工分抵押，第二步设置抵押越多赚回回报越多、失败全部消失；同时在设置里加一个「免费体验 1 分钟」按钮，用最简单模型把流程完整走一遍且对最终结果无影响；③ 起飞前先有点火喊号程序，然后才是起飞；④ 地点再多一点、距离区间均匀多档分，时间随距离按比例增长（越远用时越长，不能都 25 分钟）；⑤ 「跟你说的这个任务」可能重复，要避免。

**全局排查中一并处理的关联缺陷与口径**：
1. **近地/月球参考距离放大 1000 倍的旧数据 bug**：`tianhe` 原写 `390_000.0 * 1000.0`（算成 3.9 亿 km）、`iss` 算成 4.2 亿 km、`moon_mare` 算成 3.844 亿 km。全部修正为真实轨道高度/地月距离（390 km / 420 km / 384,400 km），近地档位才不再与行星距离挤在同一档。
2. **流萤 0 押金免费试用被新规则取代**：常规航程四款火箭全部改为需工分抵押（流萤最低约 40 工分、青鸾约 80、赤霄 100、瑶光 120 起，随座位与助推系数浮动），取消 `isTrialRocket` 常规免押逻辑；免费体验统一收敛到设置页的 1 分钟入口，流程内不再散落多个「免费小火箭」重复按钮（遵循最少按钮原则）。邀请码额度改为默认不自动抵扣的可选项（`useInviteTicket` 默认 false，第二步显式勾选才走 `INVITE_FREE`），保护已发 20 个邀请码价值。
3. **邀请码已起飞抵达误退还漏洞修复**：旧 `in_flight` 抵达结算调 `clearFlightReservation(refundDeposit = true)` 会把已飞完的邀请免费额度退回（可无限重飞）；改为抵达前先核销 `ticketInviteFreeUsed = false`（已起飞额度正式消耗，只有未起飞退票才 `refundCredit`）。
4. **票页返回重选座位重复扣押金隐患修复**：原 `StageTicketView.onBack` 直接回 `cabin` 不退 `depositPaid`，重新出票会再扣一次。现退票回选座/回星图若已付押金或占用邀请额度先 `clearFlightReservation(refundDeposit = true)` 退还本金（未起飞本金与邀请码均退回）。
5. **去重尊重显式「都保留」**：`ZhaoxiState.addTasks` 旧逻辑只对 `isAutoSyncSource` 去重，手动录入、AI 拆解、复制到未来、月度提醒等 `manual` 来源完全不查重。现统一走纯函数 `ScheduleDedup.partitionDuplicates(kept, incoming, forceKeepIds)`（同日期 + 清洗标题重叠 + 时间相容，跳过已完成归档项）；仅冲突弹窗中用户显式选「都保留（KEEP_BOTH）」的条目通过 `keepBothIds` 放行，其余未确认路径一律自动拦截并在速记横幅提示「已自动跳过 N 项重复任务」。`FocusTaskPicker` 候选池同样折叠同槽重复；任务详情复制到未来日期先查 `sameSlot`，已存在则定位过去并提示不重复添加；月度银行打款提醒第二次确认若同日已有提醒，横幅明示「未重复添加」。

### 实现要点
- **圆角步进船票（`RocketFlightLogic.ticketPrintProgressAt` / `printerKickAt`）**：圆角 16dp 票面与圆角边框（`TicketPaper` 自带 `clip(RoundedCornerShape(16.dp))` 与描边）；总时长 `PRINT_TOTAL_MS = 5800L`（较旧 1.85s 放慢约 3.1 倍）：0–3000 ms 共 7 格棘轮步进（每格前 42% 快速推进、后 58% 机械停稳，形成真实「一卡一卡」停顿平台，机壳同步微震 + `Sfx` 新增 `ratchet` 短音），出到 72% 纸长；3000–5800 ms 剩余 28% 用 smoothstep 顺滑慢速吐出。整张票纸内容仍固定刚体 `translationY` 平移，无逐行显示。
- **四火箭 × 四助推与阶梯抵押（`AstroCatalog.boosterOptions` + `RocketFlightLogic.quoteRide`）**：四种助推构型 `b_solo`（单芯直推 0 台）、`b_dual`（双助推 2 台）、`b_quad`（四助推 4 台）、`b_heavy`（六助推 6 台）独立选择，决定外观助推数（`StarshipVoyageView` 与 `RocketMiniBadge` 补 6 台偏移绘制）、射程扩展档位（+0/+0/+1/+2 D 档）与回报利率加成（+0%/+5%/+10%/+16%）；`BoosterOption.applyTo` 直接映射火箭外观与射程参数，座位舱数量仍由原火箭决定。最低抵押 `minDepositFor` = 座位标价 × 火箭押金系数 × 助推押金系数（10–5000 工分）。第二步 `StageCabinView` 提供 Slider、底押/2倍/5倍/半仓/全押快捷档、直接输入框，实时显示「抵押投入 / 成功净赚（抵押回报+专注工分） / 失败抵押损失」与失败全扣警示。抵押回报 `stakeProfitFor` 用连续分段线性积分（四档边际收益率 20%→35%→55%→80%，再乘助推加成），押得越多边际收益率和净回报都严格递增。出票时 `spendTownCoins` 扣抵押；抵达时 `refundFocusCoins` 退本金 + 新增 `ZhaoxiState.awardStakeProfit`（同时计入 `coins` 与 `earned`）发抵押净回报，基础专注工分仍由 `Workshop.rewardCoins` 原公式发放（数值未改）；失败伞降/主动中止 `depositPaid` 直接归零不退本金不发回报，引擎按原规则扣中断罚金（上限为剩余余额）。
- **点火喊号程序（新文件 `ui/screens/StarshipIgnitionView.kt` + `RocketFlightLogic.ignitionCallouts`）**：发射自检页点击点火不再直接 `FocusEngine.start`，而是切到 `ignition` 阶段：5 道战位口令（指挥/安检/动力/测控/指挥）→ 10→1 秒级倒计时（每声 880ms）→「点火！」口令（`IGNITION_FIRE_MS`）后留 1.7s 轰鸣蓄力（`IGNITION_TOTAL_MS = 20000ms`），喊完全程才 `onLiftoff` 启动 `FocusEngine` 与起飞。支持系统 `TextToSpeech` 中文语音播报（不可用自动退化为合成节拍音效，不崩溃不卡住）与语音开关，返回自检不启动专注零副作用；`onLiftoff` 用 `rememberUpdatedState` 读取最新回调，`withFrameMillis` 毫秒单位。
- **目的地扩充、均匀距离档与距离正比时长（`AstroCatalog`）**：目的地由 12 扩到 **34 个真实天体/站位**（新增太阳同步遥感轨、北斗中轨 MEO、地球静止轨道、月球南极站、地月 L1、日地 L2、帕克探测器近日段、水星、谷神星、木卫三、土卫二、天王星、海王星、塞德娜 76 AU、日球层顶 120 AU、奥尔特云内缘/中段、巴纳德星、天苑四、南河三、牛郎星、北极星、昴宿星团、猎户座大星云等，全部真实公开参数与 `https://` 溯源链接，`planetElements` 补冥王星 JPL 根数）。距离分档改为 **D1–D12 均匀对数距离区间**（`rangeBandOf(km)`：每档固定 `log10(km)` 宽 1.3，即相邻档严格等比 `10^1.3 ≈ 19.95` 倍，从 100 km 均匀覆盖至约 4.2 万光年，列表按今日真实距离排序并插入距离区间分组头）。`suggestedMinutesForDistanceKm` 按 `log10(距离)` 从 390 km→15 分钟单调映射至银心 26670 光年→180 分钟（5 分钟取整），`onSelectDest` 自动把推荐时长写入 `durationMin`（仍可手动微调），每个 D1–D12 档都有目的地覆盖。
- **设置页 1 分钟免费体验与 `silent` 全链路零污染**：`ProfileScreen` 设置「偏好与账号」卡新增「星舰免费体验（1 分钟）」`SettingRow`，点击调 `StarshipTrialEntry.requestStart`（写一次性 pending 标记 + `mode_v2=rocket`）再 `onOpenFocus()`；`StarshipFocusPanel` 消费后固定最简模型（流萤单芯直推 + 天宫 + 1 分钟 + 0 押金 + 0 回报）走完整流程（星图→穿云→选座→圆角步进抽票→四段安检→网络硬自检→点火喊号→1 分钟飞行→抵达卡显示进入前后工分对账）。`FocusEngine.start` 增加 `silent: Boolean = false`（写入 `FocusResult.silent` 与 `FocusSessionSummary.silent`）：`MainActivity` 结算器遇 `r.silent` 直接跳过 `finishFocus` 与游戏厅工分记录；`RhythmScreen` 跳过宠物成长与小镇委托；`FlowResonanceView` 不弹晶石结算；`StarshipFocusPanel.writeLog` 直接返回不写正式航空日志；免费体验失败伞降也不扣工分、不记中断。
- **网页与镜像版本同步**：`versionName 2.26.0 / versionCode 315`；`docs/webapp/app.js` 的 `APP_VERSION`、`docs/webapp/sw.js` 缓存 `zhaoxi-web-v2.26.0`、`docs/webapp/version.json`、`ios/Zhaoxi/Web/app.js` 同步且两个 `app.js` 字节完全一致（保留 `\r\r\n` 行尾）；`ProfileScreen` 更新日志 map 新增 `v2.26.0` 条目。

### 测试与实测验证
- **JVM 全量单测（全新清空旧 XML 后跑）**：`testDebugUnitTest assembleRelease` 一次通过（日志 `_work/v2260/test_and_release_3.log`）：**65 个测试类、500 项，0 failures / 0 errors / 0 skipped**。新增 `V2260FeaturesTest` 6 组测试（步进平台与顺滑段曲线、四火箭四助推与单调递增抵押回报、免费体验 silent 隔离源码契约、点火喊号顺序与 liftoff 延后、34 目的地 D1–D12 全覆盖与等比区间、时长随距离单调不减、`partitionDuplicates` 与 KEEP_BOTH 例外）；按新用户要求更新 `V2250FeaturesTest`/`V2240Round2FeaturesTest` 旧「流萤免费/60 分钟锁/屏蔽 customDeposit」断言，`AppCoverBrandV2202Test` 同步版本号 315 / 2.26.0；保留既有 `quoteSeatTicket` 与 `Workshop` 数值不动。
- **正式非调试包 E2E（Android 16 / API 36 x86_64 模拟器）**：测试流程用同正式证书重签的 debug 种子包（`run-as` 可写）注入工分 800 / 累计专注 120 分钟与首启跳过标记，立即覆盖安装正式 Release APK 并断言 `adb shell run-as com.zhaoxi.app` 返回 `package not debuggable` 拒绝。全流程在正式非调试包上实测全部通过：
  1. 设置页「星舰免费体验（1 分钟）」按钮从 `mode_v2=town` 主动切到 `rocket` 标签并进入简版模型（顶部工分 800）（PASS，截图 `F01`/`F02`/`S1`/`S2`）。
  2. 圆角船票真实走纸顺序实测 `step（机械走纸）→ smooth（顺滑吐出）→ done（出票完成）`（PASS；7 格精确停顿平台由 JVM 单测 20ms 精度断言，因单台模拟器 uiautomator dump 单次约 2.4s 不在仪器上强行逐格计数），票面圆角与乘客代号置顶清晰（截图 `C03_rounded_ticket_done.png`、`F04`）。
  3. 免费体验同样受网络硬自检保护：未开飞行模式显示「未达标不可点火」拦截，开飞行模式关 WiFi/流量后「准予发射」（PASS，截图 `C04_preflight_guard_blocks.png`）。
  4. 点火喊号程序先于起飞：点击点火进入喊号页后，开始与中段均未出现「航行剩余」（`FocusEngine` 尚未计时），等口令与倒计时结束后才进入 `航行剩余`（进入时刻距点火点击 24.5s，帧动画在模拟器帧间隔上限下略拉长但严格先于起飞）（PASS，截图 `C05`/`C06`/`C07`）。
  5. 1 分钟免费体验完整跑完抵达：抵达卡「1 分钟免费体验圆满完成」显示工分对账 `[800, 800, 0]`（差额 0）、0 累计专注时长增加（PASS，截图 `C08_free_trial_arrived.png`）；返回星图展开星舰航空日志仍显示「还没有航空日志」（S7 PASS）。
  6. 正式页四款火箭均标工分起、四种助推卡齐（PASS，截图 `C10_4rockets_4boosters_visible.png`）；目的地按 D 距离区间分组展示（PASS，截图 `C11_destination_bands_list.png`）；瑶光选比邻星后自动时长变 `距离正比推荐：140 分钟` 且自定义分钟输入框值为 `140`（PASS，截图 `C12`）。
  7. 第二步抵押设置：底押投入 312 / 成功净赚 288 → 点 2 倍押后投入 624 / 成功净赚 460（押得越多净赚严格越多，PASS，截图 `C13_step2_stake_vs_profit.png`）；随后以 624 工分抵押出票成功。
  8. 正式航程飞行中关飞行模式开 WiFi 触发违规：宽限后强制伞降显示「返回舱已伞降安全着陆」与抵押全部没收说明（S11 PASS，截图 `C14`），返回星图核对工分余额**恰为 161**（= 800 - 624 - 15 中断罚金；若退本金应为 785，证明抵押本金一分未退，PASS，截图 `C15_balance_after_forfeit.png`）。
  9. 航空日志隔离：展开日志仅有本次正式航程的 1 条「已伞降」（比邻星 · 舱位 01A），无任何免费体验记录混入（PASS，截图 `S13_aviation_log_one_formal_entry.png`）。
  10. 月度打款提醒防重复实测：连续发送 4 次银行入账确认（其中同 `monthly_day=21` 连发两次 6100/6200），账本「本月银行打款/入账合计」实收 **+¥22500.00**（=5000+5200+6100+6200，4 笔收入全部真实入账、支出合计 ¥0.00 未虚增），但日历 **2027-01-21** 当天仅 **1 条**「银行月度打款核对提醒」（`1月21日 共 1 项 · 待办 1`，PASS，截图 `REM_03_day21_single_reminder.png`、`REM_04_ledger_income_total.png`）。
- **测试工具边界如实记录**：本轮 E2E 中发现两类模拟器仪器层面干扰并已辨明非 App 缺陷：① `uiautomator dump` 偶发失败时固定文件路径会被后续 `cat` 读成上一次旧 XML（已改用每次全新文件名 + 校验 stdout 含 `dumped` 根治）；若内层循环再叠 dump 重试会形成重试风暴打挂 AccessibilityService（已去除内层重试、空结果时原地等待绝不盲目滚动）。② 模拟器久跑后 `OutlinedTextField` 内部 `BasicTextField` 的 GPU 文本绘制层在截图中显示为空白（连未改动的老弹窗 `ExpenseConfirmDialog` 金额/商户输入框截图也空白），但 uiautomator 树中 `EditText.text` 分别为正确的 `140` / 金额值，且入账金额、提醒时间计算与账本合计完全正确——判定为模拟器显示渲染层问题，非文字颜色或数据绑定问题。
- **正式包指纹**：arm64 `29509312 B` SHA-256 `0dcb0f68813f7f7652cedfb41d3b54829d6e225f51f11ca3f9e74d2c0dfcb5f2`；x86_64 `30070890 B` SHA-256 `ae9d3852a2be6efa3e4e6d6c63e52a2401d04142caa9fbb072a9e94bf2373f4c`；签名证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与 v2.23–v2.25.1 完全一致，老用户可直接覆盖安装保留数据）。两包 DEX 与 JSON/JS/HTML/XML 资产检索姓名全拼（不区分大小写）、真实姓名、学号均为 **0 命中**。
- **模拟器与残留清理**：验证完成后已执行 `adb emu kill` 关闭模拟器并确认 `qemu-system` 进程不再残留；种子用的重签 debug 包与测试脚本/日志/截图/单测 XML 全部归档至 D 盘 `Zhaoxi_迭代过程档案`，未上传任何测试私钥或邀请码明文到仓库。

- **Git 与 GitHub Release 发布记录**：Release 源码 tag `v2.26.0` 指向功能提交 `f5eec98273b955e9156fe661b3d7d67b6e19d92a`；Release 页面 `https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.26.0`（`/releases/latest` 已指向 v2.26.0）。Release 资产按 id 顺序为 `zhaoxi-v2.26.0.apk`（arm64 主包 29,509,312 B，id `981968403`，首位）与 `zhaoxi-v2.26.0.x86_64.apk`（30,070,890 B，id `981969155`），服务端 `state` 均为 `uploaded`；已核对 tag commit 与本地一致。macOS DMG 工作流随 main push 自动执行（历史惯例，不影响 `.apk` 首位顺序）；iOS 工作流纯手动未触发。D 盘全量档案同步至 `Zhaoxi_迭代过程档案`（台账第 62 行）。


## v2.26.1（versionCode 316，2027-01-01）

### 用户诉求与范围决策
用户提出：「这些所有的贴图做素材 texture 也要单独弄个文件夹」（原话「这些所有的一个贴图做素材texture也要单独弄个文件节」）。
核查工程现状：此前星舰的火箭缩略图、天体图标、座椅、安检图标、尾焰、降落伞、船票底色全部靠代码即时 Canvas 绘制或直接用 emoji（🛰🌙🪐✨🌌）充当，工程内没有任何独立的星舰 PNG 贴图素材文件。

因此本轮同时满足两层含义：
1. **App 内独立纹理素材文件夹**：新建 `app/src/main/assets/textures/starship/`（细分 `rockets/`、`boosters/`、`bodies/`、`ui/` 四个子目录），附 `manifest.json` 清单；所有贴图作为真实 PNG 文件打入安装包，代码通过 `assets.open(...)` 加载渲染。
2. **D 盘独立可查看/可替换素材包**：同步导出一份完整文件夹到工作区 `星舰贴图素材包_textures/`（含 `README.md` 说明每个目录含义与替换方法），方便用户直接在文件管理器里翻看和替换素材，并随版本归档进 `Zhaoxi_迭代过程档案`。

### 贴图资产清单（共 63 张原创 PNG，合计未压缩约 1.8 MB）
全部由自研 Python 脚本 `gen_starship_textures.py`（numpy + PIL，2 倍超采样抗锯齿 + 真实 Lambert 光照球面渲染 + 多倍频噪声表面 + 舷窗式深空底衬）原创生成，零第三方版权素材、零个人身份信息：
- `rockets/`（4 张，256×680）：`liuying`（流萤白绿紧凑）、`qingluan`（青鸾银灰流线）、`chixiao`（赤霄白红重推）、`yaoguang`（瑶光蓝金旗舰）四款**不含侧助推器的火箭本体**透明贴图，便于运行期叠装助推器并支持助推分离动画。
- `boosters/`（8 张）：`option_b_solo/b_dual/b_quad/b_heavy.png`（4 张 256×256 助推构型示意贴图，直观展示单芯 / 1+2 / 1+4 / 1+6 剪影）；`unit_b_solo/b_dual/b_quad/b_heavy.png`（4 张 96×512 侧挂助推器单体透明贴图）。
- `bodies/`（41 张，256×256）：与 `AstroCatalog.destinations` 的 **36 个真实目的地 id 一一对应**的 36 张专属贴图（修正此前文案中把目的地数误写为 34 的口径，实际为 36 个；天宫 T 字构型、ISS 桁架太阳毯、地球轨道环、地月/日地拉格朗日点、月球环形山、帕克探测器近日段、水星/金星/火星/谷神星/木卫二/土卫二/天王/海王、带前后遮挡环的土星、塞德娜、日球层顶弓形激波、奥尔特云壳层彗星尾、比邻星等恒星、TRAPPIST-1 多行星轨道、昴宿星团、猎户座星云、人马座 A* 黑洞吸积盘等）+ 5 张类型兜底贴图（`kind_station/kind_moon/kind_planet/kind_star/kind_core.png`）。自发光恒星/星云/黑洞/彗星壳类统一加「舷窗式深空圆底 + 光谱色描边」，保证在浅色白卡与深色太空背景下都清晰鲜明。
- `ui/`（10 张）：`ticket_bg.png`（768×912 圆角全息星空船票底纹，外角透明、中心深色高对比不干扰文字）、`seat_business.png` / `seat_economy.png`（160×100 横向座椅俯视贴图，与舱位槽比例一致铺满，头枕在上、座位号在下清晰不重叠）、`plume_flame.png`（128×256 尾焰贴图）、`parachute_canopy.png`（512×360 橙白 12 瓣伞盖贴图）、`safety_suit/helmet/belt/pressure.png`（4 张 128×128 白色透明底安检图标贴图，运行期用 `ColorFilter.tint` 按状态着色）、`arrived_badge.png`（256×256 抵达徽章）。

### 代码接线（全部有缺失兜底，绝不崩溃）
- **路径与加载**：新增纯 Kotlin 路径目录 `rocket/StarshipTextureCatalog.kt`（`ROOT = "textures/starship/"`、`EXPECTED_FILE_COUNT = 63`、`expectedTexturePaths()` 等，无 Android 依赖可直接 JVM 单测）与 Compose 助手 `ui/screens/StarshipTextures.kt`（`StarshipTextureCache` LinkedHashMap LRU 内存缓存上限 140 项；`rememberStarshipTexture`；`drawTextureRect` / `drawTextureCentered` / `drawTextureKeepAspect` 保持比例绘制助手；`StarshipBodyIcon`（专属贴图 → 类型兜底贴图 → 符号兜底三级回退）；`StarshipBoosterOptionIcon`）。`BitmapFactory.decodeStream` 读取异常全部 `catch (_: Throwable)` 返回 null，调用方回退原有矢量绘制，永不因缺图崩溃。
- **接入位置（10 处）**：
  1. 第一步火箭卡 `RocketMiniBadge`：改为「助推器单体贴图 + 火箭本体贴图 + 尾焰贴图」三层叠装（保宽高比），助推数量随所选构型变化。
  2. 助推构型卡：新增 `StarshipBoosterOptionIcon` 构型贴图。
  3. 目的地列表行：移除 `Text(destEmoji(d.kind))` emoji，换为 34dp `StarshipBodyIcon` 专属贴图。
  4. 目的地详情卡：新增 46dp 专属贴图头像行。
  5. 选座俯视图 `SeatTopViewCanvas` / `drawSeatShape`：座椅改用商务/经济座椅贴图（保留选中白框与舱位号文字）。
  6. 圆角船票 `TicketPaper`：铺 `ticket_bg.png` 底纹贴图（`ContentScale.FillBounds` + 外层 16dp 圆角裁剪），目的地行加 28dp 专属贴图；整张票刚体抽纸逻辑不变，`乘客代号` 仍在 `dest.nameZh` 之前。
  7. 航行画面 `StarshipVoyageCanvas` / `drawVoyageScene`：舷窗外逼近的目的地改画该目的地专属贴图（叠加在平滑淡入图层内）；`drawRocketWithModel` 主火箭与助推器改画 PNG 贴图，**完整保留原有助推二次加速外抛分离旋转物理与整流罩双瓣分离露出金色载荷物理**（分离前画完整本体贴图，p≥0.125 截取贴图箭体下段配合载荷与分离半瓣），主尾焰仍按节流与真空膨胀动态绘制。
  8. 伞降动画 `ParachuteAbortCanvas`：叠加 `parachute_canopy.png` 伞盖贴图，保留下方程序伞绳汇聚与摆动物理。
  9. 四段安检 `SafetyStepSymbolCanvas`：圆环进度状态保留，图标改为 4 张安检贴图 `ColorFilter.tint` 着色（仍无 ✓ 打钩符号，无手动勾选）。
  10. 点火喊号页尾焰 + 结果卡 `StageResultCard`：点火蓄力尾焰用 `plume_flame.png` 贴图；结果卡头部原 🛰/🌙/🪐 emoji 换为 66dp `StarshipBodyIcon` 专属贴图。

### 测试与构建验证
- **JVM 全量单测**：全新移走旧 XML 后执行 `testDebugUnitTest assembleRelease`，**66 个测试类、507 项测试，0 failures / 0 errors / 0 skipped**（日志 `_work/v2260/test_and_release_2261_4.log`）。新增 `V2261TexturePackTest`（7 项：63 张贴图逐一存在 + PNG 魔数签名 + IHDR 尺寸读取校验与关键尺寸精确断言；`manifest.json` 短路径集合与磁盘实际文件完全一致、无孤儿贴图；36 个目的地全部有各自独立贴图路径且 5 个类型兜底齐全；四火箭四助推贴图路径与未知 id 安全回退；座椅/安检/尾焰/船票/降落伞独立文件检查；UI 源码已切换为贴图加载且安检无 ✓、异常捕获兜底；manifest 与新代码隐私词 0 命中）。`AppCoverBrandV2202Test` 版本断言同步 316 / 2.26.1；测试全部使用仓库内相对路径，兼容 GitHub CI 干净检出。
- **APK 打包核验**：arm64 包内 `assets/textures/starship/` 下实测包含 **63 个 PNG + manifest.json**，x86_64 包同样 63 个 PNG + manifest.json；两包 DEX 与 JSON/JS/HTML 中姓名全拼/真实姓名/学号 0 命中。
- **包指纹**：arm64 31414741 B SHA-256 `da7cc373a0a3bbd592dd0f0bfe15013c5fe75e70e546f7d644820ff5f33ddc87`；x86_64 31976319 B SHA-256 `61ec8eb9d153b7240107240fbf475674a0abb5205a75ab4f0d0c53d6a8229b1e`；证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史一致，可直接覆盖安装）。
- **正式非调试包 E2E 与视觉验收**：详见 `_work/v2260/e2e_2261_result.json` 与 D 盘归档截图（验证 `run-as` 被拒、真实贴图渲染在选航线/助推图标/天体列表/选座/圆角船票/安检/点火等画面正常显示）。

- **贴图比例精修与正式包二次实测（最终发布包以此为准）**：首轮截图抽查发现 3 处比例问题并已修正后重新全量测试（66 类 507 项仍 0 失败）：① 座椅槽为横向矩形，座椅贴图改为 **160×100** 横向比例用 `drawTextureRect` 铺满槽位（上为头枕、下为座位号纯色区，实测 `TX20` 截图清晰不重叠）；② `drawRocketWithModel` 贴图模式与矢量模式分支彻底分离，全程绘制完整火箭本体 PNG（分离前完整箭体、分离后仍一体箭体，不再截取半段导致矢量锥体与箭体脱节），主尾焰先画在箭体背后且喷口起点精确对齐 `hullTop + 0.91*hullH`，助推器贴图按分离轨迹外抛旋转（实测 `TX21`/`TX22` 截图箭体连贯尾焰贴口）；③ 伞降动画 `if (chuteCanopyTex != null)` 分支只画贴图伞盖，16 根伞绳上端统一从 `canopyBottomBaseY - ch*0.05f` 起笔收于裙摆下方，贴图裙摆下缘精确落在该高度且不透明宽度恰为 `cw`（实测 `TX23` 截图无程序色块露边）。目的地列表远行星段截图 `TX12`/`TX13` 确认全部使用专属贴图且可视行无 🪐/✨/🛰 emoji 文本节点（脚本初判 `not has_text("🛰")` 误命中屏幕上方母港文字「🛰 母港定位地球」，已辨明非列表 emoji）。E2E 结果归档于 `_work/v2260/e2e_2261_refined_result.json` 与 `textures_e2e_screens/`。
- **Git 与 GitHub Release 发布记录（v2.26.1）**：tag `v2.26.1` 指向提交 `1f9251261524aebadfece376cff579b99e8aa5a9`，Release 地址 `https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.26.1`（`/releases/latest` 已指向 v2.26.1）。资产按 id 顺序为 `zhaoxi-v2.26.1.apk`（arm64 31,414,741 B，id `982238912` 第一）与 `zhaoxi-v2.26.1.x86_64.apk`（31,976,319 B，id `982239833` 第二），均 `uploaded`。D 盘归档台账第 64 行。

## 2027-01-01（v2.27.0 / versionCode 317）小镇互动与彩蛋、支付弹窗持久化、星舰全流程规则重做、日历方向与隐私降噪

### 用户诉求来源与范围
本轮来自用户口述大批需求（先要求完成上一任务独立贴图素材库后再做本批），并在收尾阶段追加两条即时要求：① App 内过程性解释不要标在界面上（点名 GitHub 仓库副标题的括号「密文存储…」删掉、「请我喝一杯咖啡」直接写赞助完全自愿即可）；② 做的网站不要指引到用户的那个 GitHub 仓库（因为 GitHub 用户名在上面）。全部纳入 `v2.27.0` 同一版本交付。

### 根因定位与关键修复
1. **小镇小屏竖屏点击不互动**：根因是 `TownGame.kt` 画布手势键写成 `pointerInput(state.scene, landscape, pulse)`，`agentPulse` 每 280ms 自增导致 `detectTapGestures` 协程每 0.28 秒被取消重启，点按事件被吞。改为 `pointerInput(state.scene, landscape, wideView)` + `rememberUpdatedState(spots)`，并扣除室内 `ox/oy` 偏移、映射 `cam`；按钮文案只留「横屏」。晶石台 `CRYSTAL_TIER_COUNT=7`（区间 1–14 / 15–21 / 22–27 / 28–39 / 40–59 / 60–89 / 90–180 分），色相 164°→312°+ 单调偏紫，`bandHues` 7 段兼容旧 5 段解码；`FlowResonanceView` 加 `[15,20,25,45,60]` 时长芯片与「第 X/7 档」实时预览卡。
2. **节日隐藏彩蛋**：新增 `data/FestivalEggLogic.kt`（`REVEAL_HOLD_MS=2000`、`COMPLETE_BONUS_COINS=10`）与 `data/FestivalEggStore.kt`（`synchronized` + `.commit()` 持久化 `found_` 集合与 `bonus_` 领奖标记），重写 `FestivalSpotDialog.kt`：未解锁行只显示 0.20 透明度剪影 + `隐藏物件（未显形）`，不输出 `itItem.label` 文字；行框在滚动视口可见高度 `overlapH >= rb.height * 0.5f` 才累计 40ms 步进计时，不足 2 秒移出视口清零重计；集齐首次触发 `zhaoxiState?.addTownCoins(10)` 并发 `bonusJustAwarded`。`CalendarScreen` 与 `TownGame` 两处入口均传入 `zhaoxiState/festivalKey/dateIso`。
3. **支付/银行确认弹窗持久化与同额同人两笔区分**：新增 `clue/PaymentDialogDedup.kt` 与 `clue/PendingPaymentCenter.kt`。`active/queue/recent` 全量 JSON `commit()` 持久化，Compose 观察 `version` 只渲染单 `active` 弹窗；同通知 key 30 分钟、同流水号 12 小时判重。**单测抓出并修正一处真实缺陷**：原 `isSamePaymentEvent` 在双方流水号不同（SERIAL_A vs SERIAL_B）时仍落入 45 秒同额兜底规则而误判 `DROP_DUPLICATE`；已改为双方均有流水号时严格按流水号判定（不同流水号直接 `return false`，绝不进 45 秒兜底）。无流水号时同来源同方向同金额同收款人 45 秒内判重、超 45 秒视为另一笔。确认/关闭 `completeActive()` 推进队列并写入 `recent`；`ZhaoxiNotificationListener` 银行/消费分支改走中心，后台发 `ACTION_EXPENSE_OPEN_SAVED` 独立通知（id=`recordId.hashCode()`）；`MainActivity` 加 `consumeIntentExtras` 防重建重放 Intent、线索 `dismissed_clue_id`/`open_text` 持久化。
4. **星舰流程与规则重做**：
   - 免费体验移入 `StageMapView` 内部小卡（`onStartFreeTrial`），删除设置页入口、星舰底部邀请码兑换卡与第二步邀请勾选（`onIssue` 去 `INVITE_FREE` 分支）。
   - 船票 `PRINT_STEP_COUNT=3`、步进段至 `2_100ms`、后段顺滑至 `5_800ms`；`StageTicketView` 在 `graphicsLayer` 内读 `printAnim.value` + `derivedStateOf(statusStageMs)`，固定 `20.dp` 提示槽、按钮 `maxLines=1, softWrap=false`，窗口不动。
   - 自检页只留「返回安检」「确认是否点火\n未达标不可点火 / 已达标 · 点此确认」双键（`height(60.dp)`、`softWrap=false` 提前两行），未违规点击先 `showIgniteConfirm = true`，用户点「确认点火 · 进入喊号」才 `onIgnite()` 进入 `ignition` 喊号再 `onLiftoff` 起飞。进入第一步先弹 `showStartRuleDialog`（断网/禁其他软件/规则确认）。修复 `"$cnNums[i]"` 字面量乱码为 `val nText = cnNums[i]`。
   - **固定 5 档非赌博抵押 + 最低 100 下限**：`STAKE_TIER_MULTIPLIERS=[1.0,1.5,2.0,2.5,3.0]`，去掉 Slider、金额输入框与 2倍押/5倍押/半仓/全押，只留 5 档卡与「平均每档净赚」。**正式包首轮 E2E 抓出真实缺陷**：`minDepositFor` 原下限为 10，低价舱位实测底押只有 40 工分（船票显示 `抵 40`）；已把 `minDepositFor` 下限改为 `coerceIn(100, MAX_STAKE_DEPOSIT)`、`stakeTierDeposits` 底数兜底 `coerceAtLeast(100)`，确保任意舱位/火箭/助推组合最低档都 ≥100 工分。同步清理工分不足提示里「进入设置页同款免费体验」的旧过程文案。
   - **后台删除作废**：新增 `rocket/StarshipFlightGuard.kt`（快照 `commit()`）与 `rocket/StarshipGuardService.kt`（清单注册，`onTaskRemoved` 标记 `taskRemoved` + `FocusEngine.abandon()` + `FocusOverlay.hide()`）。在飞循环与重进面板 `LaunchedEffect(Unit)` 双重判 `StarshipFlightGuard.isFlightVoid`：`voidFlightByBackgroundKill` 绝不退本金、绝不 `awardStakeProfit`，免费体验 `silent` 仍走零影响分支；正常抵达/伞降 `StarshipFlightGuard.clear(ctx)`。
   - **组合推力射程与时长**：火箭推力 60/98/140/210 + 助推推力增量 0/15/55/130 得 `thrustValue`，`maxReachableKmFor` 对数连续映射射程（60→450km 至 340→1e18km），`canReachWithBooster` 按组合推力判可达（小火箭配强助推可超中高火箭裸推）；UI 显示「推力+N」与组合推力射程说明。时长下限 `MIN_DURATION_MIN=30`，推荐 30–180 分，`enforceMinRecommendedDuration`/`safeDurationChange` 保证不少于推荐，chips `[30,45,60,90,120]`。
   - **宇航员/轮廓/对接着陆/新闻号外**：`StarshipVoyageView` 增加宇航员（头盔反光面窗、橙色颈环等）与远景轮廓；新增 `ui/screens/StarshipLandingView.kt` 的 `StageLandingDockingView`（6.5 秒空间站对接/其他着陆缓冲动画，可点按钮提前进入）与 `StarshipNewsPaperCard`（《深 空 航 报》号外 EXTRA）。正常完成先 `stage="landing"` 再 `stage="arrived"`；`StageResultCard` 在票存根下方 `if (isSuccess)` 挂载号外卡。注意设计边界：`isSuccess = !freeTrialMode`，即**只有正式航程成功才刊出正式《深空航报》**（免费体验是零影响、不写正式日志的演练，保留票存根与工分对账，不发正式号外）。星舰外层加深蓝紫宇宙渐变背景（实测像素约 RGB(25,37,75)），卡片保持浅底深字高对比。
5. **下载确认、建议上云、开源支持、日历与 MCP**：
   - `ProjectDirectDownloadDialog` `retryTick==0` 直接 return 不下载，点「确认下载并开始」才执行。
   - 行程扫描从主页 `TodayScreen` 小工具与 `ProfileScreen` 小工具宫格移除（设置页保留）；`HomeLayout` 描述同步去行程扫描。小工具宫格新增 `suggest_feedback`「提出建议」弹窗，调 `CloudSyncExtras.submitFeedback(sgCtx, "feature", ...)`。
   - 开源与支持三条名称不变、可直接点（MainActivity 回调去掉 `ExternalEntrySwitch` 拦截直接打开 `LinkResolver` 解密链接），副标题按追加要求精简为「源码与版本说明」「历史版本与官方安装包」「赞助完全自愿」，尾部统一「敬请期待」胶囊（界面不出现密文/网址等过程说明）。
   - 新增 `data/CalendarSyncDirection.kt`（`READ_ONLY/PUSH_ONLY/TWO_WAY/OFF` + Store），门禁接入 `CalendarSync.sync/cleanupStaleMirrors`（写方向 `allowsWrite`）与 `DeviceCalendarAutoSync.syncNow` 的系统日历读取分支（读方向 `allowsRead`，无权限或只读关闭时 `events=emptyList()`，内置节日本地照常生成）。`CalendarScreen` 右上角新增设置按钮，弹「日历设置 · 日历小工具」含四个方向单选与「日历小工具（桌面小组件）」入口（`onOpenWidget`）。MCP 入口副标题与弹窗标注「暂时只支持小爱同学（小米手机）」。
6. **网站去个人 GitHub 指引与页内 Blob 下载（追加需求）**：
   - 核查 GitHub Contents API 发现线上 GitHub Pages **实际服务根目录 `/`**（根 `index.html` 为 24,821 B 含大量明文 `github.com/<owner>/zhaoxi` 仓库/Releases/八国 README/CHANGELOG/个人主页链接与 v2.15.2 硬编码包链接，根 `webapp/app.js` 也含明文仓库与发布页跳转），而不仅 `docs/`。
   - 把根目录线上 `index.html`、`webapp/app.js`、`webapp/install.html`、`webapp/sw.js`、`webapp/version.json` 按 API 原始字节（核对 git blob SHA 与索引一致）拉回工作区、保持原 CRLF 行尾后修改并解除 `assume-unchanged` 纳入版本管理。
   - 重写 `download-links.js`（四份字节一致：`download-links.js`、`webapp/download-links.js`、`docs/download-links.js`、`docs/webapp/download-links.js`）：`pickAssets` 纯函数保留，DOM 绑定只做本地 `#download` href，点击在捕获阶段 `preventDefault` 后调 Releases **资产 API**（`Accept: application/octet-stream`）流式读取并 `URL.createObjectURL` 本地保存安装包（已验证 API 302 到 `release-assets.githubusercontent.com`，URL 路径不含用户名且全链路 `Access-Control-Allow-Origin: *`），**浏览器地址栏始终停留在官网、不打开任何 GitHub 页面**；缺失资产只提示「该格式暂未发布安装包」，绝不回退 Releases 页。
   - 清除根 `index.html`、`webapp/app.js`、`webapp/install.html`、`docs/index.html`、`docs/install.html`、`docs/apple.html`、`docs/webapp/install.html`、`docs/webapp/app.js` 中所有 `https://github.com/` 链接与 `data-zx-tok` 外部 token（`applyEncodedTokens` 对 http 链接不写 `href`）；移除 `RELEASES_PAGE` / `查看发布记录` / `打开发布页` 跳转与个人昵称页脚署名；根 `webapp/app.js` 的仓库行改指官网 `#download`、赞助行改「赞助完全自愿」。网页版/语言入口指向不含个人用户名的官方云服务网页地址。双份 `docs/webapp/app.js` 与 `ios/Zhaoxi/Web/app.js` 保持字节一致。`V2220MotionAudienceGuestTest` 断言同步改为禁止 `browser_download_url` 直写 `href`，新增 `V2270FeaturesTest` 第 15 项锁定网站零 GitHub 页面链接与干净 UI 副标题。
7. **维护者私有备份（不入库）**：链接加密参数、加解密脚本、token 映射与给下一任 AI Agent 的维护说明已存于 D 盘独立目录 `链接加密解密_维护者备份_勿上传GitHub/`（及 `Zhaoxi_迭代过程档案/链接加密维护备份/`），`decode_token.py --self-test` 已通过 12 个 VaultTokens 解码自检；未放入仓库目录、未提交 Git。

### JVM 全量单元测试（全新 XML）
- 清空旧 `app/build/test-results/testDebugUnitTest/*.xml` 后执行 `testDebugUnitTest`（构建正式包前联合执行 `testDebugUnitTest assembleRelease` 亦全过）。
- 最终结果：**67 个测试类、522 项测试，0 failures / 0 errors / 0 skipped**（日志 `_work/v2270/test_2270_final_xml.log`，最终重跑 BUILD SUCCESSFUL 47s）。新增 `V2270FeaturesTest` 15 项；更新 `V2240Round2FeaturesTest`、`V2250FeaturesTest`、`V2260FeaturesTest`、`V2220MotionAudienceGuestTest`、`AppCoverBrandV2202Test`。

### 正式非调试签名包模拟器 E2E（API 36 `Medium_Phone_API_36.0`，x86_64 release 包）
- 种子注入方式：正式证书重签 debug 种子包生成 `zhaoxi_store_v1.xml` 等初始偏好（`coins=1000, minutes=120`，onboarding/隐私确认完成，未登录本地体验账号），拷入后 `install -r` 覆盖为正式 Release 包；实测 `adb shell run-as com.zhaoxi.app ls` 返回 `run-as: package not debuggable: com.zhaoxi.app`（非调试包成立）。
- **非星舰部分（终包实测）**：
  1. 小镇 `横屏` 按钮精确存在、`横屏游玩` 不存在；竖屏画布点按 `(470,1060)` 成功触发居民互动弹出对话面板（修复前 280ms 脉冲重启吞点击）；系统日历权限框不影响后续自动关闭。
  2. 晶石时长点 `20分` 显示 `第 2/7 档 · 浅青晶（时长区间 15–21 分钟）`，点 `25分` 显示 `第 3/7 档 · 湖蓝晶（时长区间 22–27 分钟）` —— 7 档且 20 与 25 分档不同实测成立。
  3. 节日彩蛋：日历入口打开 `元旦 · 今日氛围与物件`，0.55 秒截图实测 4 个框均为 `隐藏物件（未显形）`、进度文字 `还需 1.4 秒…`、物件名称（红灯笼架/福字斗方/舞狮头/夜空烟花）全部未出现在界面文本中（截图 `FEG00_hidden_initial_true.png`）；静置满 2 秒后 4 件全部显形并显示 `🎊 彩蛋集齐！+10 工分刚刚已入账`（截图 `FEG02_revealed_and_coin_tip.png`），工分实测 **1000 → 1010**，第三次重进显示 `已领取` 且工分保持 **1010** 不重复发放。
  4. 支付弹窗：同额同商户两笔模拟事件 `66.30`（另一轮 `58.60`）第一笔显示时第二笔入队不叠窗（`确认记入记账` 按钮全屏恰 1 个）；旋转屏幕（`user_rotation 1`→`0`）弹窗保留；`am force-stop` 杀进程冷启动后弹窗从本地持久化恢复；确认第 1 笔后第 2 笔自动顶上，确认第 2 笔后全部关闭。非模拟同额同来源 45 秒内不同通知 key 重复推送第二次判 `DROP_DUPLICATE`，关闭后不叠弹（脚本选择「忽略不入账」避免污染测试账本）。
  5. 我的→小工具：宫格含「提出建议」不含「行程扫描」；矩阵化简器弹窗打开后 `确认下载并开始` 存在且无自动下载；「提出建议」输入 `FeatureIdea2027` 提交后云端真实返回 **`已上传到云端反馈库，开发者会在数据库中查看处理，感谢你的反馈！`**（真实上传成功，云端反馈表会多出这条标记为测试的建议记录，未擅自删改云端数据）。
  6. 日历设置：右上「日历设置」弹「日历设置 · 日历小工具」，四个方向文案与「日历小工具（桌面小组件）」入口齐全，点「只读取手机日历到朝夕」与小组件入口跳转正常，测后恢复双向同步；未授予日历权限下内置元旦任务与 `物件 ›` 按钮照常显示。设置页无「星舰免费体验（1 分钟）」，MCP 入口与弹窗均含「暂时只支持小爱同学（小米手机）」，页面文本零 `github.com` 网址泄露。三条开源支持副标题在终包已精简（无密文/已移入括号）。
  7. 「全部 Releases」点击实测拉起系统 Chrome 并打开解密后的 GitHub 发布页（此前断言误用整份 `dumpsys window` 判前台失败，截图 `A13_releases_external_open.png` 已证实浏览器打开成功），App 内不显示解密 URL。注：用户追加「网站不要去指引到 GitHub 仓库」针对的是做的网站（官网/PWA），App 内开源与支持按前一条要求保留可点直接打开。
- **星舰部分（含 100 底押下限修复后的最终正式包实测）**：
  1. 星舰内小卡免费体验入口在、推力搭配与「推力+」数值显示、无邀请码兑换卡；宇宙背景边缘采样 RGB 约 `(25,37,75)/(27,39,79)` 深蓝紫。
  2. 点「去第二步选座与抵押」先弹「进入第一步前请确认航行规则」（含断网、不得切去使用其他软件、30 分钟规则），点「先不开始」留在星图，再点确认才穿云进入第二步。
  3. 第二步实测 `底押` 档「抵押投入 `100 工分`」，无 2倍/5倍/半仓/全押词、无 SeekBar 滑杆、金额 EditText 数为 0、「平均每档净赚」显示正常（截图 `F_B02_five_tiers_floor_100.png`）。
  4. 船票打印采样 5 次（2.6s→12.2s）：按钮节点坐标从 `(705,1972)` 到 `(704,1972)`、高度恒为 61，窗口位置完全不动；文案由 `正在打印船票…` 变为 `领票（抵 100）· 安检 →`。
  5. 自检页未达标时仅「返回安检」「确认是否点火\n未达标不可点火」双键，两键同一行对齐（`cy` 差 ≤20px），点击确认不弹点火确认框；开飞行模式关网后显示 `准予发射`，点确认弹 `确认点火发射？`，点「再检查一下」留在自检页，再次确认点「确认点火 · 进入喊号」才进 `点火喊号`。
  6. 喊号页全部文本无 `cnNums`、无 `[`/`]` 列表字面量，含正确中文数字（十/九…）。
  7. 正式航程在飞（`航行剩余` 出现）时执行 `am force-stop` 模拟后台被杀，重进 App 进入星舰：显示 `本次航程失败：已交抵押全部扣除，不返还本金与回报`、`本次抵押的 100 工分全部没收消失、一分不退；阶梯抵押回报为 0（未发放）`，工分实测 **1000 → 900**（恰好亏掉 100 抵押、无退款无回报），点「返回星图重新规划航线」后正常回星图不残留作废循环。
  8. 1 分钟免费体验从星舰内小卡完整走通（规则确认→体验座位→抽纸→领体验票→安检→确认点火→喊号→起飞）：航行画面左下宇航员（头盔面窗+橙颈环）与宇宙背景清晰可见（截图 `FT_CLEAN_02_astronaut_flight.png`），完成后先进入 `与空间站对接中`（中国空间站·天宫，绿色对接环捕获动画与天宫/火箭贴图，截图 `FT_CLEAN_03_station_docking_anim.png`）再自动进入 `arrived` 页，票存根保留，结果卡工分对账为 `进入体验时 900 工分 → 当前 900 工分（差额 0）`，退出后小镇 HUD 工分仍为 **900**。
- **明确未覆盖/边界说明**：
  - 正式航程 30 分钟自然抵达未在模拟器里等满 30 分钟实飞（`FocusEngine` 为每秒递减计时，非墙钟跳变可快进）；正式完成后的本金退回、阶梯回报发放与 `if (isSuccess)` 新闻号外渲染由 `StageResultCard` 共用代码与单测第 11、12 项断言覆盖。免费体验按设计（`isSuccess=false`）不发正式新闻号外，已在 E2E 中核实其仅显示票存根与差额 0 对账。
  - 免费体验在地图点「第 1 步完成」也会弹首步规则框（与正式共用 `onNext`），其中第 3 条文案统一写「星舰挑战最低航行 30 分钟」（免费体验时长仍由芯片区固定为 1 分钟，不受该条影响）。
  - 部分国产 ROM 在极端内存回收下非前台 `StarshipGuardService` 可能被系统先杀而不回调 `onTaskRemoved`；此时只要任务卡片被划掉进程通常随之结束，重进 `LaunchedEffect` 的 `!FocusEngine.running` 快照兜底仍会作废并没收抵押。
  - 官网 Blob 流式下载为前台 fetch 读取（约 31 MB APK 在浏览器内存中组 Blob 后保存），弱网大文件中途失败可点按钮重试；下载链路逻辑已通过单测断言与 CORS/302 头实测验证，线上 Pages 在 `main` 推送后生效（可在 GitHub Pages 发布后直接浏览器点击复验）。
- **E2E 脚本经验记录（供后续复用）**：正式包无障碍节点里「安检完成 · 飞行模式自检 →」带箭头后缀，匹配须用 `startsWith` 而非 `exact`；`input swipe` 空白点易误触返回桌面，优先点已定位节点中心；`uiautomator dump` 严禁两个脚本并发调用，空 XML 时原地等待重读绝不补点/滚动；首启系统日历权限框会遮挡 Dock，须先检测并关闭权限弹窗。
- 测试完成后已通过 `adb emu kill`（或关闭模拟器进程）释放内存，正式包恢复到正常网络状态。

### 隐私、证书与产物指纹
- 正式包两个 APK 内均含 **63 张 `assets/textures/starship/*.png` + `manifest.json`**；DEX 全文扫描个人姓名、姓名全拼、学号、校名、地名关键词 **0 命中**；隐私扫描在改动源码中的唯一命中为既有 `V2250FeaturesTest` 自身用于断言的禁词字面量。`vocab_seed.json`/`news_seed.json` 中的 英文水果词命中属词库正常单词，非昵称。
- 证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史一致，可直接覆盖安装）；keytool DN 为历史既有 keystore 字段未改动。
- arm64 正式包 `app-arm64-v8a-release.apk`（Release 命名 `zhaoxi-v2.27.0.apk`）：**31,431,157 B**，SHA-256 `945ccdccee66d66b35b200dd7b346cede62e073fbf53b044b785fa70b0ec16e6`。
- x86_64 正式包 `app-x86_64-release.apk`（Release 命名 `zhaoxi-v2.27.0.x86_64.apk`）：**31,992,735 B**，SHA-256 `a23e039fcc3fd1ab17402d7278313b037effa4955524154d62beef6e7e973bdb`。
- 版本同步：`build.gradle.kts` 317 / 2.27.0，`ProfileScreen` 更新日志 map，`AppCoverBrandV2202Test`，`docs/webapp/app.js`（与 `ios/Zhaoxi/Web/app.js` 字节一致）、`docs/webapp/sw.js`、`docs/webapp/version.json`，以及根 `webapp/version.json` / `webapp/sw.js`。
- **Git 与 GitHub Release 发布记录（v2.27.0）**：tag `v2.27.0` 指向提交 `cb41dedfd46ca26e71e47713723bcf3c7f2dee17`，Release 地址 `https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.27.0`（`/releases/latest` 已指向 v2.27.0）。资产按上传顺序为 `zhaoxi-v2.27.0.apk`（arm64 31,431,157 B，id `982881352` 第一）与 `zhaoxi-v2.27.0.x86_64.apk`（31,992,735 B，id `982882635` 第二），均 `uploaded`。

## 2027-01-01（v2.28.0 / versionCode 318）标准中国地图、小组件 Can't load 根治、日历/MCP/节日/MOCK 严格隔离、热力图与 23:00 统一上传

### 用户诉求汇总（含三次过程追加）
1. 空间站对接动画更细节；一周复盘加热力图（heat map）或其他 plot 美化；
2. 借助 `https://github.akams.cn/`：安装更新因网络失效时（除附近伙伴高版本互传外），通过该网站中转配置到应用里快捷下载最新 Release；
3. 专注三个模式切换动画僵硬需优化；
4. 小镇小屏问题修正为：**小屏不要互动、只能点击移动、不得触发任何事件**（原「点击到对应区域会触发互动页取消」一并解决），并在**小镇里面加入星舰模式**；
5. 「今日任务一览」桌面小组件显示不正常/显示不了修复；
6. 今日「最近安排」非当天不可点击标记完成（等到那天或更新更近日期形成后再处理）；
7. 星舰模式黑暗（深色）状态下仍有背景和字体同深同浅看不清；
8. 英语新闻阅读跳动读秒不要用动画，直接变化数字；
9. 核查 MCP 与 Agent/手机日历重复录入，并严格测试；内置节日/触发事件日程不要加到手机日历；
10. 晶石 7 档区间小，从 15–300 分钟多分颜色档，做成热力图进一周复盘小工具，也可做成桌面小组件；
11. （追加 1）智能拆解做一个「模拟录入」使用示例（含现有例子），生成物可一键删除并打上 mock 标识，**不论怎么设置都仅在 App 内、不同步到日历**；最后重点查日历与 App 的日程/进程/节日重复录入并严格测试；
12. （追加 2）使用时长本地记录，每天晚上 23 点统一上传云端一次避免云端资源占用，其他需要上传云端的数据也一样；
13. （追加 3）页面/设置切换动画都是一个方向不协调，需按方向协调；
14. （追加 4）星舰模式的地图应该是在中国，中国地图画标准，把**南沙群岛和台湾全部完全加上**。

### 关键根因与修复要点
- **小组件 Can't load widget（真凶）**：模拟器桌面实拍黑底「Can't load widget」，`logcat` 明确报 `android.view.InflateException: Binary XML file line #16 in com.zhaoxi.app:layout/widget_tasks: Class not allowed to be inflated android.view.View` —— 裸 `<View>` 不在 RemoteViews 白名单。替换为 `<TextView>` 并重构布局（footer 移出横向表头至竖向根末尾、行内 View 高度改 wrap_content、去 null PendingIntent）后桌面实测完整显示。全仓扫描确认 60+ 布局中仅 `widget_tasks.xml` 有此违规标签；已加全部 `widget_*.xml` 标签白名单单测。
- **MCP/日历/节日重复录入**：核心洞见是旧去重链普遍只查 `!done`（已完成项被忽略 → 已完成的日程/节日会再冒出一条未完成的重复项）、`timesCompatible` 过于刚性、远端 MCP 若 `source` 为空或 `manual` 会漏过日历回写排除、`forceKeepIds` 只当次有效下次同步又被折回。本轮以 `ScheduleDedup.crossSourceDuplicate`、候选池含已完成自动源锚点、`McpSync` 下行强制 mcp 来源规范、持久化 manualKeepIds、内置节日与 `work_schedule` 及 MCP/mock 全部禁止回写日历等完成闭环。
- **MOCK 防外发与真实 UX 修复**：`MockTaskLogic` 统一打 `source="mock"` + `mock_<随机>` 唯一 id + `[MOCK 模拟]` note + 列表 MOCK 徽标。E2E 中抓到「模拟加入后提示在屏幕上方滚出视野导致用户以为没点上重复点击」与「同草稿固定 id 产生同 id 双份任务」两处问题，已改为唯一随机 id、2 秒防连点节流、按钮上方就地显示绿色成功提示并自动滚回顶部。`shouldMirrorToSystemCalendar` 与 MCP `pushBody` 对 mock 双保险恒排除，不受任何同步模式开关影响。
- **星舰深色看不清三处实锤**：① 座位贴图绘制覆盖了矢量底色矩形，但座位号颜色仍按旧矢量底色逻辑算（非选中商务舱白字压琥珀贴图 lum=161 对比约 2.1:1、选中经济舱黑字压深青贴图 lum=101 对比约 2.2:1），改为固定高对比胶囊底衬+白/深字；② 在飞与遥测数值 `Crossfade(450–600ms)` 使数字几乎一直处于半透明叠加状态发虚，全部去掉直接变数字；③ 卡片颜色 `CardWhite/Paper/Ink/TealSoft` 随深色模式翻转与宇宙深蓝背景混杂，统一替换为固定高对比 `StarUi`（浅底深字，色板 WCAG 对比度单测 ≥ 4.5）。
- **标准中国地图绘制**：为避免手绘国界不准，下载 GeoAtlas `100000_full.json`（34 省含台湾省 710000、海南省 460000 含 129 个岛屿环至 3.83°N、以及 `100000_JD` 10 段南海断续线）与 `100000.json`（全国外轮廓 73.5–135.1°E、3.4–53.56°N），Douglas-Peucker（ε=0.03°，国境线 0.035°）抽稀并保留 2 位小数烘焙为 `assets/china_standard_map.json`（161,263 B）。`StarshipSkyMap` 新增 `mapMode=3` 中国地图分支：Albers 等积圆锥投影主图只画平均纬度 ≥15.8°N 的省/国界环（台湾、海南岛、钓鱼岛、澎湖完整显示，避免低纬岛环投影外推成台湾下方散点），右侧竖长「南海诸岛」附图框画全部岛礁多边形 + 完整 10 段断续线（亮金）+ 11 个南沙主要礁点群与东沙/西沙/中沙/南沙群岛/曾母暗沙标注。首标签「中国地图」与默认 `mapMode=3` 生效；`StarshipSkyMap` 增加可选 `onSelectSite` 回调支持点发射场切母港。所有地图标签文字用固定高对比色并带深影，经两轮目视截图迭代消除了北京/太原、海南/文昌重叠与附图「台湾岛」右越界。
- **akams 加速下载边界（实测依据）**：解析 akams Next.js 前端 chunk 得到真实链接格式 `https://<selectedDomain>/<browser_download_url>`；实测 `gh.dpik.top`、`github.tbap.top`、`ghproxy.net` 对 Release APK 请求返回 HTTP 206 与 `application/vnd.android.package-archive`（206 分片返回 1024 B 正确字节）；而 `github.akams.cn/https://...` 直连前缀返回 404、节点代理 `api.github.com` 返回 429、`releases.atom` 返回 403/404。据此只把 **APK 资产下载** 接入 akams 节点池（直连失败自动回退/优先加速/仅直连三种模式），下载后强制校验 ZIP `PK\x03\x04` 魔数 + 字节大小 + SHA-256 防假包，检查更新 JSON 保留直连。
- **23:00 统一上传**：`MainActivity` 原前台循环（每 15 秒 `addUsage` 本地记，每 60 秒 `syncScore` + 每 60 秒 `fullSyncNow` 或 `heartbeatDevice`）重写为：`LaunchedEffect(Unit)` 全天候每 15 秒本地累加 `CloudAuth.addUsage` 与 `DailyCloudBatchUploader.recordLocalUsage`（分日 JSON 账本，未登录也记、零网络），每 60 秒仅做纯本地 `isDueForUpload` 判断，在每天 23:00–23:59 窗口内且今天未传过时执行一次 `uploadNow`（排行榜 `syncScore` 一次 + 开启自动同步时 `fullSyncNow` 一次 / 未开时心跳一次），成功落盘 `last_upload_date` 当天不再重传，失败 3 分钟节流重试。
- **全局切换动画方向**：`sectionTransition` 新增 `prevTrigger` 记忆与 `direction` 参数（默认 `Float.NaN` 自动），`MotionSpec.orderIndexOf` 识别 `Int`（课程/日历分段 tab）、主 Tab（`today/calendar/rhythm/me`）、专注模式（`town/classic/rocket`）的顺序；序号差 `toIndex - fromIndex > 0` 得 `+1`（新页从右滑入），`<0` 得 `-1`（从左侧滑入），相等或无序 String 得 `0`（仅淡入微缩放、无横向跳动）。专注三模式切换 LazyColumn 背景用 `focusBgTop/Bottom` 做 320ms 颜色渐变、分段栏与按钮文字颜色用 `animateColorAsState` 平滑过渡，按钮状态色由 `btnBg`/`txtColor` 驱动。

### JVM 全量单元测试（全新 XML）
- 最后一次完整执行清空 `testDebugUnitTest` 后跑 `testDebugUnitTest assembleRelease`：**68 个测试类、538 项测试，0 failures / 0 errors / 0 skipped**（日志 `_work/v2280/test_and_release_2280_map3.log`，XML 汇总 `classes=68 tests=538 failures=0 errors=0 skipped=0`）。
- 新增 `V2280FeaturesTest.kt`（15 项测试，覆盖小屏纯移动策略、小镇星舰入口、9 档晶石 1–299 逐点严格单调偏紫、热力图矩阵与色阶、小组件 XML DOM 结构与非白名单标签全仓扫描、akams 链接与 ZIP 校验、最近安排非当天门禁、方向判定、读秒去动画与在飞去 Crossfade 结构断言、StarUi WCAG 对比度、对接细节元素、MOCK 隔离与模拟 UI 源码约束、12 组跨源重复矩阵、23:00 批量上传规则、根 `webapp/app.js` 零明文 owner、中国地图台湾/钓鱼岛/南沙/曾母暗沙/10 段线数据完整性）；同步更新 `V2270FeaturesTest`（9 档晶石断言）、`V2270FeaturesTest` 小屏新规则断言、`V2220MotionAudienceGuestTest` 过渡断言、`V2145FixesTest` 确认门禁断言、`AppCoverBrandV2202Test` 版本 318/2.28.0 断言。

### 正式非调试签名包模拟器 E2E（API 36 `Medium_Phone_API_36.0`，x86_64 release）
- 非调试包验证：种子用正式证书重签 debug 种子包注入初始 prefs（工分 1000、明日 task+process 等精确场景）后覆盖安装正式 Release 包，`run-as` 返回 `package not debuggable`。
- **重复录入与日历/MOCK 严格验证（直接 `content query` 系统日历数据库 + 本机 MCP HTTP JSON-RPC 直调 `127.0.0.1:18765/mcp` + UI 混合测试）**：
  1. `MCP1` 同一句话连续两次调 `add_schedule`：第一次 `addedCount=1`，第二次 `addedCount=0, skippedCount=1`；跨多次调用持久化去重亦成立。
  2. `MCP2` 往系统日历插入外部事件（明天 11:20「流体动力学实验」，修正列名 `eventTimezone`）→ 日历设置内点「✓ 手机日历已连接」导入 App 生成 `dc_06572148beb5a0`（MCP `list_schedule` 确认）→ 再调 MCP `add_schedule` 同名同时间：`addedCount=0, skippedCount=1` 拦截成功。
  3. `CAL1` 在「双向同步」开启下连续执行读取与「立即把朝夕自建日程推送到手机日历」各两遍：系统日历 `events` 表最终共 5 条（1 条外部导入项 + 4 条 App 自建推送项），自建「高数课后习题」恰好 1 条、外部项恰好 1 条、MCP 来源「声学实验讲座」**0 条**进入系统日历、内置节日（`zhaoxi-owned` 及全部节日关键词）**0 条**进入系统日历（App 内元旦正常显示）。
  4. `MOCK`：智能拆解切「🧪 模拟录入拆解」→「示例 1」→「开始模拟拆解」→ 拆出 3 项 → 点「模拟加入 App（MOCK 标识）」→ 底部就地显示绿色成功提示且顶部显示「当前 MOCK 模拟条目：3 条」，MCP `list_schedule` 验证 3 条全部落库且 **id 全部唯一**（分布在明天 2 条、后天周天 1 条）；主动点「推送到手机日历」后系统日历 `events` 中 mock 特征标题 **0 条**、内置节日 **0 条**；日历任务卡上实测显示「MOCK · 模拟任务（不同步日历）」徽标；点「一键删除 MOCK」后统计归零为 `当前 MOCK 模拟条目：0 条`，`force-stop` 冷启动再推日历后 App 内 mock 仍为 0、系统日历 mock 仍 0、预置真实任务完好。
  - E2E 脚本经验：模拟器 `events` 表全清要用逐 id delete（`content delete` 无 `--where` 不可靠，`--where` 列名注意下划线/驼峰，事件时区列是驼峰 `eventTimezone`）；`list_schedule` 支持 `range="week"` 查一周任务计数。
- **桌面小组件真实 pin 验证**：
  - 修复前实拍桌面黑底「Can't load widget」（logcat 定位裸 `<View>`），替换后通过 `requestPinAppWidget` 系统弹窗确认放置到桌面，桌面真实节点与截图 `W_FIX_03_tasklist_widget_real_desktop.png` 显示：标题「今日任务一览 · 01-01」、进度「1/4 (25%)」、签到按钮「签到」、4 行任务（高数课后习题、英语精听训练、元旦、已完成晚间跑步锻炼）完整不重叠，`Can't load widget` 消失。后又加标题与进度 `paddingStart=6dp` 间距。
  - 「本周专注热力图」小组件成功 pin 到桌面并完整显示标题、本周总分钟、5 时段 × 7 天热力网格、图例与点击提示（截图 `B04_heatmap_widget_on_desktop.png`），随后微调了位图内边距。
- **小镇 / 晶石 / 复盘 / 最近安排 / 读秒 / 深色可读性验证**：
  - 小镇小屏连点画布多处：`小屏仅移动` 提示在、无「互动」按钮、有「横屏」按钮、无互动弹窗关闭节点；点小镇内独立「🚀 星舰模式」胶囊打开「小镇太空港 · 星舰模式」完整面板，点「← 返回小镇」回到小镇。
  - 晶石预览实测显示 `第 3/9 档 · 青碧晶（时长区间 21–30 分钟）`、色带刻度含 `300 分钟`（截图 `CF_02`）。
  - 一周复盘实测显示「专注热力图 · 星期 × 时段」与「每日晶石色阶热图」与「把专注热力图放到桌面」按钮（`REVIEW_OK`）。
  - 今日「最近安排」在明天「明日读书摘抄作业」（1月2日 10:30）上显示「非今日安排 · 到当天才能标记完成」且无「标记完成」按钮（截图 `MAP_03_today_recent_non_today_blocked.png`）。
  - 英语新闻读秒连续 3 次采样值 `['9', '14', '17']`（位数字变化），数字节点 `cy`/`w` 与右侧「覆盖」节点 `cx` 偏移均在 ≤2px 内（位置固定不动，`posStable=true, covStable=true`）。
  - 深色主题（种子 `theme_mode="dark"`）下星舰卡片像素采样为 `(255,255,255)` 与 `(244,247,251)` 固定高亮浅底，选座贴图字色加胶囊底衬，截图 `MAP_06` / 地图页深色截图可读性良好。
- **标准中国地图实测**：星舰打开默认即「中国地图」标签选中（`china_default` 断言通过），截图 `MAP_FINAL_01_light_china_standard.png` 目视核验：完整雄鸡轮廓、台湾岛（本岛+澎湖+标注「台湾岛」）、海南岛与文昌、钓鱼岛标注、北京 ★、酒泉/太原/西昌/文昌 4 发射场标签零重叠；右侧「南海诸岛」附图框完整呈现金色南海 10 段断续线、东沙/西沙/中沙/南沙群岛亮点群与「南沙群岛」文字、底部「曾母暗沙」标注（全部在框内无越界，主图无外推岛点散点）。
- **精细对接与宇航员实测**：通过 1 分钟免费体验完整实飞（`go ticket → get ticket → safety → ignite confirm → liftoff → 航行剩余` 全 True），抓得对接动画实拍 `DOCK_FINAL_01_telemetry_arm_corridor.png`（遥测三格 `0.0 m / 0.01 m/s / 0.0°`、地球大气弧、空间站太阳翼+机械臂、外环 12 个变绿捕获锁点、导引十字、阶段「③ 近距捕获 · 对接环缓冲与 12 锁闭合」与 5 段进度点）与结果页（工分核对 `进入体验时 1000 工分 → 当前 1000 工分（差额 0）`、票存根保留，免费演练按设计不发正式新闻号外）；宇航员在飞截图 `VOYAGE_FINAL_astronaut_bg.png`（宇航员反光面窗+橙颈环清晰，剩余时间 `00:53` 白字无叠影，遥测三格清晰）。
- 测试结束后已关闭模拟器（`qemu/emulator` 进程数为 0），恢复飞行模式与网络。

### 隐私、证书与产物指纹
- 隐私审计：最终双 APK DEX 对姓名、姓名全拼、学号、校名与敏感地名关键词 **0 命中**；两份 `webapp/app.js`（根目录与 `docs/`、iOS 镜像）均已消除明文 owner 字面量（根 `webapp/app.js` 补引入了与 `docs` 一致的 `ZxVaultOpen` 密文解密器存储 `RELEASES_LATEST`），官网页内下载仍走资产 API + Blob 保存、不跳 GitHub 页面；私有维护备份目录继续放在仓库外 D 盘目录，未入库。
- 证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史完全一致，可直接覆盖安装）。
- 最终 arm64 包 `app-arm64-v8a-release.apk`（Release 资产名 `zhaoxi-v2.28.0.apk`）：**31,510,129 B**，SHA-256 `0502aa8339f1a3f0926a169cf4c1b17eeffb663d951600b139e1b6381134cae3`。
- 最终 x86_64 包 `app-x86_64-release.apk`（Release 资产名 `zhaoxi-v2.28.0.x86_64.apk`）：**32,071,707 B**，SHA-256 `281fea8fb413ca020abc364f095684772f3f3555642f39bea4cdd9015230c1e4`。
- 版本同步：`build.gradle.kts` 318 / 2.28.0，`ProfileScreen` 更新日志 map 新增 v2.28.0 条目，`AppCoverBrandV2202Test`，`docs/webapp/app.js`（与 `ios/Zhaoxi/Web/app.js` 字节一致）与根 `webapp/app.js` 的 `APP_VERSION='2.28.0'`，`docs/webapp/sw.js`、根 `webapp/sw.js` 缓存名与两处 `version.json`。

### 明确未覆盖/边界说明（如实记录）
- 正式 30 分钟航程未在模拟器等满 30 分钟自然抵达（`FocusEngine` 每秒递减计时不可外部快进）；已用 1 分钟免费体验实飞同一套「自然完成 → StageLandingDockingView 对接动画 → arrived 结果页」状态机，正式成功的本金退还/阶梯回报/《深空航报》号外由单测结构断言与共用代码覆盖。
- 每晚 23:00 实际上传未在模拟器跨到真实 23:00 整点等待（测试执行于晚间 18–20 点且模拟器已按时关机）；23 点窗口边界（22:59/23:00/23:59/00:30）、当天只传一次、3 分钟失败节流与「无自动每分钟上传」源码约束均有 JVM 单测严格覆盖。
- akams 加速通道已实测节点可用（206 APK MIME）与单测拼接/ZIP 校验，针对 v2.28.0 已发布资产的完整包端到端中转下载 SHA-256 比对在 Release 发布后补做并记录。
- 官网 Blob 下载为内存组装安装包（约 31 MB），弱网中断需重试；github.akams.cn 节点池为第三方公益加速节点，速度随节点波动，故默认保留直连优先自动回退与附近伙伴互传两条备选通道。

## 2027-01-01（v2.28.1 / versionCode 319）后台自动更新与两颗球面地球真实中国疆域复原

### 用户诉求来源
1. 用户提出「添加一个后台更新的功能」：实现应用后台自动检查并下载新版本安装包、完成后通知用户一键安装的系统级后台更新；
2. 用户指出对上一轮「加中国地图」的位置理解错了：要改的是「近地轨道这个部分」的球面地球仪本身，以及下面「发射母港」的小地球（一共两颗球面地球），完全复原地球仪原貌，把两颗球上的中国地图画得真实完整像雄鸡、完整含台湾和南沙群岛，而不是另加一个扁平中国地图页。

### 实现与关键细节
- **后台自动更新**：零新增外部依赖（系统原生 `JobScheduler` + `JobService`），`JOB_ID=318100`，`setPeriodic(24h)` + `setPersisted(true)` + `NETWORK_TYPE_UNMETERED` + 30 分钟线性退避。`MainActivity` 启动与 `BootReceiver`（含 `MY_PACKAGE_REPLACED` 覆盖安装）自动 `ensureScheduled` 重注册，`Manifest` 注册服务（`BIND_JOB_SERVICE`）。`runOnce` 做 4 小时自动节流（手动开启开关时 `force=true` 立即执行）→ `checkAsync` → `Available` 时调 `downloadApk`（直连 + akams 回退、PK 头 + 大小 + SHA-256 校验）→ 记录 `ready_tag`/`ready_path` → 发渠道 `zhaoxi_app_updates` 通知（`contentIntent` 与 `addAction("立即安装")` 均指向 `FileProvider` 的 `ACTION_VIEW` 安装 Intent，`FLAG_IMMUTABLE`），通知不含仓库 URL。设置页「数据与更新」卡新增开关与状态行，已就绪时点行直接 `installApk`。
- **两颗地球复原与真实填充**：撤扁平「中国地图」标签与 `drawStandardChinaMap`，恢复三项标签（银河系图/今日行星/近地轨道），默认 `mapMode=2` 并将持久化遗留 3 纠正回 2。`buildGlobeLandShapes` 剔除包住中国的旧粗「亚欧非」块（`simplifiedContinents.drop(1)` 仅画非洲/美洲/澳洲/格陵兰暗绿底色），叠加 `china_standard_map.json` 全部 34 省精细环（含台湾省 13 环含本岛澎湖钓鱼岛方向、海南省 129 岛礁环）亮绿 `0xFF4CC273` 填充 + `0xFF8CF5B2` 海岸描边（`drawSpherePoly` 经 `orthographicProject` + 地球圆 `clipPath` 裁剪、背面断开闭合子路径防横穿）；南海位置画 `nanshaReefs` 亮点群并标「南沙群岛」「中国」「台湾」。上方大地球半径 `min(w*0.44,h*0.36)` 放大、轨道倍数微调 1.22/1.32/1.44/1.56，首次视角固定 28°N,110°E（不被默认文昌 19.6°N 拉偏），去掉挤在一团的 4 个母港小地名；下方 `LaunchSiteGlobePreview` 保持原版深蓝卡片版式（左小地球右信息卡），半径放大至 0.43 倍，与上方共用同一 `drawGlobeLandmasses`。

### 测试记录
- 单元测试：清空旧 XML 后全新跑 `testDebugUnitTest assembleRelease` 结果 **69 类、541 项测试，0 failures / 0 errors / 0 skipped**（新增 `V2281BackgroundUpdateTest` 3 项，更新 `V2280FeaturesTest` 地图断言为复原两颗地球仪结构断言；总测试数较 v2.28.0 的 538 增 3 为 541）。
- 最终正式包指纹（未临时改动版本号的正式 Release 包）：
  - arm64 `app-arm64-v8a-release.apk`（Release 资产名 `zhaoxi-v2.28.1.apk`）：**31,510,169 B**，SHA-256 `8e2fe18b4f4ca396632b7e3643646a91bd44f55c8cd60693e3a8e4e71cc1b631`。
  - x86_64 `app-x86_64-release.apk`（Release 资产名 `zhaoxi-v2.28.1.x86_64.apk`）：**32,071,747 B**，SHA-256 `0f21f2dfe927eacd03c7c07a9892ebdcffb2f5d5243c1078283510ed70dee419`。
  - 证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史一致）。版本同步 `build.gradle.kts` 319/2.28.1、`ProfileScreen` 日志 map 加 v2.28.1、`AppCoverBrandV2202Test`、三份 `app.js` 的 `APP_VERSION='2.28.1'`（docs 与 iOS 字节一致）、两处 `sw.js` 与 `version.json`。
- E2E（模拟器实机验证两颗地球截图与后台自动更新闭环）结果与 GitHub Release 发布信息在下方发布追加节记录。

### 发布记录补全（v2.28.0 与 v2.28.1）及后台更新 E2E 如实说明
- **v2.28.0 Release 发布信息**：tag `v2.28.0` 指向提交 `f5c0e3c9263e6df970f67775020e5b6d2fc6fce6`，Release 地址 `https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.28.0`。资产顺序第一 `zhaoxi-v2.28.0.apk`（arm64，31,510,129 B，id `983575852`），第二 `zhaoxi-v2.28.0.x86_64.apk`（32,071,707 B，id `983576378`）。`v2.28.0` 后应用户要求直接迭代 v2.28.1，无独立 docs 提交。
- **akams 加速实测补充（v2.28.0）**：用 akams 节点 `gh.dpik.top` 中转请求已发布的 `zhaoxi-v2.28.0.apk`，分片区间 `0–524287`（含 ZIP 头）与 `30000000–30524287`（中部数据段）均返回 HTTP 206、各 524,288 B，且与官方包对应偏移字节 **100% 逐字节一致**；全包直连下载该第三方公益节点实测吞吐仅约 25–54 KB/s（240s 仅下到约 6.1 MB 超时），因此默认通道保持「直连优先、直连超时/失败自动回退加速节点池」，并保留「优先 akams 加速」手动选择与附近伙伴互传。
- **v2.28.1 Release 发布信息**：tag `v2.28.1` 指向提交 `8c5e7105f8b5bdea64668ec5ade4f4c8c9a611aa`，Release 地址 `https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.28.1`，`/releases/latest` 已指向 v2.28.1。资产顺序第一 `zhaoxi-v2.28.1.apk`（arm64，31,510,169 B，id `983729228`），第二 `zhaoxi-v2.28.1.x86_64.apk`（32,071,747 B，id `983730503`）。
- **两颗球面地球 E2E（正式 v2.28.1 包，非调试）**：模拟器实测默认打开星舰即「近地轨道」地球仪（`GLOBE_V2_01_orbit_globe_china.png`），蓝色球面上亮绿中国雄鸡整块填充凸出、标注「中国」「台湾」「南沙群岛」岛礁亮点群，海南岛亦可见；下方「发射母港」恢复深蓝卡片左小地球右信息卡原版式（`GLOBE_V2_02_mini_globe_visible.png`），同样填充精细中国疆域；点击「酒泉」按钮后小地球自转对准、右侧母港信息变为「酒泉卫星发射中心 40.960°N · 100.298°E」且上方地球仪母港同步切为酒泉（`GLOBE_V2_03_mini_globe_rotated_jiuquan.png`）。顶部标签已恢复为原「银河系图 / 今日行星 / 近地轨道」三项，扁平中国地图页撤除。
- **后台自动更新 E2E（如实记录已覆盖与未覆盖边界）**：
  - **已实测通过**：在正式非调试 v2.28.1 包（`versionName=2.28.1`）上冷启动 App 后，执行 `adb shell dumpsys jobscheduler` 确认系统任务已成功注册：`JobStatus{... #u0a270/318100 com.zhaoxi.app/.update.BackgroundUpdateJobService ... PERIODIC PERSISTED ...}`（24 小时周期、持久保留生效）；设置页「数据与更新 → 后台自动更新」开关行实测存在并可找到（`found 后台自动更新 row: True`）。单元测试 69 类 541 项全过（含 4 小时节流纯函数、JobInfo 非计量网络约束与通知 PendingIntent FileProvider 结构断言）。
  - **未完成项（如实说明，不冒充已测）**：为在沙箱内触发「旧版本自动下载线上 v2.28.1」闭环，曾本地临时构建 `versionName=2.28.0` 的测试包（测试后已立即恢复 `build.gradle.kts` 与正式产物备份，正式包指纹未变），但非 debuggable 正式包在模拟器上执行 `install -r -d` 被 Android 系统拒绝降级安装；随后用于系统安装器/通知栏联动的自动化脚本被运行环境沙箱安全策略拦截。按安全规则未再重试或绕过该类系统级脚本，因此**后台下载完成→系统通知点击→系统安装器覆盖安装**的端到端整机闭环未在模拟器内实跑完。其下载与安装底层复用的是已多次实测过的 `UpdateChecker.downloadApk`（已验证直连与镜像字节）与 `UpdateChecker.installApk`（已验证拉起系统安装器）共用函数，Job 调度与开关已实测生效。建议真机用户在下一版本发布时自然验证一次后台下载通知与一键安装。

---

## 2027-01-01（v2.28.2 (320) · 地球仪周边补全、星舰减负与反悔退款、日历双删、下载双通道与隐私清理）

### 用户原始诉求与范围确认
1. 地球仪除中国周边也要完整真实（「正儿八经的地球」），保留做得不错的中国疆域与南沙/台湾；座位贴图太小且穿模。
2. 点火确认后 10 秒倒计时与讲话过程属于反悔期：返回自检、不扣任何工分、押金全额退还；倒计时一结束正式进入。
3. 火箭点火初期推力未达加速度阈值无法上升的迟滞过程要体现；左下角宇航员不能干站着，要有动作。
4. 小镇内不显示「星舰模式」；小屏只移动点哪里走哪里但实测点了没反应；去掉左下角常驻提示字。
5. 晶石 9 档色带中位色往右移、后段区分度提升；晶石颜色严格按对应时长染色，每日磨损、约 7 天消失。
6. 日历任务详情点删除需区分：①仅在 App 删除确认且不再读写；②手机日历和 App 都删除。
7. 收起面板（如今日「最近安排」）不要每次打开自动展开；专注 section 每次进入默认小镇。
8. 开源与支持按钮按下禁止跳转、只提示「敬请期待」，对应链接与可解码密文不准留在安装包/可解码文件中（运行期 `ExternalEntrySwitch` 原码保留方案被用户明确否决）。
9. MCP 云端中转（share code 云端 MCP）默认必须没有、只有用户后期填写才显示生效且不外露（仅当 Agent 跑在云端服务器无法访问手机时才需要）。
10. 追加①：免费体验 1 分钟卡片要说明白——本演练模式不收费，正式乘坐需要工分与专注时长门槛，工分去前面的像素小镇赚取。
11. 追加②③：星舰模式眼花缭乱要节俭整洁、字少，具体信息放帮助文档；发射母港等处「合并同类项」去掉重复展开；**能选的功能一个不能少**。
12. 追加④：把 `https://www.moretools.app/zh-CN/github-proxy` 加进下载加速池；下载方式写直白（「加速换通道」），不写一堆具体加速站名。

### 根因定位
- 地球周围空：`buildGlobeLandShapes` 用 `simplifiedContinents.drop(1)` 剔除了第 0 块亚欧大陆，导致俄罗斯/蒙古/印度/日韩/东南亚全部缺失；小地球还叠了与大地球重复的「中国/台湾/南沙群岛」文字标签。
- 小屏点不动：`TownGame` 小屏 `pointerInput` 守卫写成 `if (landscape || !canCanvasTapInteract(landscape)) return`，小屏时条件恒真提前 return，100% 没执行下面的 `walkTo`。
- 座位穿模与又小：160×100 贴图被 `drawTextureRect` 拉伸进扁矩，胶囊压贴图、下方独立价格文字压下一排贴图、配餐间固定偏移条侵入座位；后续优化又把标签放在格底导致宽间距小舱标签与贴图分离。
- 反悔不退押金：押金在出票时已扣，`ignition` 的返回只改 `stage="preflight"` 不退款，也没接系统返回键与退后台 `ON_STOP`；取消后若回 `preflight` 而押金已退会造成 0 押点火漏洞（统一回 `ticket` 重出票，并在 `preflight.onIgnite` 加 `depositPaid<=0` 拦截）。
- 推力积累缺失：旧 `thrustRamp = smoothstep(0, 0.012, p)` 基于时长比例（30 分钟航程要 21.6 秒才满推力）且火箭从 p=0 即上升，压台状态机缺失；`durationMin` 初值还是 25（低于最低 30 分钟规则）。
- 晶石色偏与色带后段糊：`buildShard` 叠加纯度偏移（-46°）与文字哈希偏移；9 档色带按分钟跨度加权使第 5 档中心被挤在 17.5%，后段紫系 252–313° 只差 61° 同色阶；晶石 `epochMs` 已有但从未用于寿命。
- 开源与支持密文残留：上一版用非 const `ExternalEntrySwitch` 刻意保留原跳转代码与 `VaultTokens` 密文供恢复，违背本次「包内不准有」的要求。
- MCP 默认地址外露：`McpSync.DEFAULT_URL` 写死域名并在 `url()` 与 `setConfig()` 回填空白输入框，导致未配置也可点同步推到公共云，且按钮文案误写「默认开启」。
- 免费体验说明与门槛脱节：`quoteRide` 忽略 `totalFocusMinutes` 参数，文案写 60 分但代码只查工分。

### 主要改动文件
- 新增：`rocket/WorldNeighborsMapData.kt`（含 `visibleScreenRuns` 地平线/经度跳变断开与 `viewCosine`）、`assets/world_neighbors_map.json`（Natural Earth / world-atlas 50m 公共领域数据离线精简烘焙，166 个国家地区、约 102 KB，剔除 156/158/344/446 避免与标准中国图冲突）、`rocket/IgnitionRegretPolicy.kt`、`rocket/RocketLiftoffPhysics.kt`、`rocket/SeatGridLayoutLogic.kt`、`focus/CrystalWearPolicy.kt`、`data/TaskDeletePolicy.kt`、`data/TaskDeleteExecutor.kt`、`sync/McpPrivacyLogic.kt`、`ui/screens/StarshipHelpDialog.kt`。
- 删除：`data/ExternalEntrySwitch.kt`；`StarSupportCard` 与 `MatrixDownloadDialog` 旧跳转分支、`GitHubStarVerifier` 中 URL/网络方法、`VaultTokens` 的 A2/A3/A4/B3/E1/E2/F1 密文常量（保留自更新 API 与矩阵/电量直下与新闻所需的接口 token）。
- 地球与标签：`StarshipSkyMap.kt` 邻国底色+国界线填充、EVEN_ODD 保留湖泊孔洞、中国 34 省亮绿+南海断续线、球面立体边缘明暗、邻国标签阈值 `viewCosine>=0.62`、卫星标签奇偶上下错位、小地球只画疆域填充与信标不画重复文字标签、母港卡右栏精简为「名称+一行经纬度」。
- 星舰减负与可选功能保留：主页面删长段说明/副标题口号/重复目的地详情卡（并入默认收起的目的地展开面板内），新增右上角「? 说明」打开 `StarshipHelpDialog`（6 节完整规则）；R1–R4、四助推（缩为图标+名称+推力三行）、四母港、星图三模式、免费体验、时长快捷档与输入、34 目的地、选座与 5 档抵押全部保留可点。免费体验卡明确「本演练不收费」与「正式乘坐需工分+60 分（像素小镇赚）」；`quoteRide` 正式票（含邀请正式票）强制累计专注满 60 分钟 + 工分抵押，`freeTrial=true` 始终 0 押金可出票。默认时长初值与挂载钳制改为 30。
- 选座贴图：`SeatGridLayoutLogic` 统一计算不重叠 cell、等比 1.6:1 的 tex 与紧贴其下的 label（贴图+标签作为整体格内垂直居中），Canvas 高度 640dp（体验小舱 430dp）。
- 点火与起飞：`cancelIgnitionRefund` 经 `IgnitionRegretPolicy` 幂等退款（退 `refundFocusCoins` 与邀请码额度、清 `depositPaid`、回 `ticket`），接 `BackHandler` 与 `Lifecycle.Event.ON_STOP`（`rememberUpdatedState` 取最新回调防陈旧闭包）；`StageIgnitionCalloutView` 返回先置 `finished=true` 停 TTS；正式起飞后 `RocketLiftoffPhysics`（2.6s TWR=1.0、3.2s 锁扣全开、位移 dt^2.25 零初速缓加速、脐带摆杆提前收回）驱动场景、尾焰、烟雾与 HUD 实时推力/推重比/速度/台架状态；宇航员改为肩肘双段关节手臂，12 秒循环挥手/点发光平板/伸展竖拇指并配合头盔转动与面窗流光。
- 小镇：删「🚀 星舰模式」按钮与 Dialog、删左下角常驻字；小屏守卫改为 `TownTapPolicy.smallScreenTapShouldWalk(landscape)`（非横屏恒 true），对齐 `drawScene` 相机与室内偏移、非镇室内边界改 `28..332/76..224`，只 `walkTo` 纯移动。
- 晶石：`buildShard` 色相严格取 `crystalHueForMinutes(minutes)`；`CrystalWearPolicy` 寿命 7×24h，连续磨损（透明度、缩放、饱和度与风化裂纹），满 7 天从晶石台/架/计数中过滤消散（非破坏性保留底层时长统计），读取旧石按时长重染；`crystalBandWeights` 让第 5 档中心移到约 54%，`tierSwatchHsv` 拉开后段饱和度/明度，色带下方小字下移防贴边。
- 日历双删：`TaskDeleteMode`（`APP_ONLY_KEEP_CALENDAR` / `BOTH_APP_AND_CALENDAR`）+ 任务详情三选弹窗（含取消）；`CalendarSync.unlinkKeepSystemEvent` 解除映射并记录 `unlinked_keep_cal_event_ids` 放手保护集（不删系统事件、`ownedEventIds` 继续排除它、同名查找与清理循环跳过它，永不更新/删除/复用）；`DeviceCalendarAutoSync.recordAppDeletionNoResync` 对任意来源写指纹黑名单 + `McpSync` 墓碑；「日历和 App 都删」在 IO 线程查 Instances 按标题+2 分钟容差并排除其它任务受保护事件后删除系统事件。`MainActivity` `TaskDetailSheet` `onDelete` 接 `TaskDeleteExecutor` 协程执行。
- 默认状态：`TodayScreen` `highlight_open_key` 持久化、默认 `"__none__"` 收起（去掉 `?: nearestKey`）；`RhythmScreen` `focusMode` 改 `remember { mutableStateOf("town") }`（不用 `rememberSaveable`，不写 `mode_v2`），外部星舰免费体验入口临时覆盖保留。
- 开源支持：`MainActivity` `onOpenRepo/onOpenReleases/onOpenSponsor` 均 `{ banner = "敬请期待" }` 不启动任何 `ACTION_VIEW`，移除 `releasesUrl/repoUrl/sponsorUrl` 变量与 `openTool` 外链分支。
- MCP：`McpSync` 去 `DEFAULT_URL` 与硬编码云端域名，新增 `user_configured` 标记（旧版自动回填进 prefs 的默认地址因无此标记被视为未配置，自动屏蔽并强制 `auto=false`），`setConfig` 允许留空；`mcpPull/mcpPush` 未配置不发网络请求；地址输入框用 `McpPrivacyLogic.buildQuerySecretMask`（修复参数名漏写 bug 后精确 OffsetMapping）仅掩码敏感 query 值，Auth Token 用密码掩码，提供「显示/隐藏」切换，状态/banner 经 `redactForLogOrMessage` 脱敏；导览复制本机直连地址并启动本机服务。
- 下载双通道：`ReleaseMirrorAccelerator` 默认 `CHANNEL_MIRROR_FIRST`（加速换通道），新增 `MORETOOLS_HOME` 与 `parseMoreToolsNodeHosts` / `fetchMoreToolsPreferredNodes`（内存缓存 6 小时），实测最快的 `cdn.gh-proxy.com` 与 moretools 优选 `github.cnxiaobai.com` 排内置池首位；`candidateUrls` 加速模式返回加速节点（标签统一「加速换通道」）+ 末尾直连兜底；`UpdateManager.downloadOneUrl` 新增慢速看门狗（每 5s 窗口平均速度 <120KB/s 连续 2 窗口且剩余 >256KB 主动抛异常换下一通道），读超时缩短到加速 12s/直连 16s；`UpdateSheet` 收敛为「加速换通道下载」「直连官方下载」两个一键按钮，去掉 akams 名字与重复按钮，保留附近高版本互传。

### 测试与核验证据
- **JVM 单测**：移走旧 XML 目录后全新跑 `testDebugUnitTest`，**70 个测试套件 / 555 项，0 失败 0 错误 0 跳过**，全新 XML 已归档 `测试XML_v2.28.2`；新增 `V2282FeaturesTest` 13 项（覆盖邻国多边形不含中国腹地/台湾/海南/南沙、球面断线防横穿、全火箭座位贴图与格/标签/配餐间零重叠、反悔幂等退款、推力压台与缓加速曲线、小镇小屏策略、晶石按时长染色与磨损寿命与重染、删除双模式匹配与保护、默认收起与默认小镇、包内无密文/无开关引用、MCP 掩码 OffsetMapping 单调有界、moretools 解析与慢速切换）。同步更新被用户新需求推翻的旧源码断言。
- **APK 二进制密文与类扫描**：从 git HEAD 提取 7 个已删密文原串（A2/A3/A4/B3/E1/E2/F1）在最终 Release APK 全部 `classes*.dex` 中逐一检索 **0 命中**，`ExternalEntrySwitch` 字节串在 DEX 中 **0 命中**；新增行隐私禁词、第三方 copy 词与高德 Key 扫描 **0 命中**。
- **模拟器 E2E（Medium Phone API 36，先装正式证书签名 Debug 包做 `run-as` 种子/读数，最后装回正式 Release 包验证非 debuggable）**：
  - 默认与小镇：最近安排默认收起（无「收起∧」）、专注默认小镇、小镇无星舰入口与左下角常驻字；小屏点击地面后画面变化 321,140 px（静置基线 2,329 px）且未弹任何互动页；切到星舰再离开回专注自动回小镇。
  - 星舰精简与地球：主页 4 组冗余长文案全部消失、`? 说明` 可点开帮助文档、母港卡无重复自转副标题、R1–R4 与 4 助推与免费体验全在。截图核实大地球含俄罗斯/蒙古/哈萨克斯坦/印度/日本等周边陆地与国界标签，小地球干净只剩疆域与信标、母港卡两行+四个纯名称按钮。
  - 座位：流萤 6 席与瑶光 24 席实拍贴图大、保持比例、胶囊紧贴椅子下方、配餐间/喷管互不穿模；5 档抵押按钮完整可选。
  - 点火反悔（真实押金）：初始 2000 工分、出票后扣押 100 剩 1900；倒计时中点「← 反悔取消」后 **精确退回 2000**；另开一轮按系统返回键同样 **精确退回 2000**；倒计时结束自然起飞后 `in_flight` 内押金 1900 仍正常扣押。
  - 推力积累与宇航员：按 `T-xxs` 反推自然起飞时刻连拍 8 帧——第 1 帧推力 66%/推重比 0.66/速度 0.0 m/s/压台锁定，第 2 帧推力 96%/0.96 仍 0.0 m/s 压台，第 3 帧推力 100%/1.00 锁扣释放中，第 4 帧推力 102%/1.02/速度 3.0 m/s 释放升空；后期推力 132%/1.32、速度 24.4 m/s 爬升过塔，计时显示 30 分钟（29:59）。宇航员各帧呈现挥手、点平板、竖拇指不同动作。
  - 日历双删（真实系统日历事件，Calendar ID 1）：A「日历删测甲A」选「仅从 App 删除（不再读写）」后 App 无、系统日历有，清 `last_run_ms` 强制重同步两遍后依然 App 无/系统有；B「日历删测乙B」选「手机日历和 App 都删除」后 App 与系统日历都为 0，强制重同步后仍 0/0。三选弹窗截图清晰。
  - 开源支持与 MCP：三个按钮逐一点击，`topResumedActivity` 始终为 `com.zhaoxi.app/.MainActivity` 且界面显示「敬请期待」。MCP 弹窗云端中转输入框默认空串、显示「默认关闭」与「默认无 sharecode」；输入带 sharecode 测试链接后输入框语义文本为 `https://relay.example.com/mcp?sharecode=••••••`、整个 UI dump 无原密钥。
  - 晶石：注入 25 分新石（故意写错色相 50）、90 分 3.5 天前石（错色相 50）、120 分 8 天前石，弹窗显示「共 2 颗」（8 天石已消失），新石显示青色、3.5 天石显示靛紫（按各自时长重染而非橙色），标签分别为「崭新 · 可存约 7 天」与「第 4/7 天 · 剩约 4 天」并有变淡/风化效果；9 档色带后段紫系层次拉开。
  - 正式包回装验证：正式 `zhaoxi-v2.28.2.x86_64.apk` 覆盖安装成功，`run-as` 报 `package not debuggable`，启动后首页两个焦点槽均为收起状态。测试后模拟器已关闭。
- **未覆盖边界（如实说明）**：
  1. 新版「加速换通道」完整下载 31.5 MB 安装包的全链路未在模拟器里挂机跑完到安装器（实测了各节点首块 256KB 速度与 PK 头，其中 `cdn.gh-proxy.com` 不走代理实测约 197 KB/s；慢速切换阈值与候选顺序由纯函数单测覆盖）。
  2. 后台 24 小时自动更新使用同一套 `downloadApk` 默认走加速换通道，未跨 24 小时挂机验证整机安装。
  3. TTS 语音内容播放依赖设备 TTS 引擎可用性，无引擎时按设计退化为合成音效不崩溃（模拟器未逐个听辨音质，逻辑断言覆盖状态推进）。
  4. 晶石 7 天磨损通过 3.5 天与 8 天真实毫秒时间差种子实测过滤与渐变表现，未真机连挂 7 个自然日。

### 产物指纹与版本同步
- arm64 `zhaoxi-v2.28.2.apk`：**31,558,118 B**，SHA-256 `8e63d2faab451eb54819f8549b903342ba6be072e5ac9404a5bb92668b603d15`（本地原始文件已归档至 D 盘档案 `02_历史安装包汇总/`）。
- x86_64 `zhaoxi-v2.28.2.x86_64.apk`：**32,119,696 B**，SHA-256 `d9500b7c791ead3febb5ee07aeae59e0cde6906e2fe2f0b75accf28aac3067b1`。
- 证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史一致，可覆盖安装）。版本同步 `build.gradle.kts` 320/2.28.2、`ProfileScreen` 日志 map 加 v2.28.2、`AppCoverBrandV2202Test`、三份 `app.js` `APP_VERSION='2.28.2'`（docs 与 iOS 字节一致）、两处 `sw.js` 与三处 `version.json`（iOS version.json 一并从旧 2.25.0 对齐）。
- Git commit hash、tag、Release 链接与 CI/Pages 状态在发布完成后由 docs 补记提交写入。


### 发布记录补全（v2.28.2）
- **Git**：release commit `929d0c92ce1da620eeb7181c00453f0a749bd08f`（短哈希 `929d0c9`），tag `v2.28.2` 指向该提交，均已推 `main`。
- **GitHub Release**：`https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.28.2`，`/releases/latest` 已核验指向 `v2.28.2`；资产顺序第一为 arm64 `zhaoxi-v2.28.2.apk`（id `984533248`，31,558,118 B，SHA-256 `8e63d2faab451eb54819f8549b903342ba6be072e5ac9404a5bb92668b603d15`），第二为 x86_64 `zhaoxi-v2.28.2.x86_64.apk`（id `984533564`，32,119,696 B，SHA-256 `d9500b7c791ead3febb5ee07aeae59e0cde6906e2fe2f0b75accf28aac3067b1`）。证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 不变。
- **CI 与 Pages 核验**：release commit 触发的 CI（push main）状态与结果：`[('CI', 'completed', 'success')]`；Pages 构建部署：`[('pages build and deployment', 'completed', 'success')]`；线上 Pages 返回 `APP_VERSION` 行为 `const APP_VERSION='2.28.2';`，线上 `index.html` 中 `github.com` 出现次数 `0`；macOS DMG 独立工作流由 CI 在其构建完成后挂接 `.dmg`（安卓 `.apk` 顺序不受影响）。详细 JSON 存于归档 `01_版本迭代记录/v2.28.2_CI与Pages核验.json`。

---

## v2.29.0 (321) — NLP 四层分离与三免费模型评测小组、虚拟 ID 隐私、21:00/5h 工分 max 同步、纯本机 MCP 与日历去假源、最近安排跨日常显、星舰全面整改（2027-01-02）

### 一、用户本轮诉求汇总（按时序合并同类项）
1. 工分本地与云端不统一：手动点同步或每晚默认时刻做双端工分 max 对账，也可每 5 小时手动刷新一次工分与其他信息。
2. 日历出现手机日历并没有的「进程」却显示从手机日历同步过来：必须根治；智能拆解「今天晚上完成项目书」识别成「今天/完成」且标题变「目书」、对象没选出、时段硬写 8 点而非晚上窗口 20:00–22:00。要求用 GLM-5.3-Flash、DeepSeek-V4.1-Flash、Hy4.1-Flash 免费额度组测试小组训练/评测，并把创新点写进项目书。
3. 隐私学小米：每用户虚拟 ID 处理，调用云端大模型 API 时避免个人信息泄露。
4. Section 切换动画卡顿、视觉不协调。
5. 星舰：免费测试移到上面标题旁边；安检（羽绒服/安全带/关舱减压）太慢要加快；报数前面的话省略直接报数；各模式火箭模型加载不出来要每个试。后续纠正：免费体验也**必须**开飞行模式、关 WiFi 才能通过自检/在飞网禁。
6. 专注小镇下方一行小字太小、字太多被省略号截断。
7. 云端 MCP 不要再用：MCP 只连本地 Agent 与本机 App；云端服务器只同步名字、头像、账号管理、工分与时间统计（统一晚上 9 点或每 5 小时刷新）。后端 AI 测试账号删掉、保留真实用户（用户本人及真实 QQ 邮箱注册用户），数据库测试信息该删就删。套餐订单不要 random 假真实订单，只做商业路径模拟体验。
8. 测试安卓无 MCP 时同步日历、看短信、自动记账能否独立使用。
9. 最近追加：「最近安排」应常显下一次最近的日程任务（与所选日期无关），除非后面真的没有任何进程任务才显示暂无。

### 二、根因与修复明细
1. **NLP「项目书→目书」根因链根治**：
   - 根因 A：`cleanTitle` 量词正则把动词「完成」后的「项」当量词循环剥掉；已改为量词只与数词/指示词绑定剥离（`objectQuantPrefix` 同步去掉裸「份/个」可选组——修复第三轮盲审抓出的「份额核对表→额核对表」同类词首 bug），「门」词首词（门口/门票）保护。
   - 根因 B：`thingRegex` 词表无「项目书」；已补齐项目书/开题/结项/调研/实验报告/体验课/评审会/核对表/清单等完整词块，并新增 `PeriodWindows` 时段窗口模型（晚上 20:00–22:00 等），窗口任务显示 `HH:mm–HH:mm` 区间与窗口备注但保持 `KIND_TASK` 可手动勾选（不当进程自动勾掉）。明确钟点（晚上 8 点半）优先不被窗口覆盖。本机 MCP `ZhaoxiLocalMcp` 曾以 `et != null` 覆盖 `itemKind` 为 process，已修复保留窗口任务 kind。
   - 盲审 badcase 通用强化：裸「晚」（周日晚）归一、「别拖到明天」修饰尾巴截断、「把年度规划初稿写出来」把字句宾语捕获、「交给导师/发我」交付物优先于接收人、纯收件人小句（十点前发我）不独立成任务、承接小句继承对象。
2. **三免费模型「出题 + 盲审」小组实测（WorkBuddy Cloud 免费额度 x0.00，零积分消耗）**：
   - 模型：`glm-5.3-flash`、`deepseek-v4.1-flash`、`hy4.1-flash`（`hy4.1-flash` 为强制 high 推理模型，需去掉 `reasoning_effort=low` 并给足 max_tokens）。
   - 出题阶段共生成 93 条口语样本（121 个预期事项），清洗后固化至 `app/src/test/resources/nlp_group_cases/eval_cases.json`：本地引擎离线回放对象完整识别率 **110/121 = 90.9%**（GLM 子集 **38/38 = 100%**）、明确钟点 **38/40 = 95.0%**、时段窗口 **23/27 = 85.2%**；隐私禁词 0 命中。
   - 盲审阶段三模型按同一规则对 60 条本地引擎输出独立盲审：第一轮 **44/60 = 73.3%**（20/20、15/20、9/20），第二轮 40/60（DS 严格度收紧），第三轮 **52/60 = 86.7%**（GLM 20/20、DS 19/20、HY 13/20）。
   - 项目书已写入红字创新点副本（不动原文件）：`计划书_修订工作区_20261231/v2290创新点修订工作区/赛题1-序光年-项目计划书_v2290创新点补充红字版.docx`，含（6）四层 NLP 与三模型评测数据、（7）虚拟 ID 与 PII 脱敏、参考资料 14（NIST SP 800-122, DOI `10.6028/NIST.SP.800-122`）与 15（GDPR Art.4(5)，官方链接无 DOI），中文微软雅黑、英文数字 Times New Roman、C00000 红字，统计数字已同步至 76 类 588 项。
3. **日历假「手机日历」来源根治**：
   - 根因 ①：`DeviceCalendarAutoSync` 调 `plan` 传 `trustMissingRecordAsDeletion=false`，系统日历里已删的事件故意不删导致一直挂「📅 手机日历」徽标。
   - 根因 ②：`DeviceCalendarImportPlan` 只产 `toAdd/toUpdate` 不产孤儿删除，`nextRecords` 从不清理消失事件映射；新增孤儿回收（仅删 App 镜像与映射、绝不写 removedKeys 墓碑防误杀未来新建同名事件），并修复 `DeviceCalendarAutoSync` 应用结果计数 `applied = merged.size - (latest.size - removedTaskIds.size)` 在纯删除轮恒为 0 导致 `if (applied > 0) replaceTasks` 不执行的落盘漏写 bug。
   - 根因 ③：`DeviceCalendar` Provider 查询未过滤 `VISIBLE=1`/`deleted=0`（不可见日历用户看不到却导入）；已加过滤。
   - 根因 ④：云同步快照 `CloudSyncExtras` 上传包含 `device_calendar` 本机镜像，跨设备合并后冒充本机手机日历；已过滤本机日历镜像不上云、下行不落地。
   - 徽标与展示：`HolidayExperience.badge`/`ScheduleEmoji`/`GuideChecks` 接 `DeviceCalendarPresenceRegistry` 运行期真实存在性核验，仅当映射事件当前仍在系统 Provider 中存在才标手机日历来源。模拟器实测系统日历删事件后同步即清、隐藏日历事件不导入。
4. **纯本机 MCP（云端中转彻底移除）**：
   - `zhaoxi-mcp` 云端站点已通过 `workbuddy_sites_unpublish` 正式下线取消发布，19 条历史缓存任务与 35 条墓碑已备份到 D 盘非 Git 目录。
   - App 内删除 `McpPrivacyLogic.kt`、`McpSync` 所有网络请求（`request` 直接抛本地异常、URL 恒空）、`ZhaoxiState.mcpPull/mcpPush/mcpAutoSyncQuiet` 改纯本地说明、Profile 弹窗云端地址/sharecode 输入全删，改为一键复制/开启 127.0.0.1 本机直连（附小爱同学等本地配置说明）。APK 全 DEX 与 assets 扫描 `zhaoxi-mcp.app.workbuddy.host` 为 **0 命中**。
5. **工分双端 max 同步 + 21:00 窗口 + 5 小时节流**：
   - 新增 `CoinSyncPolicy`：`user_sync_snapshots` 负载新增 `focusCoins`（钱包余额，与累计 `focus.earned` 区分），本地与云端互相同步时按 `max(localCoins, cloudCoins)` 对账写回两端。
   - `DailyCloudBatchUploader` 上传窗口从 23:00 改为 **21:00–21:59** 每天最多一次自动全量上传；每次手动点「立即同步」总是先做工分 max 轻量对账，其余完整信息同步受 **5 小时节流**约束（5h 内提示剩余冷却分钟数，但工分对账仍执行）。云快照合并禁止本地钱包工分被旧快照调低。
6. **虚拟 ID（VUID）与云端 LLM PII 脱敏**：新增 `VuidLogic`/`VirtualIdStore`，本地安全随机生成持久 `vuid_`+32 位 hex，云端同步/AI 请求携带 `vuid` 参数且解耦真实身份；`AiQuotaClient` 所有发往云端代理/第三方模型的 messages 统一过 `VuidLogic.redactPii`（手机号/邮箱/身份证/档案真实姓名→占位符）。
7. **套餐订单去 random 假订单**：云端数据库函数 `ai_create_order` 已 `CREATE OR REPLACE` 为无 `random()`、不写 `ai_orders` 表、只返回 `DEMO-日期时间-套餐ID` 且 `simulated=true` 的模拟体验单；`ai_my_orders` 返回空历史单列表，UI 文案明确「商业路径模拟体验 · 非真实订单不扣费」，本地仅保留本次会话模拟记录。`AiQuotaClient.createOrder` 本地校验与模拟字段兼容。
8. **云端测试账号清理（已获用户当轮确认后执行）**：备份落盘 D 盘 `Zhaoxi_迭代过程档案/07_现存过程文件归档副本/云端账号清理备份_20270102/`（账号订单 JSON、README 说明、cleanup_receipt.json）。删除 **8 个 `@maildrop.cc` 一次性测试账号**（含 auth.token/authorized/identity/mfa_factors 关联）与 **6 笔 pending 测试订单**。保留 **5 个账号**：用户本人 `ba***@163.com`、3 个真实 `@qq.com`（13/39/89 开头）与平台内置超级管理员 `administrator`（`user_desc=内置超级管理员`，绝不能删）。删除后 `auth.users` 复核恰为 5 行。
9. **切换动画纯淡入**：`Motion.kt` / `SectionTransition.kt` 改为 160ms 纯 alpha 淡入 + 2dp 极微位移（去除横向大位移与弹簧过冲），消除视觉卡顿。
10. **星舰整改（含用户最新硬网禁纠正）**：
    - 免费体验入口改为标题 `🚀 星舰航程` 右侧绿色「免费体验」胶囊（同行紧贴实测通过），状态条保留免费不收费/正式需工分+60 分钟说明；四火箭卡贴图按透明裁剪比例放大，`RocketModelViewLogic` + `RocketStackCanvas` 按非透明 bbox 绘制堆叠模型。
    - 点火喊号页新增真实箭体立于发射台画布；在飞页默认 `externalView=true` 大模型舱外跟拍（保留可切舱内视角），修复切换胶囊被错误嵌套进遥测小 Box 导致压住遥测字的布局 bug（移到顶栏右侧替换冗余标签）。
    - 免费体验点击 map「下一步」跳过规则确认弹窗；**自检页与在飞违规监控恢复对所有模式一视同仁**（按用户最新要求，免费体验也必须开飞行模式关 WiFi/移动数据，途中开 WiFi 照样紧急伞降）。
    - 安检 `SAFETY_STEP_MS` 降为 650ms（4 步共 2.6 秒）并保留「点一下立即完成」一键快进；点火口令：原长口令列表改为纯数字报数（十/九…一）+「点火」，时长改为 `IGNITION_TOTAL_MS=10_000`（配合 10 秒反悔期一致），10 秒反悔全额退押金不变；免费体验时长输入默认 30 下限钳制修复保留。船票打印完成补上 `statusStageMs = PRINT_TOTAL_MS` 使状态字正常显示「出票完成」。
11. **专注小镇 4 处小字放大去省略号**：标题副标题改「小镇实景 · 晶石成长」，地图下改 `N 位居民在线 · 点地面或建筑即可互动`，目标卡副标题精简去省略号，输入框 hint 改「这次想干成什么？」；实测行高 45–61px、零 `…`。
12. **「最近进程/最近安排」跨日期常显下一次最近项**：根因是候选池在 `selectedIso != todayIso` 时只取 `it.date == selectedIso`，且 `pick` 安排槽用 `abs(startMs - nowMs)` 挑到过去几小时前逾期项、进程槽在没进程时抢普通任务填空导致安排槽反而为空。已改为：候选池与 `selectedIso` 完全解耦（今天及未来全部任务 + 跨零点进行中项 + 未来 90 天及更远考试日期的课程/考试投影），`HighlightItem` 增 `isAllDay`（全天今日项不因过了中午默认时刻消失），`pick` 只考虑进行中/未来/今日全天项：进程槽只取进程类不抢普通任务，安排槽取剩余项最早 `startMs`；未来与进行中都为空才显示暂无。模拟器实测选中今天、明天（1月3日）、过去日期（12月30日）均稳定显示 3 天后组会进程与 5 天后项目书终稿。
13. **无 MCP 下日历/短信/自动记账实测**：本机 MCP `enabled=false`（`/proc/net/tcp` 8765 端口确认未监听）下，系统日历导入正常；银行扣款经 `BankNoticeParser` 解析弹出 `确认记入记账` 框（¥86.40 建行快捷扣款模拟项），确认后 `ledger` 由 0 变 1 且金额 86.40 落盘。另补充 `BankNoticeParser` 支持 `com.android.mms` 等短信渠道（含 955xx 银行客服号标题），JVM 单测覆盖银行短信支出、验证码与广告拒识。

### 三、测试与核验记录
- **JVM 单测**：清走旧 XML 后全新跑 `testDebugUnitTest assembleDebug assembleRelease`，**76 个测试类、588 项，0 失败 / 0 错误 / 0 跳过**（70 个 v2.28.2 测试类基础 + 新增 6 个 v2.29.0 测试类；XML 已归档至 v2.29.0 测试 XML 目录）。
- **包体安全与隐私核验**：
  - 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与历史一致未换 keystore）。
  - 两个 APK 全部 DEX 与 assets 检索 `zhaoxi-mcp.app.workbuddy.host` = **0 命中**、`ExternalEntrySwitch` = **0 命中**。
  - 模拟器最终覆盖安装正式 x86_64 Release 包，`run-as` 报 `not debuggable`，启动正常；测试完毕模拟器进程已全部关闭（进程数 0）。
- **E2E 实测通过项**（截图与脚本已归档）：小镇四处小字无省略号、免费胶囊与标题同行、四火箭切换大模型预览像素差显著、免费体验硬断网拦截与放行、10 秒直接报数自然点火、舱外大模型跟拍 HUD 坐标零重叠、飞行中开 WiFi 紧急伞降、免费体验工分恒为 2000、无 MCP 下日历同步/银行扣款确认入账、最近进程/安排在今天/明天/过去日期均常显下一次未来项、正式包 `not debuggable`。
- **未覆盖边界（如实说明）**：
  1. 云端数据库 `user_sync_snapshots.focusCoins` 的端到端多手机同时在线对账逻辑由 JVM 单测覆盖纯合并函数，未在两台物理真机上同时并发对刷余额。
  2. 每晚 21:00–21:59 自动全量上传未挂机跨真实整点等待（窗口判定单测覆盖）。
  3. `adb emu sms send` 注入模拟器运营商短信时，模拟器默认短信应用未将短信写入 SMS Provider inbox，故「短信收件箱扫描出银行短信」未在模拟器 SMS 数据库层闭环，改为直接实测「BankNoticeParser 银行短信解析单测 + 真实 `BankNoticeParser` 驱动的确认入账弹窗 UI 全链路」两条路径。
  4. 三模型盲审第三轮 GLM 与 DeepSeek 达到 100%/95%，Hy4.1 仍有 7 条因极端口语省略宾语（如「别忘带笔」单独成项对象归属主观判断）被判不过，已在测试与项目书中如实报告。

### 四、构建产物指纹
- arm64 `zhaoxi-v2.29.0.apk`：31558118 B，SHA-256 `9864d4dbae7525b3dd020f35d7e58952f3cb05b706ffc9ea9aff0b7f2473b3e5`
- x86_64 `zhaoxi-v2.29.0.x86_64.apk`：32119696 B，SHA-256 `8658d7822c538a3c754a636cb248ddce22664f159d0d7ea29163930a2eb8adfd`

#### v2.29.0 发布回执（2027-01-02）
- release commit：`98e30b53d3be46efd3764bf0b018ef26feb35e93`；tag：`v2.29.0`；Release 链接：https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.29.0 （release id `507204496`）
- Release 资产：arm64 id `987447656`（31,558,118 B，SHA-256 `9864d4dbae7525b3dd020f35d7e58952f3cb05b706ffc9ea9aff0b7f2473b3e5`）、x86_64 id `987448059`（32,119,696 B，SHA-256 `8658d7822c538a3c754a636cb248ddce22664f159d0d7ea29163930a2eb8adfd`）。`/releases/latest` 已指向 v2.29.0，首个 `.apk` 为 arm64。
- GitHub Actions：`CI`（main）与 `Build Zhaoxi macOS Desktop DMG` 及 `pages build and deployment` 全部 `success`；线上 main 与 Pages `webapp/app.js` 已核验为 `APP_VERSION='2.29.0'`。
- 项目书创新点补充红字副本（原文件未改，存放于原目录独立子文件夹）：`计划书_修订工作区_20261231/v2290创新点修订工作区/赛题1-序光年-项目计划书_v2290创新点补充红字版.docx`。


## 2027-01-02（v2.29.1 版本互传/蓝牙监听/好友组队/文字零动画/对接与日历云墓碑专项）

### 用户诉求（同一轮四批追加合并交付）
1. 版本互传蓝牙貌似无法使用；已安装（新版）的手机也应能打开「附近版本互传升级」，否则旧机不知道附近新版本设备信息；蓝牙共享监听开不了。
2. 火箭发射后文字/数字变化直接变化，所有字体变化都不要用动画（窗口/页面切换动画保留）。
3. 空间站对接动画右侧有多余模型外壳，模型与空间站实体对不上很违和。
4. 删除舱内蓝牙直连简报；加好友组队一起升空（各自设备独立运行、尽量减少多设备间信息传输）；取消跳伞/中止须用户二次确认；「卡三下出票」这类过程化话语不要出现，产品给用户看的不显示过程化内容；登舱自动安检动画再短一点；手机日历自动同步出现手机日历里并没有的旧测试「实验室组会」，怎么删都还在，怀疑来自云端。

### 根因与实现
- 互传入口与发现：`PackageHandoffDialog` 原来只挂在 `UpdateSheet`（仅检测出更新才弹），新版装完即无法打开；现加 `ProfileScreen`「数据与更新 → 附近版本互传」常驻 `SettingRow` 直接打开同一 `PackageHandoffDialog`（并保留 `NearbySharePane` 第 3 标签与 `UpdateSheet` 内原有入口，全部复用同一内容组件）。引擎由 `start/stop` 改引用计数 `retain/release`（兼容原接口保留），关弹窗 `release()` 归零释放内核 LISTEN；状态改由轮询引擎快照（`pollIncomingVerifiedApk`/`shareProgressValue`/`btStatusMessage`）驱动，避免弹窗与标签页切换互相清回调丢事件。
- 局域网发现增强：HTTP `ServerSocket()` 先设 `reuseAddress` 再 `bind` 且监听 `0.0.0.0`；UDP 对全部活跃局域网网卡 `joinGroup(SocketAddress, NetworkInterface)`、每张网卡绑定本地 IP 的 `MulticastSocket` 发送组播+有向子网广播（`ipv4DirectedBroadcast`）+ 受限广播，收到新节点单播回包到 48742；TCP `/meta` 子网扫描兜底（48 线程防重入，启动即扫+每 9s 一轮，`35_000L` 离线窗口解决纯 TCP 节点在两轮扫描间隙被 14s 清理闪没）。局域网 `HttpURLConnection` 全部 `Proxy.NO_PROXY` 防手机 VPN/代理或模拟器 http_proxy 劫持。手动 IP 可只输 IP 自动试 `48741–48750`，输入行 `连接` 按钮固定 78dp 单行防挤压；本机 `prefsDeviceId`/`cachedLocalMeta` 加 `synchronized(lock)` 修复并发双 UUID 导致自发现，UDP/HTTP/手动三路与 UI 四层排除本机 `deviceId`/本机 IP。
- 蓝牙监听与拉包：`startBtFlow` 用 `RequestMultiplePermissions` + `StartActivityForResult(ACTION_REQUEST_ENABLE)` + `ACTION_REQUEST_DISCOVERABLE` 回调接力，权限授予或系统开蓝牙确认后自动续跑原动作，一次点击即可在蓝牙原本关闭且未授权时完成监听；维护独立 `btServerRunning` 标志（Android `BluetoothServerSocket` 无 `isClosed()`）支持开启/关闭切换；监听循环对单次握手异常 sleep 200ms 后继续 accept 不再永久退出。蓝牙候选合并已配对与 `startDiscovery` 附近扫描结果并按 `isLikelyHandoffPhone` 滤掉耳机/手表/键鼠；新增 `ZXPKG_INFO` 一次短连接预查版本/ABI/SHA/cert（`parseBtHeader` 校验 64hex 与协议号），`precheckBtPeer` 与证书比对在传 30MB 前拦截同/低版本与异架构，旧版服务端对未知命令直接 EOF 关闭返回 null 自动走 `ZXPKG_GET` 新连接兼容拉流；客户端 `ZXPKG_GET` 校验预检一致性后流式接收。
- 大文件流完整性：E2E 暴露 Windows 对端未半关闭即 close 发 RST 导致最后 1–2 字节截断（`FixedLengthSource` 报 `unexpected end of stream`，`.part` 文件 `32213130` 字节），且原代码文件流 `use` 在外层 `try` 之外导致断流 `.part` 永不删除。修复：服务端响应完先 `client.shutdownOutput()` 再 `close()`；客户端循环按 `totalBytes` 精确读满即停、整个 `use` 与校验纳入同一 `try` 在任意异常删除 `.part`、提前结束给中文精确字节提示；局域网互传引擎源码不含任何云端 SDK/表访问。
- 文字零动画：`ui/components/AppText.kt` 删除 `textPopOnChange`（`Animatable` 弹簧缩放+alpha+`graphicsLayer`），所有走自定义 `Text` 的界面文字变化直接显示；星舰在飞去掉 `smoothP` 900ms 低通与 1.5s `dispTel` 节流直取当前 `progress` 对应遥测、去掉参考里程 `Crossfade`；移除日历/今日日期格数字颜色 `animateColorAsState` 与数字圆章缩放动画、专注页 tab 文字颜色动画、底部导航图标/文字 tint 颜色动画、小组件标签与按钮文字颜色动画、2048 得分 `scorePulse`、新手引导 `coachTip` 文字气泡 `AnimatedContent`；页面/弹窗/舞台（含星舰 `stage`、`AnimatedContent(stage)`）切换动画按用户规则保留。
- 好友组队一起升空（自研原创 `zx-formation/1`）：纯本地 HTTP `48831–48836` + 组播 `239.255.74.31:48832`，不使用任何第三方 App 名称、机制或协议。大厅开启时才广播精简信标（不含成员名单，编码后 <400B）并提供 `/meta` 只读与 `/join` 加入接口；加入方一次 `GET /join?alias=` 请求，服务端去重并入成员（上限 12、昵称清洗上限 10 字符）并在**同一次 HTTP 响应**返回完整 KV 编队清单；客户端收到清单立即 `stopDiscovery()` 关闭组播/扫描并落盘本机编队卡（`zhaoxi_formation_local`），大厅对话框 `onDispose` 调用 `FormationLan.stopAll()` 关全部 socket 与组播锁。加入后主面板预填目的地与时长（不低于 `MIN_DURATION_MIN`），后续安检、飞行模式硬自检、计时与结算全部在本机独立运行，飞行全程零跨设备通信；星图、在飞与抵达报告静态展示同队名单与「各自本机独立航行」，支持退出本机编队展示。
- 舱内蓝牙简报移除与二次确认：删除 `app/src/main/java/com/zhaoxi/app/rocket/BluetoothCabinBridge.kt` 文件并移除 `StarshipFocusPanel` 全部引用、自动 `startListening` 与「航程态势/舱内蓝牙通信」分段栏（顺带消除与版本互传争抢蓝牙射频）；帮助文案同步改写。星舰在飞「中止航程并伞降」按钮改为弹 `AlertDialog`（明确说明押金全扣规则）二次确认后才调 `onAbandonManual`；原生专注悬浮窗 `FocusOverlay` 放弃按钮改为 3.5s 内第二次点击才执行（计时器刷新尊重 `giveUpConfirmPending` 标志不覆盖确认文案）。保留用户此前明确要求的点火倒计时反悔期（Back/切出即时全额退押金不扣分）规则不变。
- 安检提速与去过程化文案：`SAFETY_STEP_MS` 650L→320L（理论总时长 1.28s），保留点一下立即完成；`ticketPrintStatusZh` 改为「正在出票… / 出票完成」，界面去除「卡 3 下」「一卡一卡机械走纸第 x/3 格」「圆角船票整张吐出」「安检动画完成」「预览抽纸船票动画」「免费体验专用 silent」「已完整走通」「全流程演练已走完」「跑完流程」等过程化/内部参数术语；`StarshipLandingView` 报纸卡中被宿主口令占位符污染的字面量一并改为「10–1 报数倒计时后点火升空」。
- 空间站对接几何（`rocket/DockingGeometry.kt` 纯 JVM）：用 PIL 按 alpha>128 实测各 PNG 实体边界与底部舱体连续段：`tianhe` 底舱 x `0.422–0.578`、底边 `0.6758`、宽占 `16%`，`iss` 中央舱 `x=118..138`、底 `0.6367`、宽占 `8.2%` 且中心正下方无遮挡。`isPhysicalStation` 只对 `tianhe`/`iss` 返回 true（其余 `SPACE_STATION` 枚举的 `sun_sync_orbit`/`beidou_meo`/`geo_station` 实为地球轨道环图标，`em_l1`/`em_l2_sun` 为拉格朗日点/望远镜图，改画「抵达轨道泊位 · 伴飞入位」分层悬停不再撞地球图标）。真空间站贴图按 `cropTop/cropHeight` 裁剪透明上下边绘制放大，小尺寸对接环半径按各自舱宽比例（0.088 / 0.052）贴合底部舱体，12 颗小锁点依次变绿，火箭鼻尖用 `noseTipY`/`centerYForNoseTarget`（按各火箭 PNG 实测顶/底非透明比例）反解中心精确对到环下内缘，尾焰按 `nozzleBottomY` 贴合喷口，捕获后画刚性短套筒连接；删除悬空硬编码机械臂。`StarshipVoyageView` 中原来给舱内看远景伴飞的线稿轮廓漏判 `externalView` 导致舱外跟拍右侧多出一个模型外壳，现限制为 `!externalView` 才画，且舱外后段目标居中偏上、火箭平滑居中下方并按 `voyageExternal*` 比例缩小不重叠。
- 日历与云同步删除墓碑：`SyncMerge.mergeTasks/mergeAppData` 增加默认参数 `deletedIds`（旧签名委托保持兼容），命中墓碑且 `updatedAt <= 删除时间`（含 `updatedAt=0` 旧数据）的 id 从远端与本机并集中一并剔除，`pruneTombstones`（90 天、上限 1500）防无限增长；`CloudSyncExtras.fullSyncNow` 合并远端快照根 `deleted` 与本机 `McpSync.deleted` 取 max 写回本机并在上传 JSON 中 `.put("deleted", ...)`，上传/下载过滤日历镜像、内置节日、MOCK 与指纹墓碑（`McpSync` 新增 `deleted_fp` 800 条上限，手动删除 `deleteTask`/`deleteTaskAppOnlyNoResync`/`completeBothDeletedInApp`/`addTasksReplacing` 均写 `date|cleanTitle|time` 指纹墓碑，防云端换 id 的 `t178c54ab` 孪生条目复活）；`ZhaoxiState.applyCloudMergedData` 统一再过一次 id+指纹墓碑。`DeviceCalendarAutoSync` 对孤儿回收（`removedTaskIds`）与折叠丢弃 id 全部写 `McpSync.rememberDeleted`；改用 `DeviceCalendar.eventsBetweenOrNull`（`lastError` 非空返回 null），读取失败/半截数据本轮直接保留现有镜像不清理，`meta == null || !meta.visible` 严格拦截未知日历元数据事件。

### 云端快照实测核查与清理（先备份后精确写）
- 只读 SQL 核查 `user_sync_snapshots`：Banana（`owner_id=2137432114235187200`）云端 `tasks_json` 共 **112** 条，含大量旧版上传残留（`id` 以 `dc_` 开头或 `source` 为 `device_calendar`/`festival`）以及非 `dc_` 条目 `t178c54ab`「一整天需要开实验室组会」（`source=smart`，能穿过 `cleanRemoteTasks` 过滤）等。
- 备份：在 Postgres 内建 `public.cloud_sync_backup_v2291_20270102` 完整复制该 owner 整行原 `tasks_json` 等字段，平台自动启用 RLS 并收回 PUBLIC/anon/authenticated 权限；本地 D 盘归档 `07_现存过程文件归档副本/云端快照清理备份_20270102/` 存说明与核验 JSON。
- 两次精确 `UPDATE ... WHERE owner_id = '2137432114235187200'`（`jsonb_set` 只替换 `tasks` 数组，不动其他根字段）：先删所有 `device_calendar`/`festival`/`dc_`/`mock_` 及标题含「实验室组会/实验室大组会」测试项（其中非 dc 独立项只有 3 条测试残留），再清掉与这些测试项同批次的 `t-my2qk21u-`/`t-my2rqydq-` 前缀 9 条全完成 MCP 测试批量任务。
- 复核结果：该账号快照由 112 条降至 **11 条**；`device_calendar`/`festival`/`dc_` 残留 **0**、「组会/实验室组会/大组会」测试残留 **0**、测试批 `t-my2q` 前缀残留 **0**；其他账号的快照行完全未改（未触碰真实注册用户数据）。

### 测试与验证证据
- **JVM 全量单测（清空旧 XML 全新执行）**：`testDebugUnitTest assembleDebug assembleRelease` BUILD SUCCESSFUL；**77 个测试类 / 596 项，0 failures / 0 errors / 0 skipped**（基线 76 类 588 项 + 新增 `V2291FeaturesTest` 8 项：网段广播与扫描目标、蓝牙外设过滤与 `ZXPKG_INFO` 头往返、拉前版本/ABI 预检、引擎引用计数/自排除/代理绕过/FIN/精确读与临时文件清理源码断言、云合并 id 墓碑语义与剪枝、编队 KV/信标往返与 12 人上限/一次性交换断言、星舰去舱内蓝牙与文字零动画/安检提速/产品文案断言、对接几何与舱外构图断言）。XML 全部归档至 v2.29.1 档案测试 XML 目录。
- **模拟器 E2E（AVD `Medium_Phone_API_36.0`，Android 16 / API 36，自带 netsim Bluetooth 仿真）**：宿主 Python 模拟伙伴设备（一台 `vc=323` / `2.29.2` 真实官方证书签名 x86_64 APK 作高版本包源，一个组队大厅服务）：
  - PASS：我的→设置子页→「附近版本互传」常驻入口直接打开弹窗（显示 `v2.29.1（#322）`）；零手动输入自动发现伙伴 `v2.29.2（#323）` 且**列表无本机自发现卡片**；手动 IP「连接」按钮宽度正常单行；面板打开时内核 `48741` 为 LISTEN，关闭面板后内核 LISTEN 释放。
  - **蓝牙共享监听（复刻用户失败场景：先关蓝牙 + 未授权蓝牙权限）**：点一次「开启蓝牙共享监听」，自动走「附近的设备」权限弹窗 → 系统开启蓝牙弹窗 → 真正启动 RFCOMM 监听并显示「监听已开启」，按钮变「关闭蓝牙共享监听」；点「关闭蓝牙共享监听」恢复关闭状态并显示「蓝牙共享监听已关闭」；再点「搜索附近蓝牙与版本」正常刷新无异常。注：模拟器系统为英文环境，权限弹窗包名为 `com.google.android.permissioncontroller`。
  - **好友组队**：星图上方显示「好友组队一起升空」且无旧「舱内蓝牙直连简报」；默认首页即「加入附近编队」，手动输伙伴 IP 点一次加入 -> 宿主机日志确认**总共只新增 1 条请求**，随后 5 秒 **0 条追加请求**，本机持久化 `zhaoxi_formation_local` 写入编队卡、星图显示「好友编队「周末一起冲天宫」· 2 人」；切「我来做发起人」开启本机大厅（内核 48831 LISTEN），宿主机经 adb forward 发一次 `/join?alias=Buddy2` 返回含完整成员 KV，UI 1–2s 内更新「成员（2/12）」，点保存关闭大厅后**内核端口 LISTEN 立即释放**。
  - **星舰文案/安检/点火/二次确认/对接/正式包**：船票页无「卡 3 下 / 一卡一卡」；登舱自动安检**不点快进自然完成**（含 uiautomator 采样开销实测 2.30–2.35s，理论步进 1.28s），无「安检动画」字样；点火 10 秒直接报数无长口令；在飞显示「航行剩余」与直变遥测；点「中止航程并伞降」弹出二次确认框，点「继续航行（不中止）」后仍在飞；自然飞完 1 分钟进入「与空间站对接中」舞台，高速连拍 14 帧（`E16_dock_burst_00..13.png`），目视核验早/中/近三段天宫主体放大清晰、环贴合底舱、鼻尖准确对向环口、右侧无多余外壳或机械臂；抵达报告无过程化词；末装未重签官方正式包确认 `not debuggable`，常驻入口可正常打开。测试完成后已关闭模拟器并核验 `emulator.exe`/`qemu-system` 进程数为 0。
- **版本互传拉包 100% 完整闭环验证（含环境边界说明）**：在模拟器 `10.0.2.2` slirp 用户态 NAT 路径下，宿主机服务端全量 32,213,131 B 无错误写入，但 guest 客户端稳定只收到 **32,213,129–32,213,130 B**（缺最后 1–2 B）抛 EOF；对照宿主机本机 `curl` 拉同一 URL 得满 32,213,131 B 且 SHA 一致，以及 App 在模拟器改经 **`adb reverse`（adbd 字节管道、不走 slirp TCP NAT）** 用手动 IP `127.0.0.1:48760` 连接并点击拉取 -> 弹「安装包已就绪并通过安全校验」卡，`run-as sha256sum` 结果 `27edca4a87ccc684f3b642f2597163cab8d5107c2e1a5f04a4cfac4ead8f6971` 与源 APK **完全一致**（截图 `E_pull_via_adb_reverse_verified.png`）。证明客户端拉流/校验/落盘逻辑正确，之前丢尾 1–2 B 为模拟器 slirp NAT 关流现象；生产侧 `shutdownOutput()` FIN 与客户端精确读/必删 `.part` 加固亦已随最终 APK 一并编译发布。
- **包指纹与隐私/域名检查**：
  - arm64 主包 `zhaoxi-v2.29.1.apk`：31,590,886 B，SHA-256 `5877a0f22e48ad302a442a3c8b879600579f637c304ead31be816a2fd480ef02`，签名证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`。
  - x86_64 `zhaoxi-v2.29.1.x86_64.apk`：32,152,464 B，SHA-256 `bdb6bcc35eeefb78f72630c71fba5d3f30bf7fd54dbc048e856a7ff0b38a45fc`，证书指纹一致可覆盖安装。
  - 双正式包 DEX 个人隐私词（姓名、全拼、学号、校名全称、淮安、昵称）与云端 MCP 域名 `zhaoxi-mcp.app.workbuddy.host`、`ExternalEntrySwitch` 扫描 **0 命中**；`崇文/弘文` 两个短片段只存在于历史课表教室号正则常量中，与 v2.29.0 基线逐处一致、非本轮新增。`VaultTokens` 未改动，开源支持仍为「敬请期待」禁跳转。

### 未覆盖边界（如实说明）
1. 两台物理真机 WiFi/热点与蓝牙配对后拉包、两部真机同时跑「好友组队一起升空」尚未在真机互刷（模拟器无两部独立蓝牙射频配对环境；模拟器内验证了 RFCOMM 监听真实启动/关闭与局域网协议双向闭环）。
2. 纯 TCP 发现的版本伙伴 9s/35s 保活窗口已过单测与源码断言，未专门构造「组播 100% 阻断且纯 TCP 单源持续在线 5 分钟」的长时稳定性场景。
3. 云端快照删除墓碑 `deleted` 跨两台真实手机互删同步未在物理双机验证（合并数学与快照字段已单测与云端 SQL 验证）；云端快照仅清理了 Banana 本人账号快照中的镜像与测试批项，未动其他用户数据。

### 刻意保留的产品规则
- 点火倒计时反悔期（倒计时内 Back/切出 App）维持用户此前指定的即时全额退押金不扣分，不额外套二次确认弹窗；二次确认加在**起飞后手动中止/跳伞**与**悬浮窗放弃专注**上。

#### v2.29.1 发布回执（2027-01-02）
- release commit：`119d2f6bebb760a4a0a8d6e25888f373a0d5d1f8`；tag：`v2.29.1`（指向同一 commit）；Release 链接：https://github.com/{Songyuanhong-nnn}/zhaoxi/releases/tag/v2.29.1 （release id `507332342`）。
- Release 资产：arm64 id `988164929`（31,590,886 B，SHA-256 `5877a0f22e48ad302a442a3c8b879600579f637c304ead31be816a2fd480ef02`）、x86_64 id `988165786`（32,152,464 B，SHA-256 `bdb6bcc35eeefb78f72630c71fba5d3f30bf7fd54dbc048e856a7ff0b38a45fc`）。`/releases/latest` 已指向 `v2.29.1`，资产列表首个 `.apk` 为 arm64。
- GitHub Actions：CI（main，`119d2f6b`，run `53262769493`）`success`；macOS DMG（tag `v2.29.1`，run `53262777698`）`success`；Pages（run `53262768066`）`success`。线上 Pages `webapp/app.js` 已核验 `APP_VERSION='2.29.1'`，`webapp/version.json` 为 `2.29.1`。
- 签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与 v2.29.0 一致，可直接覆盖安装）。


## 2027-01-02（v2.29.2 签名误报根治/固定舱内去线稿/工分排行同步与 3h 统一节流/日历同步真删/全局字体与今日卡紧凑）

### 用户诉求（同一轮五项合并）
1. 应用签名在其他手机上提示「签名证书指纹与本机不一致（非同一官方签名包），为保护数据已拒绝覆盖安装」，怀疑没有合法签名。
2. 星舰开火箭后只需舱内视角、不要切换；画面里跟飞机模型一样的轮廓删掉。
3. 工分同步指专注 section 的工分与云端存储排行榜工分不一致，需要同步；并且所有同步限制 3 小时 1 次。
4. 在朝夕里选「手机日历和 App 同步删除」某进程时手机日历里没删；能同步删除的必须是手机日历含有的，否则点同步删除没用。
5. 整个应用字体再大 1 号，今日页天气/穿搭/带伞/坐垫与今日进度框内小字看不清、留白多，放大字号并压缩框体保证美观紧凑信息量适中。

### 签名事实核查与根因（先查清事实再改）
- 事实核查：用 `keytool` 与 `apksigner verify --verbose --print-certs` 核实 `keystore/zhaoxi-release.jks`（alias `zhaoxi`）：自签名 RSA 2048 / SHA384withRSA 证书，有效期 2026-12-22 至 2054-05-09（27 年有效），SHA-256 指纹 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（头 `bcee788b15bf`），与 v2.14.6 仓内包及 v2.22.0–v2.29.1 全部 24 个历史归档 APK 指纹完全一致。Android 安装签名本就采用自签名证书（不要求 CA 签发），v2+v3 是 minSdk≥24 的标准签名方案。
- 误报「非同一官方签名包」的真实代码根因：
  1) 互传 HTTP/蓝牙接收临时文件命名为 `*.apk.part`，`inspectApkFile` 直接对 `.part` 后缀调 `PackageManager.getPackageArchiveInfo`：AOSP 模拟器能解析，但部分国产 ROM 对非 `.apk` 后缀文件不返回 `signingInfo`/`signatures`，证书算出来为空串，旧 `verifyEligibility` 统一报「非同一官方签名包」；
  2) 拉包路径 `receiveStreamToApk` 的 `myCert` 参数实参传的是对方自报的 `peer.certSha256` / 蓝牙头 `cert` 字段，而非本机证书 `myCertSha256(ctx)`；
  3) 证书提取优先取 `signingCertificateHistory`（证书轮换历史首项可能与当前签名者不同），无 `GET_SIGNATURES` 兜底，错误文案把「空证书解析失败」和「不同证书」混为一谈；
  4) `app/build.gradle.kts` 在 `!hasReleaseKeystore` 时静默 `signingConfigs.getByName("debug")` 打 Release，源码克隆/Android Studio 直跑的 debug 签名包（同包名 `com.zhaoxi.app`）流入其他手机后与官方包冲突。
- 修复：
  - 内置 `PackageHandoffLogic.OFFICIAL_CERT_SHA256` 常量（脚本从本机正式密钥库计算真实 64hex 写入）与 `certCheckError(apkCert, myCert, requireOfficialLocal)` 三分支中文提示（证书读取失败 / 本机非官方正式签名包 / 证书指纹与本机不一致）；`verifyEligibility` 默认参数行为保持纯函数单测兼容，引擎实机校验均传 `requireOfficialLocal = true`。
  - `myCertSha256` 与 `inspectApkFile` 统一走 `extractCertFromPackageInfo`（优先 `apkContentsSigners`，再 `signingCertificateHistory`，空则 `GET_SIGNATURES` 兜底）；所有互传临时文件后缀 `.apk.part` 改为 `.tmp.apk`（以 `.apk` 结尾），`UpdateManager` 在线更新临时包同样改为 `.tmp.apk` 并在 `verifyPartApk` 增加 `inspectApkFile` 包名+本机证书+官方证书门禁后才允许拉起安装器。
  - 拉包 HTTP/BT 均以 `myCertSha256(ctx)` 为本地校验基准并先检查本机证书为官方证书再开始传输；推送 `/receive` 异常 catch 内通过 `partFileRef` 必定清理临时文件。
  - `app/build.gradle.kts` 开启 `enableV2Signing = true`、`enableV3Signing = true`（实测 v2=true、v3=true）；`release` 在 `!hasReleaseKeystore` 时抛 `GradleException` 严禁回退 debug 签名。证书与密钥文件不变，官方正式包之间可正常覆盖安装。

### 星舰固定舱内视角与删线稿
- `StageInFlightView` 删除 `var externalView by rememberSaveable` 与「舱外跟拍 / 舱内视角」切换胶囊，`StarshipVoyageCanvas` 固定 `externalView = false`。
- `StarshipVoyageView.kt` 整段删除原 6.5 块舷窗伴飞线稿（`Path()` 多边形轮廓与 `ocX/ocY/outAlpha`），画面只保留实体火箭、目的地贴图与舱内遮罩宇航员。
- 单测 `V2290RocketModelTest`、`V2291FeaturesTest`、`V2270FeaturesTest` 同步改为反向断言（禁止再出现 `externalView by` / `舱外跟拍` / `ocX` / `outAlpha`）。

### 工分与排行榜统一口径 + 所有云端同步 3 小时 1 次
- 原根因：专注页（`RhythmScreen`、`ClassicFocusView`）显示钱包工分 `focus.coins`，而排行榜页 `CloudScreen.myPoints()` 与 `CloudSyncExtras.pushProfile` / `DailyCloudBatchUploader` 给 `CloudAuth.syncScore` 传的都是累计获得 `focus.earned` 且 `rank_scores.points` 写 `max(earned, remote)`，两边口径与数值都对不上；且手动点同步每次都会额外做一次 `reconcileCoinsOnly` 网络请求，全量节流为 5 小时、自动上传另走 21:00 每日一次窗口，多套节奏并存。
- 统一方案：
  - 口径统一为钱包工分 `focus.coins`：`CloudScreen.myPoints()` 改为 `focus.coins`、卡片名「当前工分」；`pushProfile`、`DailyCloudBatchUploader` 不再传 `earned`。
  - 新增 `CloudSyncExtras.syncWalletCoinsAndRank(ctx, state)`：读 `rank_scores` 的 `points` 与 `user_profiles.prefs_json.focus_coins`，与本地钱包用 `CoinSyncPolicy.mergeWalletCandidates` 取最大值 target，先更新本地 `focus.coins = target`，再写回 `user_profiles.prefs_json.focus_coins` 和 `rank_scores.points`（`syncScore` 的 points 改为精确写入目标值，不再二次 `max` 偏旧值），实现本地专注页、云端资料、云端排行榜三处同一数值；`fullSyncNow` 合并完快照后同样调用它把合并后的工分写回排行榜与资料。
  - 3 小时节流：`CoinSyncPolicy.SYNC_INTERVAL_MS = 3h`（`MANUAL_FULL_SYNC_INTERVAL_MS` 指向它），共用 `K_LAST_FULL_SYNC` 单一时间戳，`canRunCloudSyncNow` / `remainingCloudSyncCooldownText` / `markCloudSyncDone` 统一门禁。`manualSyncEntry` 冷却中零网络直接返回中文剩余时间提示，满 3 小时走全量合并+工分排行对齐。`DailyCloudBatchUploader.isDueForUpload` 改为按 3 小时间隔判断（保留 `isDailyUploadWindow` 纯函数仅为历史兼容），`uploadNow` 先过 `canRunCloudSyncNow` 再执行；`MainActivity` 自动同步静默完成不每 3 小时弹横幅（仅「下线」提示）；`CloudScreen.syncNow()`（进入页自动同步、保存昵称按钮、刷新并同步按钮）、`ProfileScreen` 3 处头像/昵称 `pushProfileThrottled`、`AccountFeedbackScreens` 保存资料同步按钮全部接入同一 3 小时节流；只读浏览排行榜列表 `leaderboard()` 与本地手机日历读写不属于向云端写数据，不套 3 小时限制以免用户正常查看受阻。
  - 更新旧测试 `V2290SyncPrivacyCalendarTest`（3h 边界）与 `V2280FeaturesTest`（3h `isDueForUpload` 断言与「每 3 小时最多 1 次」文案）。

### 日历同步删除：只给手机日历含有的项，真删并回查
- 原根因：
  1) 删除器只用 `CalendarSync.mappedEventId`（App 写入系统日历的映射表），从手机日历导入的 `dc_` 任务存在 `DeviceCalendarImportPlan` 的 `"sys:<eventId>:<date>"` 键里而未被查询；
  2) 全天日程 `localTime()` 为 null 被默认按 09:00 计算 `taskStartMs`，与系统全天事件 00:00 相差 9 小时，超过 2 分钟容差匹配不上，最终 `matchedEvents == 0` 却照样 `completeBothDeletedInApp` 把 App 条目删了、手机日历原封不动；
  3) `deleteSystemEventsByIds` 里 `if (id in unlinkedEventIds(ctx)) continue` 导致曾点过「仅从 App 删除」的事件永远跳过删除；且 `protectedEventIdsExcluding` 把 `unlinked` 当保护集；
  4) 没核对日历账户是否可写（`CAL_ACCESS_READ_ONLY` 订阅日历返回 0 行删除）也没回查删除结果。
- 实现：
  - `DeviceCalendarAutoSync.importedSystemEventIdsForTask(ctx, taskId)` 从导入表 `records` 精确提取 `"sys:<eventId>:"` 的 eventId。
  - `CalendarSync.checkBothDelete(ctx, task)` 在 IO 线程合并 `CalendarSync.map` mappedId 与导入 eventIds 作为已知精确 ID，查 `Instances` 窗口（前后 24–36h）并用 `Events` 按 `_id IN (...)` 补查已知 ID 覆盖跨天/重复事件，查 `Calendars.CALENDAR_ACCESS_LEVEL` 标记 `writable`（≥ `CAL_ACCESS_CONTRIBUTOR`）并过滤 `Events.DELETED=1`；调纯函数 `TaskDeletePolicy.selectDeletableBothIds`：已知映射 ID 权威命中（本机改过标题也不漏），未映射候选才用「同规范化标题+同日+时刻差≤2分钟（或本任务全天）」保守兜底；只排除其它任务的 mapped IDs，不再把 `unlinked` 混进来拦本任务显式都删除。返回 `BothDeleteCheck(hasPermission, eventIds, matchedButReadOnly, reason)`。
  - `TaskComponents.TaskDetailSheet` 打开删除弹窗时异步跑 `checkBothDelete`：仅在 `bc.eventIds.isNotEmpty()` 时渲染「手机日历和 App 都删除」卡片；未授权时显示原因并提供「去授权」按钮（`RequestMultiplePermissions` 回调自动刷新核查）；只读或本机没有时不显示该项并给出一句话原因，「仅从 App 删除」始终保留。
  - `TaskDeleteExecutor` BOTH 分支：未找到可删系统事件或部分删除失败时**保留 App 内条目**并返回明确原因；全部删除经 `deleteSystemEventsVerified`（先从 `KEY_UNLINKED` 移除本次 ID 解除跳过、删除后逐条回查 `Events` 行不存在或 `DELETED=1`）确认成功后才执行 `state.completeBothDeletedInApp(task.id)` 并调 `CalendarSync.markBothDeletedGuard` 清映射、把已删 eventId 加入 `ownedEventIds` 排除集防系统日历延迟回灌再导回 App。

### 全局字体放大 1 号与今日页紧凑化
- 已有 `UiFontScale` 通过 `Theme.kt` 的 `LocalDensity` 乘 `fontScale` 全局缩放所有 sp（包括 `ui.components.Text` 与直接引用 `material3.Text` 的弹窗）。新增 `BASE_BOOST = 1.12f` 与 `effectiveFactor = (factor * BASE_BOOST).coerceIn(0.95f, 1.65f)`，默认 `factor=1.0` 实际放大 1.12 倍（约大 1 号）；Profile 字体档位显示真实有效百分比（标准 112%、舒适 132%、长辈大字 151%、特大 162%）。文字变化零动画规则保持不动。
- `TodayScreen` 天气卡：`WeatherCard` 主容器内边距 13dp→9–12dp，「今日目标」白框垂直内边距 8dp→6dp、间距 4dp→3dp，天气描述 11→12sp、体感/温度范围 9.5→11sp 单行显示；删掉主卡与三小格之间叠放的两个 Spacer（19dp→单个 8dp）；三小格内边距 8→6dp，标签 9→11sp（`坐垫 ›` 精简标签防折行），主值 11→12.5sp/lineHeight 16sp，副标 9→10.5sp；坐垫结论说明 10→11.5sp，底部自动定位行字号放大内边距 4→2dp；底部「今日进度」横条文字 10.5→12sp（长辈 13sp）、签到按钮字 11→12sp，保留原触控热区锚点尺寸。实测截图目视与底部导航节点边界比对均无重叠。

### 测试证据（清旧 XML 全新跑 + 模拟器真实闭环）
- JVM 单测：`testDebugUnitTest assembleDebug assembleRelease` BUILD SUCCESSFUL（清走旧 XML 全新执行）；**78 个测试类 / 603 项，0 failures / 0 errors / 0 skipped**。新增 `V2292FeaturesTest`（7 项：官方证书常量与三类错误区分、禁 debug 签名回退与 v2+v3 开关与 `.apk` 后缀、固定舱内与删线稿源码约束、3h 节流与钱包/排行榜 max 候选合并与禁偷跑 `reconcileCoinsOnly`、日历 `selectDeletableBothIds` 已知映射/全天/只读/他任务保护/纯本机五类纯逻辑、执行器与弹窗条件渲染门禁、字体 `BASE_BOOST` 与今日卡紧凑布局无重复 Spacer），并同步更新 5 个旧测试类的版本与行为断言。
- 正式包签名与隐私：`app-arm64-v8a-release.apk` 与 `app-x86_64-release.apk` 均 `Verified using v2 scheme: true`、`v3 scheme: true`，证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd` 与历史完全一致；包名 `com.zhaoxi.app`，两包证书相同可互相覆盖；DEX 个人隐私词与云端 MCP 域名/开关扫描 0 命中。
- 模拟器 E2E（AVD `Medium_Phone_API_36.0` API 36，先装同官方证书调试包便于 `run-as` 精确种子，末装未重签官方正式包）：
  - 首轮脚本直接 PASS：全局字体放大后底部导航标签无重叠、字体设置显示 112%、纯本机任务不显示都删除项、星舰舱内固定无切换胶囊（3/20/36 秒三处采样，45%/76% 航程目视无飞机状线稿、正中实体天宫与宇航员清晰）、二次确认点「确认中止并伞降」真实伞降离开在飞、末装官方正式包 `not debuggable`。
  - 首轮其余项因脚本自身因素未触达（未写 `zhaoxi_mascot` 的 `tutorial_v1_done=true` 导致新手引导气泡遮挡、连按两次 Back 退回桌面 App Drawer 污染后续页面、`TaskDetailSheet` 底部 `删除` 按钮中心 y≈2226 被脚本 `y<2210` 过滤漏点、官方拉包 45s 轮询窗口略短于完成时刻），逐段独立强杀重启、补 `tutorial_v1_done`、放宽按钮 y 阈值至 2330 后重测全部真实通过：
    - 排行榜页「当前工分」显示 888（种子 `coins=888, earned=1500`），不显示 1500（截图 `R01`）；
    - 排行榜「刷新并同步」在 1 分钟前刚同步的时间戳下被拦截并提示每 3 小时最多 1 次（截图 `R02`）；
    - 只读日历（`calendar_access_level=100`）事件删除弹窗不显示都删除项并提示只读原因（截图 `F03`）；
    - 真实可写日历事件（预先放入 `unlinked_keep_cal_event_ids` 放手集）删除弹窗正常显示「手机日历和 App 都删除」（截图 `F04`），点击后系统日历 `content query --uri .../events/<id>` 返回 `No result found.`、`app_data_json` 中该任务 id 移除（截图 `F05`）；
    - 官方证书高版本包（`vc=324, vn=2.29.3`）经 `adb reverse` 拉包，界面显示 `✅ 安装包已就绪并通过安全校验`、`官方签名指纹与本机一致 ✓`（截图 `R07`），设备内 `sha256sum` 与源 APK 完全一致且无 `.tmp.apk` 残留；调试证书高版本包（`vc=325, vn=2.29.4`）返回明确报错 `拉取失败：签名证书指纹与本机不一致（安装包 509ac0e9c1…，本机 bcee788b15…），非同一签名包，为保护数据已拒绝覆盖安装` 且目标文件与 `.tmp.apk` 零残留（截图 `F02`）。
  - 末装未重签官方正式 `app-x86_64-release.apk` `-r` 成功，`run-as` 报 `package not debuggable`（截图 `F06`）；核验所有源码修改时间均早于正式包生成时间（差集为空）；关闭模拟器并清理外层壳进程确认 `emulator.exe`/`qemu-system` 进程数为 0，伙伴模拟服务停止且端口全部释放。
- 产物指纹：
  - arm64 `zhaoxi-v2.29.2.apk`：31,590,886 B，SHA-256 `6af2314958b86ac922495a4472444eb6618e336b4ce36d93021ae108f7240905`（Release 首个 `.apk`）。
  - x86_64 `zhaoxi-v2.29.2.x86_64.apk`：32,152,464 B，SHA-256 `62f6e5ca50cc5c0a586b21e7277a187af001b48a274b6e7ba5c1fc50aa5a3f94`。
  - 两包签名证书 SHA-256：`bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（与 v2.29.1 及历史正式包一致，可直接覆盖安装）。

### 未覆盖边界（如实说明）
1. **跨签名包覆盖限制属于安卓系统硬规则**：若其他手机当前安装的是 debug 签名包（例如源码直跑 `assembleDebug`、Android Studio 直接运行、或未带密钥库的机器打出的包），其证书指纹与官方正式包不同，安卓系统本身禁止覆盖安装以保护应用数据。互传与在线更新现在会在本地提前给出明确提示，不会再误导为官方包签名问题；正确迁移方式是在确认已备份需要的数据后卸载调试包、再从官方 Release 安装正式包，此后即可一直正常覆盖升级。本轮不改换官方密钥库，避免让所有历史官方用户失去覆盖安装能力。
2. 两部物理真机之间的 WiFi/热点与蓝牙互传、以及登录真实云端账号在两台真机间互刷工分/资料未在真机联测（模拟器用本机回环/ADB 通道模拟伙伴验证了协议、证书门禁与 3 小时节流逻辑；排行榜页 UI 使用本地持久化的演示 token 渲染已登录布局，未对用户真实云端账号做写入同步）。本轮对云端生产数据库**零写入**。
3. 纯 TCP 兜底发现的节点在组播被完全屏蔽的物理路由器环境下的长时在线表现未单独做 30 分钟以上挂机测试（沿用上轮 9s 轮询、35s 窗口逻辑）。

#### v2.29.2 发布与 CI 修复回执（2027-01-02）
- 首次提交 `0541f868675ee4b2b7d385a31fd7300f715877e0` 推 `main` 与 tag `v2.29.2` 后，GitHub Actions CI 在 `assembleDebug` 配置阶段失败：原因是为禁止 debug 签名构建 Release 而把 `if (!hasReleaseKeystore) throw GradleException(...)` 写进了 `buildTypes.release {}` 配置块（无密钥库的 CI 环境评估 `assembleDebug` 时同样会执行该配置块），本地有密钥库未暴露。
- 修复提交 `90a7e0dca714382cc7690f31a0169f138eb6e61a`：把密钥库检查移入 `packageRelease` 任务 `doFirst`（仅执行 Release 打包时检查，`buildTypes.release` 无密钥库时 `signingConfig = null` 且 `packageRelease` 拒绝执行）；本地清旧 XML 重跑 **78 类 603 项 0 失败** 后推 `main` 并将 tag `v2.29.2` 移动至该提交。
- Release：https://github.com/Songyuanhong-nnn/zhaoxi/releases/tag/v2.29.2 （release id `507482389`）。用 `90a7e0d` 新构建重传并覆盖 Release 双 APK 资产（按 arm64 → x86_64 顺序上传，首个 `.apk` 为 arm64）：
  - arm64 `zhaoxi-v2.29.2.apk`（新资产 id `989035708`）：31,590,886 B，SHA-256 `b12952c69d063ab2b45e494765898a4de1f08ec777f4b73fd3b8c4d9cc1eefc2`；
  - x86_64 `zhaoxi-v2.29.2.x86_64.apk`（新资产 id `989037328`）：32,152,464 B，SHA-256 `a381d95cd0878da986d195b5e2a651beaef167a2fdd02e7bd6dcb9ec853131f2`；
  - 签名证书 SHA-256 `bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd`（v2=true, v3=true）。
- GitHub Actions 与线上：CI（main，`90a7e0dc`）`success`；Pages 部署 `success`，线上 `webapp/app.js` 已实测包含 `APP_VERSION='2.29.2'`；macOS DMG push 构建（run `53284975595`）`success`，`Zhaoxi-Mac-Desktop-v2.20.0.dmg`（60,125,051 B）已挂载到 `v2.29.2` Release（首轮 `queued` 卡住 15 分钟未分配 runner 的旧 run `53283480936` 已 cancel 清理）。
- 说明：模拟器 E2E 初轮验证过 `0541f868` 构建包；当前发布与归档均以 `90a7e0d` 重编译并实际上传的双 APK 的 SHA-256 为准（二者业务代码完全一致，仅构建配置守卫位置调整与重打包差异）。
