# 朝夕 Zhaoxi

![朝夕 Zhaoxi](docs/assets/img/banner-v1.3.png)

> 给重要的事一个位置，给坚持的事一个日历。

## 介绍

**朝夕 Zhaoxi** 是一款离线优先的个人日程与专注工具：一句话拆成事项，日历自己排期，像素小镇陪你专注，桌面组件把习惯钉在桌面。

- **智能拆解**：一句话自动拆成作业 / 考试 / 会议 / 任务，以及旅游、聚餐、电影、健身、购物、看病、纪念日、搬家维修、做饭烘焙、宠物、约会社交、通勤接送等 12 类生活事件；按「时间节点 + 事件」分段，一个时间点可以挂多个任务。
- **日历与课表**：自适应月历、今日安排、周概览（跟手滑动切周、点一天看当天安排）；可粘贴课表，智能排期自动避让。
- **像素小镇 · 专注**：木工坊、陶窑、织造坊、巧工阁、星象台；咖啡馆与食堂可进入室内；8 位居民按真实时间生活，可以对话、送礼、邀约同行。专注换工分，工分换器物。
- **小朝**：选一次形象，喂食 / 摸摸 / 改名都是图像按钮；5 个成长阶段；带高亮式新手引导。
- **小镇生活 2.0**：所有摆件都能互动——树下捡香菇、工坊拿材料、集市买菜、9 道菜谱做饭、食堂/咖啡馆点单、背包吃东西（饱腹度）；
- **v2.7.0 新增**：食堂吃饭动画与后厨帮工洗盘子、钓鱼区间随时间收窄的连点稳线、广场套圈；日记本书页外观与预览/导出；任务本机附件与 AI 解答/计划；音效开关；屏幕使用提醒与宠物桌面组件；国外常用城市一键切换。
- **v2.7.1 新增**：首次进入自动弹「功能导览」——用普通学生能看懂的话讲清朝夕能做什么、功能藏在哪，并解释手机 AI 助手 + MCP 是什么、3 步怎么开；最后一页可直接选「去设置开启」（自动定位到 MCP 并复制地址）或「以后再说」，设置里「功能导览」可随时重看。
- **v2.7.2 新增**：每日英语新闻改为内置短文（点词查中文、滑到文末并查词自动打卡 +5，不再需要按钮；复习一轮自动 +2）；深色模式卡片与文字对比度全面修正；提示音重做并可试听；首次导览改为小朝圈选真实控件的引导；修掉设置→桌面组件页点击穿透（点 4×4 误触主题/语言）。
- **v2.8.0 双端文件互传 + 远控加固**：同一 App 下两台设备用同一配对码、走同一 Wi-Fi / 热点或蓝牙互传<b>照片 / 视频 / 文档</b>——独立文件通道（TCP 47812 / 蓝牙 RFCOMM 文件服务），不阻塞远控指令流；2 GB 上限、定长二进制、SHA-256 校验、失败自动清半成品；收到的照片进相册、视频进 <code>Movies/Zhaoxi</code>、文档进 <code>Download/Zhaoxi</code>。来源仿打印店：<b>手机相册、手机文档、微信文件 / 相册、QQ 文件 / 相册</b>，并支持从微信 / QQ / WPS 等「分享 → 朝夕」缓存后进入传文件页；<b>华为平板作控制端 → 手机被控端没反应</b>：控制指令优先队列 + <code>move</code> 单槽合并 24ms 节流、2.5s 心跳 / 9s 超时明确提示、横屏统一缩放、鼠标 / 电脑模式滚轮与拖动，被控端屏幕尺寸随旋转刷新、手势被拒重试一次、连接期间唤醒屏幕。
- **v2.7.9 配置向导**：自动识别手机系统（HyperOS / HarmonyOS / ColorOS / OriginOS / MagicOS / One UI / 原生），把通知、后台、自启动、无障碍、悬浮窗、使用情况访问、安装未知应用和 **AI 接口（API）**、**MCP 日程同步**列成清单——点一步自动跳到这台机器对应的设置页，屏幕上方浮出可拖动引导卡写清点哪里，开启后自动识别并回到朝夕。
- **v2.7.8 触控板对齐联想笔记本**：**长按 = 按住不放**（按住后继续移动即拖动：图标、滑块、选中文字跟着光标走，抬手才松开；被控端无障碍分段续接同一根手指）；单指点击单击 / 双击双击；双指轻点右键、双指上下左右滑对应方向滑动、双指捏合放大缩小；三指上滑多任务后台、三指下滑返回桌面（左滑返回、右滑通知栏保留）。
- **v2.7.7 修复 / 增强**：**手机远控**——修好控制端显示已连接却操作不了被控端（指令改为独立写线程队列发送，逐条回执把「对方锁屏 / 无障碍被关 / 手势被取消 / 超时」提示出来）；连接期间被控端保持亮屏、息屏自动唤醒 + 滑动锁自动解锁；**多指触控板**（单指移光标 / 轻点左键 / 双击 / 长按 / 右下角右键；双指轻点右键、双指滑动滚动、双指捏合缩放；三指轻点或上滑多任务、下滑桌面、左滑返回、右滑通知栏）。
- **v2.7.6 新增**：课表与考试接入**日历**与**今天**（按教学周 / 作息换算时间、月历与周条圆点、当天议程按时间排在任务前，点卡片直接修改）；**我的 → 手机远控**：同一 Wi-Fi / 热点 / 已配对蓝牙下两台手机互控——上一页 / 下一页翻 PPT、抖音、文档，触控板移动被控端光标并单击 / 双击 / 长按，返回 / 桌面 / 多任务；被控端无障碍注入 + 4 位随机配对码，局域网直连不经服务器。
- **v2.7.5 新增**：整页拍照版面分析——自动放大与倾斜校正（投影方差估角）、横拍/倒拍自动翻正；一页多份准考证按 XY-Cut 空白切分分别解析；科目/时间/地点/座位表头按列还原；支持竖表/转置课表。
- **v2.7.4 新增**：课表 / 准考证拍照改为**内置离线 OCR**（中文 + 英文/数字/标点模型打包进 App，不联网、不用配 AI 模型）：按文字坐标还原「周一~周日 × 节次」网格，自动拆课程名 / 周次（含单双周）/ 教室 / 教师；准考证自动提取科目 / 日期 / 上下午时间区间 / 考场 / 座位（准考证号不保存）；离线认不出且你配了视觉模型时，可遮住隐私再交给 AI 兜底。口语化拆解更聪明：过滤「帮我记一下」、放假不建待办、日期区间 + 每天自动展开、月底一周窗口变多日行程、跨句补时间并沿用晚上时段。
- **v2.7.3 新增**：网页云端版加入「账号与排行榜」——邮箱 + 密码注册 / 登录、邮箱验证码找回密码；累计获得的工分与使用时长自动同步到云端（WorkBuddy 云服务 + 行级权限数据库），可看「工分榜」「使用时长榜」（只显示昵称）；安卓端同步升级到 2.7.3（含 2.7.2 全部改进）。
- **日记本**：每天一页 + 心情 + 自动带上完成 / 专注 / 签到统计。
- **桌面组件**：4×4 习惯日历组件，直接放在桌面打卡。
- **健康与饮水**：记录手表 / 手环体征与每日喝水，给出今日安排建议；喝水有防连点保护。
- **跨端同步**：Android、网页版 / PWA、Windows 桌面版可加入同一个「一起专注」房间，小镇 / 小朝 / 互动记录互通。
- **AI 智能体 · MCP**：小爱同学等支持 MCP 的手机 AI Agent 填上服务地址即可读写日程（不用特地提朝夕）；`add_schedule` 一步写入或 `parse_schedule → AI 润色 → add_events` 二次处理；App / 网页版双向同步；手机日历用订阅地址自动同步。
- **本地优先**：数据只存本机；可选接入你自己的 AI（OpenAI 兼容接口），不填也能用。

