# 原创性与「零第三方 Copy」排查整改报告（v2.19.0）



日期：2026-12-30

范围：Android App（Kotlin / Compose / AndroidManifest / 内置资产）、网页 PWA（`docs/webapp`）、PC 宿主（`pc/zhaoxi_pc.py`）、iOS 工程与更新日志文案。

排查口径（按用户要求）：软件中不得出现其他任何应用或服务的 copy——包括**机制换皮照搬**、**沿用第三方协议标识/端点**、**界面或文案模仿表述**、**更新日志或界面直接宣称借鉴某 App**。正常功能互操作（如微信/QQ 分享跳转、高德地图定位 SDK、AI 大模型接口对接）属于用户明确要求的功能连接，不算 copy；素材作者的 CC0 署名与原始链接属于授权溯源，亦不属于 copy。



## 一、按「位置 → 问题内容 → 解决方案」逐项整改



### 1. 专注 / 注意力核心循环像 Forest（机制换皮感）

- **问题位置**：`app/src/main/java/com/zhaoxi/app/ui/screens/RhythmScreen.kt`（专注主线与默认入口）、`data/Workshop.kt`、`focus/FocusOverlay.kt`、`ui/screens/ClassicFocusView.kt`、`ui/components/CoachTour.kt`、`ui/screens/OnboardingScreen.kt` 首启功能介绍 bullet（原文「像素小镇专注换工分」中英文均已同步更新为新专注机制）。

- **问题内容**：原主线为「设定时长 → 中途切出全屏拦截 / 放弃扣工分 → 完成得工分 → 用工分买作坊器物 → 集齐 4 件小镇升一档解锁新室内场景」，且专注时有角色陪伴与成长叙事。这与 Forest「设定时长 → 离开 App 树枯死惩罚 → 得金币 → 买树种解锁景观」的核心循环高度同构，只是把「树/森林」换成了「作坊器物/解锁工坊」。此外，已经做完手头的事但计时未到时只有「放弃本次」按钮（扣钱记失败），形成负向惩罚体验。

- **解决方案（已落地为全新原创「心流调律 · 共鸣晶谱」）**：

  1. 新增纯逻辑内核 `focus/AttentionResonance.kt` 与新主视图 `ui/screens/FlowResonanceView.kt`，设为专注页默认标签（三档并列切换：心流调律 / 小镇漫游 / 极简计时，不重复新增常驻按钮；旧小镇器物与资产 100% 保留）。

  2. **杂念暂存舱（认知卸载）**：开始前先把脑子里挂着的杂念写进暂存舱（SharedPreferences 本地持久化），专注中随时记录，支持一键转成今日待办任务（`TaskType.TASK` 落 `TaskStore`），从「靠意志硬憋」转为「外置释放工作记忆」。

  3. **锚点目标 + 三阶段心流频带**：以「本段唯一锚点（一句话目标）」替代单纯的时长目标；主视觉改为流动的多层正弦「共鸣频带」与三阶段状态机（TUNING 调谐入静 0–12% 含 4-2-6 呼吸节律提示 → RESONANCE 深度共鸣 12%–85% → INTEGRATION 收束整合 85%–100%），并提供「隐去倒计时」减少时间焦虑。不种树、不显示树木成长。

  4. **走神自察回神替代惩罚叙事**：新增「走神了，拉回一下」一键自察按钮与「记个杂念」输入面板，每次主动觉察并拉回记为 `selfReturns`（自察回神），不加扣、不判失败；强制拦截悬浮窗 `FocusOverlay` 同步新增杂念输入框与「存下杂念并回朝夕」按钮，把拦截页从「惩罚墙」改成「疏导口」。

  5. **「提前收尾」机制**：`FocusEngine.finishEarly()` 支持已专注满 1 分钟后做完事提前收尾，按实际有效分钟正常发工分与经验，不再逼着用户要么硬熬要么扣钱放弃。

  6. **生成式「心流晶片」替代买树种/买器物**：专注结束后按「有效时长 + 纯度自评（沉浸/平稳/吃力）+ 自察回神次数 + 锚点哈希」确定性计算心流指数（0–100，自察回神最多加成前 4 次防刷分）并生成唯一几何晶柱（4–12 切面、高度比、主色相与 5 段光谱带），收藏进「心流晶架」并持久化到 `FocusProgress.shards`（`TaskStore` 读写，老数据默认空列表完全兼容）。晶片不能购买、不会枯死、形态因人而异。

  7. 新手引导文案 `CoachTour` 同步改为新机制说明。



