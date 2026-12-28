# 朝夕 Zhaoxi

<div align="center">

<img src="docs/assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**一句话拆成日程，像逛小镇一样专注，把每一天过成自己的作品。**  
本地优先的日程 / 习惯 / 专注 App：Android 原生 + 跨端网页 PWA + Windows 桌面版。

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**语言 / Languages:**
**简体中文** · [English](README.en.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](docs/readme/de.md) · [Français](docs/readme/fr.md) · [Español](docs/readme/es.md) · [Русский](docs/readme/ru.md)

[下载 APK](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [打开网页版](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [产品官网](https://songyuanhong-nnn.github.io/zhaoxi/) · [更新日志](CHANGELOG.md)

</div>

---

## 这是什么

朝夕是一款**本地优先**的个人日程与专注 App：把一句话倒进去，四道确定性逻辑门把它拆成作业 / 考试 / 会议 / 任务并排好时间；今天、日历、专注、我的四个页面互相联动；数据只存本机，不注册、不联网也能用。

- **一句话智能拆解**：时间、对象、类型、提醒四道逻辑门，支持口语、相对日期、时段与截止时间
- **今天与日历**：今日安排、周概览、自适应月历、智能排期，记账为独立分区
- **习惯与桌面**：习惯日历 + 4×4 桌面组件，不开 App 也能打卡
- **专注 · 像素小镇**：作坊计时换工分；8 位生成式居民各有日程、记忆与对话
- **课表与考试**：内置离线 OCR，拍照识别课表网格与准考证
- **小工具**：英语背诵、每日英语新闻、矩阵化简器、悬浮译、日记本，集中在一处
- **双端远控与互传**：同一 Wi-Fi / 热点 / 蓝牙下，触控板远控 + 照片 / 视频 / 文档互传
- **重要日程优先卡**：任务详情 / 卡片点星标标记重要；今日页只置顶最近一个（进行中显示进度，否则倒计时），截止日期不进入
- **朝夕账号与云排行榜**：邮箱登录 / 验证码注册，工分榜与使用时长榜云端同步（只存昵称、累计工分、使用时长）
- **可选 AI 与 MCP**：接自己的 OpenAI 兼容模型，或让手机 AI 助手经 MCP 读写日程

## 主要功能

| 模块 | 能力 |
|---|---|
| 智能拆解 | 时间 / 对象 / 类型 / 提醒四道逻辑门；口语、相对日期、时段、截止时间、跨句补全 |
| 今天 & 日历 | 今日安排按紧急度排序，周概览左右滑，月历、智能排期、独立记账分区 |
| 习惯 & 组件 | 习惯标签与打卡日历；4×4 桌面组件单分栏切换、确认后打卡 |
| 专注 · 小镇 | 作坊计时得工分；8 位居民记忆流 / 日程 / 对话 / 好感；支持一起专注 |
| 课表 & 考试 | 离线 OCR 识别课表网格与准考证；课程、考试投影进日历和今天 |
| 小工具 | 手机远控与互传、英语背诵、每日英语新闻、矩阵化简器、悬浮译、日记本 |
| 双端互传 | 独立文件通道（TCP 47812 / 蓝牙），2 GB 上限，SHA-256 校验，双向发送 |
| 更新 & 备份 | 应用内检查 GitHub Release 并下载安装；JSON 导出 / 导入备份 |

## v2.14.4 重点更新

- **专注页顶部层级与刘海避让修正**：标题「专注」固定在最上方并完整避开刘海与状态栏安全区（经典专注模式也保留标题）；「小镇探索 / 经典专注」切换条与「英语阅读与背诵」依次下移到标题下方，地图与专注主线再往下排，不再顶到刘海。
- **小镇 22 个中外节日，中国节日最优先（14 个）**：春节、元宵、龙抬头、清明、端午、七夕、中秋、重阳、腊八、冬至、元旦、劳动节、儿童节、国庆全部配专属装饰与居民祝福；另含情人节、愚人节、复活节、母亲节、父亲节、万圣夜、感恩节、圣诞节 8 个世界大节。内置 **2020–2060 精确农历与节气换算**（含闰月，全量 14,952 天零误差校验），节庆面板分「中国节日 / 世界大节」可随时预览。
- **小镇防穿模与建模精修**：道路全网整改（不再穿过第四档巧工阁等建筑/农田），统一按地面纵深 Y-Sort 遮挡；补齐道具碰撞、摊位与小船等画面，修复居民锚点落水与热区错位；地图标签全部深底浅字高对比（WCAG ≥ 4.5）。
- **横屏防误触**：横屏只认摇杆与互动键，点画面绝不触发移动。
- **看漂提竿钓鱼重做**：去掉连点稳线，纯看漂抓时机（假动作试探漂 + 品质越高提竿区间越窄 36%/27%/19%/12%）；17 种鱼分四品质，支持**卖工分、吃掉加饱腹、送朋友加好感**与鱼篓一键卖鱼（安卓与网页同步）。
- **节庆互动与布局**：圣诞帽全镇同戴、彩花球喷彩带并听居民祝福、圣诞领姜饼、生日蛋糕庆生；专注页小镇上移、删除直接种菜保留一起专注同服；包含适老字体、本地短信通知线索、时间框架 NLP 与云端 AI 配额等改进（完整历史见 [CHANGELOG.md](CHANGELOG.md)）。JUnit **290 项**测试全部通过。

## 下载与使用

### 下载

| 端 | 方式 | 说明 |
|---|---|---|
| Android | [`zhaoxi-v2.14.4.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+，arm64-v8a，约 19.1 MB，内置离线 OCR |
| Windows | `zhaoxi-pc-v2.14.4.exe`（Releases） | 双击运行，用 Edge / Chrome 应用窗口打开同一套网页版 |
| iPhone / iPad | [网页版](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) → Safari 分享 → 添加到主屏幕 | PWA，离线可用；需要原生壳可下载 iOS 源码包自行签名 |
| 任意系统 | [浏览器打开网页版](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) | 跨端 PWA；同一 Wi-Fi 下可与 Android「一起专注」互通 |

### 三步上手

1. 装好打开，完成首次权限体检（通知 / 精确闹钟 / 后台运行，可稍后再开）
2. 点底部橙色「＋」，把一句话倒进去，检查拆解结果后上传到日程
3. 到「我的 → 小工具」按需打开习惯日历、桌面组件、英语背诵、手机远控与互传等

## 界面

| 今天 | 我的 · 小工具 | 专注 |
|---|---|---|
| <img src="docs/assets/img/shot-today.jpg" width="240" /> | <img src="docs/assets/img/shot-me.jpg" width="240" /> | <img src="docs/assets/img/shot-focus.jpg" width="240" /> |

## 其他补充

- **数据与隐私**：默认全部存本机；AI 与 MCP 都是可选，不填也能用；导出 JSON 备份可换机恢复。
- **平台边界**：网页版强制专注受浏览器沙箱限制（会记录离开标签页）；iOS 为 PWA 或源码包自签；鸿蒙 NEXT 不兼容 Android APK。
- **构建**：`gradle :app:testDebugUnitTest` 运行 290 项单元测试；`gradle :app:assembleRelease` 打包。网页版见 `webapp/`（即 `zhaoxi-web`；需要 Node 18+，`node webapp/server.mjs` 可开局域网房间）。
- **技术栈**：JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose；minSdk 26，targetSdk 35。
- **更新记录**：[CHANGELOG.md](CHANGELOG.md) 记录每个版本的详细改动；当前版本 v2.14.4。

---

作者：Banana · [GitHub](https://github.com/Songyuanhong-nnn)
