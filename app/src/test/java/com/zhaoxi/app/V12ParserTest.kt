package com.zhaoxi.app

import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v1.2 智能拆解验收：标题清洗、沉默日期跳过、会议/考试分区、不臆造时间。 */
class V12ParserTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 23) // 周三

    @Test fun userExample_splitsIntoThreeCleanTasks() {
        val input = "今天晚上我需要在12点之前把物理作业完成，然后明天，后天没什么事，然后大后天的话需要开一个物理组会，然后这周天的下午7点~9点有一场考试"
        val tasks = SmartParser.parse(input, today)
        assertEquals(3, tasks.size)
        tasks.forEach { println("TASK => ${it.type} | ${it.date} | ${it.time} | deadline=${it.isDeadline} | title=${it.title} | note=${it.note} | raw=${it.rawSegment}") }

        val hw = tasks[0]
        assertEquals("物理作业", hw.title)
        assertEquals(TaskType.HOMEWORK, hw.type)
        assertEquals("2026-12-23", hw.date)
        assertTrue(hw.isDeadline)
        assertEquals("23:59", hw.time)

        val meeting = tasks[1]
        assertEquals("物理组会", meeting.title)
        assertEquals(TaskType.MEETING, meeting.type)
        assertEquals("2026-12-26", meeting.date)
        assertNull(meeting.time)
        assertTrue(meeting.needsTime)
        assertFalse(meeting.note.contains("未说明")) // 不展示过程话术

        val exam = tasks[2]
        assertEquals("考试", exam.title)
        assertEquals(TaskType.EXAM, exam.type)
        assertEquals("2026-12-27", exam.date)
        assertEquals("19:00", exam.time)
        assertFalse(exam.isDeadline)
        assertTrue(exam.note.contains("19:00–21:00"))
    }

    @Test fun idleDaysAreDropped() {
        val tasks = SmartParser.parse("明天放假，后天没什么事，大后天把英语作业写完", today)
        assertEquals(1, tasks.size)
        assertEquals("英语作业", tasks[0].title)
        assertEquals("2026-12-26", tasks[0].date)
    }
}
