package com.zhaoxi.app

import com.zhaoxi.app.data.DeviceCalendarImportPlan
import com.zhaoxi.app.data.DeviceEvent
import com.zhaoxi.app.data.ScheduleDedup
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer
import com.zhaoxi.app.rocket.BluetoothCabinBridge
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.sync.McpSync
import com.zhaoxi.app.ui.screens.TownWeatherView
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.pow

class V2240Round2FeaturesTest {

    private fun readSrc(rel: String): String {
        val p = if (rel.startsWith("app/")) rel.removePrefix("app/") else rel
        return File(p).readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    private fun relLum(hex: String): Double {
        val h = hex.removePrefix("#").let { if (it.length == 8) it.substring(2) else it }
        val r = h.substring(0, 2).toInt(16) / 255.0
        val g = h.substring(2, 4).toInt(16) / 255.0
        val b = h.substring(4, 6).toInt(16) / 255.0
        fun lin(c: Double) = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }

    private fun contrast(a: String, b: String): Double {
        val la = relLum(a); val lb = relLum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun starshipFormalUnlockRequires60MinutesWithoutCoinGateAndTrialAlwaysOpen() {
        // v2.25.0：取消工分 >50 门槛；正式火箭解锁看累计专注满 60 分钟；小型火箭全员免费试用、邀请码可换免费正式票
        assertFalse(RocketFlightLogic.isSectionUnlocked(0, 200))
        assertFalse(RocketFlightLogic.isSectionUnlocked(59, 200))
        assertTrue("工分哪怕只有 0 分，专注满 60 分钟也解锁正式星舰", RocketFlightLogic.isSectionUnlocked(60, 0))
        assertTrue(RocketFlightLogic.isSectionUnlocked(60, 50))
        assertTrue(RocketFlightLogic.isSectionUnlocked(180, 120))
        assertTrue("v2.26.0 出票改为以工分抵押为承诺，四款火箭均可直接选", RocketFlightLogic.unlockStatusText(10, 20).contains("抵押"))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("isSectionUnlocked"))
        assertTrue("已出真票后点火只查飞行模式网络守卫（小火箭试用与邀请码票不被 60 分钟卡死）", panel.contains("if (!RocketFlightLogic.isNetworkViolation(env) && !FocusEngine.running)"))
        assertTrue("点火需先弹用户确认框（未达标先刷新状态不直接点火）", panel.contains("if (!violation) showIgniteConfirm = true") && panel.contains("onIgnite()"))
        val preMap = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue("船票禁用出票按钮也须消费点击并提示原因", preMap.contains("if (canIssue) onIssue()") && preMap.contains("onHint("))
        assertTrue("预览票使用小徽章不遮挡字段且座位号完整显示", preMap.contains("!quote.canIssue -> \"预览样票\"") && preMap.contains("Text(badgeText") && !preMap.contains("预 览 样 票") && preMap.contains("TicketCell(\"座位号\", seat.code"))
    }

    @Test
    fun customDurationIsMultipleOfFiveAndAtLeast30IncludingDirectInput() {
        // v2.27.0 用户要求：星舰挑战最低从半小时（30 分钟）开始算
        assertEquals(30, RocketFlightLogic.normalizeCustomDuration(5))
        assertEquals(30, RocketFlightLogic.normalizeCustomDuration(15))
        assertEquals(30, RocketFlightLogic.normalizeCustomDuration(25))
        assertEquals(30, RocketFlightLogic.normalizeCustomDuration(32))
        assertEquals(35, RocketFlightLogic.normalizeCustomDuration(33))
        assertEquals(45, RocketFlightLogic.normalizeCustomDuration(45))
        assertEquals(180, RocketFlightLogic.normalizeCustomDuration(500))
        for (raw in -20..300) {
            val v = RocketFlightLogic.normalizeCustomDuration(raw)
            assertTrue("raw=$raw normalized=$v", v >= 30 && v <= 180 && v % 5 == 0)
        }
        val mapSrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue("时长必须支持直接键盘输入", mapSrc.contains("KeyboardType.Number"))
        assertTrue(mapSrc.contains("commitDurationInput"))
        assertTrue("时长只能多于或等于推荐值", mapSrc.contains("safeDurationChange") && mapSrc.contains("不少于推荐值"))
    }

    @Test
    fun cabinSeatMapHasBusinessEconomyAndFlexibleDepositPricing() {
        val seats = AstroCatalog.cabinSeats
        assertTrue(seats.size >= 18)
        val biz = seats.filter { it.seatClass == AstroCatalog.SeatClass.BUSINESS }
        val eco = seats.filter { it.seatClass == AstroCatalog.SeatClass.ECONOMY }
        assertTrue(biz.isNotEmpty() && eco.isNotEmpty())
        assertTrue(biz.all { it.priceCoins >= 160 })
        assertTrue(eco.any { it.priceCoins == 100 })

        // 俯视图网格坐标不重叠：同舱段同排同列不能有两把椅子
        val gridKeys = seats.map { "${it.seatClass}|${it.gridRow}|${it.gridCol}" }
        assertEquals(gridKeys.size, gridKeys.toSet().size)

        val stdSeat = seats.first { it.id == "e_05c" }
        assertEquals(100, stdSeat.priceCoins)
        assertEquals(100, RocketFlightLogic.quoteSeatTicket(stdSeat, 500).depositCoins)
        assertEquals(180, RocketFlightLogic.quoteSeatTicket(biz.first(), 500).depositCoins)
        // v2.25.0：取消自定义押金与助学金票，按所选座位标价直接交押金
        assertEquals(100, RocketFlightLogic.quoteSeatTicket(stdSeat, 500, customDeposit = 60).depositCoins)
        assertEquals(100, RocketFlightLogic.quoteSeatTicket(stdSeat, 5, customDeposit = 0).depositCoins)
        assertTrue(RocketFlightLogic.quoteSeatTicket(stdSeat, 5).insufficient)
        val noSchol = RocketFlightLogic.quoteSeatTicket(biz.first(), 20, customDeposit = 100, allowScholarship = true)
        assertTrue(!noSchol.scholarship && noSchol.insufficient)

        val cabinSrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue("选舱位必须是俯视座位图而非纯列表", cabinSrc.contains("SeatTopViewCanvas"))
        assertTrue(cabinSrc.contains("detectTapGestures"))
    }

    @Test
    fun rocketModelsCatalogOffersDistinctOriginalChoices() {
        val models = AstroCatalog.rocketModels
        assertTrue(models.size >= 4)
        assertEquals(models.size, models.map { it.id }.toSet().size)
        assertTrue(models.map { it.boosterCount }.toSet().containsAll(listOf(0, 2, 4)))
        assertTrue(models.map { it.engineCount }.toSet().size >= 3)
        assertTrue(models.map { it.bodyColorArgb }.toSet().size >= 3)
        assertEquals(models.first(), AstroCatalog.rocketModel("not_exist"))
    }

    @Test
    fun safetyAnimationTimelineAutoPlaysAllFourStepsAndUsesSymbolsNotCheckboxes() {
        val items = RocketFlightLogic.safetyItems
        assertEquals(4, items.size)
        assertTrue(items.map { it.first }.containsAll(listOf("suit", "helmet", "belt", "press")))
        assertEquals(0, RocketFlightLogic.safetyStepAt(0L).first)
        assertEquals(1, RocketFlightLogic.safetyStepAt(RocketFlightLogic.SAFETY_STEP_MS).first)
        val end = RocketFlightLogic.safetyStepAt(RocketFlightLogic.SAFETY_STEP_MS * 4)
        assertEquals(4, end.first)
        assertTrue(RocketFlightLogic.safetyReady(items.map { it.first }.toSet()))

        val src = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipSafetyAnimView.kt")
        assertTrue(src.contains("SafetyAnimCanvas"))
        assertTrue(src.contains("SafetyStepSymbolCanvas"))
        assertFalse("安检动画页不应出现 ✓ 打钩符号", src.contains("✓"))
        assertFalse("安检页不应保留逐项手动点击勾选切换", src.contains("clickable { onToggle"))
    }

    @Test
    fun frameClockMillisUnitMathHasNoNanosecondMistake() {
        // 回归防呆：withFrameMillis 单位是毫秒，严禁再除以 1_000_000
        val safety = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipSafetyAnimView.kt")
        assertTrue(safety.contains("(nowMs - lastMs).coerceIn(0L, 120L).toFloat()"))
        assertFalse(safety.contains("1_000_000"))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("(nowMs - lastMs).coerceIn(0L, 80L)"))
        assertFalse("航行平滑与伞降推进时钟禁止出现毫秒当纳秒除法", panel.contains("1_000_000L") || panel.contains("1_000_000f"))

        val voyage = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipVoyageView.kt")
        assertTrue(voyage.contains("(nowMs - lastMs).coerceIn(1L, 100L) / 1000f"))
        assertFalse(voyage.contains("1_000_000L"))
        assertTrue("Canvas 帧循环必须用 rememberUpdatedState 读取最新 progress 避免捕获旧值", voyage.contains("rememberUpdatedState(progress)"))
        assertTrue("进度百分比必须按剩余计时计算而非离地高度除总航程", panel.contains("(FocusEngine.totalSec - FocusEngine.remainSec)") && !panel.contains("dispTel.coveredKm / maxOf"))
    }

