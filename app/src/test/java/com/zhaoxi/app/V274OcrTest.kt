package com.zhaoxi.app

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.parser.TimetableParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.7.4：离线 OCR 文字 -> 课表网格重建 / 准考证结构化。 */
class V274OcrTest {
    private fun ln(t: String, left: Int, top: Int, width: Int = 90, height: Int = 18) =
        TimetableParser.BoxLine(t, left, top, left + width, top + height)

    private fun grid(): List<TimetableParser.BoxLine> = listOf(
        // 表头：周一~周五 五列（中心 175 / 275 / 375 / 475 / 575）
        ln("节次", 20, 100, 50), ln("周一", 150, 100, 50), ln("周二", 250, 100, 50),
        ln("周三", 350, 100, 50), ln("周四", 450, 100, 50), ln("周五", 550, 100, 50),
        // 节次行：1-2 节（160-180）、3-4 节（240-260）
        ln("1-2节", 20, 160, 50), ln("3-4节", 20, 240, 50),
        // 周一 1-2 节：高等数学A
        ln("高等数学A", 130, 162, 90), ln("1-16周", 130, 180, 90),
        ln("理工楼302", 130, 198, 90), ln("张老师", 130, 216, 90),
        // 周三 3-4 节：大学英语（双周）
        ln("大学英语", 330, 242, 90), ln("3-16周(双)", 330, 260, 90),
        ln("文科楼205", 330, 278, 90), ln("李老师", 330, 296, 90),
        // 周五 3-4 节：实验课（地点用短代码）
        ln("大学物理实验", 530, 242, 90), ln("5-12周", 530, 260, 90),
        ln("A302", 530, 278, 60), ln("王教授", 530, 296, 90)
    )

    @Test fun gridTimetableReconstructedByCoordinates() {
        val list = TimetableParser.parse(grid())
        assertEquals("应识别 3 门课: ${list.map { it.name }}", 3, list.size)

        val math = list.first { it.name.contains("高等数学") }
        assertEquals(1, math.weekday)
        assertEquals(1, math.startPeriod)
        assertEquals(2, math.endPeriod)
        assertEquals("1-16", math.weeks)
        assertEquals("理工楼302", math.place)
        assertEquals("张", math.teacher.take(1))
        assertEquals("讲课", math.kind)

        val eng = list.first { it.name.contains("大学英语") }
        assertEquals(3, eng.weekday)
        assertEquals(3, eng.startPeriod)
        assertEquals(4, eng.endPeriod)
        assertEquals("4,6,8,10,12,14,16", eng.weeks)
        assertEquals("文科楼205", eng.place)

        val phy = list.first { it.name.contains("物理实验") }
        assertEquals(5, phy.weekday)
        assertEquals("5-12", phy.weeks)
        assertEquals("A302", phy.place)
        assertEquals("实验", phy.kind)
    }

    @Test fun examTicketWithYearDateRange() {
        val raw = """
            准考证
            姓名 张三
            准考证号 110101200001011234
            考试科目：大学英语
            考试时间：2026年12月26日 上午 9:00-11:00
            考试地点：教A302
            座位号：12
        """.trimIndent()
        val list = KbOcr.parseExams(raw)
        assertEquals(1, list.size)
        val e = list[0]
        assertEquals("大学英语", e.subject)
        assertEquals("2026-12-26", e.date)
        assertEquals("09:00", e.startTime)
        assertEquals("11:00", e.endTime)
        assertEquals("教A302", e.place)
        assertEquals("12", e.seatNo)
        assertEquals("准考证号不入库", "", e.ticketNo)
    }

    @Test fun examTicketCollapsedLineAfternoon() {
        val raw = "考试科目 高等数学 考试时间 2027年1月8日 下午2:30-4:30 考试地点 理工楼302 座位号 8 准考证号 110101200001011234"
        val e = KbOcr.parseExams(raw).single()
        assertEquals("高等数学", e.subject)
        assertEquals("2027-01-08", e.date)
        assertEquals("14:30", e.startTime)
        assertEquals("16:30", e.endTime)
        assertEquals("理工楼302", e.place)
        assertEquals("8", e.seatNo)
        assertTrue("不能保存准考证号", e.ticketNo.isEmpty())
    }

    @Test fun examTicketSingleAfternoonTime() {
        val raw = "考试科目：物理\n考试时间：12月30日 下午2:00\n考试地点：一教201"
        val e = KbOcr.parseExams(raw).single()
        assertEquals("物理", e.subject)
        assertEquals("14:00", e.startTime)
        assertEquals("", e.endTime)
        assertTrue("12月30日应解析", e.date.endsWith("-12-30"))
    }
}
