package com.zhaoxi.app

import com.zhaoxi.app.data.DeviceCalendarImportPlan
import com.zhaoxi.app.data.DeviceEvent
import com.zhaoxi.app.data.FocusHeatmapLogic
import com.zhaoxi.app.data.HolidayExperience
import com.zhaoxi.app.data.MockTaskLogic
import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.ScheduleDedup
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TodayCompletionGate
import com.zhaoxi.app.focus.AttentionResonance
import com.zhaoxi.app.focus.FocusPurity
import com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.sync.CalendarSync
import com.zhaoxi.app.sync.DailyCloudBatchUploader
import com.zhaoxi.app.sync.CoinSyncPolicy
import com.zhaoxi.app.sync.McpSync
import com.zhaoxi.app.town.TownInteractGate
import com.zhaoxi.app.town.TownTapPolicy
import com.zhaoxi.app.ui.theme.MotionSpec
import com.zhaoxi.app.ui.theme.StarUi
import com.zhaoxi.app.update.ReleaseMirrorAccelerator
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory

class V2280FeaturesTest {

    private fun mainSrc(rel: String): String = File("src/main/java/com/zhaoxi/app/$rel").readText().replace("\r\n", "\n")

    private fun task(
        id: String, title: String, date: String, time: String? = null,
        source: String = "manual", done: Boolean = false, kind: String = ""
    ) = TaskItem(id = id, title = title, type = TaskType.TASK, date = date, time = time, source = source, done = done, itemKind = kind)

    // 1) 小镇小屏仅移动，不得触发任何事件
    @Test
    fun smallScreenOnlyMovesNeverTriggersInteraction() {
        assertFalse(TownTapPolicy.canCanvasTapInteract(false))
        assertTrue(TownTapPolicy.canCanvasTapInteract(true))
        assertFalse(TownTapPolicy.canSmallScreenInteractButton())
        val p = TownTapPolicy.smallScreenMoveTarget(-50f, 5f, true, 1280f, 840f)
        assertTrue(p.first >= 14f && p.second >= 46f)

        val tg = mainSrc("ui/screens/TownGame.kt")
        val seg = tg.substring(tg.indexOf("val worldModifier = if (landscape)"), tg.indexOf("val worldLayerModifier = worldModifier"))
        assertTrue(seg.contains("TownTapPolicy.smallScreenMoveTarget"))
        assertFalse("小屏手势段不得调用 walkToHotspot", seg.contains("walkToHotspot"))
        assertFalse("小屏手势段不得触发 actionRequest", seg.contains("actionRequest++") || seg.contains("actionRequest ="))
        assertFalse("小屏手势段不得直接调 interact(", seg.contains("interact("))
        assertFalse("左下角常驻小屏提示文字已按要求移除", tg.contains("小屏仅移动：点哪里走到哪里"))
        assertTrue("小屏必须走纯移动判定而不误判为不可点", TownTapPolicy.smallScreenTapShouldWalk(false))
        assertFalse("横屏不由画布点按移动触发互动", TownTapPolicy.smallScreenTapShouldWalk(true))
        assertTrue("横屏显式互动按钮走 explicit 通道", tg.contains("interact(h, explicit = true)"))

        // explicit 跳过防抖但仍尊重业务冷却与演出进行中
        val now = 100_000L
        val d1 = TownInteractGate.evaluate("cat", now, lastAnyTapMs = now - 100, lastSameSpotTapMs = now - 100, lastBusinessTriggerMs = 0L, businessCdMs = 0L, sessionKind = "", sessionStartMs = 0L, explicit = true)
        assertTrue(d1.allow)
        val d2 = TownInteractGate.evaluate("cat", now, lastAnyTapMs = now - 100, lastSameSpotTapMs = now - 100, lastBusinessTriggerMs = now - 5000, businessCdMs = 20_000L, sessionKind = "", sessionStartMs = 0L, explicit = true)
        assertFalse("业务冷却仍拦截显式连点", d2.allow)
    }

    // 2) 小镇内不再显示星舰模式入口（v2.28.2 用户要求移除）
    @Test
    fun townHasNoEmbeddedStarshipMode() {
        val tg = mainSrc("ui/screens/TownGame.kt")
        assertFalse(tg.contains("🚀 星舰模式"))
        assertFalse(tg.contains("小镇太空港 · 星舰模式"))
        assertFalse(tg.contains("townStarshipOpen"))
    }

