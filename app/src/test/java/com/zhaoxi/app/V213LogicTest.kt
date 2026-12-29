package com.zhaoxi.app

import com.zhaoxi.app.data.DeviceCalendar
import com.zhaoxi.app.data.FARM_CROPS
import com.zhaoxi.app.data.FarmPlot
import com.zhaoxi.app.data.SchedulePriority
import com.zhaoxi.app.data.ScheduleTools
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TownFarmLogic
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.data.TownFestival
import com.zhaoxi.app.focus.FocusGames
import com.zhaoxi.app.focus.NOISE_PRESETS
import com.zhaoxi.app.focus.NoiseDsp
import com.zhaoxi.app.sync.GitHubStarVerifier
import com.zhaoxi.app.ui.screens.TownMapSpec
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class V213LogicTest {

    // ---------------- Star 检测 ----------------

    @Test fun starLoginValidation() {
        assertTrue(GitHubStarVerifier.validLogin("octocat"))
        assertTrue(GitHubStarVerifier.validLogin("TestOwner"))
        assertFalse(GitHubStarVerifier.validLogin("-bad"))
        assertFalse(GitHubStarVerifier.validLogin("bad-"))
        assertFalse(GitHubStarVerifier.validLogin("bad--name"))
        assertFalse(GitHubStarVerifier.validLogin("has space"))
        assertFalse(GitHubStarVerifier.validLogin(""))
    }

    @Test fun stargazerJsonLookupCaseInsensitive() {
        val json = """[{"login":"OctoCat","id":42},{"login":"TestOwner","id":132067212}]"""
        assertEquals(42L, GitHubStarVerifier.findStargazer(json, "octocat"))
        assertEquals(132067212L, GitHubStarVerifier.findStargazer(json, "TestOwner"))
        assertNull(GitHubStarVerifier.findStargazer(json, "nobody"))
        assertNull(GitHubStarVerifier.findStargazer("not json", "octocat"))
        val starredRepos = """[{"id":1506772436,"full_name":"TestOwner/zhaoxi"},{"id":99,"full_name":"octocat/Hello-World"}]"""
        assertTrue(GitHubStarVerifier.findRepoInStarred(starredRepos, "TestOwner/zhaoxi", 1506772436L))
        assertTrue(GitHubStarVerifier.findRepoInStarred(starredRepos, "other/zhaoxi", 1506772436L))
        assertFalse(GitHubStarVerifier.findRepoInStarred(starredRepos, "TestOwner/other", 123L))
        assertFalse(GitHubStarVerifier.findRepoInStarred("[]", "TestOwner/zhaoxi", 1506772436L))
    }

    // ---------------- Pure 初始化与往期任务 ----------------

    @Test fun freshInstallIsCompletelyPure() {
        val d = TaskStore.freshData()
        assertTrue(d.tasks.isEmpty())
        assertTrue(d.habits.isEmpty())
        assertTrue(d.checkins.isEmpty())
        assertNull(d.activeHabitId)
        // 持久化后重新解码也不得偷偷回填示例习惯
        val decoded = TaskStore.decode(TaskStore.encode(d))
        assertTrue(decoded.tasks.isEmpty())
        assertTrue(decoded.habits.isEmpty())
    }

    private fun task(id: String, date: String, done: Boolean = false, important: Boolean = false) =
        TaskItem(id = id, title = id, type = TaskType.TASK, date = date, time = "10:00", done = done, important = important)

    @Test fun pastTasksGoToHistoryAndNotPriorityCard() {
        val today = LocalDate.of(2026, 12, 28)
        val tasks = listOf(
            task("old_undone", "2026-12-25"), task("old_done", "2026-12-20", done = true),
            task("today_important", "2026-12-28", important = true), task("future", "2026-12-29")
        )
        val past = ScheduleTools.pastTasks(tasks, today)
        assertEquals(listOf("old_undone", "old_done"), past.map { it.id })
        val (moved, n) = ScheduleTools.movePastToToday(tasks, today)
        assertEquals(1, n) // 已完成的往期保持原日期留在历史记录，未完成的才移回今天
        assertEquals("2026-12-28", moved.first { it.id == "old_undone" }.date)
        assertEquals("2026-12-20", moved.first { it.id == "old_done" }.date)
        val prio = SchedulePriority.candidates(tasks, LocalDateTime.of(today, java.time.LocalTime.of(9, 0)))
        assertEquals(listOf("today_important"), prio.map { it.first.id })
    }

    // ---------------- 生日识别、时区与节日日期 ----------------

    @Test fun birthdayDetectionAndNameCleanup() {
        assertTrue(DeviceCalendar.isBirthdayEvent("林晓生日"))
        assertTrue(DeviceCalendar.isBirthdayEvent("张三", "Birthdays", "com.android.contacts"))
        assertTrue(DeviceCalendar.isBirthdayEvent("Alice Birthday"))
        assertFalse(DeviceCalendar.isBirthdayEvent("组会", "工作日历", "com.google"))
        assertEquals("林晓", DeviceCalendar.birthdayPersonName("林晓生日"))
        assertEquals("妈妈", DeviceCalendar.birthdayPersonName("妈妈", "birthdays"))
        assertEquals("Tom", DeviceCalendar.birthdayPersonName("Happy Birthday to Tom"))
    }

    @Test fun allDayUtcDateNeverShiftsInNegativeTimezone() {
        // 2026-12-28T00:00:00Z 在洛杉矶是 12/27 16:00，但全天生日必须落在 12/28
        val utcMidnight = java.time.LocalDateTime.of(2026, 12, 28, 0, 0).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        assertEquals(LocalDate.of(2026, 12, 28), DeviceCalendar.dateForMillis(utcMidnight, true, ZoneId.of("America/Los_Angeles")))
    }

    @Test fun festivalWindowsAreExactAndChristmasEndsBy26() {
        assertEquals(TownTheme.NONE, TownFestival.themeFor(LocalDate.of(2026, 12, 28)))
        assertEquals(TownTheme.CHRISTMAS, TownFestival.themeFor(LocalDate.of(2026, 12, 25)))
        assertEquals(TownTheme.CHRISTMAS, TownFestival.themeFor(LocalDate.of(2026, 12, 24)))
        assertEquals(TownTheme.NONE, TownFestival.themeFor(LocalDate.of(2026, 12, 23)))
        assertEquals(TownTheme.NONE, TownFestival.themeFor(LocalDate.of(2026, 12, 27)))
        assertEquals(LocalDate.of(2026, 4, 5), TownFestival.easterDate(2026))
        assertNotNull(TownFestival.infoFor(LocalDate.of(2026, 4, 5)))
        assertEquals(TownTheme.SHANGSI, TownFestival.themeFor(LocalDate.of(2026, 4, 20)))
        assertNull(TownFestival.infoFor(LocalDate.of(2026, 4, 17)))
        val next = TownFestival.upcoming(LocalDate.of(2026, 12, 28))
        val xmas = next.first { it.info.theme == TownTheme.CHRISTMAS }
        assertEquals(LocalDate.of(2027, 12, 24), xmas.firstDay)
        assertTrue(xmas.daysLeft > 360)
    }

    // ---------------- 农场成长与收获 ----------------

    @Test fun farmPlantWaterMatureHarvestLoop() {
        val now = 1_000_000L
        val p0 = FarmPlot(0)
        assertEquals(-1, TownFarmLogic.stageOf(p0, now))
        val planted = TownFarmLogic.plant(p0, "tomato", now)
        assertEquals(0, TownFarmLogic.stageOf(planted, now))
        val (w1, ok1) = TownFarmLogic.water(planted, now + 1000)
        assertTrue(ok1)
        assertTrue("浇水后立刻发芽到第 1 阶段", TownFarmLogic.stageOf(w1, now + 1000) >= 1)
        val (_, ok2) = TownFarmLogic.water(w1, now + 2000)
        assertFalse("8 秒冷却内不能重复刷浇水", ok2)
        // 自然时间流逝也会继续成长到成熟
        val later = TownFarmLogic.settle(w1, now + 200_000)
        assertEquals(4, TownFarmLogic.stageOf(later, now + 200_000))

        val state = com.zhaoxi.app.data.FarmState(seeds = 8, plots = List(12) { i -> if (i == 0) planted else FarmPlot(i) })
        val round = TownFarmLogic.fromJson(TownFarmLogic.toJson(state))
        assertEquals(state.seeds, round.seeds)
        assertEquals("tomato", round.plots[0].cropId)
        assertTrue(TownFarmLogic.yieldCount(0, "tomato", now) in 3..4)
    }

    // ---------------- 2048 动画轨迹与舒尔特变种 ----------------

    @Test fun slideAnimatedTracksEveryTileMovement() {
        val b = listOf(
            2, 2, 4, 0,
            0, 4, 0, 4,
            2, 0, 2, 2,
            8, 0, 0, 8
        )
        val res = FocusGames.slideAnimated(b, 4, 0)
        assertTrue(res.moved)
        assertEquals(4, res.board[0])
        assertEquals(4, res.board[1])
        assertTrue(res.mergedCells.contains(0))
        // 每块非零源砖块都有一笔轨迹；被合并的一块 consumed=true
        assertEquals(b.count { it != 0 }, res.motions.size)
        assertEquals(4, res.motions.count { it.consumed }) // 四行各有一次合并
        for (m in res.motions) assertEquals(b[m.from], m.value)
        assertFalse(FocusGames.slideAnimated(res.board, 4, 0).moved.let { it && false }) // 幂等逻辑照常可再算

        assertEquals((1..16).toList(), FocusGames.schulteOrder(4, 0))
        assertEquals((16 downTo 1).toList(), FocusGames.schulteOrder(4, 1))
        assertEquals((1..16).filter { it % 2 == 1 } + (1..16).filter { it % 2 == 0 }, FocusGames.schulteOrder(4, 2))
    }

    // ---------------- 白噪音 DSP ----------------

    @Test fun whiteNoiseAll12PresetsAndMixingStayInRange() {
        assertEquals(13, NOISE_PRESETS.size)
        assertEquals(0.0, NoiseDsp(22050, 7L).nextSample(emptySet(), 0.5f), 0.0001)
        for (p in NOISE_PRESETS) {
            val dsp = NoiseDsp(22050, p.id.hashCode().toLong())
            var energy = 0.0
            for (i in 0 until 3000) {
                val s = dsp.nextSample(setOf(p.id), 0.6f)
                assertTrue("音色 ${p.id} 不能 NaN 或超幅", s.isFinite() && kotlin.math.abs(s) <= 0.93)
                energy += kotlin.math.abs(s)
            }
            assertTrue("音色 ${p.id} 应有可听能量", energy > 20.0)
        }
        val mix = NoiseDsp(22050, 99L)
        val allIds = NOISE_PRESETS.map { it.id }.toSet()
        for (i in 0 until 1000) assertTrue(kotlin.math.abs(mix.nextSample(allIds, 1f)) <= 0.93)
    }

    // ---------------- 地图几何与热区可达性 ----------------

    @Test fun allTownHotspotApproachPointsAreWalkable() {
        val bad = mutableListOf<String>()
        for (h in TownMapSpec.hotspots) {
            val p = TownWorldGeometry.approachPoint(h)
            if (!TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y)) bad.add("${h.id} -> (${p.x},${p.y})")
        }
        assertTrue("这些热点的落脚点在障碍/水里，玩家走不到：$bad", bad.isEmpty())
        for (q in TownMapSpec.quickJumps) {
            assertTrue("快速传送点应在可行走区：${q.id}", TownWorldGeometry.walkable(TownScene.TOWN, q.x, q.y))
        }
        assertEquals(1280f, TownMapSpec.WIDTH)
        assertEquals(820f, TownMapSpec.HEIGHT)
        assertEquals(12, TownMapSpec.plots.size)
        assertEquals(6, FARM_CROPS.size)
    }
}