    @Test
    fun flightViewUsesSmoothNumbersFadeAndSmoothRocketWithoutRedStrobe() {
        val v = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipVoyageView.kt")
        assertTrue(v.contains("smoothP"))
        assertTrue(v.contains("rocketModel"))
        assertTrue(v.contains("bloomU")) // 主伞两段充气
        assertTrue(v.contains("着陆反推火箭点火"))
        assertFalse("禁止再入时红屏高频闪烁", v.contains("(p * 24f).toInt() % 2"))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("Crossfade("))
        assertTrue(panel.contains("星舰航空日志"))
        assertFalse(panel.contains("星舰航海日志"))
        assertTrue("伞降必须帧级平滑推进", panel.contains("withFrameMillis"))
    }

    @Test
    fun launchSiteGlobeRotationAndMapListExpandCollapseWired() {
        val sky = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipSkyMap.kt")
        assertTrue(sky.contains("LaunchSiteGlobePreview"))
        assertTrue(sky.contains("latAnim"))
        assertTrue(sky.contains("selectedSite"))

        val map = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue(map.contains("var destListOpen by remember { mutableStateOf(false) }"))
        assertTrue(map.contains("destListOpen = false")) // 选中后自动收起
        assertTrue(map.contains("logs.take(5)")) // 航空日志默认只展示最新 5 条
        assertTrue(map.contains("logsShowAll")) // 其余可二次展开
    }

    @Test
    fun bluetoothFiltersPeripheralsAndKeepsPhones() {
        assertFalse(BluetoothCabinBridge.isLikelyCabinPeer("AirPods Pro", 1024))
        assertFalse(BluetoothCabinBridge.isLikelyCabinPeer("HUAWEI FreeBuds 5", 1024))
        assertFalse(BluetoothCabinBridge.isLikelyCabinPeer("小米手环8", 1792))
        assertFalse(BluetoothCabinBridge.isLikelyCabinPeer("Watch GT4", 0))
        assertFalse(BluetoothCabinBridge.isLikelyCabinPeer("小米蓝牙音箱", 0))
        assertTrue(BluetoothCabinBridge.isLikelyCabinPeer("小米 14 Pro", 512))
        assertTrue(BluetoothCabinBridge.isLikelyCabinPeer("测试手机Pixel", 512))
        assertTrue(BluetoothCabinBridge.isLikelyCabinPeer("HUAWEI MatePad Pro", 256))
        assertTrue(BluetoothCabinBridge.isLikelyCabinPeer("Pixel 9", 0))

        // 面板内保留自动监听与一键准备扫描入口
        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("一键准备蓝牙并扫描附近舱友"))
        assertTrue(panel.contains("BluetoothCabinBridge.startListening(ctx)"))
    }

    @Test
    fun mcpMergeByIdDeduplicatesCrossIdSameSlotAndConvertsEndTime() {
        val d = "2026-12-31"
        val local = listOf(
            TaskItem(id = "mcp_local1", title = "和导师开会", type = TaskType.MEETING, date = d, time = "15:00", source = "mcp_agent", updatedAt = 100L)
        )
        val remote = JSONArray()
            .put(JSONObject().put("id", "t-cloud99").put("title", "下午和导师开会").put("type", "MEETING").put("date", d).put("time", "15:00").put("updatedAt", 120L))
            .put(JSONObject().put("id", "t-other").put("title", "晚上看电影").put("type", "MOVIE").put("date", d).put("time", "20:00").put("updatedAt", 120L))
        val detail = McpSync.mergeDetailed(local, remote, emptyMap())
        assertEquals("同槽跨 id 的重复会议必须合并成一条", 2, detail.merged.size)
        assertTrue(detail.droppedIds.contains("t-cloud99"))
        assertEquals(1, detail.merged.count { it.date == d && ScheduleDedup.titlesOverlap(it.title, "和导师开会") })

        // timeEnd -> endTime 字段兼容
        val fromCloud = McpSync.taskFromJson(JSONObject().apply {
            put("id", "t-x"); put("title", "物理考试"); put("type", "exam"); put("date", d)
            put("time", "08:00"); put("timeEnd", "10:30")
        })
        assertEquals("10:30", fromCloud.endTime)
        assertEquals("process", fromCloud.itemKind)
    }

    @Test
    fun localMcpComputeDedupBlocksRephrasedRetries() {
        val d = "2026-12-31"
        val existing = listOf(TaskItem(id = "m1", title = "和导师开会", type = TaskType.TASK, date = d, time = "15:00", source = "mcp_agent"))
        val (added, skipped) = ZhaoxiLocalMcpServer.computeDedup(
            existing,
            listOf(
                TaskItem(id = "m2", title = "下午和导师开会", type = TaskType.TASK, date = d, time = "15:00", source = "mcp_agent"),
                TaskItem(id = "m3", title = "提交实验报告", type = TaskType.TASK, date = d, time = "20:00", source = "mcp_agent"),
                TaskItem(id = "m4", title = "交实验报告", type = TaskType.TASK, date = d, time = "20:00", source = "mcp_agent")
            )
        )
        assertEquals(1, added.size)
        assertEquals(2, skipped.size)
    }

    @Test
    fun calendarImportDeletionBlocksReimportEvenWhenEventIdChangesAndSkipsMcpIcsFeed() {
        val today = LocalDate.of(2026, 12, 31)
        val ev = DeviceEvent("2027-01-05", "牙医复诊", time = "10:00", endTime = "11:00", eventId = 101, calendarName = "个人")
        val r1 = DeviceCalendarImportPlan.plan(listOf(ev), emptyList(), emptyList(), emptySet(), DeviceCalendarImportPlan.ImportState(), today)
        assertEquals(1, r1.toAdd.size)
        val imported = r1.toAdd[0]
        assertEquals(DeviceCalendarImportPlan.SOURCE_DEVICE, imported.source)

        // 用户在朝夕删除该导入项（模拟 removeTasks 先写墓碑，再同步发现缺失）
        val afterDelete = r1.toAdd.filterNot { it.id == imported.id }
        val r2 = DeviceCalendarImportPlan.plan(listOf(ev), emptyList(), afterDelete, emptySet(), r1.nextState, today)
        assertTrue(r2.toAdd.isEmpty())
        assertTrue(r2.nextState.removedFingerprints.isNotEmpty())

        // 手机日历云端重建该事件换了新 eventId（旧版只按 eventId 记墓碑必复活，现在指纹黑名单拦截）
        val rebornWithNewId = ev.copy(eventId = 987654L)
        val r3 = DeviceCalendarImportPlan.plan(listOf(rebornWithNewId), emptyList(), r2.toAdd + afterDelete, emptySet(), r2.nextState, today)
        assertTrue("换新 eventId 也不许从日历重新读回已删事件", r3.toAdd.isEmpty())

        // 朝夕 MCP 自身的 ICS 订阅日历（calendarName=朝夕日程）绝不反向导回成第二条
        val mcpIcsEv = DeviceEvent("2027-01-06", "MCP 创建的任务", time = "09:00", eventId = 777, calendarName = "朝夕日程", description = "zhaoxi-mcp-id:t-123")
        val r4 = DeviceCalendarImportPlan.plan(listOf(mcpIcsEv), emptyList(), emptyList(), emptySet(), DeviceCalendarImportPlan.ImportState(), today)
        assertTrue(r4.toAdd.isEmpty())
        assertTrue(r4.skippedSelfCount >= 1)

        // 即时删除登记把指纹持久化（Android 侧纯逻辑部分验证 isDeviceCalendarTask / 指纹）
        val manualSameTitleDiffDay = DeviceEvent("2027-01-08", "牙医复诊", time = "10:00", eventId = 102, calendarName = "个人")
        val r5 = DeviceCalendarImportPlan.plan(listOf(manualSameTitleDiffDay), emptyList(), r3.toAdd, emptySet(), r3.nextState, today)
        assertEquals("指纹黑名单只拦截被删除的那一天日程，不误伤其他日期同名复诊", 1, r5.toAdd.size)
    }

    @Test
    fun audienceHasSingleCollapsibleWindowAndFestivalWeatherReduced() {
        val profile = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertEquals(1, Regex(Regex.escape("Text(\"使用人群与界面\"")).findAll(profile).count())
        assertEquals(1, Regex(Regex.escape("AudienceCatalog.all.forEach")).findAll(profile).count())
        assertTrue(profile.contains("audienceExpanded"))
        assertTrue(profile.contains("AnimatedVisibility"))
        assertTrue(profile.contains("收起 ∧"))

        assertEquals(1f, TownWeatherView.festivalWeatherScale(TownTheme.NONE), 0.0001f)
        assertTrue(TownWeatherView.festivalWeatherScale(TownTheme.LUNAR_NEW_YEAR) < 0.3f)
        assertTrue(TownWeatherView.festivalWeatherScale(TownTheme.CHRISTMAS) < 0.3f)
        val tgSrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt")
        assertTrue("模拟天气测试期间居民按白天排班外出以便观察伞/厚衣/冰雹反应，关闭模拟即恢复", tgSrc.contains("simScheduleMinute = if (com.zhaoxi.app.town.TownWeatherSim.overrideVisual != null) 630 else null"))
    }

    @Test
    fun starshipStringsAndNewHighContrastTokensMeetContracts() {
        assertTrue(contrast("4A3FD6", "ECE9FF") >= 4.5)
        assertTrue(contrast("C9C4FF", "272544") >= 4.5)
        assertTrue(contrast("8A5300", "FFF1D6") >= 4.5)
        assertTrue(contrast("FFD166", "3B2D16") >= 4.5)
        assertTrue(contrast("F1EFE5", "283630") >= 4.5)
        assertTrue("深色 InkFaint 在深色 CardWhite 上对比度 ≥ 4.5", contrast("83918B", "1A2420") >= 4.5)
        assertTrue(contrast("B6C2BC", "1A2420") >= 4.5)

        val theme = readSrc("app/src/main/java/com/zhaoxi/app/ui/theme/Theme.kt")
        for (tok in listOf("val VioletStrong", "val AmberStrong", "val InkInverse", "val TealStrong", "val CoralStrong")) assertTrue(theme.contains(tok))
        // 深色软底浅字修复已落到具体页面
        val course = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/CourseScreen.kt")
        assertTrue(course.contains("color = com.zhaoxi.app.ui.theme.VioletStrong"))
    }
}
