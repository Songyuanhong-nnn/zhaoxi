package com.zhaoxi.app

import com.zhaoxi.app.data.FarmPlot
import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TownFarmLogic
import com.zhaoxi.app.data.WorkSchedule
import com.zhaoxi.app.focus.NOISE_PRESETS
import com.zhaoxi.app.town.AGENT_DEFS
import com.zhaoxi.app.town.ImmersiveSceneSpec
import com.zhaoxi.app.town.JiaoCupEngine
import com.zhaoxi.app.town.StationStopLogic
import com.zhaoxi.app.town.TownDayAmbience
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** v2.21.0 批量需求落地验证（纯逻辑 + 关键源码守护断言）。 */
class V2210FeaturesTest {

    private fun readMain(rel: String): String =
        File("src/main/java/com/zhaoxi/app/$rel").readText(Charsets.UTF_8).replace("\r\n", "\n")

    @Test
    fun itineraryItemsAreForcedProcessesAndOnlyTasksHomeworkWorkCheckable() {
        val date = "2026-12-31"
        val travelLegacy = TaskItem(id = "t1", title = "去苏州旅行", type = TaskType.TRIP, date = date, time = "09:00", itemKind = "task")
        assertTrue("旅游即便旧数据存成 task 也必须按进程处理", travelLegacy.isProcessItem)
        val chucha = TaskItem(id = "t2", title = "下周去北京出差", type = TaskType.TASK, date = date, time = "08:30", itemKind = "task")
        assertTrue(chucha.isProcessItem)
        val allDayTrip = TaskItem(id = "t3", title = "周边旅游", type = TaskType.TRIP, date = date, time = null, itemKind = "task")
        assertTrue(allDayTrip.isProcessItem)
        assertEquals(LocalDateTime.of(2026, 12, 31, 23, 59), ProcessSchedule.endDateTime(allDayTrip))
        assertTrue(ProcessSchedule.expiredProcessIds(listOf(allDayTrip), LocalDateTime.of(2027, 1, 1, 0, 0)).contains("t3"))

        val meeting = TaskItem(id = "m", title = "季度总结", type = TaskType.MEETING, date = date, time = "10:00", itemKind = "task")
        val exam = TaskItem(id = "e", title = "高数期末", type = TaskType.EXAM, date = date, time = "14:00", itemKind = "task")
        assertTrue(meeting.isProcessItem && exam.isProcessItem)

        val hw = TaskItem(id = "h", title = "完成物理作业", type = TaskType.HOMEWORK, date = date, time = "19:00")
        val workTask = TaskItem(id = "w", title = "做完季度报表", type = TaskType.TASK, date = date, time = "17:00", itemKind = "task")
        assertFalse(hw.isProcessItem)
        assertFalse(workTask.isProcessItem)
        assertEquals(ProcessSchedule.KIND_PROCESS, ProcessSchedule.classifyKind(TaskType.TASK, "09:00", null, false, false, "下周一出差"))
        assertEquals(ProcessSchedule.KIND_TASK, ProcessSchedule.classifyKind(TaskType.TASK, "09:00", null, false, false, "买打印纸"))

        val norm = ProcessSchedule.normalizeItem(chucha)
        assertEquals(ProcessSchedule.KIND_PROCESS, norm.itemKind)
        assertFalse(norm.isDeadline)
    }

    @Test
    fun noiseRemovedTvAndFanAndKeptWarmLowpassPresets() {
        val ids = NOISE_PRESETS.map { it.id }
        assertEquals(11, NOISE_PRESETS.size)
        assertFalse("white" in ids)
        assertFalse("pink" in ids)
        assertFalse(File("src/main/res/raw/noise_white.ogg").exists())
        assertFalse(File("src/main/res/raw/noise_pink_1.ogg").exists())
        assertTrue(NOISE_PRESETS.take(5).all { it.descZh.length >= 15 })
        val wnSrc = readMain("focus/WhiteNoise.kt")
        assertFalse(wnSrc.contains("R.raw.noise_white") || wnSrc.contains("R.raw.noise_pink"))
    }

