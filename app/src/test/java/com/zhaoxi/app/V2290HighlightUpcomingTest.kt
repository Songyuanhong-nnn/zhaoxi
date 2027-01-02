package com.zhaoxi.app

import com.zhaoxi.app.data.HighlightItem
import com.zhaoxi.app.data.TodayHighlightPicker
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

class V2290HighlightUpcomingTest {
    private val zone = java.time.ZoneId.systemDefault()
    private fun ms(dt: LocalDateTime) = dt.atZone(zone).toInstant().toEpochMilli()
    private val now = LocalDateTime.of(2027, 1, 2, 16, 0)

    @Test
    fun nextUpcomingTaskDaysLaterAlwaysShownNotPastOverdue() {
        val overdue = HighlightItem("pastTask", "三小时前的旧任务", "", "任务", ms(now.minusHours(3)), ms(now.minusHours(2)), isProcess = false)
        val farFuture = HighlightItem("in5d", "五天后交项目书", "", "任务", ms(now.plusDays(5)), ms(now.plusDays(5).plusMinutes(30)), isProcess = false)
        val (p, t) = TodayHighlightPicker.pick(listOf(overdue, farFuture), now)
        assertEquals("五天后交项目书", t?.title)
        assertNull("已结束的过去任务不应出现在进程槽", p)

        // Only overdue past remains -> truly nothing upcoming -> null to null (显示暂无合理)
        val (p2, t2) = TodayHighlightPicker.pick(listOf(overdue), now)
        assertNull(p2)
        assertNull(t2)
    }

    @Test
    fun futureProcessPreferredOverPastFinishedProcess() {
        val endedMeeting = HighlightItem("mYesterday", "昨天开的会", "", "会议", ms(now.minusDays(1)), ms(now.minusDays(1).plusHours(1)), isProcess = true)
        val nextWeekClass = HighlightItem("cNext", "下周二专业课", "", "课程", ms(now.plusDays(7)), ms(now.plusDays(7).plusHours(2)), isProcess = true)
        val (p, _) = TodayHighlightPicker.pick(listOf(endedMeeting, nextWeekClass), now)
        assertEquals("下周二专业课", p?.title)
    }

    @Test
    fun ongoingBeatsFutureAndAllDayTodayDoesNotExpireAtNoon() {
        val ongoingProc = HighlightItem("mNow", "正在进行的组会", "", "会议", ms(now.minusMinutes(20)), ms(now.plusMinutes(40)), isProcess = true)
        val futureTask = HighlightItem("tTomorrow", "明天上午答辩", "", "答辩", ms(now.plusDays(1)), ms(now.plusDays(1).plusHours(1)), isProcess = false)
        val (p, t) = TodayHighlightPicker.pick(listOf(ongoingProc, futureTask), now)
        assertEquals("正在进行的组会", p?.title)
        assertEquals("明天上午答辩", t?.title)

        // Untimed today task at 16:00 should still show as upcoming/today all-day (endMs = 12:30 < now must not exclude it)
        val allDayToday = HighlightItem("allDay", "今天抽时间还书", "", "任务", ms(now.toLocalDate().atTime(12, 0)), ms(now.toLocalDate().atTime(12, 30)), isProcess = false, isAllDay = true)
        assertEquals("今天抽时间还书", TodayHighlightPicker.pick(listOf(allDayToday), now).second?.title)
    }

    @Test
    fun todayScreenCandidatePoolNeverFiltersBySelectedDate() {
        val src = File("src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt").readText(Charsets.UTF_8)
        val s = src.indexOf("val candidates = remember(")
        val e = src.indexOf("val pair = remember(", s)
        assertTrue(s > 0 && e > s)
        val block = src.substring(s, e)
        assertFalse("最近进程/最近安排候选池不得按 selectedIso 过滤", block.contains("selectedIso"))
        assertTrue(block.contains("0..90"))
    }
}