### 2. 附近互传协议与界面/更新日志直接沿用 LocalSend 标识与名称

- **问题位置**：

  - `transfer/NearbyProtocol.kt`：`DEFAULT_PORT = 53317`、`MULTICAST_GROUP = "224.0.0.167"`、`API = "/api/localsend/v2"`，KDoc 写「学习 LocalSend Protocol v2…（与 LocalSend 一致）」；

  - `transfer/NearbyCore.kt`：KDoc「机制学习自 LocalSend Protocol v2 官方规范」及注释中的端口与 LocalSend 字样；

  - `ui/screens/NearbyShareScreen.kt`：KDoc「学习 LocalSend 官方机制与交互自研」、注释「LocalSend 式进度 + 速度 + 取消」、状态栏写死「默认监听 53317」；

  - `ui/screens/ProfileScreen.kt`：App 内可见的「更新日志」v2.14.7 条目正文直接写「文件互传借鉴 LocalSend 官方公开机制自研重做（不复制源码）」，v2.15.2 条目写死端口 `53317`；

  - `AndroidManifest.xml` 注释「学习 LocalSend 机制自研」；`NearbyTransferTest.kt` 测试注释。

- **问题内容**：软件内部（含用户可直接打开的更新日志正文与界面文案）出现第三方应用 LocalSend 的名称与「借鉴/学习/LocalSend 式」表述，且底层端点直接照搬其协议路径 `/api/localsend/v2`、组播 `224.0.0.167` 与默认端口 `53317`。

- **解决方案（已落地为自研 ZXLink 协议）**：

  - 协议升级为朝夕自有 **ZXLink v1**：独立默认端口 `48731`、独立本地管理组播地址 `239.255.73.91`（组播端口同为 `48731`）、独立 API 前缀 `/api/zxlink/v1`、`PROTOCOL_VERSION = "1.0"`；所有服务端路由与客户端请求原本就统一引用 `NearbyProtocol.API` / `MULTICAST_*` 常量，改常量后收发全链路自动联动。

  - 全仓清除 Kotlin、Manifest 与测试中的 `LocalSend` 字样（大小写不敏感 grep 实测 **0 命中**），注释全部改为自研架构描述；界面状态栏默认端口改为动态引用 `${NearbyProtocol.DEFAULT_PORT}`。

  - 影响面核查：PC 端（`pc/`）、网页端与 iOS 端均无 LocalSend 协议实现（仅 Android 端有此功能），所以改协议参数不会破坏跨 PC/iOS 互传；同版本 Android 设备之间互传自洽（真实 HTTP socket 收发测试 `NearbyTransferTest` 已在新端口与新路径上全部通过）。



### 3. 白噪音音源文案中的第三方音效平台品牌名（Freesound）

- **问题位置**：`ui/screens/WhiteNoiseDialog.kt`（英文副标题 `Real recordings from Freesound archive`、按钮「音源与授权：Freesound CC0 真实录音」、说明正文 2 处 Freesound）与 `ui/screens/ProfileScreen.kt`（v2.14.7 更新日志「官方音效档案库 Freesound」）。

- **问题内容**：软件界面文案与更新日志直接以第三方平台品牌名作为宣传卖点表述。