    @Test
    fun stationStopJiaoCupAndFarmPureRulesDeterministic() {
        val perfect = StationStopLogic.evaluateStop(0.62f, 0)
        assertEquals(3, perfect.stars)
        assertEquals(10, perfect.coinsGiven)
        val early = StationStopLogic.evaluateStop(0.20f, 0)
        assertEquals(0, early.stars)
        assertEquals(0, early.coinsGiven)
        assertEquals(1, StationStopLogic.evaluateStop(0.62f, 29).coinsGiven) // 每日 30 封顶

        val combos = listOf(
            listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.SHENG),
            listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.XIAO),
            listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.YIN),
            listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.XIAO),
            listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.YIN),
            listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.YIN, JiaoCupEngine.JiaoOutcome.YIN),
            listOf(JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.XIAO),
            listOf(JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.YIN),
            listOf(JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.JiaoOutcome.YIN, JiaoCupEngine.JiaoOutcome.YIN),
            listOf(JiaoCupEngine.JiaoOutcome.YIN, JiaoCupEngine.JiaoOutcome.YIN, JiaoCupEngine.JiaoOutcome.YIN)
        )
        val cards = combos.map { JiaoCupEngine.buildDivination(JiaoCupEngine.QuestionTopic.STUDY, "期末高数", it) }
        assertEquals(10, cards.map { it.lotNo }.toSet().size)
        assertEquals(1, cards.first().lotNo)
        assertTrue(cards.all { it.poem.isNotBlank() && it.grannyLine.isNotBlank() && it.actionTip.isNotBlank() })
        assertEquals(1, JiaoCupEngine.roundCoinReward(listOf(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.JiaoOutcome.XIAO), 8))

        assertEquals(TownFarmLogic.dailyOrders("2026-12-30"), TownFarmLogic.dailyOrders("2026-12-30"))
        assertEquals(3, TownFarmLogic.dailyOrders("2026-12-30").map { it.crop.itemId }.toSet().size)
        assertEquals(TownFarmLogic.yieldCount(2, "tomato", 1000L), TownFarmLogic.yieldCount(2, "tomato", 999_999_999L))
        assertEquals(1, TownFarmLogic.qualityStars(0))
        assertEquals(2, TownFarmLogic.qualityStars(4))
        assertEquals(3, TownFarmLogic.qualityStars(8))
    }

    @Test
    fun dayAmbiencePropsMatchItineraryAndSlotsAreWalkable() {
        val today = LocalDate.parse("2026-12-30")
        fun t(id: String, title: String, type: TaskType) = TaskItem(id = id, title = title, type = type, date = today.toString(), time = "18:00")
        val tasks = listOf(
            t("p", "部门派对聚餐", TaskType.MEAL),
            t("c", "去郊外露营", TaskType.TASK),
            t("tr", "乘 G123 高铁出差", TaskType.TRIP)
        )
        val props = TownDayAmbience.detectToday(tasks, today)
        assertEquals(3, props.size)
        assertEquals(setOf(com.zhaoxi.app.town.DayPropKind.PARTY_TABLE, com.zhaoxi.app.town.DayPropKind.CAMP_TENT, com.zhaoxi.app.town.DayPropKind.LUGGAGE_TRIP), props.map { it.kind }.toSet())
        for ((x, y) in TownDayAmbience.SLOTS) {
            assertTrue("氛围物件槽位 ($x,$y) 必须是玩家可行走位置", TownWorldGeometry.walkable(TownScene.TOWN, x, y))
            assertTrue("氛围物件槽位 ($x,$y) 不得在秘境门控区内", com.zhaoxi.app.town.TownRegions.canStand(x, y, 1))
            for (r in com.zhaoxi.app.town.TownRegions.ALL) {
                assertFalse("氛围物件槽位不得落在秘境矩形内", x >= r.x0 && x <= r.x1 && y >= r.y0 && y <= r.y1)
            }
            for (h in com.zhaoxi.app.ui.screens.TownMapSpec.hotspots) {
                val dist = kotlin.math.hypot((x - h.x).toDouble(), (y - h.y).toDouble())
                assertTrue("槽位 ($x,$y) 与热区 ${h.id} 距离太近: $dist", dist >= h.radius + 20)
            }
        }
    }

    @Test
    fun dayPhaseAndStaggeredNpcBedtimeMatchRealLife() {
        assertEquals(ImmersiveSceneSpec.SceneDayPhase.NIGHT, ImmersiveSceneSpec.dayPhaseOf(22 * 60))
        assertEquals(ImmersiveSceneSpec.SceneDayPhase.DAY, ImmersiveSceneSpec.dayPhaseOf(12 * 60))
        assertEquals(ImmersiveSceneSpec.SceneDayPhase.DUSK, ImmersiveSceneSpec.dayPhaseOf(18 * 60))
        assertEquals(ImmersiveSceneSpec.SceneDayPhase.DAWN, ImmersiveSceneSpec.dayPhaseOf(6 * 60))

        val eveningBedtimes = AGENT_DEFS.map { def ->
            val blk = def.blocks.firstOrNull { it.fromMin >= 20 * 60 && it.loc == "dorm" }
            assertNotNull("居民 ${def.id} 晚间应有回宿舍睡觉的班次", blk)
            blk!!.fromMin
        }
        assertTrue("23:00 后所有居民都应已回宿舍", eveningBedtimes.all { it < 23 * 60 })
        assertTrue("回寝时间应错峰陆续进行，而不是同一时刻集体消失", eveningBedtimes.toSet().size >= 6)
    }

    @Test
    fun workScheduleTemplatesCrossNightAndTextParsing() {
        val monday = LocalDate.of(2026, 12, 28) // 周一
        val std = WorkSchedule.expandTemplate("std_full", monday, 7)
        assertEquals(5, std.size)
        assertTrue(std.all { it.isProcessItem })
        assertEquals("18:00", std.first().endTime)

        val night = WorkSchedule.expandTemplate("night", monday, 1).first()
        assertEquals(LocalDateTime.of(2026, 12, 29, 4, 0), ProcessSchedule.endDateTime(night))

        val parsed = WorkSchedule.parseShiftText("12月31日 早班 08:00-16:00\n1月1日 夜班 20:00-次日04:00", LocalDate.of(2026, 12, 30))
        assertEquals(2, parsed.size)
        assertTrue(parsed.all { it.isProcessItem })
        assertEquals(LocalDateTime.of(2027, 1, 2, 4, 0), ProcessSchedule.endDateTime(parsed.last()))
    }

    @Test
    fun uiSourceGuardsForRemovedButtonsDialogsAndTheme() {
        val profile = readMain("ui/screens/ProfileScreen.kt")
        assertFalse(profile.contains("BatteryMeshDialog"))
        assertFalse(profile.contains("showBatteryMesh"))
        assertFalse(profile.contains("附近设备电量拓扑"))
        assertFalse(File("src/main/java/com/zhaoxi/app/ui/screens/BatteryMeshDialog.kt").exists())
        assertTrue(profile.contains("TaskCelebration.fire("))
        assertTrue(profile.contains("showDeviceLayout = true"))

        val rhythm = readMain("ui/screens/RhythmScreen.kt")
        assertFalse(rhythm.contains("todayJourneyChips"))
        assertFalse(rhythm.contains("杂念邮筒"))

        val tg = readMain("ui/screens/TownGame.kt")
        assertFalse(tg.contains("tag(\"东操场"))
        assertFalse(tg.contains("\"🎊 彩花球\""))
        assertFalse(tg.contains("T(\"杂念邮筒\""))
        assertTrue(tg.contains("tag(\"新闻栏\""))
        assertTrue(tg.contains("chibi(1196.5f")) // 圣杯旁的解签婆婆立绘
        assertTrue(tg.contains("fun doPartyCheer")) // 彩花球内容函数保留，仅按钮删掉
        assertTrue(tg.contains("小镇新闻"))

        val clue = readMain("ui/screens/ClueImportDialog.kt")
        assertFalse(clue.contains(".height(34.dp)"))
        assertFalse(clue.contains(".height(36.dp)"))

        val theme = readMain("ui/theme/Theme.kt")
        assertTrue(theme.contains("darkColorScheme("))
        assertTrue(theme.contains("surfaceContainerHigh"))

        // 自有 AI 优先路由四个入口都接上，且云端接口不被误改
        val aiQ = readMain("ai/AiQuotaClient.kt")
        assertTrue(aiQ.contains("fun hasOwnApi(ctx: Context)"))
        assertTrue(aiQ.split("val own = ownApiConfig(ctx)").size - 1 >= 4)
        assertTrue(readMain("ui/screens/CourseScreen.kt").contains("hasOwnApi(context)"))
        assertTrue(readMain("ui/screens/ClueConfirmDialog.kt").contains("AiQuotaClient.hasOwnApi(ctx)"))
        assertTrue(readMain("ui/screens/LifeAssistantScreens.kt").contains("hasOwnApi(ctx)"))
    }
}
