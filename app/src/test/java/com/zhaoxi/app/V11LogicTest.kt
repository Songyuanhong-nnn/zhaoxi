package com.zhaoxi.app

import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.FocusProgress
import com.zhaoxi.app.data.ProjectCatalog
import com.zhaoxi.app.data.Profile
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.ui.screens.currentWeek
import com.zhaoxi.app.ui.screens.inWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v1.1 新增数据与推荐逻辑。 */
class V11LogicTest {

    // ---------------------------------------------------------- 教学周

    @Test fun weekNumberFromTermStart() {
        // 2026-08-31 是周一，作为第 1 周开始
        val start = "2026-08-31"
        assertEquals(1, currentWeek(start, LocalDate.of(2026, 8, 31)))
        assertEquals(1, currentWeek(start, LocalDate.of(2026, 9, 6)))
        assertEquals(2, currentWeek(start, LocalDate.of(2026, 9, 7)))
        assertEquals(17, currentWeek(start, LocalDate.of(2026, 12, 22)))
    }

    @Test fun weekNumberWithoutTermStart() {
        assertEquals(1, currentWeek("", LocalDate.now()))
    }

    @Test fun courseWeekSpecMatching() {
        assertTrue(inWeek("", 5))              // 空 = 每周
        assertTrue(inWeek("1-16", 8))
        assertFalse(inWeek("1-16", 17))
        assertTrue(inWeek("1,3,5", 3))
        assertFalse(inWeek("1,3,5", 4))
        assertTrue(inWeek("1-8,10-16", 12))
        assertFalse(inWeek("1-8,10-16", 9))
        assertTrue(inWeek("6", 6))
    }

    // ---------------------------------------------------------- 专注成长

    @Test fun focusLevelProgression() {
        assertEquals(1, FocusProgress(exp = 0).level)
        assertEquals(1, FocusProgress(exp = 99).level)
        assertEquals(2, FocusProgress(exp = 100).level)
        assertEquals(3, FocusProgress(exp = 200).level)
        assertEquals(0, FocusProgress(exp = 200).expInLevel)
    }

    @Test fun focusLevelTitles() {
        assertEquals("初学者", FocusProgress(exp = 0).levelTitle)
        assertEquals("上路的人", FocusProgress(exp = 500).levelTitle)   // Lv.6
        assertEquals("长跑者", FocusProgress(exp = 1100).levelTitle)    // Lv.12
    }

    // ---------------------------------------------------------- 推荐

    @Test fun recommendForFreshmanPutsMatrixFirst() {
        val recs = ProjectCatalog.recommend(Profile(stage = "大一", major = "软件工程"))
        assertEquals("matrix", recs.first().id)
    }

    @Test fun recommendForSeniorPutsNewsAndFloatBeforeMatrix() {
        val recs = ProjectCatalog.recommend(Profile(stage = "研究生", major = "生物信息"))
        val ids = recs.map { it.id }
        assertTrue("研究生应优先英语类工具，实际 $ids", ids.first() in listOf("news", "float", "word"))
        assertFalse("矩阵化简器不该排在研究生首位", ids.first() == "matrix")
    }

    @Test fun catalogOnlyContainsPhoneApps() {
        // 只保留手机端三件套：不再出现 MCP / 脚本等非手机项目
        assertEquals(setOf("news", "matrix", "float", "word"), ProjectCatalog.all.map { it.id }.toSet())
        assertTrue(ProjectCatalog.all.none { it.embed == com.zhaoxi.app.data.ProjectEmbed.EXTERNAL })
        assertTrue("英语背诵应为原生内置", ProjectCatalog.byId("word")?.embed == com.zhaoxi.app.data.ProjectEmbed.NATIVE)
    }

    @Test fun recommendWithoutProfileFallsBackToWeight() {
        val recs = ProjectCatalog.recommend(Profile())
        assertTrue(recs.isNotEmpty())
        // 未填画像时按权重降序：英语新闻 90 或矩阵 95
        assertTrue(recs.first().id in listOf("matrix", "news"))
    }

    @Test fun featuredContainsFourApps() {
        assertEquals(4, ProjectCatalog.featured.size)
        val ids = ProjectCatalog.featured.map { it.id }.toSet()
        assertEquals(setOf("news", "matrix", "float", "word"), ids)
    }

    // ---------------------------------------------------------- 存储兼容

    @Test fun encodeDecodeKeepsNewFields() {
        val data = TaskStore.freshData().copy(
            courses = listOf(Course(id = "c1", name = "高等数学", weekday = 2, startPeriod = 1, endPeriod = 2, place = "崇文3-202")),
            termStart = "2026-08-31",
            profile = Profile(stage = "大二", age = 20, gender = "男", major = "生物化学"),
            focus = FocusProgress(exp = 150, minutes = 75, sessions = 3)
        )
        val round = TaskStore.decode(TaskStore.encode(data))
        assertEquals(1, round.courses.size)
        assertEquals("高等数学", round.courses[0].name)
        assertEquals("2026-08-31", round.termStart)
        assertEquals("大二", round.profile.stage)
        assertEquals(150, round.focus.exp)
        assertEquals(2, round.focus.level)
    }

    @Test fun decodeOldDataWithoutNewFields() {
        // 模拟 v1.0.1 的旧 JSON：没有 courses / profile / focus
        val old = """{"tasks":[],"checkins":[],"name":"OldUser","dailyReminderEnabled":true,"dailyReminderTime":"21:00"}"""
        val data = TaskStore.decode(old)
        assertEquals("OldUser", data.name)
        assertTrue(data.courses.isEmpty())
        assertEquals("", data.profile.stage)
        assertEquals(1, data.focus.level)
        assertEquals(11, data.periodTimes.size)
    }

    @Test fun periodTimeConversion() {
        val data = TaskStore.freshData()
        assertEquals("08:30", data.periodStart(1))
        assertEquals("09:15", data.periodEnd(1))   // 45 分钟
        assertEquals("19:00", data.periodStart(9))
        assertEquals("19:45", data.periodEnd(9))
    }
}
