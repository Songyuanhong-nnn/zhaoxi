package com.zhaoxi.app

import com.zhaoxi.app.data.ScheduleTools
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class V2121Test {
    private fun t(id: String, date: String, title: String = "M$id", time: String? = "09:00", deadline: Boolean = false) =
        TaskItem(id = id, title = title, type = TaskType.MEETING, date = date, time = time, isDeadline = deadline)

    @Test fun shiftRangeMovesBlockWithOffsets() {
        val src = listOf(t("a", "2027-01-01"), t("b", "2027-01-02"), t("out", "2027-01-05"))
        val out = ScheduleTools.shiftRange(src, LocalDate.parse("2027-01-01"), LocalDate.parse("2027-01-02"), LocalDate.parse("2027-01-08"))
        assertEquals("2027-01-08", out[0].date)
        assertEquals("2027-01-09", out[1].date)
        assertEquals("2027-01-05", out[2].date)
        assertEquals("09:00", out[0].time)
        assertTrue(out[0].note.contains("调休平移"))
    }

    @Test fun meetingOcrExtractsNoTimeAndTopic() {
        val raw = "腾讯会议\n会议主题：项目组会\n会议号：123-456-789\n2027年1月5日 15:00-16:00\n链接 https://meeting.tencent.com/dm/abc"
        val d = ScheduleTools.parseMeetingText(raw, LocalDate.of(2026, 12, 28))
        assertNotNull(d)
        assertEquals("123456789", d!!.meetingNo)
        assertEquals("2027-01-05", d.date)
        assertEquals("15:00", d.time)
        assertEquals("项目组会", d.title)
        assertEquals("腾讯会议", d.platform)
    }

    @Test fun billCsvParsesExpensesAndSkipsIncome() {
        val csv = "支付宝账单导出\n交易时间,交易分类,交易对方,商品说明,收/支,金额\n2027-01-02 12:30,餐饮美食,某餐厅,午饭,支出,28.50\n2027-01-02 14:00,转账,张三,退款,收入,100.00\n"
        val rows = ScheduleTools.parseBillCsv(csv)
        assertEquals(1, rows.size)
        assertEquals("2027-01-02", rows[0].date)
        assertEquals(28.50, rows[0].amount, 0.001)
        assertEquals("餐饮", rows[0].category)
    }

    @Test fun ddlFunnelAndPlaceRoundtrip() {
        val today = LocalDate.parse("2026-12-28")
        val tasks = listOf(t("far", "2026-12-30", deadline = false), t("dl", "2026-12-29", deadline = true), t("later", "2027-02-01", deadline = true))
        val f = ScheduleTools.ddlFunnel(tasks, today, 5)
        assertEquals(listOf("dl", "far"), f.map { it.id })
        assertTrue(ScheduleTools.ddlRemainText(java.time.LocalDateTime.parse("2026-12-28T10:00:00"), "2026-12-28", "12:00").contains("小时"))
        val t0 = t("p", "2026-12-29").copy(place = "崇文3-305")
        val back = TaskStore.decode(TaskStore.encode(com.zhaoxi.app.data.AppData(tasks = listOf(t0))))
        assertEquals("崇文3-305", back.tasks[0].place)
    }
}
