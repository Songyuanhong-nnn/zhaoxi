package com.zhaoxi.app

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.data.Workshop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.3.0：作坊工分规则、OCR 关键词兜底与脱敏后的字段约束。 */
class V13LogicTest {

    @Test fun rewardBaseAndBonus() {
        assertEquals(0, Workshop.rewardCoins(0, false))
        assertEquals(10, Workshop.rewardCoins(10, false))
        assertEquals(20, Workshop.rewardCoins(20, false))
        // 满 25 分钟：25 + 10 = 35；强制 ×1.2 = 42
        assertEquals(35, Workshop.rewardCoins(25, false))
        assertEquals(42, Workshop.rewardCoins(25, true))
        // 满 50 分钟：50 + 10 + 10 = 70；强制 84
        assertEquals(70, Workshop.rewardCoins(50, false))
        assertEquals(84, Workshop.rewardCoins(50, true))
        assertEquals(80, Workshop.rewardCoins(60, false))
    }

    @Test fun catalogHasEnoughVarietyAndFiveTiers() {
        assertTrue(Workshop.items.size >= 15)
        assertEquals(5, Workshop.tierNames.size)
        assertEquals((1..5).toSet(), Workshop.items.map { it.tier }.toSet())
        assertEquals(Workshop.items.size, Workshop.items.map { it.id }.toSet().size)
        assertTrue(Workshop.items.all { it.cost > 0 && it.glyph.isNotBlank() })
    }

    @Test fun courseJsonParsing() {
        val raw = """```json
            [{"name":"高等数学","weekday":1,"startPeriod":1,"endPeriod":2,"weeks":"1-16","place":"理工楼302","teacher":"张"},
             {"name":"大学物理实验","weekday":"周三","startPeriod":"5-6节","weeks":"单周","place":"","teacher":""}]
        ```"""
        val list = KbOcr.coursesFrom(raw)
        assertEquals(2, list.size)
        assertEquals("高等数学", list[0].name)
        assertEquals(1, list[0].weekday)
        assertEquals(2, list[0].endPeriod)
        assertEquals("1-16", list[0].weeks)
        assertEquals(3, list[1].weekday)
        assertEquals(5, list[1].startPeriod)
        assertEquals(6, list[1].endPeriod)
        assertEquals("1,3,5,7,9,11,13,15", list[1].weeks)
        assertEquals("实验", list[1].kind)
    }

    @Test fun courseKeywordFallbackFromTextLines() {
        val raw = "课程表\n高等数学 周一 1-2节 1-16周 理工楼302\n英语 周四 3-4节 单周 文科楼105"
        val list = KbOcr.coursesFrom(raw)
        assertEquals(2, list.size)
        assertEquals(1, list[0].weekday)
        assertEquals(1, list[0].startPeriod)
        assertEquals("理工楼302", list[0].place)
        assertEquals("1-16", list[0].weeks)
        assertEquals(4, list[1].weekday)
        assertEquals("1,3,5,7,9,11,13,15", list[1].weeks)
    }

    @Test fun examKeywordFallbackDropsTicketNo() {
        val raw = "科目：大学英语\n时间：2027年1月8日 09:00-11:00\n地点：文汇楼201\n座位：17\n准考证号：320123456"
        val e = KbOcr.parseExamFromKeywords(raw)
        assertNotNull(e)
        assertEquals("大学英语", e!!.subject)
        assertEquals("2027-01-08", e.date)
        assertEquals("09:00", e.startTime)
        assertEquals("11:00", e.endTime)
        assertEquals("文汇楼201", e.place)
        assertEquals("17", e.seatNo)
        assertEquals("", e.ticketNo)
    }

    @Test fun garbageTextGivesNoCourseAndNoExam() {
        assertTrue(KbOcr.coursesFrom("这张图片有点糊，看不清").isEmpty())
        assertEquals(null, KbOcr.parseExamFromKeywords("无有效信息"))
        assertFalse(KbOcr.coursesFrom("周一 1-2节 高数").isEmpty())
    }
}