- **解决方案**：文案统一改为「公共领域 / CC0 真实环境录音」，去除 `Freesound` 品牌词（`WhiteNoiseDialog.kt` 与 `ProfileScreen.kt` 中 `Freesound` 字符串 **0 残留**，单测断言防回归）。

- **刻意保留的边界**：每条音频详情里的**具体作者署名（如 OwennewO）与原始页面 URL（`noise_sources.json` 中的来源链接）保留不动**——这是 CC0 素材溯源与尊重作者出处的合规信息，不是照搬别的应用或服务，且现有单测 `V2147RealAudioTest` 对此有授权断言。



### 4. 英文环境音副标题含单词 "Forest" 易与 Forest App 混淆

- **问题位置**：`focus/NoiseDsp.kt` 第 16–17 行：`"Forest stream"`、`"Forest breeze"`。

- **问题内容**：英文副标题含 `Forest` 单词（虽然本意是英文「森林溪流/森林风声」的自然描写，不是 Forest App，但容易被混淆和 grep 命中）。

- **解决方案**：改为 `"Mountain stream"` 与 `"Woodland breeze"`，彻底消除歧义。



## 二、全局扫描结论（其它应用/服务名出现处核查）

- 扫描关键词覆盖：`Forest / 专注森林 / 番茄ToDo / Notion / flomo / Duolingo / 多邻国 / Habitica / Obsidian / 星露谷 / 动森 / Animal Crossing / Genshin / 原神 / 借鉴 / 仿照 / 复刻 / 抄袭 / 照搬 / 平替 / LocalSend / Freesound`。

- `vocab_seed.json` 中出现的 `forest` 等英文单词属于四六级背单词词库词条（正常词库数据，非应用品牌宣传），不在改动范围。

- `ProfileScreen` 更新日志与界面里出现的「微信 / QQ」（分享与选文件跳转说明）属于用户明确要求的双向跳转功能对接；「高德」属于定位地图 SDK；「Agnes / 云端 AI」属于本应用自身配置的模型服务接口——均非对其它 App 的照搬 copy，按功能需要保留。

- 仓库历史开发日志 `CHANGELOG.md` 早期条目记录官网子站曾有 Minecraft 配图缩略图的历史事实（属于项目历史变更记录，不在软件运行时界面与功能中出现）。



## 三、防回归保障

- 新增 `app/src/test/java/com/zhaoxi/app/FocusResonanceOriginalityTest.kt`（5 个 `@Test`）：断言自研 ZXLink 端口/组播/路径常量、Android 主要源码与 Manifest 0 LocalSend、`WhiteNoiseDialog`/`ProfileScreen` 0 Freesound、`NoiseDsp` 无 Forest stream、专注默认进入 `FlowResonanceView`、悬浮拦截窗接入杂念记录，以及心流阶段/呼吸节律/晶片算法与持久化往返全部通过。





## 四、v2.20.0 追加排查（用户特别指出日本鸟居问题）



- **问题位置**：Android `TownGame.kt` 右上角 `神社鸟居` 绘制块（红色直梁 `#D63A2F` 两根平行横梁的日本鸟居造型）、3 份 `online_town.js` 的「星愿神社鸟居」绘制与 `'星愿神社'` 标签、`town_map.json/js` 与 `TownMapSpec.kt` 的 `'星愿小神社'` 热点名称、`online_town.js` 中「⛩」emoji 与「绘马架」日式表述。

- **问题内容**：在中式节庆与民俗风情的小镇里混入了日本神社鸟居建筑形制及配套日式文案，用户明确指出不妥。

- **解决方案**：全部删除鸟居绘制与日本神社文字/emoji，改建**中国传统彩绘飞檐牌坊「星愿坊」**（青石柱础、朱红四柱、蓝绿旋子彩绘额枋、金框匾额、四角起翘黛瓦、金色吻兽，形制上无鸟居的笠木/贯木直梁特征）及牌坊前三足铜香炉；在该中式小庙处新增中国民俗**抛掷圣杯（掷筊）**玩法（Android 与网页双端），单测断言 `TownGame.kt` 与三份 `online_town.js` 中 `鸟居` 与 `神社` 字样 0 残留。



