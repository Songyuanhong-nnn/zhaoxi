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

## v2.14.6 重点更新

> v2.14.6: 最终修复已登录仍提示需登录云端 AI——平台网关改写 `Authorization` 头，客户端与代理改用自定义 `x-zx-user-token` 头透传 JWT（线上真实 JWT 拆解/OCR/扣次实测通过）；含 NPC A* 防卡脚与今日安排二次确认。

- **修复已登录仍提示需先登录用云端 AI**：服务端核验登录态改走数据库 RPC 验证通道（修复代理内部请求用户接口失败误判 401）；401 自动强制续期重试一次；额度弹窗显示已登录邮箱、登录后自动刷新，去登录不再关掉底层拆解页丢失原文。
- **修复小镇 NPC 卡脚与原地踏步**：改用网格 A* 寻路与视线平滑（禁斜切墙角、逐段可行走校验），微散步与玩家点地走路同用干净路径；走路动画只在真实位移时播放。
- **今日安排完成二次确认**：「最近进程 / 最近安排」点「标记完成」先弹确认框，取消任务状态不变，确认才完成。同时包含 22 个中外节日（14 个中国节日最优先）、看漂提竿品质钓鱼（卖/吃/送）与小镇防穿模等全部功能。JUnit **294 项**测试全部通过。

## 下载与使用

### 下载

| 端 | 方式 | 说明 |
|---|---|---|
| Android | [`zhaoxi-v2.14.6.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+，arm64-v8a，约 19.1 MB，内置离线 OCR |
| Windows | `zhaoxi-pc-v2.14.6.exe`（Releases） | 双击运行，用 Edge / Chrome 应用窗口打开同一套网页版 |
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
- **构建**：`gradle :app:testDebugUnitTest` 运行 294 项单元测试；`gradle :app:assembleRelease` 打包。网页版见 `webapp/`（即 `zhaoxi-web`；需要 Node 18+，`node webapp/server.mjs` 可开局域网房间）。
- **技术栈**：JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose；minSdk 26，targetSdk 35。
- **更新记录**：[CHANGELOG.md](CHANGELOG.md) 记录每个版本的详细改动；当前版本 v2.14.4。

---

作者：Banana · [GitHub](https://github.com/Songyuanhong-nnn)
