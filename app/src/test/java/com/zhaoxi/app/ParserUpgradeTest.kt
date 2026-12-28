package com.zhaoxi.app

import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** v1.1 速记升级：分隔符、语气词、日期映射、时间区间。 */
class ParserUpgradeTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 22) // 周二

    // ---------------------------------------------------------- 日期映射

    @Test fun dayWordMapping() {
        val cases = mapOf(
            "大大前天" to "2026-12-18",
            "大前天" to "2026-12-19",
            "前天" to "2026-12-20",
            "昨天" to "2026-12-21",
            "今天" to "2026-12-22",
            "明天" to "2026-12-23",
            "后天" to "2026-12-24",
            "大后天" to "2026-12-25",
            "大大后天" to "2026-12-26"
        )
        for ((word, expected) in cases) {
            val tasks = SmartParser.parse("${word}交作业", today)
            assertEquals("日期词「$word」", expected, tasks[0].date)
        }
    }

    @Test fun longerDayWordWins() {
        // 「大后天」不能被「后天」抢先匹配，否则会算成 +2 天
        val t = SmartParser.parse("大后天上午九点开组会", today)
        assertEquals("2026-12-25", t[0].date)
        assertEquals("09:00", t[0].time)
    }

    @Test fun workdaysSkipWeekend() {
        // 2026-12-22 周二，3 个工作日 → 12-25 周五
        val t = SmartParser.parse("3个工作日内提交材料", today)
        assertEquals("2026-12-25", t[0].date)
    }

    // ---------------------------------------------------------- 时间区间

    @Test fun timeRangeWithPeriod() {
        val t = SmartParser.parse("明天下午两点到四点半开组会", today)
        assertEquals("14:00", t[0].time)
        assertTrue("终点应写进备注", t[0].note.contains("14:00–16:30"))
    }

    @Test fun timeRangeColon() {
        val t = SmartParser.parse("明天 14:00-16:00 实验室值班", today)
        assertEquals("14:00", t[0].time)
        assertTrue(t[0].note.contains("14:00–16:00"))
    }

    @Test fun timeRangeEndInheritsPeriod() {
        // 「下午两点到四点」= 14:00–16:00，不是 14:00–04:00
        val r = SmartParser.parseTimeRange("下午两点到四点")
        assertNotNull(r)
        assertEquals(LocalTime.of(14, 0), r!!.start)
        assertEquals(LocalTime.of(16, 0), r.end)
    }

    @Test fun timeRangeChineseHour() {
        val r = SmartParser.parseTimeRange("晚上七点半到九点")
        assertNotNull(r)
        assertEquals(LocalTime.of(19, 30), r!!.start)
        assertEquals(LocalTime.of(21, 0), r.end)
    }

    @Test fun singleClockStillWorks() {
        val t = SmartParser.parse("明天下午三点和导师讨论", today)
        assertEquals("15:00", t[0].time)
        assertNull("单点时间不该写区间备注", SmartParser.parseTimeRange("下午三点"))
    }

    // ---------------------------------------------------------- 语气词

    @Test fun speechFillersRemoved() {
        val cleaned = SmartParser.stripSpeechFillers("嗯嗯，那个，明天下午三点，呃，开个组会")
        assertTrue("应去掉「嗯嗯」", !cleaned.contains("嗯"))
        assertTrue("应去掉「呃」", !cleaned.contains("呃"))
        assertTrue("应保留正文", cleaned.contains("开个组会"))
    }

    @Test fun fillerDoesNotEatContent() {
        // 「那个会议室」里的「那个」是指示代词，不能删
        val cleaned = SmartParser.stripSpeechFillers("明天去那个会议室开会")
        assertTrue(cleaned.contains("那个会议室"))
    }

    @Test fun parseWithFillersProducesCleanTitle() {
        val tasks = SmartParser.parse("嗯，就是，明天下午三点，那个，和导师开组会", today)
        assertEquals(1, tasks.size)
        assertEquals("和导师开组会", tasks[0].title)
        assertEquals("15:00", tasks[0].time)
        assertEquals("2026-12-23", tasks[0].date)
        assertEquals(TaskType.MEETING, tasks[0].type)
    }

    @Test fun fillerOnlyInputReturnsEmpty() {
        assertTrue(SmartParser.parse("嗯嗯，呃，啊", today).isEmpty())
    }

    // ---------------------------------------------------------- 分隔符

    @Test fun semicolonSplits() {
        val tasks = SmartParser.parse("明天交高数作业；后天交英语作文", today)
        assertEquals(2, tasks.size)
        assertEquals("2026-12-23", tasks[0].date)
        assertEquals("2026-12-24", tasks[1].date)
    }

    @Test fun multipleSpacesSplit() {
        val tasks = SmartParser.parse("明天交高数作业   后天交英语作文", today)
        assertEquals(2, tasks.size)
    }

    @Test fun quoteContentNotSplit() {
        // 引号/书名号里的逗号不能切开
        val tasks = SmartParser.parse("明天读《高等数学，第三章》", today)
        assertEquals(1, tasks.size)
        assertTrue(tasks[0].title.contains("高等数学"))
    }

    @Test fun englishCommaSplits() {
        val tasks = SmartParser.parse("明天交作业,后天交报告", today)
        assertEquals(2, tasks.size)
    }

    @Test fun mixedDelimiters() {
        val tasks = SmartParser.parse("明天交高数作业、后天交英语作文;大后天开班会", today)
        assertEquals(3, tasks.size)
    }

    // ---------------------------------------------------------- 真实长句（用户截图原句）

    @Test fun userSentencePrecision() {
        val day = LocalDate.of(2026, 12, 23) // 周三
        val s = "今天晚上要把物理作业写完，然后呢明天，后天放假，然后大后天有一场英语考试是早上8点开始，为时两个小时，然后这周末晚上7点有一个实验室组会"
        val t = SmartParser.parse(s, day)
        assertEquals(3, t.size)

        // 今天晚上 → 今天 20:00 物理作业（不能被后面的「后天」抢走日期）
        assertEquals("2026-12-23", t[0].date)
        assertEquals("20:00", t[0].time)
        assertEquals(TaskType.HOMEWORK, t[0].type)
        assertEquals("物理作业", t[0].title)

        // 大后天 8 点开始，为时两小时 → 08:00–10:00
        assertEquals("2026-12-26", t[1].date)
        assertEquals("08:00", t[1].time)
        assertEquals("英语考试", t[1].title)
        assertTrue("应为 08:00–10:00，实际 ${t[1].note}", t[1].note.contains("08:00–10:00"))

        // 这周末晚上 7 点 → 周日 19:00 组会（v2.9.1：周末按周日）
        assertEquals("2026-12-27", t[2].date)
        assertEquals("19:00", t[2].time)
        assertEquals(TaskType.MEETING, t[2].type)
        assertEquals("实验室组会", t[2].title)
    }

    @Test fun dateChosenByPositionNotByPriority() {
        val t = SmartParser.parse("今天交作业，后天放假", LocalDate.of(2026, 12, 23))
        assertEquals(1, t.size)
        assertEquals("2026-12-23", t[0].date)
        assertEquals("作业提交", t[0].title) // v2.14 标题名词化精简
    }

    @Test fun holidayStatementIsNotATask() {
        val t = SmartParser.parse("明天放假，这周六开组会", LocalDate.of(2026, 12, 23))
        assertEquals(1, t.size)
        assertEquals("2026-12-26", t[0].date)
        assertTrue(t[0].title.contains("组会"))
    }

    @Test fun conjunctionSplitsWithoutComma() {
        val t = SmartParser.parse("明天交作业然后后天开组会", LocalDate.of(2026, 12, 23))
        assertEquals(2, t.size)
        assertEquals("2026-12-24", t[0].date)
        assertEquals("2026-12-25", t[1].date)
    }

    @Test fun pureDateFragmentCarriesToNext() {
        val t = SmartParser.parse("明天，下午三点开会", LocalDate.of(2026, 12, 23))
        assertEquals(1, t.size)
        assertEquals("2026-12-24", t[0].date)
        assertEquals("15:00", t[0].time)
        assertEquals("开会", t[0].title)
    }

    @Test fun durationMinutesAddsEnd() {
        val t = SmartParser.parse("明天晚上7点开会为时90分钟", LocalDate.of(2026, 12, 23))
        assertEquals(1, t.size)
        assertEquals("19:00", t[0].time)
        assertTrue(t[0].note.contains("19:00–20:30"))
    }

    @Test fun leadingMeasureWordStripped() {
        val t = SmartParser.parse("这周六晚上7点有一个实验室组会", LocalDate.of(2026, 12, 23))
        assertEquals(1, t.size)
        assertEquals("实验室组会", t[0].title)
        assertEquals("19:00", t[0].time)
    }
}
