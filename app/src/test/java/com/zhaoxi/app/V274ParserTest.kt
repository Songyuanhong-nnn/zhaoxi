package com.zhaoxi.app

import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v2.7.4：用户给的真实口语句——记一下指令、放假、日期区间+每天、月底一周、跨句补时间。 */
class V274ParserTest {
    private val today = LocalDate.of(2026, 12, 26)

    @Test fun commandOnlyTailIsIgnored() {
        val list = SmartParser.parse("今天晚上5点~6点有一场这个物理考试，帮我记一下", today, 15)
        assertEquals("只生成一条考试", 1, list.size)
        val t = list[0]
        assertEquals("物理考试", t.title)
        assertEquals(TaskType.EXAM, t.type)
        assertEquals("2026-12-26", t.date)
        assertEquals("17:00", t.time)
        assertTrue("带起止时段", t.note.contains("17:00–18:00"))
    }

    @Test fun holidayStatementProducesNoTask() {
        val list = SmartParser.parse("然后呢明天，后天是放假的", today, 15)
        assertTrue("放假陈述不应变成待办: $list", list.isEmpty())
    }

    @Test fun nextTuesdayLabMeeting() {
        val list = SmartParser.parse("然后呢到下周二的晚上7点~8点有个实验室组会", today, 15)
        assertEquals(1, list.size)
        assertEquals("实验室组会", list[0].title)
        assertEquals(TaskType.MEETING, list[0].type)
        assertEquals("2026-12-29", list[0].date)
        assertEquals("19:00", list[0].time)
        assertTrue(list[0].note.contains("19:00–20:00"))
    }

    @Test fun dateRangeWithDailyExpandsEachDay() {
        val list = SmartParser.parse("然后在10月1日到10月4日，每天上午4点有一场比赛", today, 15)
        assertEquals("每天展开成 4 条", 4, list.size)
        assertEquals(listOf("2027-10-01", "2027-10-02", "2027-10-03", "2027-10-04"), list.map { it.date })
        assertTrue(list.all { it.title == "比赛" })
        assertTrue(list.all { it.time == "04:00" })
    }

    @Test fun endOfNovemberWeekWindow() {
        val list = SmartParser.parse("并且在11月底的一个星期之内。我要出去旅游", today, 15)
        assertEquals(1, list.size)
        val t = list[0]
        assertEquals(TaskType.TRIP, t.type)
        assertEquals("2027-11-30", t.date)
        assertTrue("备注写明 7 天与结束日期: ${t.note}", t.note.contains("7 天") && t.note.contains("2027-12-06"))
        assertTrue("多日行程不提示补钟点", !t.note.contains("未说明具体时间"))
    }

    @Test fun trailingTimeAfterPeriodIsMergedIntoMovie() {
        val list = SmartParser.parse("对了，在明天晚上我要看一场电影大概。8点~9点。", today, 15)
        assertEquals(1, list.size)
        val t = list[0]
        assertEquals(TaskType.MOVIE, t.type)
        assertEquals("2026-12-27", t.date)
        assertEquals("20:00", t.time)
        assertTrue("晚上时段沿用: ${t.note}", t.note.contains("20:00–21:00"))
    }
}
