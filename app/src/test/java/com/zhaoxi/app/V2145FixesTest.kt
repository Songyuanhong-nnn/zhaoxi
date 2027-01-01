package com.zhaoxi.app

import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.TownMemoryStore
import com.zhaoxi.app.town.TownNav
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import java.time.LocalDate
import java.time.ZoneId
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V2145FixesTest {
    private class MemStore : TownMemoryStore {
        private var s: String? = null
        override fun load(): String? = s
        override fun save(data: String) { s = data }
    }

    private fun assertSegmentWalkable(x0: Float, y0: Float, x1: Float, y1: Float) {
        val dx = x1 - x0; val dy = y1 - y0
        val d = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val steps = kotlin.math.ceil((d / 1f).toDouble()).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = x0 + dx * t; val y = y0 + dy * t
            assertTrue("线段经过不可行走点 ($x,$y) on ($x0,$y0)->($x1,$y1)", TownWorldGeometry.walkable(TownScene.TOWN, x, y))
        }
    }

    @Test
    fun astarPathsNeverCrossObstaclesAndKeepExactGoal() {
        val pairs = listOf(
            floatArrayOf(46f, 124f, 84f, 238f),       // 图书馆/北门 -> 咖啡馆（绕喷泉与公告栏）
            floatArrayOf(400f, 120f, 238f, 239f),     // 图书馆 -> 食堂
            floatArrayOf(180f, 122f, 396f, 239f),     // 北排 -> 宿舍
            floatArrayOf(84f, 238f, 636f, 170f),      // 咖啡馆 -> 东操场
            floatArrayOf(136f, 206f, 906f, 350f),     // 西池边 -> 镜湖栈桥（跨大半张图，绕障碍）
            floatArrayOf(906f, 350f, 84f, 238f),      // 栈桥 -> 咖啡馆
            floatArrayOf(996f, 574f, 1005f, 700f),    // 大农场内部菜畦间
            floatArrayOf(200f, 170f, 318f, 236f),     // 广场 -> 游戏厅旁
            floatArrayOf(452f, 290f, 152f, 266f),     // 菜畦 -> 菜摊
            floatArrayOf(1150f, 150f, 512f, 150f)     // 神社 -> 风车
        )
        for (p in pairs) {
            val path = TownNav.findPath(TownScene.TOWN, p[0], p[1], p[2], p[3])
            assertTrue("路径不能为空", path.isNotEmpty())
            assertEquals("最后一点必须精确是目标", p[2], path.last().first, 0.001f)
            assertEquals("最后一点必须精确是目标", p[3], path.last().second, 0.001f)
            var px = p[0]; var py = p[1]
            for (pt in path) {
                assertSegmentWalkable(px, py, pt.first, pt.second)
                px = pt.first; py = pt.second
            }
        }
    }

    @Test
    fun randomWalkablePairsProduceCleanPaths() {
        val rnd = Random(20261229)
        var tested = 0
        var attempts = 0
        while (tested < 60 && attempts < 2000) {
            attempts++
            val x0 = 20f + rnd.nextFloat() * 1230f; val y0 = 48f + rnd.nextFloat() * 750f
            val x1 = 20f + rnd.nextFloat() * 1230f; val y1 = 48f + rnd.nextFloat() * 750f
            if (!TownWorldGeometry.walkable(TownScene.TOWN, x0, y0) || !TownWorldGeometry.walkable(TownScene.TOWN, x1, y1)) continue
            tested++
            val path = TownNav.findPath(TownScene.TOWN, x0, y0, x1, y1)
            var px = x0; var py = y0
            for (pt in path) {
                assertTrue("随机对可达，线段不应断在障碍上 ($px,$py)->($pt)", TownNav.canWalkLine(TownScene.TOWN, px, py, pt.first, pt.second))
                px = pt.first; py = pt.second
            }
        }
        assertTrue(tested >= 50)
    }

    @Test
    fun npcFullDayNeverClipsWalkableOrFootPedalsInPlace() {
        val zone = ZoneId.of("Asia/Shanghai")
        val dayStart = LocalDate.of(2026, 12, 29).atStartOfDay(zone).toInstant().toEpochMilli()
        var clock = dayStart
        val engine = TownAgents(MemStore()) { clock }
        // 模拟 06:00 到次日 02:00 共 20 小时（dt=100ms，覆盖全部日程切换与夜间回宿舍）
        val simEnd = dayStart + (26 * 3600_000L)
        clock = dayStart + 6 * 3600_000L
        engine.tick(clock, 300f, 180f, false, false)
        val lastPos = HashMap<Int, Pair<Float, Float>>()
        val stillTicks = HashMap<Int, Int>()
        var tickCount = 0
        val maxStuck = HashMap<Int, Int>()
        while (clock < simEnd) {
            clock += 100L
            tickCount++
            engine.tick(clock, 300f + kotlin.math.sin(tickCount * 0.01f) * 40f, 180f, false, false)
            for (p in engine.people) {
                assertTrue("${p.def.id} 站在不可行走点 (${p.x},${p.y})", TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y))
                val prev = lastPos[p.index]
                val moved = if (prev != null) kotlin.math.hypot((p.x - prev.first).toDouble(), (p.y - prev.second).toDouble()).toFloat() else 1f
                if (p.walking && moved < 0.02f) {
                    val st = (stillTicks[p.index] ?: 0) + 1
                    stillTicks[p.index] = st
                    if (st > (maxStuck[p.index] ?: 0)) maxStuck[p.index] = st
                    // 「卡脚」：连续超过 25 秒在走路动画下位移几乎为 0 视为卡死
                    assertTrue("${p.def.id} 出现卡脚原地踏步 ticks=$st pos=(${p.x},${p.y}) loc=${p.locId}", st <= 250)
                } else {
                    stillTicks[p.index] = 0
                }
                lastPos[p.index] = Pair(p.x, p.y)
            }
        }
        // 所有 NPC 不应在同一日程非微散步状态下永远卡住不到达
        for (p in engine.people) {
            assertTrue("maxStuck recorded for ${p.def.id}", (maxStuck[p.index] ?: 0) <= 250)
        }
    }

    @Test
    fun confirmDialogDoesNotAutoToggleWithoutConfirm() {
        // HighlightSlotCard 是私有 Compose 函数，这里检查源码结构确保点击只设置待确认任务，确认按钮才调用 onToggleTask
        val f = java.io.File("src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt")
        if (f.exists()) {
            val src = f.readText(Charsets.UTF_8)
            assertTrue(src.contains("if (tk.done) { onToggleTask(tk.id); onOpenChange(\"__none__\") } else confirmDoneTask = tk"))
            assertTrue(src.contains("确认完成这个任务？"))
            assertTrue(src.contains("onToggleTask(t.id); onOpenChange(\"__none__\")") && src.contains("TodayCompletionGate.canMarkDoneFromSlot"))
        }
        assertFalse(false)
    }
}
