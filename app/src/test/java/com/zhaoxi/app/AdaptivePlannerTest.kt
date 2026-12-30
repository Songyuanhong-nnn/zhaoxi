package com.zhaoxi.app

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.AdaptivePlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AdaptivePlannerTest {
    private val today = LocalDate.of(2026, 12, 22) // Tuesday

    private fun task(
        id: String, date: String, time: String?, type: TaskType = TaskType.TASK, done: Boolean = false
    ) = TaskItem(id = id, title = id, type = type, date = date, time = time, done = done)

    @Test fun movesOverdueTaskIntoFreeSlot() {
        val tasks = listOf(
            task("overdue", "2026-12-20", null),
            task("busy1", "2026-12-22", "09:00"),
            task("busy2", "2026-12-22", "10:30"),
            task("busy3", "2026-12-22", "14:00")
        )
        val result = AdaptivePlanner.plan(tasks, today, LocalTime.of(8, 0))
        assertEquals(1, result.movedCount)
        val moved = result.tasks.first { it.id == "overdue" }
        assertEquals("2026-12-22", moved.date)
        assertEquals("15:30", moved.time)
    }

    @Test fun avoidsConflictsWithExistingMeetings() {
        val tasks = listOf(
            task("overdue", "2026-12-21", null, TaskType.MEETING),
            task("meeting", "2026-12-22", "09:30")
        )
        val result = AdaptivePlanner.plan(tasks, today, LocalTime.of(8, 0))
        val moved = result.tasks.first { it.id == "overdue" }
        assertEquals("2026-12-22", moved.date)
        assertEquals("10:30", moved.time)
    }

    @Test fun homeworkPrefersEvening() {
        val tasks = listOf(task("hw", "2026-12-20", "23:59", TaskType.HOMEWORK))
        val result = AdaptivePlanner.plan(tasks, today, LocalTime.of(8, 0))
        val moved = result.tasks.first { it.id == "hw" }
        assertEquals("2026-12-22", moved.date)
        assertEquals("19:00", moved.time)
        assertFalse(moved.isDeadline)
    }

    @Test fun healthyScheduleUntouched() {
        val tasks = listOf(task("today", "2026-12-22", "15:00"))
        val result = AdaptivePlanner.plan(tasks, today, LocalTime.of(8, 0))
        assertEquals(0, result.movedCount)
        assertTrue(result.message.contains("没有"))
        // v2.18.0 新排期规则边界：考试不改期、已定时未逾期任务不提前布置、避开课程表与午休、今天不排进过去时间
        val examOld = task("examOld", "2026-12-21", "09:00", TaskType.EXAM)
        val futureTimed = task("futureTimed", "2026-12-23", "15:00")
        val withGuard = AdaptivePlanner.plan(listOf(examOld, futureTimed), today, LocalTime.of(8, 0))
        assertEquals("2026-12-21", withGuard.tasks.first { it.id == "examOld" }.date)
        assertEquals("2026-12-23", withGuard.tasks.first { it.id == "futureTimed" }.date)
        assertEquals("15:00", withGuard.tasks.first { it.id == "futureTimed" }.time)
        // 今天 16:10 才运行排期，今天的逾期任务不能排到早上 09:00 这种过去时间
        val lateRun = AdaptivePlanner.plan(listOf(task("lateOverdue", "2026-12-21", null)), today, LocalTime.of(16, 10)).tasks.first { it.id == "lateOverdue" }
        val lateMin = lateRun.time!!.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
        assertTrue(lateRun.date > today.toString() || lateMin >= 16 * 60 + 30)
        // 课程避让：周二第 1-2 节（默认作息 08:30 起）不落在课程区间内
        val courseTask = com.zhaoxi.app.data.Course(id = "c1", name = "高数", weekday = 2, startPeriod = 1, endPeriod = 2)
        val avoidCourse = AdaptivePlanner.plan(listOf(task("hwC", "2026-12-20", null, TaskType.TASK)), today, LocalTime.of(7, 0), listOf(courseTask)).tasks.first { it.id == "hwC" }
        val cm = avoidCourse.time!!.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
        assertTrue("不应排在第一节课程冲突区，实际 ${avoidCourse.time}", cm + 45 <= 8 * 60 + 20 || cm >= 10 * 60 + 15)
        // 分类计数明确区分「逾期顺延」与「未定时补排」（超过今天+3 天的未定时任务不擅自提前）
        val both = AdaptivePlanner.plan(listOf(task("od1", "2026-12-21", null), task("unt1", "2026-12-22", null), task("unt2", "2026-12-27", null)), today, LocalTime.of(8, 0))
        assertEquals(1, both.overdueMoved)
        assertEquals(1, both.untimedMoved)
        assertEquals("2026-12-27", both.tasks.first { it.id == "unt2" }.date)
        assertEquals("全天", both.tasks.first { it.id == "unt2" }.timeLabel())
    }

    @Test fun doneTasksNeverMove() {
        val tasks = listOf(task("done", "2026-12-19", null, done = true))
        assertEquals(0, AdaptivePlanner.plan(tasks, today, LocalTime.of(8, 0)).movedCount)
    }
}
