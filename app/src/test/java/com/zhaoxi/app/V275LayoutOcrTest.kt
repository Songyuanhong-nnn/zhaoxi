package com.zhaoxi.app

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.ai.OcrBoxLine
import com.zhaoxi.app.ai.OcrPreprocessor
import com.zhaoxi.app.parser.DocumentLayout
import com.zhaoxi.app.parser.TimetableParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tan

/** v2.7.5：整页版面分析 —— 倾斜校正、XY-Cut 分区、一页多份准考证、表头列名考试表、转置课表。 */
class V275LayoutOcrTest {

    @Test fun skewEstimatorFindsFiveDegreeTilt() {
        val w = 320; val h = 220
        val lum = IntArray(w * h) { 255 }
        val t = tan(Math.toRadians(5.0))
        // 画三条向右下倾斜 5° 的「文字行」，每行由一段段深色块组成
        for (line in 0..2) {
            val y0 = 70.0 + line * 35
            for (x in 40..280) {
                val y = (y0 + (x - 160) * t).roundToInt()
                for (dy in -2..2) for (dx in 0..3) {
                    val xx = x + dx; val yy = y + dy
                    if (xx in 0 until w && yy in 0 until h) lum[yy * w + xx] = 20
                }
            }
        }
        val est = OcrPreprocessor.estimateSkew(lum, w, h)
        assertTrue("估计角应接近 +5°，实际 $est", abs(est - 5f) <= 1.01f)
        val zero = IntArray(w * h) { 255 }
        for (line in 0..2) for (x in 40..280) for (dy in -2..2) for (dx in 0..3) zero[(70 + line * 35 + dy) * w + x + dx] = 20
        assertTrue("水平文字应估计为 0° 附近", abs(OcrPreprocessor.estimateSkew(zero, w, h)) <= 1.01f)
    }

    private fun ln(t: String, l: Int, top: Int, w: Int = 110, h: Int = 20) = OcrBoxLine(t, l, top, l + w, top + h)

    @Test fun sideBySideTicketsSplitIntoTwoDocuments() {
        val left = listOf(
            ln("准考证", 20, 40, 80), ln("姓名 张三", 20, 70, 110), ln("考试科目：大学英语", 20, 100, 170),
            ln("考试时间：2026年12月26日 上午9:00-11:00", 20, 130, 260), ln("考试地点：教A302", 20, 160, 150)
        )
        val right = listOf(
            ln("准考证", 560, 40, 80), ln("姓名 李四", 560, 70, 110), ln("考试科目：高等数学", 560, 100, 170),
            ln("考试时间：2026年12月27日 下午2:30-4:30", 560, 130, 260), ln("考试地点：理工楼201", 560, 160, 150)
        )
        val docs = DocumentLayout.splitDocuments(left + right)
        assertEquals("左右并排两张准考证应切成 2 份: ${docs.map { it.text.take(16) }}", 2, docs.size)
        val exams = docs.flatMap { KbOcr.parseExams(it.text) }
        assertEquals(2, exams.size)
        assertEquals(setOf("大学英语", "高等数学"), exams.map { it.subject }.toSet())
        assertEquals("14:30", exams.first { it.subject == "高等数学" }.startTime)
    }

    @Test fun headerColumnExamTableParsed() {
        val lines = listOf(
            ln("考试科目", 10, 100, 70), ln("考试时间", 210, 100, 70),
            ln("考试地点", 410, 100, 70), ln("座位号", 610, 100, 55),
            ln("大学英语", 10, 150, 85), ln("2026年12月26日 上午9:00-11:00", 170, 150, 230),
            ln("教A302", 410, 150, 60), ln("12", 620, 150, 25),
            ln("高等数学", 10, 210, 85), ln("2026年12月27日 下午2:30-4:30", 170, 210, 230),
            ln("理工楼201", 410, 210, 70), ln("5", 620, 210, 18)
        )
        val exams = DocumentLayout.parseExamTable(lines)
        assertEquals("两行应解析成两场考试: $exams", 2, exams.size)
        val eng = exams.first { it.subject == "大学英语" }
        assertEquals("2026-12-26", eng.date); assertEquals("09:00", eng.startTime); assertEquals("11:00", eng.endTime)
        assertEquals("教A302", eng.place); assertEquals("12", eng.seatNo)
        val math = exams.first { it.subject == "高等数学" }
        assertEquals("2026-12-27", math.date); assertEquals("14:30", math.startTime); assertEquals("16:30", math.endTime)
        assertEquals("5", math.seatNo)
    }

    @Test fun multipleExamsInOneNoticeText() {
        val raw = """
            2026 年秋季期末考试安排
            考试科目：大学英语
            考试时间：2026年12月26日 上午9:00-11:00
            考试地点：教A302
            考试科目：高等数学
            考试时间：2026年12月27日 下午2:30-4:30
            考试地点：理工楼201
        """.trimIndent()
        val list = KbOcr.parseExams(raw)
        assertEquals(2, list.size)
        assertEquals(listOf("大学英语", "高等数学"), list.map { it.subject })
        assertEquals("14:30", list[1].startTime)
    }

    @Test fun transposedTimetableWeekdayRowsPeriodColumns() {
        // 转置课表：列=节次（1-2节 / 3-4节 横排在上方），行=星期（周一 / 周二 竖排在左侧）
        val lines = listOf(
            TimetableParser.BoxLine("1-2节", 150, 10, 210, 30),
            TimetableParser.BoxLine("3-4节", 350, 10, 410, 30),
            TimetableParser.BoxLine("周一", 10, 100, 50, 120),
            TimetableParser.BoxLine("周二", 10, 200, 50, 220),
            TimetableParser.BoxLine("周三", 10, 300, 50, 320),
            TimetableParser.BoxLine("周四", 10, 400, 50, 420),
            TimetableParser.BoxLine("周五", 10, 500, 50, 520),
            // 周一 1-2 节
            TimetableParser.BoxLine("高等数学A", 150, 100, 230, 118),
            TimetableParser.BoxLine("1-16周", 150, 118, 210, 136),
            TimetableParser.BoxLine("理工楼302", 150, 136, 230, 154),
            // 周二 3-4 节
            TimetableParser.BoxLine("大学英语", 350, 200, 430, 218),
            TimetableParser.BoxLine("3-16周(双)", 350, 218, 440, 236),
            TimetableParser.BoxLine("文科楼205", 350, 236, 430, 254)
        )
        val list = TimetableParser.parse(lines)
        assertEquals("竖表/转置课表应解析出 2 门课: ${list.map { it.name }}", 2, list.size)
        val math = list.first { it.name.contains("高等数学") }
        assertEquals(1, math.weekday); assertEquals(1, math.startPeriod); assertEquals(2, math.endPeriod)
        assertEquals("理工楼302", math.place)
        val eng = list.first { it.name.contains("大学英语") }
        assertEquals(2, eng.weekday); assertEquals(3, eng.startPeriod); assertEquals(4, eng.endPeriod)
        assertEquals("4,6,8,10,12,14,16", eng.weeks)
    }
}