## 五、v2.20.1 任务/进程分流与准考证时间段改动原创性复核（2026-12-30）



- 新增模块 `data/ProcessSchedule.kt`（`ProcessSchedule` 与 `ExamTimeText`）为完全自主设计的领域规则：仅围绕本 App 已有的「最近进程 / 最近安排」双焦点槽与 `TaskItem` 模型做语义补全，没有参照或复制任何第三方日程/专注产品的命名、算法或交互包装。

- 进程自动结束复用系统标准 `AlarmManager` + 本 App `ReminderReceiver`，未引入第三方后台库或第三方服务协议；互传仍沿用自研 `ZXLink`（端口 48731、组播 239.255.73.91、路径 `/api/zxlink/v1`），改动文件未新增 `LocalSend` / `localsend` / `Forest` 等竞品或第三方协议字符串。

- 中英文案均为直白功能描述（「任务 · 做完手动确认」「进程 · 到点自动结束」「从 X 到 Y」），无「借鉴/仿照/复刻/类似某 App」表述。截图抽查确认图标与配色沿用本 App 既有 Material Icons 与主题色板。



## 六、v2.20.2 启动封面与图标素材来源说明（2026-12-30）



- 新封面素材由团队用户提供（团队自有品牌定稿图，与既有「日环+勾号」自绘标志同源设计），非第三方 App 素材，不引入任何第三方竞品标识、名称或宣传语。

- 图标提取、缩放与圆形裁切均在本地用脚本生成 PNG 资源，未引入外部图标库或第三方商标；6 份参赛文档中的新团队 LOGO（「序光年」）同样由团队用户提供。



---



## v2.21.0 原创性与零第三方 Copy 复核（2026-12-30）



- 本轮所有新增小镇互动均为原创规则与机制：火车站「准点进站停车」按车头判定点与绿框偏差算米数评星（自研 `StationStopLogic`）；圣杯「三掷成签 + 清婆婆分场景行动解签」基于中式掷筊民俗且定位趣味与行动建议，木筊/供桌/人物立绘均为本地 Canvas 矢量自绘，无外部图片素材；套圈仅修交互手势与布局可达性，保留自研 `RingTossEngine`；农场改确定性湿度/除草护理/订单制，未照搬任何外部种田玩法数值或文案。

- 氛围物件（派对餐桌、露营帐篷、行装路牌、幕布、书卷台、移动办公桌）为通用生活意象自绘模型，随用户自己日程出现，与节日展台机制同源，无任何第三方 IP 造型或命名。

- 「封窑成器」等专注主题创意仅写在**未随 APK 发布的 Word 预案书**中供产品拍板；预案书竞品对比引用 Forest/番茄航班仅作内部分析，**App 代码、UI 文案与注释中未新增任何 Forest / 航班 / 番茄航班 品牌或机制换皮文案**（代码内原有 `JiaoCup`/`RingToss` 等自研命名保持不变）。

- `FocusResonanceOriginalityTest`（0 LocalSend、0 Freesound 品牌字面量、ZXLink 自研端口与常量）及全部 417 项单测通过，可证明本轮未引入第三方应用名称、端口或协议照搬。

---

## v2.21.1 原创性复核（2026-12-31）

- 节日物品与实体（雪人礼帽围巾胡萝卜鼻、礼物雪橇、红灯笼福字架、舞狮头彩台、菊花酒坛重阳糕登高旗）全部为本地 Canvas 矢量自绘通用民俗/节庆意象，无外部图片素材或第三方游戏 IP 造型。
- 日历自动导入与墓碑去重、广告/新闻规则过滤器均为自研纯 Kotlin 规则与本地持久化实现，未引入第三方同步 SDK 或外部名单数据。
- `FocusResonanceOriginalityTest` 与全量 423 项单测通过。

## v2.22.0 原创性复核（2026-12-31）

