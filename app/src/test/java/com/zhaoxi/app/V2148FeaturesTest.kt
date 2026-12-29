package com.zhaoxi.app

import com.zhaoxi.app.clue.ScheduleClue
import com.zhaoxi.app.data.HomeLayout
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.AdaptivePlanner
import com.zhaoxi.app.parser.TravelPrep
import com.zhaoxi.app.town.TownNav
import com.zhaoxi.app.town.TownRegions
import com.zhaoxi.app.ui.screens.TownExtraContent
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class V2148FeaturesTest {

    // ---------------- 1. 区域开发与境界解锁 ----------------

    @Test fun regionRealmAndStandRules() {
        assertEquals(4, TownRegions.ALL.size)
        assertEquals("一境·初啼", TownRegions.realmTitle(1))
        assertEquals("二境·匠心", TownRegions.realmTitle(2))
        assertEquals("三境·织云", TownRegions.realmTitle(3))
        assertEquals("四境·巧工", TownRegions.realmTitle(4))
        assertEquals("五境·星穹", TownRegions.realmTitle(5))

        for (r in TownRegions.ALL) {
            assertFalse("低境界不能解锁 ${r.id}", TownRegions.canEnter(r, r.minTier - 1))
            assertTrue(TownRegions.canEnter(r, r.minTier))
            assertFalse("未解锁时不能站在区域内部 ${r.id}", TownRegions.canStand(r.centerX, r.centerY, r.minTier - 1))
            assertTrue("解锁后可站在区域内部 ${r.id}", TownRegions.canStand(r.centerX, r.centerY, r.minTier))
            assertTrue("门外引导点静态可站立且不在锁内：${r.id}", TownWorldGeometry.walkable(TownScene.TOWN, r.outsideX, r.outsideY))
            assertTrue(TownRegions.canStand(r.outsideX, r.outsideY, r.minTier - 1))
        }
        // 原有城镇出生点与主街在 1 档也不受区域锁影响
        assertTrue(TownRegions.canStand(236f, 182f, 1))
        assertTrue(TownRegions.canStand(480f, 300f, 1))
    }

    @Test fun allNewHotspotApproachPointsStaticallyWalkable() {
        val bad = ArrayList<String>()
        for (h in TownExtraContent.hotspots) {
            val p = TownWorldGeometry.approachPoint(h)
            if (!TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y)) bad.add("${h.id}->(${(p.x).toInt()},${(p.y).toInt()})")
        }
        assertTrue("新热区落脚点不可走：$bad", bad.isEmpty())
        assertTrue(TownExtraContent.hotspots.size >= 25)
    }

    @Test fun lockedRegionsCannotBeEnteredByPathfindingAndUnlockedAllReachable() {
        try {
            // 低境界（tier 1）：设置动态结界锁，A* 路径全程绕开所有未解锁区域内部
            TownNav.extraBlocker = { x, y -> TownRegions.isBlockedByGate(x, y, 1) }
            TownNav.extraBlockerVersion++
            for (r in TownRegions.ALL) {
                val out = TownNav.findPath(TownScene.TOWN, 236f, 182f, r.outsideX, r.outsideY)
                assertTrue("去门外路径不为空 ${r.id}", out.isNotEmpty())
                var px = 236f; var py = 182f
                for (wp in out) {
                    assertTrue("寻路不能穿过锁定结界 ${r.id} 段($px,$py)->(${wp.first},${wp.second})", TownNav.canWalkLine(TownScene.TOWN, px, py, wp.first, wp.second))
                    // 逐段采样不能进入区域内部
                    val steps = 24
                    for (i in 1..steps) {
                        val u = i / steps.toFloat()
                        val sx = px + (wp.first - px) * u; val sy = py + (wp.second - py) * u
                        assertFalse("路径误入锁定区 ${r.id} 内 ($sx,$sy)", sx >= r.x0 && sx <= r.x1 && sy >= r.y0 && sy <= r.y1)
                    }
                    px = wp.first; py = wp.second
                }
            }
            // 直接对区域中心发目标时也不会把终点放在锁定区内部
            for (r in TownRegions.ALL) {
                val path = TownNav.findPath(TownScene.TOWN, 236f, 182f, r.centerX, r.centerY)
                val last = path.lastOrNull()
                assertTrue(last != null && !(last.first >= r.x0 && last.first <= r.x1 && last.second >= r.y0 && last.second <= r.y1))
            }

            // 全解锁（tier 5）：清除动态锁，所有新热区落脚点从城镇出生点 A* 全部可达
            TownNav.extraBlocker = null
            TownNav.extraBlockerVersion++
            val unreachable = ArrayList<String>()
            for (h in TownExtraContent.hotspots) {
                val p = TownWorldGeometry.approachPoint(h)
                val path = TownNav.findPath(TownScene.TOWN, 236f, 182f, p.x, p.y)
                val last = path.lastOrNull()
                if (last == null || Math.hypot((last.first - p.x).toDouble(), (last.second - p.y).toDouble()) > 3.5) unreachable.add(h.id)
            }
            assertTrue("全解锁后仍无法到达的新热区：$unreachable", unreachable.isEmpty())
        } finally {
            TownNav.extraBlocker = null
            TownNav.extraBlockerVersion++
        }
    }

    // ---------------- 2. 旅行智能排期：不排旅行本体，只生成行前准备 ----------------

    private fun mkTask(id: String, title: String, date: String, time: String? = null, type: TaskType = TaskType.TASK) =
        TaskItem(id = id, title = title, date = date, time = time, type = type)

    @Test fun travelExcludedFromSlotsAndGeneratesIdempotentPrep() {
        val today = LocalDate.of(2026, 12, 22)
        val now = LocalTime.of(9, 0)
        val trip = mkTask("t1", "元旦去杭州旅行", "2027-01-06", null, TaskType.TRIP)
        val busy = mkTask("b1", "例行会议", "2027-01-03", "10:30")
        val tasks = listOf(trip, busy)

        val prep = TravelPrep.plan(tasks, today, now)
        assertTrue("旅行应生成行前准备", prep.isNotEmpty())
        assertTrue(prep.all { it.type != TaskType.TRIP })
        assertTrue("所有行前准备必须早于出发日", prep.all { LocalDate.parse(it.date).isBefore(trip.localDate()) })
        assertFalse("订票/住宿/行李标记来自旅行准备源", prep.any { !it.source.startsWith("travel_prep:") })

        // 避开同日已有 10:30 会议前后 45 分钟
        prep.filter { it.date == busy.date && it.time != null }.forEach { p ->
            val pMin = p.time!!.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
            assertTrue(kotlin.math.abs(pMin - (10 * 60 + 30)) >= 45)
        }

        // 幂等：已有行前准备后再次运行不再重复
        val second = TravelPrep.plan(tasks + prep, today, now)
        assertTrue("重复运行不应重复生成行前准备，实际 ${second.size} 条", second.isEmpty())

        // 旅行本体保留在原日期且不被排进作业时段
        val planRes = AdaptivePlanner.plan(tasks, today, now)
        val tripAfter = planRes.tasks.first { it.id == "t1" }
        assertEquals("2027-01-06", tripAfter.date)
    }

    // ---------------- 3. 主页架构自定义纯逻辑 ----------------

    @Test fun homeLayoutToggleReorderAndPersistenceCodec() {
        val def = HomeLayout.defaultOrder()
        assertTrue(HomeLayout.parseOrder(null) == def)
        assertEquals(emptyList<String>(), HomeLayout.parseOrder(""))

        // 移除后追加到指定位置，编码/解码可逆
        val noAgenda = HomeLayout.setEnabled(def, HomeLayout.AGENDA, false)
        assertFalse(noAgenda.contains(HomeLayout.AGENDA))
        val withAgenda = HomeLayout.setEnabled(noAgenda, HomeLayout.AGENDA, true)
        assertTrue(withAgenda.contains(HomeLayout.AGENDA))
        assertEquals(withAgenda, HomeLayout.parseOrder(HomeLayout.encode(withAgenda)))

        // 开启签到自动落在周历下方；开关小工具
        val base = listOf(HomeLayout.WEATHER, HomeLayout.WEEK, HomeLayout.AGENDA)
        val withCheck = HomeLayout.setEnabled(base, HomeLayout.CHECKIN, true)
        assertEquals(HomeLayout.CHECKIN, withCheck[withCheck.indexOf(HomeLayout.WEEK) + 1])
        val movedUp = HomeLayout.move(def, HomeLayout.AGENDA, -1)
        assertEquals(def.indexOf(HomeLayout.AGENDA) - 1, movedUp.indexOf(HomeLayout.AGENDA))
        // 越界移动安全
        assertEquals(def, HomeLayout.move(def, def.first(), -1))
    }

    // ---------------- 4. 邮件/通知行程线索识别 ----------------

    @Test fun clueParserHandlesEnglishChineseAndIsoFormats() {
        val today = LocalDate.of(2026, 12, 22)

        val cnTicket = "【12306】您购买的12月30日G123次列车已出票成功，08:15开，上海虹桥站发车。"
        assertTrue(ScheduleClue.looksLikeScheduleClue("com.android.mms", cnTicket))
        val t1 = ScheduleClue.parseBest(cnTicket, today)
        assertNotNull(t1)
        assertEquals(LocalDate.of(2026, 12, 30), t1!!.localDate())
        assertEquals("08:15", t1.time)

        val enBooking = "Flight Booking confirmation: CA1831 on Dec 30 at 14:30 pm, Shanghai to Beijing."
        assertTrue(ScheduleClue.looksLikeScheduleClue("com.google.android.gm", enBooking))
        val t2 = ScheduleClue.parseBest(enBooking, today)
        assertNotNull(t2)
        assertEquals(LocalDate.of(2026, 12, 30), t2!!.localDate())
        assertEquals("14:30", t2.time)

        val isoMeet = "Meeting invitation: 2026-12-31 19:00 年度总结会，会议室 A 座 3 楼"
        assertTrue(ScheduleClue.looksLikeScheduleClue("com.tencent.qqmail", isoMeet))
        val t3 = ScheduleClue.parseBest(isoMeet, today)
        assertNotNull(t3)
        assertEquals(LocalDate.of(2026, 12, 31), t3!!.localDate())
        assertEquals("19:00", t3.time)

        // 验证码与纯营销绝不识别为行程
        assertFalse(ScheduleClue.looksLikeScheduleClue("mms", "【快递】您的验证码是 482910，5分钟内有效，请勿泄露。"))
        assertFalse(ScheduleClue.looksLikeScheduleClue("bank", "您尾号1234卡12月22日消费人民币299.00元，积分翻倍免费领取点击领取。"))
    }
}
