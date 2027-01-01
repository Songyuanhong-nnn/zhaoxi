package com.zhaoxi.app

import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.5.2：按「时间节点 + 事件」重构后的回归用例。
 *
 * 核心规则：
 *  - 一个时间节点可以挂多个任务（后天 8–11 点：英语考试 + 记得带耳机）；
 *  - 「明天休息」这类状态句直接丢弃，不生成任务、不污染标题；
 *  - 口水词 / 量词 / 动词外壳进词库清洗（要开实验室组会 → 实验室组会，带一下耳机 → 带耳机）。
 */
class V252Test {
    private val day = LocalDate.of(2026, 12, 24)

    @Test fun userSentenceSplitsIntoThreeWithSharedNode() {
        val tasks = SmartParser.parse(
            "今天晚上7点~9点有一场物理考试，然后明天休息，后天的话，早上8点~11点有一场英语考试，记得提醒我带一下耳机。",
            day, 14
        )
        assertEquals(3, tasks.size)

        assertEquals(TaskType.EXAM, tasks[0].type)
        assertEquals("物理考试", tasks[0].title)
        assertEquals("2026-12-24", tasks[0].date)
        assertEquals("19:00", tasks[0].time)

        assertEquals(TaskType.EXAM, tasks[1].type)
        assertEquals("英语考试", tasks[1].title)
        assertEquals("2026-12-26", tasks[1].date)
        assertEquals("08:00", tasks[1].time)

        assertEquals("携带提醒按 v2.25.0 需求独立为提醒类型而非普通任务", TaskType.REMIND, tasks[2].type)
        assertFalse(tasks[2].isDeadline)
        assertEquals("带耳机", tasks[2].title)
        assertEquals("2026-12-26", tasks[2].date)
        assertEquals("08:00", tasks[2].time)

        tasks.forEach {
            assertFalse("标题不该含「的话」：${it.title}", it.title.contains("的话"))
            assertFalse("标题不该含量词：${it.title}", it.title.contains("一场"))
            assertFalse("「明天休息」不该变成任务：${it.title}", it.title.contains("休息"))
        }
    }

    @Test fun openPrefixIsStripped() {
        val tasks = SmartParser.parse("明天要开实验室组会", day, 14)
        assertEquals(1, tasks.size)
        assertEquals(TaskType.MEETING, tasks[0].type)
        assertEquals("实验室组会", tasks[0].title)
    }

    @Test fun remindSentenceInheritsSameClock() {
        val tasks = SmartParser.parse("明天上午10点开会，记得带一下材料。", day, 14)
        assertEquals(2, tasks.size)
        assertEquals("带材料", tasks[1].title)
        assertEquals("10:00", tasks[1].time)
        assertTrue(tasks[1].date == tasks[0].date)
    }
}