    // 3) 晶石 9 档覆盖 15–300 分钟、20 与 25 不同档、单调偏紫
    @Test
    fun crystalNineTiersCoverUpTo300AndStrictlyPurple() {
        assertEquals(9, AttentionResonance.CRYSTAL_TIER_COUNT)
        assertEquals(9, AttentionResonance.crystalTiers.size)
        assertEquals(300, AttentionResonance.crystalTiers.last().maxMinutes)
        assertEquals(2, AttentionResonance.crystalTierForMinutes(20).index)
        assertEquals(3, AttentionResonance.crystalTierForMinutes(25).index)
        assertEquals(2, AttentionResonance.crystalTierForMinutes(15).index)
        assertEquals(2, AttentionResonance.crystalTierForMinutes(20).index)
        assertEquals(3, AttentionResonance.crystalTierForMinutes(21).index)
        assertEquals(9, AttentionResonance.crystalTierForMinutes(300).index)
        for (m in 1 until 300) {
            assertTrue("hue not increasing at m=$m", AttentionResonance.crystalHueForMinutes(m + 1) > AttentionResonance.crystalHueForMinutes(m))
        }
        assertTrue(AttentionResonance.crystalHueForMinutes(300) >= 318f)

        val rhythm = mainSrc("ui/screens/RhythmScreen.kt")
        assertTrue(rhythm.contains("5..300"))
        assertFalse(rhythm.contains("duration !in 5..180"))
        val flow = mainSrc("ui/screens/FlowResonanceView.kt")
        assertTrue(flow.contains("300") && flow.contains("AttentionResonance.CRYSTAL_TIER_COUNT"))
    }

    // 4) 热力图计算与色阶对比
    @Test
    fun focusHeatmapMatrixAndColorsCorrect() {
        val zone = ZoneId.of("Asia/Shanghai")
        val monday = LocalDate.of(2026, 12, 28) // 周一
        fun ep(dayOffset: Long, hour: Int, min: Int = 0): Long =
            LocalDateTime.of(monday.plusDays(dayOffset), java.time.LocalTime.of(hour, min)).atZone(zone).toInstant().toEpochMilli()
        val s1 = AttentionResonance.buildShard(1L, ep(0, 10, 0), 30, 30, FocusPurity.DEEP, 0, 0, "A", "", emptyList())!!
        val s2 = AttentionResonance.buildShard(2L, ep(0, 10, 30), 15, 15, FocusPurity.DEEP, 0, 0, "A", "", emptyList())!!
        val s3 = AttentionResonance.buildShard(3L, ep(2, 15, 0), 60, 60, FocusPurity.DEEP, 0, 0, "B", "", emptyList())!!
        val outside = AttentionResonance.buildShard(4L, ep(10, 15, 0), 45, 45, FocusPurity.DEEP, 0, 0, "C", "", emptyList())!!
        val hm = FocusHeatmapLogic.build(listOf(s1, s2, s3, outside), mapOf("2026-12-28" to 90), monday, zone)
        assertEquals(45, hm.slotMinutes[1][0]) // 周一上午 10 点 30+15=45
        assertEquals(60, hm.slotMinutes[2][2]) // 周三午后 15 点 60
        assertEquals(90, hm.dayTotals[0])      // dayMinutes 显式值优先
        assertTrue(hm.peakLabel!!.contains("午后"))
        assertEquals(0xFFFFFFFF.toInt(), FocusHeatmapLogic.heatTextColorArgb(hm.maxSlotMinutes, hm.maxSlotMinutes))
        assertEquals(4, FocusHeatmapLogic.slotIndexForHour(23))
        assertEquals(0, FocusHeatmapLogic.slotIndexForHour(6))
        assertEquals(4, FocusHeatmapLogic.slotIndexForHour(2))
    }

