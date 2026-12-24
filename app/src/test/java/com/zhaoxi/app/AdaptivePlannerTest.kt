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
    }

    @Test fun doneTasksNeverMove() {
        val tasks = listOf(task("done", "2026-12-19", null, done = true))
        assertEquals(0, AdaptivePlanner.plan(tasks, today, LocalTime.of(8, 0)).movedCount)
    }
}