当前版本：**v2.8.0**（Android 8.0+ / 跨端网页版 / Windows 桌面版 / iOS 源码工程）。

## 相关网站

| 网站 | 地址 | 说明 |
| --- | --- | --- |
| 产品介绍网站（GitHub Pages） | https://songyuanhong-nnn.github.io/zhaoxi/ | 产品官网：功能、界面、下载与验证 |
| 跨端网页版 / PWA | https://songyuanhong-nnn.github.io/zhaoxi/webapp/ | 在线直接使用：iPhone / Android / Windows / macOS / Linux |
| 安装向导 | https://songyuanhong-nnn.github.io/zhaoxi/install.html | 自动识别设备，给出对应的安装方式 |
| 八国语言教程 | https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html | 简体中文 / English / 日本語 / 한국어 / Español / Français / Deutsch / Русский |
| GitHub Releases | https://github.com/songyuanhong-nnn/zhaoxi/releases | 安装包下载（APK / PC exe / Web ZIP / iOS 源码包） |

## 下载途径

- **Android APK**：[`docs/assets/zhaoxi-v2.7.2.apk`](docs/assets/zhaoxi-v2.7.2.apk) 或 [Releases 最新版](https://github.com/songyuanhong-nnn/zhaoxi/releases/latest)（`zhaoxi-v2.7.2.apk`）
- **Windows 桌面版**：[Releases 最新版](https://github.com/songyuanhong-nnn/zhaoxi/releases/latest) 里的 `zhaoxi-pc-v2.7.2.exe`（内置网页版，双击即用）
- **跨端网页包**：[`docs/assets/zhaoxi-web-v2.7.2.zip`](docs/assets/zhaoxi-web-v2.7.2.zip)，或直接使用[在线网页版](https://songyuanhong-nnn.github.io/zhaoxi/webapp/)；iPhone / iPad 用 Safari 打开网页版 → 分享 → 添加到主屏幕即可安装。
- **iOS Xcode 工程**：[Releases 最新版](https://github.com/songyuanhong-nnn/zhaoxi/releases/latest) 里的 `zhaoxi-ios-v2.7.2-source.zip`（需在 macOS + Xcode 用你自己的 Apple 开发者证书签名后导出 IPA）。

## 使用教程

1. **安装**：Android 下载 APK 安装；Windows 双击 exe；iPhone / iPad 用 Safari 打开网页版并「添加到主屏幕」。
2. **拆解**：点底部橙色「＋」，输入一句话（例如「后天上午 8 点有英语考试，记得带耳机」），确认后上传到日历。
3. **日历与安排**：今天页周概览左右滑动切周、点任意一天下方就是那天安排；「智能排期」一键安放没时间的作业与复习；设置里可把日程同步到手机日历（订阅地址或直写）。
4. **专注**：底部「专注」进入像素小镇，走到木工坊刨床前按「互动」开工；想逛小镇点「横屏游玩」。
5. **小朝**：右下角小朝，点开看今日建议，喂食 / 摸摸 / 改名都是图标按钮。
6. **桌面组件与习惯**：在「我的 → 桌面组件」一键添加 4×4 习惯日历。

完整的图文教程在 [八国语言教程页](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html)，每个语种的 Markdown 原稿在 [`docs/tutorials/`](docs/tutorials/)。

## 八国语言介绍

| 语言 | 教程页面 | Markdown 原稿 |
| --- | --- | --- |
| 简体中文 | [中文教程](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-zh) | [README.zh-CN.md](docs/tutorials/README.zh-CN.md) |
| English | [English tutorial](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-en) | [README.en.md](docs/tutorials/README.en.md) |
| 日本語 | [日本語チュートリアル](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-ja) | [README.ja.md](docs/tutorials/README.ja.md) |
| 한국어 | [한국어 가이드](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-ko) | [README.ko.md](docs/tutorials/README.ko.md) |
| Español | [Tutorial en español](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-es) | [README.es.md](docs/tutorials/README.es.md) |
| Français | [Tutoriel en français](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-fr) | [README.fr.md](docs/tutorials/README.fr.md) |
| Deutsch | [Deutsch-Anleitung](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-de) | [README.de.md](docs/tutorials/README.de.md) |
| Русский | [Руководство на русском](https://songyuanhong-nnn.github.io/zhaoxi/tutorials.html#lang-ru) | [README.ru.md](docs/tutorials/README.ru.md) |

## 请我喝一杯咖啡

这是给个人开发者的**自愿赞赏入口**，不是付费墙：所有功能（AI 配置、OCR、专注游戏、桌面组件等）对不赞助的用户完全开放，没有广告、没有内购、没有会员。

入口在 App 的「我的 → 开源与支持 → 请我喝一杯咖啡」，或直接点这里：[请我喝一杯咖啡](https://github.com/songyuanhong-nnn#%E8%AF%B7%E6%88%91%E5%96%9D%E6%9D%AF%E5%92%96%E5%95%A1)。App 内不收集任何支付信息。

---

完整更新日志（单文件）：[CHANGELOG.md](CHANGELOG.md)