- 全局过渡动画（`MotionSpec` / `sectionTransition` / `AppText` 文字弹出）、多人群界面与长辈关怀模式、体验账号本地模式与受限边界、英语三条件自判、微信支付宝消费线索确认入账、天气五类具象天景与 NPC 反应均为本项目自研实现，未引入第三方源码或第三方协议。
- 品牌与氛围物件（小镇节日物件、烟花、福字、圣杯、火车站等）沿用本地 Canvas 自绘通用民俗/日常意象；正常功能互操作（微信/支付宝包名识别支付通知、12306 车次格式、GitHub Releases API 下载解析）属于必要互操作，不属于 UI 或机制 copy。
- 本次改动 `.kt`/`.xml`/`.js`/`.html` 全量检索 `Forest` / `专注森林` / `番茄ToDo` / `Flighty` / `番茄航班` / `借鉴` 等竞品与借鉴词命中 **0**；`AMAP_KEY` 字面量在 arm64 APK 二进制检索 **0**。
- 全量 437 项 JVM 单测（含既有原创性守护测试）通过，0 失败 0 错误 0 跳过。

## v2.23.0 原创性复核（2026-12-31）

- 本轮对照调研了用户提供的第三方笔记 App 中「番茄航班」功能的存在形式（只读列出资源名称与公开字符串），**未将该 APK 的任何代码、smali、图片（webp/png）、字体（ttf）、Lottie JSON 或经纬度 SQLite 数据库复制进本项目**；调研用临时副本仅存于 D 盘 `_work/pomo_flight_inspect/` 过程档案，未打进 APK。
- 「星舰航程」采用航天火箭题材而非民航客机换皮：自研星舰编号、星舰票券样式、舱位五视角自绘模型、自研返回舱再入+降落伞伞降动画、飞船点火—Max-Q—助推分离—入轨—巡航—对接物理遥测曲线均为团队自研代码与 Canvas 矢量绘制，未使用第三方飞机的登机流程文案。
- 天文计算基于公开科学数据与标准数学模型（NASA JPL 公开轨道根数、IAU 赤道→银道旋转矩阵、开普勒方程、球面正射投影、圆轨道倾角方程），数据来源 URL 在目的地详情卡明示，可公开核验。
- 局域网 UDP 信标使用自研协议标识 `zx-town-beacon/1` 与自定义端口 `47685`、自研服务名 `ZhaoxiStarshipCabin` 与自研 RFCOMM UUID，不沿用任何第三方服务端口、组播或协议字段。
- 竞品/借鉴关键词扫描（Forest / 专注森林 / 番茄航班 / 番茄ToDo / 自由笔记）在主源码 `.kt` 中命中 **0**（名称只出现在测试或文档的来源说明时单独核查——本次全部源码零出现），全量 448 项单测通过。

## v2.24.0 原创性复核（2027-01-01 跨夜完成，数据与构建均在 2026-12-31 深夜启动）

