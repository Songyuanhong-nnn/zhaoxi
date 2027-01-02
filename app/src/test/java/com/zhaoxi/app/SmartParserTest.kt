package com.zhaoxi.app

import com.zhaoxi.app.parser.SmartParser
import com.zhaoxi.app.data.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SmartParserTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 22) // 周二

    @Test fun numberNormalization() {
        assertEquals("12月25日 下午3点半", SmartParser.normalizeNumbers("十二月二十五日 下午三点半"))
        assertEquals("下下周三 10点15分", SmartParser.normalizeNumbers("下下周三 十点十五分"))
        assertEquals("2周后 3天内", SmartParser.normalizeNumbers("两周后 三天内"))
    }

    @Test fun sampleOne_homeworkDeadline() {
        val tasks = SmartParser.parse("我需要在明天之前完成某某作业", today)
        assertEquals(1, tasks.size)
        val t = tasks[0]
        assertEquals("某某作业", t.title)
        assertEquals(TaskType.HOMEWORK, t.type)
        assertEquals("2026-12-23", t.date)
        assertEquals("23:59", t.time)
        assertTrue(t.isDeadline)
        assertEquals("某某作业", t.objectName)
        assertTrue(t.done.not())
    }

    @Test fun sampleTwo_saturdayMeeting() {
        val tasks = SmartParser.parse("这周六要开一个会议", today)
        assertEquals(1, tasks.size)
        val t = tasks[0]
        assertEquals("会议", t.title)
        assertEquals(TaskType.MEETING, t.type)
        assertEquals("2026-12-26", t.date)
        assertNull(t.time)
        assertFalse(t.isDeadline)
        assertTrue(t.needsTime)
    }

    @Test fun sampleThree_sundayTellPerson() {
        val tasks = SmartParser.parse("周天要把任务告知某某人", today)
        assertEquals(1, tasks.size)
        val t = tasks[0]
        assertEquals("任务告知某某人", t.title) // v2.14 去「把」壳
        assertEquals(TaskType.TASK, t.type)
        assertEquals("2026-12-27", t.date)
        assertEquals("某某人", t.objectName)
        assertNull(t.time)
    }

    @Test fun longParagraphSplitAndInherit() {
        val tasks = SmartParser.parse(
            "明天上午十点开组会，下午三点前把实验报告交给学委，晚上提醒我给妈妈打电话",
            today
        )
        assertEquals(3, tasks.size)
        // v2.5.2：按新规则「要开实验室组会 → 实验室组会」去掉动词外壳，故此处为「组会」
        assertEquals("组会", tasks[0].title)
        assertEquals("2026-12-23", tasks[0].date)
        assertEquals("10:00", tasks[0].time)
        assertEquals(TaskType.MEETING, tasks[0].type)

        assertEquals("实验报告交给学委", tasks[1].title)
        assertEquals("2026-12-23", tasks[1].date)
        assertEquals("15:00", tasks[1].time)
        assertTrue(tasks[1].isDeadline)
        assertEquals("实验报告", tasks[1].objectName)
        assertEquals(TaskType.HOMEWORK, tasks[1].type)

        assertEquals("给妈妈打电话", tasks[2].title)
        assertEquals("2026-12-23", tasks[2].date)
        assertEquals("20:00", tasks[2].time)
        assertEquals("妈妈", tasks[2].objectName)
        assertEquals(TaskType.TASK, tasks[2].type)
    }

    @Test fun chineseWeekAndClock() {
        val tasks = SmartParser.parse("下下周三下午三点半和导师开会", today)
        assertEquals(1, tasks.size)
        assertEquals("2027-01-06", tasks[0].date)
        assertEquals("15:30", tasks[0].time)
        assertEquals("导师", tasks[0].objectName)
        assertEquals(TaskType.MEETING, tasks[0].type)
        assertEquals("和导师开会", tasks[0].title)
    }

    @Test fun monthEndDeadline() {
        val tasks = SmartParser.parse("这个月底前提交课程论文", today)
        assertEquals(1, tasks.size)
        assertEquals("2026-12-31", tasks[0].date)
        assertEquals("23:59", tasks[0].time)
        assertTrue(tasks[0].isDeadline)
        assertEquals(TaskType.HOMEWORK, tasks[0].type)
        assertEquals("课程论文", tasks[0].objectName)
    }

    @Test fun relativeDaysAndDates() {
        val threeDays = SmartParser.parse("三天后给妈妈打电话", today)
        assertEquals("2026-12-25", threeDays[0].date)
        assertEquals("妈妈", threeDays[0].objectName)

        val date = SmartParser.parse("12月25号上午十点答辩", today)
        assertEquals("2026-12-25", date[0].date)
        assertEquals("10:00", date[0].time)
        assertEquals(TaskType.MEETING, date[0].type)

        val twoWeeks = SmartParser.parse("两周内完成文献综述", today)
        assertEquals("2027-01-05", twoWeeks[0].date)
        assertTrue(twoWeeks[0].isDeadline)
        assertTrue(twoWeeks[0].time == "23:59")
    }

    @Test fun thisWeekAndWeekend() {
        val weekend = SmartParser.parse("周末去超市采购", today)
        // v2.9.1：周末 = 周日（原来按周六）
        assertEquals("2026-12-27", weekend[0].date)
        val thisWeek = SmartParser.parse("这周内整理实验数据", today)
        assertEquals("2026-12-27", thisWeek[0].date)
    }

    @Test fun noDateFallsBackTodayWithNote() {
        val tasks = SmartParser.parse("记得买猫粮", today)
        assertEquals(1, tasks.size)
        assertEquals("2026-12-22", tasks[0].date)
        assertFalse(tasks[0].note.contains("默认排到今天")) // v2.15：不展示过程解释
        assertEquals("买猫粮", tasks[0].title)
        assertEquals(TaskType.TASK, tasks[0].type)
    }

    @Test fun listWithCommasStaysOneTask() {
        val tasks = SmartParser.parse("买牛奶、鸡蛋、面包", today)
        assertEquals(1, tasks.size)
        assertEquals("买牛奶、鸡蛋、面包", tasks[0].title)
    }

    @Test fun sampleTwo_meetingHomeworkAndDeadline() {
        val tasks = SmartParser.parse("明天下午三点和导师讨论开题方向，晚上整理实验报告，下周五前提交课程论文初稿。", today)
        assertEquals(3, tasks.size)
        assertEquals("和导师讨论开题方向", tasks[0].title)
        assertEquals(TaskType.MEETING, tasks[0].type)
        assertEquals("2026-12-23", tasks[0].date)
        assertEquals("15:00", tasks[0].time)
        assertEquals("导师", tasks[0].objectName)

        assertEquals("整理实验报告", tasks[1].title)
        assertEquals(TaskType.HOMEWORK, tasks[1].type)
        assertEquals("2026-12-23", tasks[1].date)
        assertEquals("20:00", tasks[1].time)
        assertEquals("实验报告", tasks[1].objectName)

        assertEquals("课程论文初稿", tasks[2].title) // v2.1：标题去动词前缀，只留名词短语
        assertEquals(TaskType.HOMEWORK, tasks[2].type)
        assertEquals("2027-01-01", tasks[2].date)
        assertEquals("23:59", tasks[2].time)
        assertTrue(tasks[2].isDeadline)
        assertEquals("课程论文初稿", tasks[2].objectName)
    }

    @Test fun sampleThree_softDatesAndNextMonth() {
        val tasks = SmartParser.parse("过几天把材料交给学委，下个月十号之前完成文献综述。", today)
        assertEquals(2, tasks.size)
        assertEquals("材料交给学委", tasks[0].title)
        assertEquals(TaskType.TASK, tasks[0].type)
        assertEquals("2026-12-25", tasks[0].date)
        assertEquals("材料", tasks[0].objectName)

        assertEquals("文献综述", tasks[1].title)
        assertEquals(TaskType.HOMEWORK, tasks[1].type)
        assertEquals("2027-01-10", tasks[1].date)
        assertEquals("23:59", tasks[1].time)
        assertTrue(tasks[1].isDeadline)
        assertEquals("文献综述", tasks[1].objectName)
    }

    @Test fun twoSentencesGetIndependentDates() {
        val tasks = SmartParser.parse("明天交高数作业。周天给王老师发邮件汇报进度。", today)
        assertEquals(2, tasks.size)
        assertEquals("2026-12-23", tasks[0].date)
        assertEquals(TaskType.HOMEWORK, tasks[0].type)
        assertEquals("2026-12-27", tasks[1].date)
        assertEquals("王老师", tasks[1].objectName)
    }
}