    // 5) 今日任务一览小组件结构修复 + 热力图小组件注册
    @Test
    fun taskListWidgetStructureAndHeatmapWidgetRegistered() {
        val xml = File("src/main/res/layout/widget_tasks.xml").readText()
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/layout/widget_tasks.xml"))
        doc.normalize()
        fun findById(node: org.w3c.dom.Node, id: String): org.w3c.dom.Element? {
            if (node is org.w3c.dom.Element && node.getAttribute("android:id") == "@+id/$id") return node
            val kids = node.childNodes
            for (i in 0 until kids.length) {
                val r = findById(kids.item(i), id)
                if (r != null) return r
            }
            return null
        }
        val footer = findById(doc, "tasks_footer")!!
        val parent = footer.parentNode as org.w3c.dom.Element
        assertNotEquals("tasks_footer 不能再放进横向表头挤掉标题", "horizontal", parent.getAttribute("android:orientation"))
        val root = findById(doc, "tasks_root")!!
        assertTrue(root.isSameNode(parent))
        val box1 = findById(doc, "task_box_1")!!
        assertEquals("wrap_content", box1.getAttribute("android:layout_height"))
        assertTrue(xml.contains("android:textColor=\"#FF14231D\""))

        val tl = File("src/main/java/com/zhaoxi/app/widget/TaskListWidgetProvider.kt").readText()
        assertFalse(tl.contains("setOnClickPendingIntent(R.id.tasks_root, null)"))
        assertFalse(tl.contains("⏱"))

        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("FocusHeatmapWidgetProvider"))
        assertTrue(File("src/main/res/layout/widget_heatmap.xml").exists())
        assertTrue(File("src/main/res/xml/widget_heatmap_info.xml").exists())
        val fp = File("src/main/java/com/zhaoxi/app/widget/FocusHeatmapWidgetProvider.kt").readText()
        assertTrue(fp.contains("setImageViewBitmap") && fp.contains("renderHeatmapBitmap"))
    }

    // 6) akams 加速下载规则
    @Test
    fun akamsMirrorRulesAndZipValidation() {
        assertEquals("gh.dpik.top", ReleaseMirrorAccelerator.normalizeNodeHost("https://gh.dpik.top/"))
        assertNull(ReleaseMirrorAccelerator.normalizeNodeHost("not a host"))
        val gh = "https://github.com/example/proj/releases/download/v1/app.apk"
        assertEquals("https://gh.dpik.top/$gh", ReleaseMirrorAccelerator.buildMirrorUrl("gh.dpik.top", gh))
        assertEquals("", ReleaseMirrorAccelerator.buildMirrorUrl("gh.dpik.top", "https://other.example.com/a.apk"))

        val html = """{label:"contribute",value:"gh.dpik.top"},{label:"contribute",value:"github.tbap.top"},{label:"search",value:"ignore.example.com"}"""
        assertEquals(listOf("gh.dpik.top", "github.tbap.top"), ReleaseMirrorAccelerator.parseContributeNodeHosts(html))

        val nodes = listOf("gh.dpik.top", "github.tbap.top")
        val auto = ReleaseMirrorAccelerator.candidateUrls(ReleaseMirrorAccelerator.CHANNEL_AUTO, gh, nodes)
        assertEquals("直连", auto.first().first)
        assertTrue(auto.size == 3)
        val mir = ReleaseMirrorAccelerator.candidateUrls(ReleaseMirrorAccelerator.CHANNEL_MIRROR_FIRST, gh, nodes)
        assertEquals("加速换通道", mir.first().first)
        val onlyDir = ReleaseMirrorAccelerator.candidateUrls(ReleaseMirrorAccelerator.CHANNEL_DIRECT_ONLY, gh, nodes)
        assertEquals(1, onlyDir.size)

        assertTrue(ReleaseMirrorAccelerator.isZipApkHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(ReleaseMirrorAccelerator.isZipApkHeader("<htm".toByteArray()))
        val um = mainSrc("update/UpdateManager.kt")
        assertTrue(um.contains("verifyPartApk") && um.contains("ReleaseMirrorAccelerator.fetchAkamsPreferredNodes"))
        val us = mainSrc("ui/screens/UpdateSheet.kt")
        assertTrue(us.contains("CHANNEL_MIRROR_FIRST") && us.contains("showPkgHandoff = true"))
    }

    // 7) 最近安排非当天禁标记完成
    @Test
    fun recentScheduleNonTodayBlocked() {
        assertTrue(TodayCompletionGate.canMarkDoneFromSlot("最近安排", "2027-01-02", "2027-01-02"))
        assertFalse(TodayCompletionGate.canMarkDoneFromSlot("最近安排", "2027-01-03", "2027-01-02"))
        assertFalse(TodayCompletionGate.canMarkDoneFromSlot("最近安排", "2027-01-01", "2027-01-02"))
        val today = mainSrc("ui/screens/TodayScreen.kt")
        assertTrue(today.split("TodayCompletionGate.canMarkDoneFromSlot").size >= 3) // 按钮处 + 弹窗确认处
    }

    // 8) 页面切换方向协调 + 读秒直显无动画 + 星舰数字去 Crossfade
    @Test
    fun directionalTransitionsAndNoTimerAnimation() {
        assertEquals(1f, MotionSpec.directionForIndexChange(0, 2), 0.001f)
        assertEquals(-1f, MotionSpec.directionForIndexChange(3, 1), 0.001f)
        assertEquals(0f, MotionSpec.directionForIndexChange(2, 2), 0.001f)
        assertEquals(0, MotionSpec.orderIndexOf("today"))
        assertEquals(3, MotionSpec.orderIndexOf("me"))
        assertEquals(2, MotionSpec.orderIndexOf("rocket"))
        assertNull(MotionSpec.orderIndexOf("unordered_custom_tab"))

        val st = mainSrc("ui/components/SectionTransition.kt")
        assertTrue(st.contains("MotionSpec.sectionFadeAlpha") && !st.contains("translationX =") && !st.contains("scaleX ="))

        val news = mainSrc("ui/screens/NewsReaderScreen.kt")
        assertTrue(news.contains("FontFamily.Monospace") && news.contains("width(32.dp)"))
        assertFalse(news.contains("Crossfade") || news.contains("AnimatedContent"))

        val panel = mainSrc("ui/screens/StarshipFocusPanel.kt")
        assertFalse(panel.contains("clockFade") || panel.contains("teleFade") || panel.contains("pctFade"))
        val pre = mainSrc("ui/screens/StarshipPreFlightViews.kt")
        assertTrue(pre.contains("pillBg") && pre.contains("txtCol"))
    }

    // 9) StarUi 固定高对比色板 WCAG 对比度 ≥ 4.5
    @Test
    fun starshipPaletteContrastPassesWcag() {
        val bgColors = listOf(StarUi.Card, StarUi.Surface, StarUi.Subtle, StarUi.TealSoft, StarUi.CoralSoft, StarUi.LimeSoft, StarUi.AmberSoft)
        val fgColors = listOf(StarUi.Ink, StarUi.InkSoft, StarUi.InkFaint)
        for (bg in bgColors) for (fg in fgColors) {
            val cr = contrastRatio(bg, fg)
            assertTrue("contrast $cr < 4.5 for $fg on $bg", cr >= 4.5)
        }
        assertTrue(contrastRatio(StarUi.TealStrong, StarUi.TealSoft) >= 4.5)
        assertTrue(contrastRatio(StarUi.CoralStrong, StarUi.CoralSoft) >= 4.5)
        val src = mainSrc("ui/theme/StarUi.kt")
        assertFalse(src.contains("AppTheme") || src.contains("pick("))
    }

    private fun relLum(c: androidx.compose.ui.graphics.Color): Double {
        fun f(v: Float): Double = if (v <= 0.03928) v / 12.92 else Math.pow(((v + 0.055) / 1.055).toDouble(), 2.4)
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }
    private fun contrastRatio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val la = relLum(a); val lb = relLum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    // 10) 对接动画细节元素与标题保留
    @Test
    fun dockingAnimationHasRichDetails() {
        val land = mainSrc("ui/screens/StarshipLandingView.kt")
        assertTrue(land.contains("与空间站对接中") && land.contains("目的地着陆缓冲中"))
        assertTrue(land.contains("相对距离") && land.contains("接近速度") && land.contains("轴向偏差"))
        assertTrue(land.contains("for (i in 0 until 12)") && land.contains("DockingGeometry") && land.contains("姿控"))
        assertFalse("对接画布严禁再出现拍脑袋悬空机械臂 armBase 与多余轨道伴飞硬塞气闸", land.contains("armBase"))
        assertTrue(land.contains("双层视差星空"))
    }

    // 11) MOCK 模拟任务规则与日历/云隔离源码约束
    @Test
    fun mockTasksNeverSyncToCalendarAndUiPresent() {
        val base = task("t12345678", "下午复习", "2027-01-05", "19:00", source = "smart")
        val m = MockTaskLogic.markMock(base)
        assertTrue(MockTaskLogic.isMock(m))
        assertEquals("mock", m.source)
        assertTrue(m.id.startsWith("mock_"))
        assertTrue(m.note.contains(MockTaskLogic.NOTE_TAG))
        val m2 = MockTaskLogic.markMock(m)
        assertEquals(m.id, m2.id)
        assertEquals(m.note, m2.note)
        // 同一新草稿重复调用生成全新唯一 mock id，避免 App 内同 id 双份任务
        val freshA = MockTaskLogic.markMock(base)
        val freshB = MockTaskLogic.markMock(base)
        assertTrue(freshA.id != freshB.id)
        val batch = MockTaskLogic.markMockAll(listOf(base, base), avoidIds = setOf(freshA.id, freshB.id))
        assertEquals(2, batch.map { it.id }.toSet().size)
        assertFalse(batch.any { it.id in setOf(freshA.id, freshB.id) })

        assertTrue(CalendarSync.shouldMirrorToSystemCalendar(base))
        assertFalse("mock 任务绝不写手机日历", CalendarSync.shouldMirrorToSystemCalendar(m))
        assertFalse(MockTaskLogic.isMock(base))
        assertTrue(MockTaskLogic.isMock(task("mock_check", "x", "2027-01-05")))

        // 内置节日/内置触发/日历导入/MCP 各来源均不回写手机日历
        for (src in listOf("festival", "device_calendar", "mcp", "mcp_agent", "mcp_cloud", "work_schedule")) {
            assertFalse("source=$src 不应写手机日历", CalendarSync.shouldMirrorToSystemCalendar(task("t9$src", "测试", "2027-01-05", source = src)))
        }
        assertFalse(CalendarSync.shouldMirrorToSystemCalendar(task("t-abcde123", "云端任务", "2027-01-05", source = "manual")))

        val csSrc = mainSrc("sync/CalendarSync.kt")
        assertTrue(csSrc.contains("MockTaskLogic.isMock(t)"))
        val zs = mainSrc("state/ZhaoxiState.kt")
        assertTrue(zs.contains("MockTaskLogic.isMock(it)")) // pushBody 排除 mock
        assertTrue(zs.contains("fun addMockTasks") && zs.contains("fun clearAllMockTasks"))

        val cap = mainSrc("ui/screens/CaptureScreen.kt")
        assertTrue(cap.contains("🧪 模拟录入拆解") && cap.contains("一键删除 MOCK") && cap.contains("onMockCommit(results.toList())"))
        assertTrue(cap.split("SampleLine(").size - 1 >= 5) // data class + 4 个示例
        val mainA = File("src/main/java/com/zhaoxi/app/MainActivity.kt").readText()
        assertTrue(mainA.contains("onMockCommit = { items -> state.addMockTasks(items)") && mainA.contains("state.clearAllMockTasks()"))
        val tc = mainSrc("ui/components/TaskComponents.kt")
        assertTrue(tc.contains("MOCK · 模拟任务（不同步日历）"))
    }

    // 12) 重复录入严格矩阵测试（Agent/MCP/手机日历/节日/进程）
    @Test
    fun strictDuplicateMatrixAcrossMcpAndCalendar() {
        val day = "2027-01-10"
        // A. Agent 同时写手机日历（已导入为 dc_）又调 MCP：标题前缀差异 + 时间差 5 分钟也判重拦截
        val dcExisting = task("dc_abc12345", "产品评审会", day, "15:00", source = "device_calendar")
        val mcpIncoming = task("mcp_new00001", "提醒我产品评审会", day, "15:05", source = "mcp_agent")
        val (addA, skipA) = ZhaoxiLocalMcpServer.computeDedup(listOf(dcExisting), listOf(mcpIncoming))
        assertEquals(0, addA.size)
        assertEquals(1, skipA.size)

        // B. 时间差 45 分钟不误判为重复
        val farTime = task("mcp_new2", "产品评审会", day, "15:50", source = "mcp_agent")
        assertFalse(ScheduleDedup.crossSourceDuplicate(dcExisting, farTime))

        // C. 已完成的自动源同槽任务拦截未完成副本复活，折叠后只留 1 条且保持已完成
        val doneAuto = task("mcp_done1", "英语精听训练", day, "20:00", source = "mcp", done = true)
        val undoneCopy = task("mcp_dup2", "英语精听训练", day, "20:00", source = "mcp_agent", done = false)
        val (addC, skipC) = ZhaoxiLocalMcpServer.computeDedup(listOf(doneAuto), listOf(undoneCopy))
        assertTrue(addC.isEmpty() && skipC.size == 1)
        val (collapsedC, remapC) = ScheduleDedup.collapseAutoSourceDuplicates(listOf(doneAuto, undoneCopy))
        assertEquals(1, collapsedC.size)
        assertTrue("折叠后必须保留已完成状态", collapsedC[0].done)
        assertEquals(1, remapC.size)

        // D. 两条纯手动同名同时间任务不自动合并
        val man1 = task("t11111111", "练琴", day, "19:00", source = "manual")
        val man2 = task("t22222222", "练琴", day, "19:00", source = "manual")
        assertEquals(2, ScheduleDedup.collapseAutoSourceDuplicates(listOf(man1, man2)).first.size)

        // E. forceKeepIds（用户在冲突弹窗明确选「都保留」）豁免自动折叠
        val (keptE, _) = ScheduleDedup.collapseAutoSourceDuplicates(listOf(doneAuto, undoneCopy), forceKeepIds = setOf(undoneCopy.id))
        assertEquals(2, keptE.size)

        // F. MCP 拉取的 JSON 即便误写 source=manual 或空串，也强制规范为 mcp 来源且不回写手机日历
        val remoteJson = org.json.JSONObject()
            .put("id", "t-cloud001").put("title", "部门周会").put("date", day).put("time", "10:00").put("source", "manual")
        val rt = McpSync.taskFromJson(remoteJson)
        assertTrue(rt.source.startsWith("mcp"))
        assertFalse(CalendarSync.shouldMirrorToSystemCalendar(rt))

        // G. MCP mergeDetailed：远端同槽未完成且本地已有已完成项时不新增重复
        val localDone = listOf(task("t-local001", "晨跑", day, "07:00", source = "manual", done = true))
        val remoteArr = org.json.JSONArray().put(org.json.JSONObject()
            .put("id", "t-cloud002").put("title", "晨跑").put("date", day).put("time", "07:00").put("source", "mcp"))
        // 本地是纯手动已完成、远端为自动源：crossSourceDuplicate 允许至少一方自动源 → 不新增第二条
        val mergedG = McpSync.mergeDetailed(localDone, remoteArr, emptyMap())
        assertEquals(1, mergedG.merged.size)

        // H. 内置节日（source=festival）与手机日历同节日（holiday=true）只入一份；已有已完成节日时不新增未完成节日副本
        val nyDate = LocalDate.of(2027, 1, 1)
        val builtins = HolidayExperience.builtinForYear(2027)
        val existingFestivalDone = task("dc_fest_done", "元旦", "2027-01-01", null, source = "festival", done = true, kind = ProcessSchedule.KIND_PROCESS)
        val planH = DeviceCalendarImportPlan.plan(
            events = listOf(DeviceEvent("2027-01-01", "元旦节", null, true, holiday = true, calendarName = "节假日", eventId = 555)),
            builtinHolidays = builtins,
            existingTasks = listOf(existingFestivalDone),
            selfEventIds = emptySet(),
            prevState = DeviceCalendarImportPlan.ImportState(),
            today = nyDate.minusDays(5)
        )
        assertTrue("已有已完成元旦时不得再新增未完成的元旦副本", planH.toAdd.none { it.date == "2027-01-01" })
        assertFalse("内置节日绝不推手机日历", CalendarSync.shouldMirrorToSystemCalendar(existingFestivalDone))

        // I. zhaoxi-owned 归属标记事件读取时跳过（卸载重装防回灌）
        val ownedEvent = DeviceEvent("2027-01-11", "App 写入的事件", "10:00", false, calendarName = "本地日历", eventId = 777, description = "zhaoxi-owned:t99999999")
        val planI = DeviceCalendarImportPlan.plan(
            events = listOf(ownedEvent), builtinHolidays = emptyList(), existingTasks = emptyList(),
            selfEventIds = emptySet(), prevState = DeviceCalendarImportPlan.ImportState(), today = LocalDate.of(2027, 1, 10)
        )
        assertEquals(0, planI.toAdd.size)

        // J. cleanupStaleMirrors 清理非镜像任务的已有映射（内置节日/mock/导入项若历史上被误写会主动删除）
        val csText = mainSrc("sync/CalendarSync.kt")
        assertTrue(csText.contains("t == null || !shouldMirrorToSystemCalendar(t)"))
    }

    // 13) 使用时长本地记录 + 每晚 23:00 统一上传一次（其它自动上传同样收口）
    @Test
    fun daily21UnifiedCloudUploadBatching() {
        assertTrue(DailyCloudBatchUploader.isDailyUploadWindow(java.time.LocalDateTime.of(2027, 1, 2, 21, 0)))
        assertTrue(DailyCloudBatchUploader.isDailyUploadWindow(java.time.LocalDateTime.of(2027, 1, 2, 21, 59)))
        assertFalse(DailyCloudBatchUploader.isDailyUploadWindow(java.time.LocalDateTime.of(2027, 1, 2, 22, 0)))
        assertFalse(DailyCloudBatchUploader.isDailyUploadWindow(java.time.LocalDateTime.of(2027, 1, 2, 23, 5)))
        assertFalse(DailyCloudBatchUploader.isDailyUploadWindow(java.time.LocalDateTime.of(2027, 1, 2, 0, 30)))

        val now23 = java.time.LocalDateTime.of(2027, 1, 2, 21, 5)
        val nowEp = 100_000_000L
        val threeH = CoinSyncPolicy.SYNC_INTERVAL_MS
        assertTrue(DailyCloudBatchUploader.isDueForUpload(now23, "", 0L, nowEpochMs = nowEp))
        assertFalse(DailyCloudBatchUploader.isDueForUpload(now23, "2027-01-02", nowEp - threeH + 1L, nowEpochMs = nowEp))
        assertTrue(DailyCloudBatchUploader.isDueForUpload(now23, "2027-01-02", nowEp - threeH, nowEpochMs = nowEp))
        assertFalse(DailyCloudBatchUploader.isDueForUpload(java.time.LocalDateTime.of(2027, 1, 2, 14, 0), "", nowEp - 600_000L, nowEpochMs = nowEp))

        val ma = File("src/main/java/com/zhaoxi/app/MainActivity.kt").readText().replace("\r\n", "\n")
        val loopSeg = ma.substring(ma.indexOf("// 使用时长本地记录"), ma.indexOf("BackHandler(", ma.indexOf("// 使用时长本地记录")))
        assertTrue(loopSeg.contains("recordLocalUsage(context, 15)"))
        assertTrue(loopSeg.contains("DailyCloudBatchUploader.uploadNow(context, state)"))
        assertFalse("前台循环不得再每分钟自动上传排行榜分数", loopSeg.contains("syncScore("))
        assertFalse("前台循环不得再每分钟自动全量上传", loopSeg.contains("fullSyncNow("))
        assertTrue("未登录时也要本地记录使用时长（循环不以 cloudLoggedIn 为前置 return）", !loopSeg.contains("if (!cloudLoggedIn) return@LaunchedEffect"))
        val af = mainSrc("ui/screens/AccountFeedbackScreens.kt")
        assertTrue(af.contains("每 3 小时最多 1 次") && af.contains("DailyCloudBatchUploader.statusText"))
    }


    @Test
    fun rootWebappHasNoPlainOwnerLiteral() {
        val ownerLike = listOf("song", "yuanhong").joinToString("")
        val rootJs = File("../webapp/app.js").readText()
        assertFalse("root webapp/app.js must not contain plaintext owner name", rootJs.lowercase().contains(ownerLike))
        assertFalse(rootJs.contains("https://github.com/"))
        assertTrue(rootJs.contains("ZxVaultOpen("))
    }

    @Test
    fun widgetLayoutsContainOnlyRemoteViewsWhitelistedTags() {
        // 线上 logcat 实锤根因：裸 <View> 会触发 Class not allowed to be inflated android.view.View → 桌面显示 Can't load widget
        val allowed = setOf(
            "LinearLayout", "RelativeLayout", "FrameLayout", "GridLayout", "TextView", "ImageView",
            "ImageButton", "Button", "ProgressBar", "Chronometer", "AnalogClock", "ViewFlipper",
            "ImageSwitcher", "TextSwitcher", "StackView", "ListView", "GridView", "AdapterViewFlipper", "ViewStub"
        )
        val files = File("src/main/res/layout").listFiles { f -> f.name.startsWith("widget_") && f.name.endsWith(".xml") } ?: emptyArray()
        assertTrue(files.size >= 5)
        for (f in files) {
            val txt = f.readText()
            assertFalse("RemoteViews 布局 ${f.name} 不得包含裸 <View> 标签（会导致 Launcher Can't load widget）", Regex("<View(?=[\\s>])").containsMatchIn(txt))
            for (m in Regex("<([A-Za-z_][A-Za-z0-9_.]*)\\b").findAll(txt)) {
                val tag = m.groupValues[1]
                assertTrue("布局 ${f.name} 标签 <$tag> 不在 RemoteViews 常用白名单内", tag in allowed || tag.contains("."))
            }
        }
    }

    @Test
    fun chinaStandardMapCompleteWithTaiwanAndSouthChinaSea() {
        val json = File("src/main/assets/china_standard_map.json").readText(Charsets.UTF_8)
        val data = com.zhaoxi.app.rocket.ChinaStandardMapData.parse(json)
        assertEquals(34, data.provinces.size)
        assertTrue(data.provinces.any { it.adcode == "710000" && it.name == "台湾省" })

        val tw = data.provinceByName("台湾省")!!
        val twPts = tw.rings.flatten()
        assertTrue("台湾本岛必须在数据中", twPts.any { it.first in 120.2..122.0 && it.second in 22.2..25.3 })
        // 钓鱼岛（约 123.5°E, 25.7°N 附近）或台湾东北附属岛屿坐标存在
        assertTrue("台湾附属岛屿/钓鱼岛方向多边形存在", tw.rings.size >= 2)

        val hn = data.provinceByName("海南省")!!
        val hnAll = hn.rings.flatten()
        assertTrue("疆域最南须包含曾母暗沙纬度（<4.2°N）", hnAll.minOf { it.second } < 4.2)
        val nanshaRings = hn.rings.filter { ring ->
            val cx = ring.map { it.first }.average()
            val cy = ring.map { it.second }.average()
            cx in 111.0..118.0 && cy in 3.8..12.5
        }
        assertTrue("南沙群岛岛礁多边形数量须足够（成片岛群，不得只画一点），当前=${nanshaRings.size}", nanshaRings.size >= 15)

        // 标准 10 段南海断续线完整
        assertEquals(10, data.dashedLinePolys.size)
        assertTrue(com.zhaoxi.app.rocket.ChinaStandardMapData.nanshaReefs.size >= 10)

        // 用户最终澄清：地图是「近地轨道」球面地球仪与下方「发射母港」小地球一共两个地球，复原地球仪并在两颗球上画真实中国版图
        val sky = mainSrc("ui/screens/StarshipSkyMap.kt")
        assertTrue(sky.contains("drawGlobeLandmasses") && sky.contains("南沙群岛") && sky.contains("台"))
        assertTrue(sky.contains("orthographicProject") && sky.contains("clipPath") && sky.contains("chinaFill"))
        assertTrue(sky.split("drawGlobeLandmasses(globeShapes").size - 1 >= 2) // 近地大地球仪与母港小地球两处均调用
        assertFalse("扁平中国地图页已撤除", sky.contains("drawStandardChinaMap"))
        val pre = mainSrc("ui/screens/StarshipPreFlightViews.kt")
        assertTrue(pre.contains("0 to \"🌌 银河系图\"") && pre.contains("2 to \"🛰 近地轨道\""))
        assertTrue(pre.contains("LaunchSiteGlobePreview(site = site"))
        val panel = mainSrc("ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("var mapMode by rememberSaveable { mutableIntStateOf(2) }") && panel.contains("mapMode !in listOf(0, 1, 2)"))
    }

}