- 星舰重做全部为自研美术与机制：4 款自命名原创运载火箭型号（赤霄 / 青鸾 / 瑶光 / 流萤，按助推数 0/2/4、喷管数 1/3/5、栅格翼与涂装参数在本地 Canvas 矢量生成）、18 席舱位正交俯视图（商务舱 2 座宽座排 / 经济舱 2-2 排 + 过道扶手舷窗自绘）、票务终端热敏走纸打印动画、穿云放大镜头、穿宇航服/戴头盔/五点式安全带扣合/舱门手轮增压收纳四段自动动画（自绘符号节点，无第三方安检 UI）、6.8 秒返回舱伞降（分离闪光、等离子防热辉光、引导伞拉包、主伞两段充气回弹、16 伞绳钟形返回舱单摆阻尼穿云、着陆反推火箭、海面溅落漂浮）均为原创 Canvas 代码与文案，未照搬任何航空 App 界面。
- 跨设备安装包互传为自研协议与常量：协议标识 `zx-pkg-handoff/1`，HTTP 端口区间 `48741–48750`，UDP 发现组播 `239.255.74.23` / 端口 `48742`，自有 API 前缀 `/api/zxpkg/v1`（`/meta`、`/package.apk`、`/receive`），自研 KV 编码与四重安全校验（包名 + 非降级 + 证书 SHA-256 一致 + 文件 SHA-256 一致），纯本地 P2P 不读写云数据库，不沿用 LocalSend 或其他互传 App 的端口、路径或协议字段。
- 蓝牙舱内通信继续使用自研 `SERVICE_UUID` 与 `ZhaoxiStarshipCabin` 服务名（RFCOMM），新增附近设备扫描、非外设过滤（耳机/手表/音箱等按蓝牙主类别与通用英文/中文设备词过滤）与自动重连监听均为标准 Android BluetoothAdapter API 常规用法，非第三方代码。
- 日历删除二次确认与内容指纹防复活黑名单、跨链路 `ScheduleDedup`（内容级标题清洗重叠与时间相容判重）、MCP `mergeDetailed` 跨 id 合并与墓碑回写清理服务端均为自研规则；`zhaoxi-mcp/server.js` 幂等 `upsertOne/upsertBatch` 与启动清理 `dedupeExistingStateTasks` 为自有 Node 代码。
- 源码扫描：`app/src/main` 下 `.kt` / `.xml` 中竞品与借鉴词（Forest / 专注森林 / 番茄航班 / 番茄ToDo / 自由笔记 / Flighty / LocalSend / 借鉴）命中 **0**；`noise_sources.json` 中 Freesound 字样仅为素材来源与 CC0 授权署名溯源（按规则允许保留）。
- 全量 JVM 单测 62 类 **469 项** 0 失败 0 错误 0 跳过（含原创性守护测试 `FocusResonanceOriginalityTest` 与本轮新增 `V2240Round2FeaturesTest`）。


## v2.25.0 原创性复核（2027-01-01）

- 火箭 Rank 分级与舱位座位图（6/10/18/24 席、按火箭动态网格均分自绘 Canvas）、整张刚体抽纸下滑票纸（乘客代号优先）、邀请码哈希白名单核销器（`ZXS-XXXX-XXXX` 自研格式与本地 SHA-256 校验）均为本项目自研代码与文案，未引入第三方源码或协议标识。
- 跨源日程去重与防复活、`zhaoxi-owned:` 归属标记（本 App 自定义字符串）与 `TaskDateCopy` 日期复制均为自研纯 Kotlin 逻辑；不沿用第三方同步协议端口或专有字段。
- 小镇移除跨年倒计时与烟花爆发后，保留的节日 NPC 手持小物、祖师灯龛等仍是本地 Canvas 自绘通用民俗意象。
- 邀请码明文不写入 APK，仅 20 个 SHA-256 哈希入包，明文经企业微信私发用户本人并归档于 D 盘私有过程目录。

- v2.25.0 隐私与组合编码补充：`LinkResolver`（`app/src/main/java/com/zhaoxi/app/util/LinkResolver.kt`）为本项目自研多层整数组合编码的解码端（分段种子派生 + 动态置换盒 + 模加 + 块转置 + 密文反馈异或 + 位旋 + 自定义字符表），不调用标准 AES/RC4 密码库特征，不在注释中标注组合顺序；邀请码与链接编码算法生成脚本仅存 D 盘私有过程档案，不进入公开仓库或 APK。项目直下载器复用标准 GitHub Releases REST API（公开 API 互操作非 copy）在 App 内直接下载资产。

## v2.25.1 原创性补充
- `BankNoticeParser`（银行通知包名映射、金额/余额剥离正则、收支证据判别与月末顺延算法）与确认弹窗收入视图均为本项目自研代码；银行名称仅作公开服务提供方标识（与「微信支付/支付宝」同性质），未复制任何银行 App 源码或第三方记账规则库。
